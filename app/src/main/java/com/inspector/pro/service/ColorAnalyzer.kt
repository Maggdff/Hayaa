package com.inspector.pro.service

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.inspector.pro.model.UiNode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Colors are ESTIMATED from the screenshot pixels and always labelled as such. */
object ColorAnalyzer {
    fun annotate(bmp: Bitmap, nodes: List<UiNode>): List<UiNode> = nodes.map { n ->
        if (!n.visible || n.width < 4 || n.height < 4) return@map n
        val bg = background(bmp, n) ?: return@map n
        val needText = n.text != null || (n.contentDescription != null && n.kind == "button")
        val tc = if (needText) textColor(bmp, n, bg) else null
        n.copy(bgColor = hex(bg), textColor = tc?.let { hex(it) })
    }

    /** Paints over password / redacted fields so sensitive content never lands in a saved screenshot. */
    fun maskSensitive(bmp: Bitmap, nodes: List<UiNode>) {
        val c = Canvas(bmp)
        val p = Paint().apply { color = Color.DKGRAY; style = Paint.Style.FILL }
        nodes.filter { it.password || it.redacted }.forEach {
            c.drawRect(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat(), p)
        }
    }

    private fun hex(c: Int) = String.format("#%06X", c and 0xFFFFFF)

    private fun background(bmp: Bitmap, n: UiNode): Int? {
        val l = max(n.left, 0)
        val t = max(n.top, 0)
        val rt = min(n.right, bmp.width) - 1
        val b = min(n.bottom, bmp.height) - 1
        if (rt - l < 3 || b - t < 3) return null
        val counts = HashMap<Int, Int>()
        val rep = HashMap<Int, Int>()
        fun add(x: Int, y: Int) {
            val c = bmp.getPixel(x.coerceIn(0, bmp.width - 1), y.coerceIn(0, bmp.height - 1))
            val k = c and 0x00F8F8F8
            counts[k] = (counts[k] ?: 0) + 1
            if (!rep.containsKey(k)) rep[k] = c
        }
        val steps = 8
        for (i in 0..steps) {
            val x = l + (rt - l) * i / steps
            val y = t + (b - t) * i / steps
            add(x, t + 1); add(x, b - 1); add(l + 1, y); add(rt - 1, y)
        }
        val best = counts.maxByOrNull { it.value }?.key ?: return null
        return rep[best]
    }

    private fun textColor(bmp: Bitmap, n: UiNode, bg: Int): Int? {
        val l = max(n.left, 0)
        val t = max(n.top, 0)
        val rt = min(n.right, bmp.width) - 1
        val b = min(n.bottom, bmp.height) - 1
        if (rt - l < 3 || b - t < 3) return null
        val counts = HashMap<Int, Int>()
        val rep = HashMap<Int, Int>()
        val g = 20
        for (i in 0 until g) for (j in 0 until g) {
            val x = l + (rt - l) * i / (g - 1)
            val y = t + (b - t) * j / (g - 1)
            val c = bmp.getPixel(x, y)
            val d = abs(Color.red(c) - Color.red(bg)) + abs(Color.green(c) - Color.green(bg)) + abs(Color.blue(c) - Color.blue(bg))
            if (d > 150) {
                val k = c and 0x00F0F0F0
                counts[k] = (counts[k] ?: 0) + 1
                if (!rep.containsKey(k)) rep[k] = c
            }
        }
        if (counts.values.sum() < 3) return null
        return rep[counts.maxByOrNull { it.value }?.key]
    }
}
