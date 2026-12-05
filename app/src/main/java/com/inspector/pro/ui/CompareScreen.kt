@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.inspector.pro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.inspector.pro.R
import com.inspector.pro.data.CaptureSummary
import com.inspector.pro.export.Diff
import com.inspector.pro.export.DiffItem
import com.inspector.pro.export.DiffResult
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun CompareScreen(vm: MainViewModel, onBack: () -> Unit) {
    val list by vm.summaries.collectAsState()
    var first by remember { mutableStateOf<CaptureSummary?>(null) }
    var second by remember { mutableStateOf<CaptureSummary?>(null) }
    var result by remember { mutableStateOf<DiffResult?>(null) }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
            Text(stringResource(R.string.compare), style = MaterialTheme.typography.titleLarge)
        }
        Picker(stringResource(R.string.cmp_first), first, list) { first = it }
        Picker(stringResource(R.string.cmp_second), second, list) { second = it }
        Button(
            enabled = first != null && second != null,
            onClick = {
                scope.launch {
                    val a = vm.loadCapture(first!!.id)
                    val b = vm.loadCapture(second!!.id)
                    if (a != null && b != null) result = Diff.compare(a, b)
                }
            }
        ) { Text(stringResource(R.string.cmp_run)) }

        result?.let { r ->
            if (r.added.isEmpty() && r.removed.isEmpty() && r.changed.isEmpty()) {
                Text(stringResource(R.string.cmp_none))
            } else LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                section(R.string.cmp_added, r.added)
                section(R.string.cmp_removed, r.removed)
                section(R.string.cmp_changed, r.changed)
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(title: Int, entries: List<DiffItem>) {
    if (entries.isEmpty()) return
    item { SectionTitle(title, entries.size) }
    items(entries) { d ->
        val n = d.b ?: d.a!!
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(10.dp)) {
                Text("${n.shortClass} ${n.resourceId ?: ""}", fontWeight = FontWeight.Medium)
                (n.text ?: n.contentDescription)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                d.fields.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
            }
        }
    }
}

@Composable
private fun SectionTitle(res: Int, count: Int) {
    Text("${stringResource(res)} ($count)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun Picker(label: String, value: CaptureSummary?, list: List<CaptureSummary>, onPick: (CaptureSummary) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                Text(
                    value?.let { "${it.appLabel} · ${DateFormat.getDateTimeInstance().format(Date(it.timestamp))}" }
                        ?: stringResource(R.string.cmp_pick),
                    maxLines = 1
                )
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                list.forEach { s ->
                    DropdownMenuItem(
                        text = { Text("${s.appLabel} · ${DateFormat.getDateTimeInstance().format(Date(s.timestamp))}") },
                        onClick = { open = false; onPick(s) }
                    )
                }
            }
        }
    }
}
