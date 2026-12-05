package com.inspector.pro

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.inspector.pro.service.InspectorBridge
import com.inspector.pro.ui.*

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.getBooleanExtra("open_inspector", false) == true) {
            InspectorBridge.openInspectorTick.value = InspectorBridge.openInspectorTick.value + 1
        }
        setContent { InspectorTheme { AppRoot() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}

private data class Dest(val route: String, val label: Int, val icon: ImageVector)

@Composable
private fun AppRoot() {
    val vm: MainViewModel = viewModel()
    val nav = rememberNavController()
    val dests = listOf(
        Dest("dashboard", R.string.nav_dashboard, Icons.Filled.Home),
        Dest("apps", R.string.nav_apps, Icons.Filled.Menu),
        Dest("inspector", R.string.nav_inspector, Icons.Filled.Search),
        Dest("history", R.string.nav_history, Icons.AutoMirrored.Filled.List),
        Dest("settings", R.string.nav_settings, Icons.Filled.Settings)
    )
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route

    fun go(r: String) = nav.navigate(r) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    val tick by InspectorBridge.openInspectorTick.collectAsState()
    LaunchedEffect(tick) { if (tick > 0) go("inspector") }

    Scaffold(
        bottomBar = {
            if (route != "compare") NavigationBar {
                dests.forEach { d ->
                    NavigationBarItem(
                        selected = route == d.route,
                        onClick = { go(d.route) },
                        icon = { Icon(d.icon, null) },
                        label = { Text(stringResource(d.label), fontSize = 11.sp, maxLines = 1) }
                    )
                }
            }
        }
    ) { pad ->
        NavHost(nav, startDestination = "dashboard", modifier = Modifier.padding(pad)) {
            composable("dashboard") { DashboardScreen(vm, onOpenInspector = { go("inspector") }) }
            composable("apps") { AppsScreen() }
            composable("inspector") { InspectorScreen(vm) }
            composable("history") {
                HistoryScreen(vm, onOpen = { go("inspector") }, onCompare = { nav.navigate("compare") })
            }
            composable("settings") { SettingsScreen() }
            composable("compare") { CompareScreen(vm, onBack = { nav.popBackStack() }) }
        }
    }
}
