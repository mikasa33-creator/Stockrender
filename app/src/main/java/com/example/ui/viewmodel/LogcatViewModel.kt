package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.diagnostics.AppLogEntry
import com.example.diagnostics.AppLogStore
import com.example.diagnostics.LogLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LogSourceMode(val label: String) {
    APP_LOG("Log App"),
    SYSTEM_LOGCAT("Logcat PID")
}

data class LogcatUiState(
    val sourceMode: LogSourceMode = LogSourceMode.APP_LOG,
    val selectedLevel: LogLevel? = null,
    val searchQuery: String = "",
    val appEntries: List<AppLogEntry> = emptyList(),
    val systemEntries: List<AppLogEntry> = emptyList(),
    val filteredEntries: List<AppLogEntry> = emptyList(),
    val lastCrashReport: String? = null,
    val gpuSafeFallbackEnabled: Boolean = false,
    val deviceSummary: String = "",
    val isRefreshing: Boolean = false,
    val message: String? = null
)

class LogcatViewModel(application: Application) : AndroidViewModel(application) {
    private val _sourceMode = MutableStateFlow(LogSourceMode.APP_LOG)
    private val _selectedLevel = MutableStateFlow<LogLevel?>(null)
    private val _searchQuery = MutableStateFlow("")
    private val _systemEntries = MutableStateFlow<List<AppLogEntry>>(emptyList())
    private val _isRefreshing = MutableStateFlow(false)
    private val _message = MutableStateFlow<String?>(null)

    private val _uiState = MutableStateFlow(
        LogcatUiState(
            deviceSummary = AppLogStore.buildDeviceSummary(application),
            lastCrashReport = AppLogStore.lastCrashReport.value,
            gpuSafeFallbackEnabled = AppLogStore.gpuSafeFallbackEnabled.value
        )
    )
    val uiState: StateFlow<LogcatUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                AppLogStore.entries,
                _systemEntries,
                _sourceMode,
                _selectedLevel,
                _searchQuery
            ) { appLogs, sysLogs, mode, level, query ->
                val raw = if (mode == LogSourceMode.APP_LOG) appLogs else sysLogs
                val q = query.trim().lowercase()
                val filtered = raw.filter { entry ->
                    val okLevel = when (level) {
                        null -> true
                        LogLevel.ERROR -> entry.level == LogLevel.ERROR
                        LogLevel.WARN -> entry.level == LogLevel.WARN || entry.level == LogLevel.ERROR
                        LogLevel.INFO -> entry.level != LogLevel.DEBUG
                        LogLevel.DEBUG -> true
                    }
                    val okQuery = q.isEmpty() ||
                        entry.tag.lowercase().contains(q) ||
                        entry.message.lowercase().contains(q)
                    okLevel && okQuery
                }
                Triple(raw, filtered, mode) to (level to query)
            }.collect { (data, filters) ->
                val (raw, filtered, mode) = data
                val (level, query) = filters
                _uiState.update { state ->
                    state.copy(
                        sourceMode = mode,
                        selectedLevel = level,
                        searchQuery = query,
                        appEntries = if (mode == LogSourceMode.APP_LOG) raw else state.appEntries,
                        systemEntries = if (mode == LogSourceMode.SYSTEM_LOGCAT) raw else state.systemEntries,
                        filteredEntries = filtered
                    )
                }
            }
        }
        viewModelScope.launch {
            AppLogStore.lastCrashReport.collect { crash ->
                _uiState.update { it.copy(lastCrashReport = crash) }
            }
        }
        viewModelScope.launch {
            AppLogStore.gpuSafeFallbackEnabled.collect { enabled ->
                _uiState.update { it.copy(gpuSafeFallbackEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            _isRefreshing.collect { busy ->
                _uiState.update { it.copy(isRefreshing = busy) }
            }
        }
        viewModelScope.launch {
            _message.collect { msg ->
                _uiState.update { it.copy(message = msg) }
            }
        }
    }

    fun onTabOpened() {
        AppLogStore.markCrashRead()
        _uiState.update { it.copy(deviceSummary = AppLogStore.buildDeviceSummary(getApplication())) }
    }

    fun setSourceMode(mode: LogSourceMode) {
        _sourceMode.value = mode
        if (mode == LogSourceMode.SYSTEM_LOGCAT && _systemEntries.value.isEmpty()) {
            refreshSystemLogcat()
        }
    }

    fun setLevelFilter(level: LogLevel?) {
        _selectedLevel.value = level
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun refreshSystemLogcat() {
        if (_isRefreshing.value) return
        _isRefreshing.value = true
        _uiState.update { it.copy(deviceSummary = AppLogStore.buildDeviceSummary(getApplication())) }
        viewModelScope.launch {
            val result = AppLogStore.readSystemLogcat(250)
            result.onSuccess { lines ->
                _systemEntries.value = lines
                if (_sourceMode.value == LogSourceMode.SYSTEM_LOGCAT) {
                    _message.value = "${lines.size} baris logcat PID dimuat."
                }
            }.onFailure { err ->
                _message.value = "Gagal membaca logcat sistem: ${err.localizedMessage ?: "izin dibatasi"}"
            }
            _isRefreshing.value = false
        }
    }

    fun setGpuSafeFallback(enabled: Boolean) {
        AppLogStore.setGpuSafeFallbackEnabled(enabled)
        _message.value = if (enabled) {
            "Mode aman aktif: Upscale 4× otomatis pakai CPU Ubin Aman."
        } else {
            "Mode aman dimatikan: AUTO boleh mencoba GPU AGSL kembali."
        }
    }

    fun dismissCrashReport() {
        AppLogStore.dismissCrashReport()
        _message.value = "Laporan crash sebelumnya dibersihkan."
    }

    fun clearLogs() {
        if (_sourceMode.value == LogSourceMode.APP_LOG) {
            AppLogStore.clearAppLogs()
            _message.value = "Log aplikasi dibersihkan."
        } else {
            _systemEntries.value = emptyList()
            _message.value = "Tampilan Logcat PID dikosongkan (ketuk muat ulang untuk mengambil lagi)."
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    fun buildExportReport(): String {
        val state = _uiState.value
        return AppLogStore.formatFullReport(
            deviceSummary = state.deviceSummary,
            crashReport = state.lastCrashReport,
            entries = state.filteredEntries
        )
    }
}
