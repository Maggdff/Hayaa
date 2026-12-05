package com.inspector.pro.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.RequiresApi
import com.inspector.pro.InspectorApp
import com.inspector.pro.MainActivity
import com.inspector.pro.R
import com.inspector.pro.model.Capture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class InspectorService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: InspectorService? = null
    }

    private lateinit var wm: WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var panel: LinearLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var pick: PickOverlay? = null
    private var capturing = false

    private val repo get() = (application as InspectorApp).repo

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        InspectorBridge.connected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) { /* inspection is on demand only */ }
    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        removePick()
        removePanel()
        instance = null
        InspectorBridge.connected.value = false
        scope.cancel()
        return super.onUnbind(intent)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_SHORT).show()

    // ───────────────────────── floating panel ─────────────────────────

    fun showPanel() {
        if (panel != null) return
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(4))
            background = GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(0xE6111827.toInt()) }
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = dp(8); y = dp(140) }

        val handle = TextView(this).apply {
            text = "⠿"; setTextColor(Color.LTGRAY); textSize = 18f; setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnTouchListener(object : View.OnTouchListener {
                var sx = 0; var sy = 0; var tx = 0f; var ty = 0f
                override fun onTouch(v: View, e: MotionEvent): Boolean {
                    when (e.action) {
                        MotionEvent.ACTION_DOWN -> { sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY }
                        MotionEvent.ACTION_MOVE -> {
                            lp.x = sx + (e.rawX - tx).toInt(); lp.y = sy + (e.rawY - ty).toInt()
                            try { wm.updateViewLayout(box, lp) } catch (_: Exception) {}
                        }
                    }
                    return true
                }
            })
        }
        box.addView(handle)
        box.addView(chip(getString(R.string.panel_capture), 0xFF0E7490.toInt()) { startCapture(false) })
        box.addView(chip(getString(R.string.panel_pick), 0xFF6D28D9.toInt()) { startCapture(true) })
        box.addView(chip(getString(R.string.panel_close), 0xFF374151.toInt()) { removePick(); removePanel() })
        try {
            wm.addView(box, lp)
            panel = box; panelParams = lp
        } catch (e: Exception) { /* window could not be added */ }
    }

    private fun chip(label: String, color: Int, click: () -> Unit) = TextView(this).apply {
        text = label; setTextColor(Color.WHITE); textSize = 13f
        setPadding(dp(12), dp(8), dp(12), dp(8))
        background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(color) }
        setOnClickListener { click() }
    }.also { it.layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(4) } }

    private fun removePanel() {
        panel?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        panel = null
    }

    private fun removePick() {
        pick?.dismiss(); pick = null
    }

    // ───────────────────────── capture ─────────────────────────

    /** Finds the top-most application window that does not belong to this app. */
    private fun findTargetRoot(): AccessibilityNodeInfo? {
        try {
            for (w in windows) {
                if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
                val r = w.root ?: continue
                if (r.packageName?.toString() == packageName) {
                    @Suppress("DEPRECATION") r.recycle(); continue
                }
                return r
            }
        } catch (_: Exception) {}
        val r = rootInActiveWindow
        return if (r != null && r.packageName?.toString() != packageName) r else null
    }

    private fun startCapture(thenPick: Boolean) {
        if (capturing) return
        val probe = findTargetRoot()
        if (probe == null) { toast(R.string.no_target); return }
        @Suppress("DEPRECATION") probe.recycle()
        capturing = true
        panel?.visibility = View.INVISIBLE
        handler.postDelayed({
            if (Build.VERSION.SDK_INT >= 30) grabWithScreenshot(thenPick)
            else finish(null, getString(R.string.screenshot_failed), thenPick)
        }, 350)
    }

    @RequiresApi(30)
    private fun grabWithScreenshot(thenPick: Boolean) {
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                var bmp: Bitmap? = null
                try {
                    val hw = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                    bmp = hw?.copy(Bitmap.Config.ARGB_8888, true)
                    hw?.recycle()
                } catch (_: Exception) {
                } finally {
                    result.hardwareBuffer.close()
                }
                finish(bmp, if (bmp == null) getString(R.string.screenshot_failed) else null, thenPick)
            }

            override fun onFailure(errorCode: Int) {
                finish(null, getString(R.string.screenshot_failed) + " (code $errorCode)", thenPick)
            }
        })
    }

    private fun finish(bmp: Bitmap?, note: String?, thenPick: Boolean) {
        val root = findTargetRoot()
        if (root == null) { endCapture(thenPick = false); toast(R.string.no_target); return }
        val dm = resources.displayMetrics
        val ts = System.currentTimeMillis()
        scope.launch {
            var started = false
            try {
                val capture = withContext(Dispatchers.Default) {
                    val pkg = root.packageName?.toString() ?: "unknown"
                    var nodes = TreeBuilder(dm.density).build(root)
                    @Suppress("DEPRECATION") root.recycle()
                    if (bmp != null) {
                        nodes = ColorAnalyzer.annotate(bmp, nodes)
                        ColorAnalyzer.maskSensitive(bmp, nodes)
                    }
                    Capture(
                        id = 0, packageName = pkg, appLabel = labelFor(pkg), timestamp = ts,
                        screenshotPath = null, screenshotNote = note,
                        widthPx = bmp?.width ?: dm.widthPixels, heightPx = bmp?.height ?: dm.heightPixels,
                        density = dm.density, flags = detectFlags(nodes), nodes = nodes
                    )
                }
                val id = repo.save(capture, bmp)
                bmp?.recycle()
                InspectorBridge.selectedIndex.value = null
                InspectorBridge.lastCaptureId.value = id
                Toast.makeText(this@InspectorService, getString(R.string.captured, capture.nodes.size), Toast.LENGTH_SHORT).show()
                if (thenPick) {
                    pick = PickOverlay(this@InspectorService, wm, capture.copy(id = id),
                        onClose = { removePick(); panel?.visibility = View.VISIBLE },
                        onOpen = { openApp() })
                    pick?.show()
                    started = true
                }
            } catch (e: Exception) {
                toast(R.string.capture_failed)
            } finally {
                endCapture(thenPick = started)
            }
        }
    }

    private fun endCapture(thenPick: Boolean) {
        capturing = false
        if (!thenPick) panel?.visibility = View.VISIBLE
    }

    private fun labelFor(pkg: String): String = try {
        @Suppress("DEPRECATION")
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) { pkg }

    private fun detectFlags(nodes: List<com.inspector.pro.model.UiNode>): List<String> {
        val f = ArrayList<String>()
        if (nodes.any { it.className?.contains("compose", true) == true }) f.add("compose")
        if (nodes.any { it.kind == "web" }) f.add("webview")
        if (nodes.any { it.className?.contains("RecyclerView") == true }) f.add("recyclerview")
        if (nodes.any { it.customView }) f.add("custom_views")
        return f
    }

    private fun openApp() {
        InspectorBridge.openInspectorTick.value = InspectorBridge.openInspectorTick.value + 1
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra("open_inspector", true)
        )
    }
}
