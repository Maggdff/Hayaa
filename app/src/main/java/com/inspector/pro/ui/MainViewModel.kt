package com.inspector.pro.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.inspector.pro.InspectorApp
import com.inspector.pro.data.CaptureSummary
import com.inspector.pro.model.Capture
import com.inspector.pro.service.InspectorBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as InspectorApp).repo

    val summaries: StateFlow<List<CaptureSummary>> =
        repo.summaries.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _capture = MutableStateFlow<Capture?>(null)
    val capture: StateFlow<Capture?> = _capture
    val selected = MutableStateFlow<Int?>(null)

    init {
        viewModelScope.launch {
            val first = repo.summaries.first().firstOrNull()
            if (first != null && _capture.value == null && InspectorBridge.lastCaptureId.value == null) open(first.id)
        }
        viewModelScope.launch { InspectorBridge.lastCaptureId.filterNotNull().collect { open(it) } }
        viewModelScope.launch { InspectorBridge.selectedIndex.collect { selected.value = it } }
    }

    fun open(id: Long) {
        viewModelScope.launch { _capture.value = repo.load(id) }
    }

    fun openFromHistory(id: Long) {
        selected.value = null
        open(id)
    }

    fun select(i: Int?) { selected.value = i }

    fun delete(id: Long) {
        viewModelScope.launch {
            repo.delete(id)
            if (_capture.value?.id == id) { _capture.value = null; selected.value = null }
        }
    }

    suspend fun loadCapture(id: Long): Capture? = repo.load(id)
}
