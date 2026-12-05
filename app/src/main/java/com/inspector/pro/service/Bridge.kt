package com.inspector.pro.service

import kotlinx.coroutines.flow.MutableStateFlow

/** In-process channel between the AccessibilityService and the Compose UI. */
object InspectorBridge {
    val connected = MutableStateFlow(false)
    val lastCaptureId = MutableStateFlow<Long?>(null)
    val selectedIndex = MutableStateFlow<Int?>(null)
    val openInspectorTick = MutableStateFlow(0)
}
