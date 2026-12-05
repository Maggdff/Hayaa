package com.inspector.pro.export

import android.content.Context
import android.content.Intent
import android.util.Base64
import androidx.core.content.FileProvider
import com.inspector.pro.R
import com.inspector.pro.model.Capture
import com.inspector.pro.model.UiNode
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ExportFormat(val label: Int, val ext: String, val mime: String) {
    JSON(R.string.fmt_json, "json", "application/json"),
    XML(R.string.fmt_xml, "xml", "text/xml"),
    PNG(R.string.fmt_png, "png", "image/png"),
    HTML(R.string.fmt_html, "html", "text/html"),
    FLUTTER_JSON(R.string.fmt_flutter_json, "flutter_spec.json", "application/json"),
    FLUTTER_DART(R.string.fmt_flutter_dart, "dart", "text/plain"),
    REPORT(R.string.fmt_report, "md", "text/plain")
}

object ExportManager {
    fun export(ctx: Context, c: Capture, f: ExportFormat): File {
        val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(c.timestamp))
        val file = File(dir, "${c.packageName}_$stamp.${f.ext}")
        when (f) {
            ExportFormat.JSON -> file.writeText(Exporters.json(c))
            ExportFormat.XML -> file.writeText(Exporters.xml(c))
            ExportFormat.PNG -> {
                val p = c.screenshotPath ?: throw IllegalStateException(ctx.getString(R.string.no_screenshot))
                File(p).copyTo(file, overwrite = true)
            }
            ExportFormat.HTML -> file.writeText(Exporters.html(c, c.screenshotPath?.let { File(it).readBytes() }))
            ExportFormat.FLUTTER_JSON -> file.writeText(FlutterSpec.json(c))
            ExportFormat.FLUTTER_DART -> file.writeText(FlutterSpec.dart(c))
            ExportFormat.REPORT -> file.writeText(Exporters.markdown(c))
        }
        return file
    }

    fun share(ctx: Context, file: File, mime: String) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        val i = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(i, file.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

object Exporters {

    // ───────────── JSON ─────────────
    fun json(c: Capture): String {
        val o = JSONObject()
        o.put("tool", "Android UI Inspector Pro")
        o.put("package", c.packageName)
        o.put("appLabel", c.appLabel)
        o.put("timestamp", c.timestamp)
        o.put("screen", JSONObject().put("widthPx", c.widthPx).put("heightPx", c.heightPx).put("density", c.density.toDouble()))
        o.put("flags", JSONArray(c.flags))
        o.put("screenshotNote", c.screenshotNote ?: JSONObject.NULL)
        o.put("limitations", JSONArray(Capture.LIMITATIONS))
        o.put("nodeCount", c.nodes.size)
        o.put("nodes", JSONArray().also { a -> c.nodes.forEach { a.put(it.toJson()) } })
        o.put("tree", if (c.nodes.isEmpty()) JSONObject.NULL else tree(c, 0))
        return o.toString(2)
    }

    private fun tree(c: Capture, i: Int): JSONObject {
        val n = c.nodes[i]
        val o = n.toJson()
        o.remove("children")
        val arr = JSONArray()
        n.children.forEach { arr.put(tree(c, it)) }
        o.put("children", arr)
        return o
    }

    // ───────────── XML ─────────────
    private fun x(s: String): String {
        val sb = StringBuilder()
        for (ch in s) {
            when {
                ch == '&' -> sb.append("&amp;")
                ch == '<' -> sb.append("&lt;")
                ch == '>' -> sb.append("&gt;")
                ch == '"' -> sb.append("&quot;")
                ch == '\'' -> sb.append("&apos;")
                ch == '\t' || ch == '\n' || ch == '\r' || ch.code >= 0x20 -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun attr(name: String, v: String?): String = if (v == null) "" else " $name=\"${x(v)}\""

    fun xml(c: Capture): String {
        val sb = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<hierarchy package=\"${x(c.packageName)}\" timestamp=\"${c.timestamp}\" width=\"${c.widthPx}\" height=\"${c.heightPx}\" density=\"${c.density}\">\n")
        if (c.nodes.isNotEmpty()) xmlNode(c, 0, 1, sb)
        sb.append("</hierarchy>\n")
        return sb.toString()
    }

    private fun xmlNode(c: Capture, i: Int, lvl: Int, sb: StringBuilder) {
        val n = c.nodes[i]
        val pad = "  ".repeat(lvl)
        sb.append(pad).append("<node index=\"${n.index}\"")
        sb.append(attr("class", n.className)).append(attr("package", n.packageName))
        sb.append(attr("resource-id", n.resourceId)).append(attr("text", n.text))
        sb.append(attr("content-desc", n.contentDescription)).append(attr("hint", n.hintText))
        sb.append(" bounds=\"[${n.left},${n.top}][${n.right},${n.bottom}]\" width=\"${n.width}\" height=\"${n.height}\"")
        sb.append(" clickable=\"${n.clickable}\" long-clickable=\"${n.longClickable}\" focusable=\"${n.focusable}\"")
        sb.append(" scrollable=\"${n.scrollable}\" enabled=\"${n.enabled}\" checkable=\"${n.checkable}\" checked=\"${n.checked}\"")
        sb.append(" selected=\"${n.selected}\" password=\"${n.password}\" redacted=\"${n.redacted}\" visible=\"${n.visible}\"")
        sb.append(" kind=\"${n.kind}\"").append(attr("bg-estimated", n.bgColor)).append(attr("text-color-estimated", n.textColor))
        if (n.children.isEmpty()) sb.append("/>\n") else {
            sb.append(">\n")
            n.children.forEach { xmlNode(c, it, lvl + 1, sb) }
            sb.append(pad).append("</node>\n")
        }
    }

    // ───────────── HTML ─────────────
    private fun h(s: String?): String = (s ?: "").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    fun html(c: Capture, shot: ByteArray?): String {
        val sb = StringBuilder()
        sb.append("<!DOCTYPE html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
        sb.append("<title>").append(h(c.appLabel)).append(" – UI report</title><style>")
        sb.append("body{background:#0d1117;color:#e6edf3;font:14px system-ui,sans-serif;margin:16px}")
        sb.append(".wrap{display:flex;gap:24px;flex-wrap:wrap;align-items:flex-start}")
        sb.append(".shot{position:relative;width:360px;background:#000;flex:none}.shot img{width:100%;display:block}")
        sb.append(".b{position:absolute;border:1px solid rgba(0,229,255,.35);box-sizing:border-box}.b:hover,.b.sel{background:rgba(0,229,255,.25);border-color:#00e5ff}")
        sb.append("table{border-collapse:collapse;font-size:12px}td,th{border:1px solid #30363d;padding:4px 6px;text-align:left;vertical-align:top}tr.sel{background:#0b3b44}")
        sb.append(".na{color:#ff6b6b}.warn{color:#ffb86b}</style></head><body>")
        sb.append("<h1>").append(h(c.appLabel)).append("</h1><p>").append(h(c.packageName)).append(" · ")
        sb.append(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(c.timestamp)))
        sb.append(" · ${c.widthPx}×${c.heightPx}px · density ${c.density} · ${c.nodes.size} elements</p>")
        if (c.flags.isNotEmpty()) sb.append("<p>Detected: ").append(h(c.flags.joinToString(", "))).append("</p>")
        c.screenshotNote?.let { sb.append("<p class=\"warn\">").append(h(it)).append("</p>") }
        sb.append("<details><summary>Properties that could not be read</summary><ul>")
        Capture.LIMITATIONS.forEach { sb.append("<li>").append(h(it)).append("</li>") }
        sb.append("</ul></details><div class=\"wrap\"><div class=\"shot\" style=\"aspect-ratio:${c.widthPx}/${c.heightPx}\">")
        if (shot != null) sb.append("<img src=\"data:image/png;base64,").append(Base64.encodeToString(shot, Base64.NO_WRAP)).append("\">")
        for (n in c.nodes) {
            if (!n.visible || !n.hasBounds) continue
            val l = n.left * 100.0 / c.widthPx; val t = n.top * 100.0 / c.heightPx
            val w = n.width * 100.0 / c.widthPx; val hh = n.height * 100.0 / c.heightPx
            sb.append(String.format(Locale.US, "<div class=\"b\" data-i=\"%d\" style=\"left:%.3f%%;top:%.3f%%;width:%.3f%%;height:%.3f%%\" title=\"%s\"></div>",
                n.index, l, t, w, hh, h("#${n.index} ${n.shortClass} ${n.resourceId ?: ""}")))
        }
        sb.append("</div><table><tr><th>#</th><th>Class</th><th>Resource ID</th><th>Text / Desc</th><th>Bounds (px)</th><th>Size (dp)</th><th>Flags</th><th>Colors (est.)</th></tr>")
        for (n in c.nodes) {
            val fl = listOfNotNull(
                if (n.clickable) "click" else null, if (n.scrollable) "scroll" else null,
                if (n.focusable) "focus" else null, if (!n.enabled) "disabled" else null,
                if (n.redacted) "redacted" else null
            ).joinToString(" ")
            sb.append("<tr id=\"r${n.index}\"><td>${n.index}</td><td>").append("&nbsp;".repeat(minOf(n.depth, 20) * 2)).append(h(n.shortClass)).append("</td>")
            sb.append(if (n.resourceId != null) "<td>${h(n.resourceId)}</td>" else "<td class=\"na\">unavailable</td>")
            sb.append("<td>").append(h(n.text ?: n.contentDescription)).append("</td>")
            sb.append("<td>[${n.left},${n.top}][${n.right},${n.bottom}]</td><td>${c.dpStr(n.width)}×${c.dpStr(n.height)}</td><td>${h(fl)}</td>")
            sb.append("<td>${h(listOfNotNull(n.bgColor?.let { "bg $it" }, n.textColor?.let { "text $it" }).joinToString(" "))}</td></tr>")
        }
        sb.append("</table></div><script>document.querySelectorAll('.b').forEach(function(b){b.onclick=function(){")
        sb.append("document.querySelectorAll('.sel').forEach(function(e){e.classList.remove('sel')});b.classList.add('sel');")
        sb.append("var r=document.getElementById('r'+b.dataset.i);r.classList.add('sel');r.scrollIntoView({block:'center'})}})</script></body></html>")
        return sb.toString()
    }

    // ───────────── Markdown report ─────────────
    fun markdown(c: Capture): String {
        val sb = StringBuilder()
        sb.append("# UI report – ${c.appLabel}\n\n")
        sb.append("- Package: `${c.packageName}`\n")
        sb.append("- Captured: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(c.timestamp))}\n")
        sb.append("- Screen: ${c.widthPx}×${c.heightPx}px, density ${c.density} (${c.dpStr(c.widthPx)}×${c.dpStr(c.heightPx)} dp)\n")
        sb.append("- Elements: ${c.nodes.size}\n")
        if (c.flags.isNotEmpty()) sb.append("- Detected: ${c.flags.joinToString(", ")}\n")
        c.screenshotNote?.let { sb.append("- Screenshot: $it\n") }
        sb.append("\n## Properties that could not be read\n")
        Capture.LIMITATIONS.forEach { sb.append("- $it\n") }
        sb.append("\n## Element tree\n")
        for (n in c.nodes) {
            val pad = "  ".repeat(minOf(n.depth, 30))
            sb.append("$pad- **#${n.index} ${n.shortClass}** (${n.kind})")
            n.resourceId?.let { sb.append(" id=`$it`") }
            n.text?.let { sb.append(" text=\"${it.replace("\n", " ")}\"") }
            n.contentDescription?.let { sb.append(" desc=\"${it.replace("\n", " ")}\"") }
            sb.append("\n$pad  - bounds [${n.left},${n.top}][${n.right},${n.bottom}] · ${c.dpStr(n.width)}×${c.dpStr(n.height)} dp")
            val states = listOfNotNull(
                if (n.clickable) "clickable" else null, if (n.longClickable) "long-clickable" else null,
                if (n.focusable) "focusable" else null, if (n.scrollable) "scrollable" else null,
                if (!n.enabled) "disabled" else null, if (n.checked) "checked" else null,
                if (n.redacted) "redacted" else null, if (n.customView) "custom-view" else null
            )
            if (states.isNotEmpty()) sb.append(" · ${states.joinToString(", ")}")
            if (n.bgColor != null || n.textColor != null) sb.append(" · est. colors: bg ${n.bgColor ?: "?"}, text ${n.textColor ?: "?"}")
            if (n.unavailable.isNotEmpty()) sb.append("\n$pad  - unavailable: ${n.unavailable.joinToString("; ")}")
            sb.append("\n")
        }
        return sb.toString()
    }
}
