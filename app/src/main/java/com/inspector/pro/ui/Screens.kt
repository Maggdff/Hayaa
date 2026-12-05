@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.inspector.pro.ui

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.os.LocaleListCompat
import com.inspector.pro.R
import com.inspector.pro.service.InspectorBridge
import com.inspector.pro.service.InspectorService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

// ───────────────────────── Dashboard ─────────────────────────
@Composable
fun DashboardScreen(vm: MainViewModel, onOpenInspector: () -> Unit) {
    val ctx = LocalContext.current
    val connected by InspectorBridge.connected.collectAsState()
    val summaries by vm.summaries.collectAsState()
    var consent by remember { mutableStateOf(false) }
    if (consent) ConsentDialog { consent = false }

    LazyColumn(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (connected) Icons.Filled.Check else Icons.Filled.Warning, null,
                        tint = if (connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(if (connected) R.string.acc_enabled else R.string.acc_disabled),
                        Modifier.weight(1f)
                    )
                    if (!connected) Button(onClick = { consent = true }) { Text(stringResource(R.string.acc_enable)) }
                }
            }
        }
        item {
            Button(
                onClick = {
                    val s = InspectorService.instance
                    if (connected && s != null) {
                        s.showPanel()
                        Toast.makeText(ctx, R.string.panel_ready, Toast.LENGTH_LONG).show()
                    } else consent = true
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.PlayArrow, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.start_inspect))
            }
        }
        item { Text(stringResource(R.string.start_inspect_hint), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(stringResource(R.string.stat_captures), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${summaries.size}", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        item { Text(stringResource(R.string.last_capture), style = MaterialTheme.typography.titleMedium) }
        val latest = summaries.firstOrNull()
        if (latest == null) {
            item { Text(stringResource(R.string.no_captures), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            item {
                Card(
                    Modifier.fillMaxWidth().clickable { vm.openFromHistory(latest.id); onOpenInspector() },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(latest.appLabel, fontWeight = FontWeight.Bold)
                        Text(latest.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "${latest.nodeCount} ${stringResource(R.string.elements)} · " +
                                DateFormat.getDateTimeInstance().format(Date(latest.timestamp)),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

// ───────────────────────── Apps ─────────────────────────
private data class AppItem(val label: String, val pkg: String, val icon: ImageBitmap?, val system: Boolean)

@Composable
fun AppsScreen() {
    val ctx = LocalContext.current
    val connected by InspectorBridge.connected.collectAsState()
    var apps by remember { mutableStateOf<List<AppItem>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableIntStateOf(0) }
    var consent by remember { mutableStateOf(false) }
    if (consent) ConsentDialog { consent = false }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(i, 0)
                .filter { it.activityInfo.packageName != ctx.packageName }
                .distinctBy { it.activityInfo.packageName }
                .map {
                    AppItem(
                        label = it.loadLabel(pm).toString(),
                        pkg = it.activityInfo.packageName,
                        icon = try { it.loadIcon(pm).toBitmap(96, 96).asImageBitmap() } catch (e: Exception) { null },
                        system = (it.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    )
                }
                .sortedBy { it.label.lowercase() }
        }
    }

    val shown = apps.filter {
        (filter == 0 || (filter == 1 && !it.system) || (filter == 2 && it.system)) &&
            (query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true))
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            label = { Text(stringResource(R.string.apps_search)) },
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
        )
        Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(R.string.apps_all, R.string.apps_user, R.string.apps_system).forEachIndexed { i, r ->
                FilterChip(selected = filter == i, onClick = { filter = i }, label = { Text(stringResource(r)) })
            }
        }
        Text(stringResource(R.string.apps_tip), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it.pkg }) { app ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        val s = InspectorService.instance
                        if (connected && s != null) {
                            s.showPanel()
                            ctx.packageManager.getLaunchIntentForPackage(app.pkg)?.let {
                                ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        } else consent = true
                    }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    app.icon?.let { Image(it, null, Modifier.size(40.dp)) } ?: Spacer(Modifier.size(40.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(app.label, fontWeight = FontWeight.Medium)
                        Text(app.pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}

// ───────────────────────── History ─────────────────────────
@Composable
fun HistoryScreen(vm: MainViewModel, onOpen: () -> Unit, onCompare: () -> Unit) {
    val list by vm.summaries.collectAsState()
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.hist_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = onCompare, enabled = list.size >= 2) { Text(stringResource(R.string.compare)) }
        }
        Spacer(Modifier.height(8.dp))
        if (list.isEmpty()) EmptyState(stringResource(R.string.no_captures))
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { s ->
                Card(
                    Modifier.fillMaxWidth().clickable { vm.openFromHistory(s.id); onOpen() },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.appLabel, fontWeight = FontWeight.Bold)
                            Text(s.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "${s.nodeCount} ${stringResource(R.string.elements)} · " +
                                    DateFormat.getDateTimeInstance().format(Date(s.timestamp)),
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (s.flags.isNotBlank()) Text(s.flags.replace(",", " · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { vm.delete(s.id) }) { Icon(Icons.Filled.Delete, null) }
                    }
                }
            }
        }
    }
}

// ───────────────────────── Settings ─────────────────────────
@Composable
fun SettingsScreen() {
    val connected by InspectorBridge.connected.collectAsState()
    var consent by remember { mutableStateOf(false) }
    if (consent) ConsentDialog { consent = false }
    fun setLang(tag: String) = AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.set_title), style = MaterialTheme.typography.titleLarge)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(if (connected) R.string.acc_enabled else R.string.acc_disabled), fontWeight = FontWeight.Medium)
                Button(onClick = { consent = true }) { Text(stringResource(R.string.set_open_acc)) }
            }
        }
        Text(stringResource(R.string.set_language), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { setLang("") }) { Text(stringResource(R.string.lang_system)) }
            OutlinedButton(onClick = { setLang("en") }) { Text(stringResource(R.string.lang_en)) }
            OutlinedButton(onClick = { setLang("ar") }) { Text(stringResource(R.string.lang_ar)) }
        }
        Text(stringResource(R.string.set_privacy), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.privacy_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.set_limits), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.limits_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
