package com.inspector.pro.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.inspector.pro.R
import com.inspector.pro.model.Capture
import com.inspector.pro.model.Hit
import com.inspector.pro.model.UiNode

/** Full-screen accessibility overlay: tap anywhere to select the element under the finger. */
class PickOverlay(
    private val ctx: Context,
    private val wm: WindowManager,
    private val capture: Capture,
    private val onClose: () -> Unit,
    private val onOpen: () -> Unit
) {
    private var selected: Int? = null
    private val root = FrameLayout(ctx)
    private val info = TextView(ctx)

    private val drawView = object : View(ctx) {
        private val fill = Paint().apply { color = 0x3300E5FF; style = Paint.Style.FILL }
        private val stroke = Paint().apply { color = 0xFF00E5FF.toInt(); style = Paint.Style.STROKE; strokeWidth = 4f }
        private val loc = IntArray(2)
        override fun onDraw(canvas: Canvas) {
            val s = selected ?: return
            val n = capture.nodes[s]
            getLocationOnScreen(loc)
            canvas.save()
            canvas.translate(-loc[0].toFloat(), -loc[1].toFloat())
            val r = RectF(n.left.toFloat(), n.top.toFloat(), n.right.toFloat(), n.bottom.toFloat())
            canvas.drawRect(r, fill)
            canvas.drawRect(r, stroke)
            canvas.restore()
        }
    }

    private fun dp(v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    private fun chip(label: String, click: () -> Unit) = TextView(ctx).apply {
        text = label
        setTextColor(Color.WHITE)
        textSize = 14f
        setPadding(dp(14), dp(8), dp(14), dp(8))
        background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(0xFF1F2937.toInt()) }
        setOnClickListener { click() }
    }

    fun show() {
        drawView.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_DOWN) select(Hit.find(capture.nodes, e.rawX.toInt(), e.rawY.toInt()))
            true
        }
        root.addView(drawView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(0xF0111827.toInt()) }
        }
        info.setTextColor(Color.WHITE)
        info.textSize = 13f
        info.text = ctx.getString(R.string.tap_to_select)
        card.addView(info)
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, 0) }
        row.addView(chip(ctx.getString(R.string.panel_open)) { onOpen() })
        row.addView(View(ctx), LinearLayout.LayoutParams(dp(8), 1))
        row.addView(chip(ctx.getString(R.string.panel_done)) { onClose() })
        card.addView(row)
        val lp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
        lp.setMargins(dp(12), 0, dp(12), dp(48))
        root.addView(card, lp)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        wm.addView(root, params)
    }

    fun dismiss() {
        try { wm.removeView(root) } catch (_: Exception) {}
    }

    private fun select(i: Int?) {
        selected = i
        InspectorBridge.selectedIndex.value = i
        info.text = if (i == null) ctx.getString(R.string.tap_to_select) else describe(capture.nodes[i])
        drawView.invalidate()
    }

    private fun describe(n: UiNode): String {
        val na = ctx.getString(R.string.unavailable)
        return "${n.shortClass}  #${n.index}\n" +
            "id: ${n.resourceId ?: na}\n" +
            "text: ${n.text ?: n.contentDescription ?: "—"}\n" +
            "${capture.dpStr(n.width)}×${capture.dpStr(n.height)} dp @ (${capture.dpStr(n.left)}, ${capture.dpStr(n.top)})"
    }
}
