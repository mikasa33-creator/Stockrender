package com.example.diagnostics

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

enum class LogLevel(val code: String, val label: String) {
    DEBUG("D", "DEBUG"),
    INFO("I", "INFO"),
    WARN("W", "WARN"),
    ERROR("E", "ERR")
}

data class AppLogEntry(
    val id: Long,
    val timestamp: String,
    val level: LogLevel,
    val tag: String,
    val message: String,
    val fromSystemLogcat: Boolean = false
) {
    fun formatLine(): String = "$timestamp ${level.code}/$tag: $message"
}

object AppLogStore {
    private const val MAX_ENTRIES = 600
    private const val LOG_DIR = "logs"
    private const val CRASH_FILE = "last_crash.txt"
    private const val BREADCRUMB_FILE = "active_op.txt"
    private const val PREFS_NAME = "stockrender_diag"
    private const val KEY_GPU_SAFE_FALLBACK = "gpu_safe_fallback_enabled"
    private const val KEY_UNREAD_CRASH = "unread_crash_flag"

    private val lock = Any()
    private val nextId = AtomicLong(1L)
    private val buffer = ArrayDeque<AppLogEntry>(MAX_ENTRIES)
    private val timeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    }
    private val dateTimeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    }

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var handlerInstalled = false

    private val _entries = MutableStateFlow<List<AppLogEntry>>(emptyList())
    val entries: StateFlow<List<AppLogEntry>> = _entries.asStateFlow()

    private val _lastCrashReport = MutableStateFlow<String?>(null)
    val lastCrashReport: StateFlow<String?> = _lastCrashReport.asStateFlow()

    private val _hasUnreadCrash = MutableStateFlow(false)
    val hasUnreadCrash: StateFlow<Boolean> = _hasUnreadCrash.asStateFlow()

    private val _gpuSafeFallbackEnabled = MutableStateFlow(false)
    val gpuSafeFallbackEnabled: StateFlow<Boolean> = _gpuSafeFallbackEnabled.asStateFlow()

    fun init(context: Context) {
        val ctx = context.applicationContext
        val firstInit: Boolean
        synchronized(lock) {
            firstInit = appContext == null
            appContext = ctx
        }
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _gpuSafeFallbackEnabled.value = prefs.getBoolean(KEY_GPU_SAFE_FALLBACK, false)

        if (firstInit) {
            checkPreviousAbruptExit(ctx)
            loadSavedCrashReport(ctx)
            _hasUnreadCrash.value = prefs.getBoolean(KEY_UNREAD_CRASH, _lastCrashReport.value != null)
            installUncaughtHandler(ctx)
            log(
                LogLevel.INFO,
                "AppInit",
                "StockRender dimulai • ${buildDeviceSummary(ctx)} • GPU Safe Fallback=${_gpuSafeFallbackEnabled.value}"
            )
        }
    }

    private fun logDir(ctx: Context): File = File(ctx.filesDir, LOG_DIR).apply { mkdirs() }

    private fun crashFile(ctx: Context): File = File(logDir(ctx), CRASH_FILE)

    private fun breadcrumbFile(ctx: Context): File = File(logDir(ctx), BREADCRUMB_FILE)

    private fun checkPreviousAbruptExit(ctx: Context) {
        val file = breadcrumbFile(ctx)
        if (!file.exists()) return
        val breadcrumb = runCatching { file.readText(Charsets.UTF_8).trim() }.getOrDefault("")
        runCatching { file.delete() }
        if (breadcrumb.isBlank()) return

        val wasGpu = breadcrumb.contains("GPU_AGSL", ignoreCase = true)
        if (wasGpu) {
            setGpuSafeFallbackEnabled(true)
        }

        val now = dateTimeFormat.get()?.format(Date()) ?: ""
        val report = buildString {
            appendLine("=== DETEKSI FORCE CLOSE / LMK / NATIVE CRASH ===")
            appendLine("Terdeteksi saat restart: $now")
            appendLine("Perangkat: ${buildDeviceSummary(ctx)}")
            appendLine("Operasi terakhir sebelum aplikasi mati:")
            appendLine(breadcrumb)
            if (wasGpu) {
                appendLine()
                appendLine("Tindakan otomatis: Mode GPU AGSL ditandai tidak stabil -> AUTO beralih ke CPU Ubin Aman.")
            }
            appendLine("Penyebab umum: Kehabisan RAM (LMK) atau crash driver Vulkan/GPU native saat merender ubin besar.")
        }.trimEnd()

        runCatching { crashFile(ctx).writeText(report, Charsets.UTF_8) }
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_UNREAD_CRASH, true)
            .apply()
        log(LogLevel.ERROR, "CrashGuard", "Force close terdeteksi pada operasi sebelumnya: ${breadcrumb.lineSequence().firstOrNull().orEmpty()}")
    }

    private fun loadSavedCrashReport(ctx: Context) {
        val file = crashFile(ctx)
        if (!file.exists()) {
            _lastCrashReport.value = null
            return
        }
        val text = runCatching { file.readText(Charsets.UTF_8).trim() }.getOrDefault("")
        _lastCrashReport.value = text.takeIf { it.isNotBlank() }
    }

    private fun installUncaughtHandler(ctx: Context) {
        if (handlerInstalled) return
        handlerInstalled = true
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val breadcrumb = runCatching {
                    breadcrumbFile(ctx).takeIf { it.exists() }?.readText(Charsets.UTF_8)?.trim()
                }.getOrNull().orEmpty()
                if (breadcrumb.contains("GPU_AGSL", ignoreCase = true) ||
                    throwable.stackTraceToString().contains("HardwareRenderer") ||
                    throwable.stackTraceToString().contains("RuntimeShader")
                ) {
                    ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_GPU_SAFE_FALLBACK, true)
                        .commit()
                }

                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val now = dateTimeFormat.get()?.format(Date()) ?: ""
                val report = buildString {
                    appendLine("=== UNCAUGHT EXCEPTION (FORCE CLOSE) ===")
                    appendLine("Waktu: $now")
                    appendLine("Thread: ${thread.name}")
                    appendLine("Perangkat: ${buildDeviceSummary(ctx)}")
                    if (breadcrumb.isNotBlank()) {
                        appendLine("Operasi aktif: $breadcrumb")
                    }
                    appendLine()
                    appendLine(sw.toString().take(12_000))
                }.trimEnd()

                crashFile(ctx).writeText(report, Charsets.UTF_8)
                runCatching { breadcrumbFile(ctx).delete() }
                ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_UNREAD_CRASH, true)
                    .commit()
                _lastCrashReport.value = report
                _hasUnreadCrash.value = true
                log(LogLevel.ERROR, "Fatal", "${throwable.javaClass.simpleName}: ${throwable.message.orEmpty()}")
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    fun setGpuSafeFallbackEnabled(enabled: Boolean) {
        _gpuSafeFallbackEnabled.value = enabled
        val ctx = appContext ?: return
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_GPU_SAFE_FALLBACK, enabled)
            .apply()
        log(
            LogLevel.INFO,
            "GpuGuard",
            if (enabled) "GPU Safe Fallback AKTIF (AUTO pakai CPU Ubin Aman)" else "GPU Safe Fallback dinonaktifkan (AUTO boleh coba GPU)"
        )
    }

    fun markCrashRead() {
        _hasUnreadCrash.value = false
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putBoolean(KEY_UNREAD_CRASH, false)
            ?.apply()
    }

    fun dismissCrashReport() {
        _lastCrashReport.value = null
        _hasUnreadCrash.value = false
        val ctx = appContext ?: return
        runCatching { crashFile(ctx).delete() }
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_UNREAD_CRASH, false)
            .apply()
    }

    fun beginOperation(tag: String, detail: String) {
        val ts = dateTimeFormat.get()?.format(Date()) ?: ""
        val content = "[$ts] $tag | $detail"
        log(LogLevel.INFO, tag, "MULAI: $detail")
        appContext?.let { ctx ->
            runCatching { breadcrumbFile(ctx).writeText(content, Charsets.UTF_8) }
        }
    }

    fun updateOperation(tag: String, detail: String) {
        val ts = dateTimeFormat.get()?.format(Date()) ?: ""
        val content = "[$ts] $tag | $detail"
        appContext?.let { ctx ->
            runCatching { breadcrumbFile(ctx).writeText(content, Charsets.UTF_8) }
        }
    }

    fun endOperation(tag: String, summary: String? = null) {
        appContext?.let { ctx ->
            runCatching { breadcrumbFile(ctx).delete() }
        }
        if (!summary.isNullOrBlank()) {
            log(LogLevel.INFO, tag, "SELESAI: $summary")
        }
    }

    fun log(level: LogLevel, tag: String, message: String) {
        val ts = timeFormat.get()?.format(Date()) ?: "--:--:--"
        val entry = AppLogEntry(
            id = nextId.getAndIncrement(),
            timestamp = ts,
            level = level,
            tag = tag,
            message = message
        )
        synchronized(lock) {
            if (buffer.size >= MAX_ENTRIES) buffer.removeFirst()
            buffer.addLast(entry)
            _entries.value = buffer.toList()
        }
        runCatching {
            when (level) {
                LogLevel.DEBUG -> Log.d("SR/$tag", message)
                LogLevel.INFO -> Log.i("SR/$tag", message)
                LogLevel.WARN -> Log.w("SR/$tag", message)
                LogLevel.ERROR -> Log.e("SR/$tag", message)
            }
        }
    }

    fun clearAppLogs() {
        synchronized(lock) {
            buffer.clear()
            _entries.value = emptyList()
        }
        log(LogLevel.INFO, "Logcat", "Buffer log aplikasi dibersihkan.")
    }

    fun buildDeviceSummary(context: Context? = appContext): String {
        val base = "${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        if (context == null) return base
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val ramPart = if (am != null) {
            am.getMemoryInfo(memInfo)
            val totalGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
            val availMb = memInfo.availMem / (1024L * 1024L)
            String.format(Locale.US, " • RAM %.1fGB (sisa %dMB)", totalGb, availMb)
        } else ""
        return base + ramPart
    }

    suspend fun readSystemLogcat(maxLines: Int = 250): Result<List<AppLogEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val pid = Process.myPid().toString()
                val cmd = arrayOf("logcat", "-d", "-v", "time", "--pid=$pid", "-t", maxLines.coerceIn(50, 500).toString())
                val proc = ProcessBuilder(*cmd).redirectErrorStream(true).start()
                val finished = proc.waitFor(4, TimeUnit.SECONDS)
                val raw = proc.inputStream.bufferedReader(Charsets.UTF_8).use { it.readLines() }
                if (!finished) {
                    runCatching { proc.destroyForcibly() }
                }
                val regex = Regex("""^\d{2}-\d{2}\s+(\d{2}:\d{2}:\d{2}\.\d{3})\s+([VDIWEF])/([^:(]+)\(\s*\d+\):\s*(.*)$""")
                raw.mapNotNull { line ->
                    val trimmed = line.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith("---------")) return@mapNotNull null
                    val m = regex.matchEntire(trimmed)
                    if (m != null) {
                        val (time, lvlChar, rawTag, msg) = m.destructured
                        val level = when (lvlChar) {
                            "E", "F" -> LogLevel.ERROR
                            "W" -> LogLevel.WARN
                            "I" -> LogLevel.INFO
                            else -> LogLevel.DEBUG
                        }
                        AppLogEntry(
                            id = nextId.getAndIncrement(),
                            timestamp = time,
                            level = level,
                            tag = rawTag.trim(),
                            message = msg,
                            fromSystemLogcat = true
                        )
                    } else {
                        val guessLevel = when {
                            trimmed.contains("FATAL", true) || trimmed.contains("Exception") || trimmed.contains("SIGSEGV") || trimmed.contains("OOM") -> LogLevel.ERROR
                            trimmed.contains("warn", true) -> LogLevel.WARN
                            else -> LogLevel.DEBUG
                        }
                        AppLogEntry(
                            id = nextId.getAndIncrement(),
                            timestamp = "--:--:--",
                            level = guessLevel,
                            tag = "sys",
                            message = trimmed,
                            fromSystemLogcat = true
                        )
                    }
                }
            }
        }

    fun formatFullReport(
        deviceSummary: String,
        crashReport: String?,
        entries: List<AppLogEntry>
    ): String = buildString {
        appendLine("StockRender Diagnostic Report")
        appendLine("Perangkat: $deviceSummary")
        appendLine("GPU Safe Fallback: ${_gpuSafeFallbackEnabled.value}")
        appendLine("Waktu Ekspor: ${dateTimeFormat.get()?.format(Date()).orEmpty()}")
        appendLine()
        if (!crashReport.isNullOrBlank()) {
            appendLine(crashReport)
            appendLine()
        }
        appendLine("=== LOG (${entries.size} baris) ===")
        entries.forEach { appendLine(it.formatLine()) }
    }
}

object AppLogger {
    fun d(tag: String, message: String) = AppLogStore.log(LogLevel.DEBUG, tag, message)
    fun i(tag: String, message: String) = AppLogStore.log(LogLevel.INFO, tag, message)
    fun w(tag: String, message: String) = AppLogStore.log(LogLevel.WARN, tag, message)
    fun e(tag: String, message: String, error: Throwable? = null) {
        val full = if (error != null) "$message (${error.javaClass.simpleName}: ${error.message.orEmpty()})" else message
        AppLogStore.log(LogLevel.ERROR, tag, full)
    }
}
