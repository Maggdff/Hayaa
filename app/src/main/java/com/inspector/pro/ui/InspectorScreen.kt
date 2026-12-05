@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.inspector.pro.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.inspector.pro.R
import com.inspector.pro.export.ExportFormat
import com.inspector.pro.export.ExportManager
import com.inspector.pro.model.Capture
import com.inspector.pro.model.Hit
import com.inspector.pro.model.UiNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun InspectorScreen(vm: MainViewModel) {
    val capture by vm.capture.collectAsState()
    val selected by vm.selected.collectAsState()
    val c = capture
    if (c == null) {
        EmptyState(stringResource(R.string.insp_empty))
        return
    }
    var tab by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(c.appLabel, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${c.packageName} · ${c.nodes.size}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (c.flags.isNotEmpty()) Text(c.flags.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.Share, null) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    ExportFormat.values().forEach { f ->
                        DropdownMenuItem(text = { Text(stringResource(f.label)) }, onClick = {
                            menu = false
                            scope.launch { doExport(ctx, c, f) }
                        })
                    }
                }
            }
        }
        TabRow(selectedTabIndex = tab) {
            listOf(R.string.tab_preview, R.string.tab_tree, R.string.tab_details).forEachIndexed { i, r ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(stringResource(r)) })
            }
        }
        when (tab) {
            0 -> PreviewTab(c, selected) { vm.select(it) }
            1 -> TreeTab(c, selected) { vm.select(it); tab = 2 }
            else -> DetailsTab(c, selected) { vm.select(it) }
        }
    }
}

private suspend fun doExport(ctx: Context, c: Capture, f: ExportFormat) {
    try {
        val file = withContext(Dispatchers.IO) { ExportManager.export(ctx, c, f) }
        ExportManager.share(ctx, file, f.mime)
    } catch (e: Exception) {
        Toast.makeText(ctx, ctx.getString(R.string.share_failed) + ": " + (e.message ?: ""), Toast.LENGTH_LONG).show()
    }
}

// ───────────────────────── Preview ─────────────────────────
@Composable
private fun PreviewTab(c: Capture, selected: Int?, onSelect: (Int?) -> Unit) {
    var showAll by remember { mutableStateOf(false) }
    val bmp by produceState<ImageBitmap?>(null, c.id) {
        value = withContext(Dispatchers.IO) { c.screenshotPath?.let { BitmapFactory.decodeFile(it)?.asImageBitmap() } }
    }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val drawAll = showAll || c.screenshotPath == null

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = showAll, onCheckedChange = { showAll = it })
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.show_boxes), style = MaterialTheme.typography.bodyMedium)
        }
        c.screenshotNote?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        if (selected != null) {
            val n = c.nodes[selected]
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(10.dp)) {
                    Text("#${n.index} ${n.shortClass}", fontWeight = FontWeight.Bold)
                    Text(n.resourceId ?: stringResource(R.string.unavailable), style = MaterialTheme.typography.bodySmall)
                    Text("${c.dpStr(n.width)}×${c.dpStr(n.height)} dp  @ (${c.dpStr(n.left)}, ${c.dpStr(n.top)})", style = MaterialTheme.typography.bodySmall)
                }
            }
        } else Text(stringResource(R.string.tap_to_select), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Box(
            Modifier.fillMaxWidth().aspectRatio(c.widthPx.toFloat() / c.heightPx)
                .background(Color(0xFF0A0E14))
                .onSizeChanged { boxSize = it }
                .pointerInput(c.id) {
                    detectTapGestures { off ->
                        if (boxSize.width > 0) {
                            val s = c.widthPx.toFloat() / boxSize.width
                            onSelect(Hit.find(c.nodes, (off.x * s).toInt(), (off.y * s).toInt()))
                        }
                    }
                }
        ) {
            bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
            Canvas(Modifier.fillMaxSize()) {
                val k = size.width / c.widthPx
                if (drawAll) c.nodes.forEach { n ->
                    if (n.visible && n.hasBounds) drawRect(
                        Color(0x6600E5FF), topLeft = Offset(n.left * k, n.top * k),
                        size = Size(n.width * k, n.height * k), style = Stroke(1f)
                    )
                }
                if (selected != null) {
                    val n = c.nodes[selected]
                    drawRect(Color(0x3300E5FF), topLeft = Offset(n.left * k, n.top * k), size = Size(n.width * k, n.height * k))
                    drawRect(Color(0xFF00E5FF), topLeft = Offset(n.left * k, n.top * k), size = Size(n.width * k, n.height * k), style = Stroke(3f))
                }
            }
        }
    }
}

// ───────────────────────── Tree ─────────────────────────
@Composable
private fun TreeTab(c: Capture, selected: Int?, onSelect: (Int) -> Unit) {
    var query by remember { mutableStateOf("") }
    val collapsed = remember(c.id) { mutableStateListOf<Int>() }
    val rows = remember(c.id, query, collapsed.toList()) {
        if (query.isNotBlank()) {
            val q = query.trim().lowercase()
            c.nodes.filter { n ->
                listOfNotNull(n.text, n.contentDescription, n.resourceId, n.className, n.hintText).any { it.lowercase().contains(q) }
            }.map { it.index }
        } else {
            val out = ArrayList<Int>()
            var skipDepth = Int.MAX_VALUE
            for (n in c.nodes) {
                if (n.depth > skipDepth) continue
                skipDepth = Int.MAX_VALUE
                out.add(n.index)
                if (n.index in collapsed && n.children.isNotEmpty()) skipDepth = n.depth
            }
            out
        }
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            label = { Text(stringResource(R.string.search_hint)) },
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        )
        LazyColumn(Modifier.fillMaxSize()) {
            items(rows, key = { it }) { i ->
                val n = c.nodes[i]
                val isCollapsed = i in collapsed
                Row(
                    Modifier.fillMaxWidth()
                        .background(if (i == selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .clickable { onSelect(i) }
                        .padding(start = (8 + minOf(n.depth, 20) * 10).dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (query.isBlank() && n.children.isNotEmpty()) {
                        Icon(
                            if (isCollapsed) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.Filled.KeyboardArrowDown, null,
                            Modifier.size(22.dp).clickable { if (isCollapsed) collapsed.remove(i) else collapsed.add(i) }
                        )
                    } else Spacer(Modifier.width(22.dp))
                    Spacer(Modifier.width(4.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${n.shortClass}  #${n.index}", fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
                        val sub = listOfNotNull(
                            n.resourceId?.substringAfter(":id/"),
                            (n.text ?: n.contentDescription)?.take(40)?.let { "\"$it\"" }
                        ).joinToString(" · ")
                        if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (n.clickable) Text("●", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

// ───────────────────────── Details ─────────────────────────
@Composable
private fun DetailsTab(c: Capture, selected: Int?, onSelect: (Int?) -> Unit) {
    if (selected == null) { EmptyState(stringResource(R.string.select_first)); return }
    val n = c.nodes[selected]
    val na = stringResource(R.string.unavailable)
    val parent = if (n.parent >= 0) c.nodes[n.parent] else null

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Section(R.string.sec_identity) {
            Prop("className", n.className, na); Prop("resourceId", n.resourceId, na); Prop("package", n.packageName, na)
            Prop("kind", n.kind, na); Prop("customView", n.customView.toString(), na)
        }
        Section(R.string.sec_content) {
            Prop("text", n.text, na); Prop("contentDescription", n.contentDescription, na)
            Prop("hint", n.hintText, na); Prop("tooltip", n.tooltip, na); Prop("paneTitle", n.paneTitle, na)
        }
        Section(R.string.sec_geometry) {
            Prop("bounds (px)", "[${n.left},${n.top}][${n.right},${n.bottom}]", na)
            Prop("size (px)", "${n.width} × ${n.height}", na)
            Prop("size (dp)", "${c.dpStr(n.width)} × ${c.dpStr(n.height)}", na)
            Prop("position (dp)", "${c.dpStr(n.left)}, ${c.dpStr(n.top)}", na)
            if (parent != null) Prop(
                "offset in parent (dp)",
                "L ${c.dpStr(n.left - parent.left)}  T ${c.dpStr(n.top - parent.top)}  R ${c.dpStr(parent.right - n.right)}  B ${c.dpStr(parent.bottom - n.bottom)}", na
            )
            Prop("depth", n.depth.toString(), na)
        }
        Section(R.string.sec_flags) {
            Prop("clickable", n.clickable.toString(), na); Prop("longClickable", n.longClickable.toString(), na)
            Prop("focusable", n.focusable.toString(), na); Prop("scrollable", n.scrollable.toString(), na)
            Prop("enabled", n.enabled.toString(), na); Prop("checkable / checked", "${n.checkable} / ${n.checked}", na)
            Prop("selected", n.selected.toString(), na); Prop("editable", n.editable.toString(), na)
            Prop("visibleToUser", n.visible.toString(), na)
        }
        Section(R.string.sec_appearance) {
            Prop("background", n.bgColor, na, swatch = n.bgColor)
            Prop("text color", n.textColor, na, swatch = n.textColor)
            Prop("text size (dp)", n.textSizePx?.let { com.inspector.pro.model.f1(it / c.density) }, na)
        }
        Section(R.string.sec_hierarchy) {
            if (parent != null) TextButton(onClick = { onSelect(parent.index) }) {
                Text("↑ ${stringResource(R.string.parent)}: #${parent.index} ${parent.shortClass}")
            }
            Text("${stringResource(R.string.children)}: ${n.children.size}", style = MaterialTheme.typography.labelMedium)
            n.children.forEach { ci ->
                val ch = c.nodes[ci]
                TextButton(onClick = { onSelect(ci) }) {
                    Text("↳ #${ch.index} ${ch.shortClass} ${(ch.text ?: ch.contentDescription ?: "").take(24)}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Section(R.string.sec_unavailable) {
            (n.unavailable + Capture.LIMITATIONS).forEach {
                Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun Section(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun Prop(label: String, value: String?, na: String, swatch: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(label, Modifier.weight(0.4f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.weight(0.6f), verticalAlignment = Alignment.CenterVertically) {
            if (swatch != null) {
                val col = try { Color(android.graphics.Color.parseColor(swatch)) } catch (e: Exception) { Color.Transparent }
                Box(Modifier.size(14.dp).background(col))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                value ?: na, style = MaterialTheme.typography.bodySmall,
                color = if (value == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
