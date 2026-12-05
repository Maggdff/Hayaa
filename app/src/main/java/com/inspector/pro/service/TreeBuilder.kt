package com.inspector.pro.service

import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.RequiresApi
import com.inspector.pro.model.UiNode

/** Walks a real AccessibilityNodeInfo tree. Only values reported by the system are stored. */
class TreeBuilder(private val density: Float) {
    private val nodes = ArrayList<UiNode>()
    private val kids = ArrayList<MutableList<Int>>()

    fun build(root: AccessibilityNodeInfo): List<UiNode> {
        walk(root, -1, 0)
        return nodes.mapIndexed { i, n -> n.copy(children = kids[i]) }
    }

    private fun walk(n: AccessibilityNodeInfo, parent: Int, depth: Int) {
        if (nodes.size >= MAX_NODES || depth > MAX_DEPTH) return
        val idx = nodes.size
        val r = Rect()
        n.getBoundsInScreen(r)
        val cls = n.className?.toString()
        val pwd = n.isPassword
        val editable = n.isEditable
        val showingHint = n.isShowingHintText
        val rawText = n.text?.toString()?.takeIf { it.isNotEmpty() }
        val redact = pwd || (editable && !showingHint && rawText != null)
        val text = if (redact || showingHint) null else rawText
        val hint = (if (showingHint) rawText else null) ?: n.hintText?.toString()
        val resId = n.viewIdResourceName
        val kind = classify(cls, editable, r, text)

        val unavailable = ArrayList<String>()
        if (resId == null) unavailable.add("resourceId")
        if (cls == null) unavailable.add("className")
        if (redact) unavailable.add("text (redacted: password / editable field)")
        if (r.width() <= 0 || r.height() <= 0) unavailable.add("bounds (empty)")
        var textSize: Float? = null
        if (Build.VERSION.SDK_INT >= 33 && text != null) textSize = readTextSize(n)
        if (text != null && textSize == null) unavailable.add("textSize")

        nodes.add(
            UiNode(
                index = idx, parent = parent, depth = depth,
                packageName = n.packageName?.toString(), className = cls, resourceId = resId,
                text = text, contentDescription = n.contentDescription?.toString(),
                hintText = hint, tooltip = n.tooltipText?.toString(), paneTitle = n.paneTitle?.toString(),
                left = r.left, top = r.top, right = r.right, bottom = r.bottom,
                clickable = n.isClickable, longClickable = n.isLongClickable,
                focusable = n.isFocusable, focused = n.isFocused,
                scrollable = n.isScrollable, enabled = n.isEnabled,
                checkable = n.isCheckable, checked = n.isChecked, selected = n.isSelected,
                editable = editable, password = pwd, visible = n.isVisibleToUser,
                important = n.isImportantForAccessibility, redacted = redact,
                textSizePx = textSize, kind = kind, customView = isCustom(cls),
                unavailable = unavailable
            )
        )
        kids.add(ArrayList())
        if (parent >= 0) kids[parent].add(idx)

        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            walk(c, idx, depth + 1)
            @Suppress("DEPRECATION")
            c.recycle()
        }
    }

    @RequiresApi(33)
    private fun readTextSize(n: AccessibilityNodeInfo): Float? = try {
        if (n.refreshWithExtraData(AccessibilityNodeInfo.EXTRA_DATA_RENDERING_INFO_KEY, Bundle())) {
            n.extraRenderingInfo?.textSizeInPx?.takeIf { it > 0f }
        } else null
    } catch (e: Exception) {
        null
    }

    private fun isCustom(cls: String?): Boolean =
        cls != null && !cls.startsWith("android.") && !cls.startsWith("androidx.") &&
            !cls.startsWith("com.google.android.material.") && !cls.startsWith("com.android.")

    private fun classify(cls: String?, editable: Boolean, r: Rect, text: String?): String {
        val c = cls ?: ""
        return when {
            c.contains("WebView") -> "web"
            c.contains("RecyclerView") || c.contains("ListView") || c.contains("GridView") ||
                c.contains("ViewPager") || c.contains("LazyColumn") -> "list"
            c.contains("ScrollView") -> "scroll"
            editable || c.contains("EditText") -> "input"
            c.contains("Switch") || c.contains("CheckBox") || c.contains("RadioButton") ||
                c.contains("ToggleButton") -> "toggle"
            c.endsWith("Button") -> "button"
            c.contains("ImageView") -> {
                val limit = (64 * density).toInt()
                if (maxOf(r.width(), r.height()) <= limit) "icon" else "image"
            }
            c.contains("TextView") || text != null -> "text"
            c.contains("Layout") || c.contains("ViewGroup") -> "container"
            else -> "view"
        }
    }

    companion object {
        const val MAX_NODES = 6000
        const val MAX_DEPTH = 80
    }
}
