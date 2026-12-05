package com.inspector.pro.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class UiNode(
    val index: Int,
    val parent: Int,
    val depth: Int,
    val packageName: String?,
    val className: String?,
    val resourceId: String?,
    val text: String?,
    val contentDescription: String?,
    val hintText: String?,
    val tooltip: String?,
    val paneTitle: String?,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val clickable: Boolean,
    val longClickable: Boolean,
    val focusable: Boolean,
    val focused: Boolean,
    val scrollable: Boolean,
    val enabled: Boolean,
    val checkable: Boolean,
    val checked: Boolean,
    val selected: Boolean,
    val editable: Boolean,
    val password: Boolean,
    val visible: Boolean,
    val important: Boolean,
    val redacted: Boolean,
    val textSizePx: Float?,
    val kind: String,
    val customView: Boolean,
    val bgColor: String? = null,
    val textColor: String? = null,
    val children: List<Int> = emptyList(),
    val unavailable: List<String> = emptyList()
) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val hasBounds: Boolean get() = width > 0 && height > 0
    val shortClass: String get() = className?.substringAfterLast('.') ?: "View"

    private fun JSONObject.putN(k: String, v: Any?) { put(k, v ?: JSONObject.NULL) }

    fun toJson(): JSONObject = JSONObject().apply {
        putN("index", index); putN("parent", parent); putN("depth", depth)
        putN("package", packageName); putN("className", className); putN("resourceId", resourceId)
        putN("text", text); putN("contentDescription", contentDescription)
        putN("hintText", hintText); putN("tooltip", tooltip); putN("paneTitle", paneTitle)
        putN("left", left); putN("top", top); putN("right", right); putN("bottom", bottom)
        putN("width", width); putN("height", height)
        putN("clickable", clickable); putN("longClickable", longClickable)
        putN("focusable", focusable); putN("focused", focused)
        putN("scrollable", scrollable); putN("enabled", enabled)
        putN("checkable", checkable); putN("checked", checked); putN("selected", selected)
        putN("editable", editable); putN("password", password)
        putN("visibleToUser", visible); putN("important", important)
        putN("redacted", redacted)
        putN("textSizePx", textSizePx?.toDouble())
        putN("kind", kind); putN("customView", customView)
        putN("bgColorEstimated", bgColor); putN("textColorEstimated", textColor)
        putN("children", JSONArray(children))
        putN("unavailable", JSONArray(unavailable))
    }

    companion object {
        private fun JSONObject.s(k: String): String? = if (isNull(k)) null else getString(k)

        fun fromJson(o: JSONObject): UiNode {
            val ch = o.optJSONArray("children")
            val un = o.optJSONArray("unavailable")
            return UiNode(
                index = o.getInt("index"), parent = o.getInt("parent"), depth = o.getInt("depth"),
                packageName = o.s("package"), className = o.s("className"), resourceId = o.s("resourceId"),
                text = o.s("text"), contentDescription = o.s("contentDescription"),
                hintText = o.s("hintText"), tooltip = o.s("tooltip"), paneTitle = o.s("paneTitle"),
                left = o.getInt("left"), top = o.getInt("top"), right = o.getInt("right"), bottom = o.getInt("bottom"),
                clickable = o.getBoolean("clickable"), longClickable = o.getBoolean("longClickable"),
                focusable = o.getBoolean("focusable"), focused = o.getBoolean("focused"),
                scrollable = o.getBoolean("scrollable"), enabled = o.getBoolean("enabled"),
                checkable = o.getBoolean("checkable"), checked = o.getBoolean("checked"),
                selected = o.getBoolean("selected"), editable = o.getBoolean("editable"),
                password = o.getBoolean("password"), visible = o.getBoolean("visibleToUser"),
                important = o.getBoolean("important"), redacted = o.getBoolean("redacted"),
                textSizePx = if (o.isNull("textSizePx")) null else o.getDouble("textSizePx").toFloat(),
                kind = o.getString("kind"), customView = o.getBoolean("customView"),
                bgColor = o.s("bgColorEstimated"), textColor = o.s("textColorEstimated"),
                children = List(ch?.length() ?: 0) { ch!!.getInt(it) },
                unavailable = List(un?.length() ?: 0) { un!!.getString(it) }
            )
        }
    }
}

data class Capture(
    val id: Long,
    val packageName: String,
    val appLabel: String,
    val timestamp: Long,
    val screenshotPath: String?,
    val screenshotNote: String?,
    val widthPx: Int,
    val heightPx: Int,
    val density: Float,
    val flags: List<String>,
    val nodes: List<UiNode>
) {
    fun dp(px: Int): Float = px / density
    fun dpStr(px: Int): String = f1(px / density)

    companion object {
        val LIMITATIONS = listOf(
            "Padding / margin values (only computed from bounds)",
            "Font family, weight and line height",
            "Corner radius, elevation, shadows, gradients",
            "Background drawables and image/icon source files (colors are estimated from the screenshot)",
            "Text size on Android 12 and older (needs Android 13+)",
            "Screenshot on Android 10 and older, and on secure (FLAG_SECURE) screens",
            "Content of password and editable fields (redacted by design)"
        )
    }
}

fun f1(v: Float): String = String.format(Locale.US, "%.1f", v).removeSuffix(".0")

object Hit {
    /** Deepest / top-most visible node containing the screen point. */
    fun find(nodes: List<UiNode>, x: Int, y: Int): Int? {
        var best: UiNode? = null
        for (n in nodes) {
            if (!n.visible || !n.hasBounds) continue
            if (x < n.left || x >= n.right || y < n.top || y >= n.bottom) continue
            val b = best
            if (b == null || n.depth > b.depth ||
                (n.depth == b.depth && n.width.toLong() * n.height <= b.width.toLong() * b.height)
            ) best = n
        }
        return best?.index
    }
}
