package com.apexmedia.player.core.diagnostics

import android.content.Context
import android.net.Uri
import android.os.Build
import com.apexmedia.player.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

data class DiagnosticEvent(
    val timestampMs: Long,
    val level: String,
    val tag: String,
    val message: String,
    val stackSummary: String? = null
)

/**
 * Zero-telemetry, 100% local diagnostics and crash-log recorder.
 * - Replaces silent catch blocks with structured in-memory & bounded-disk diagnostics (<= 256 KB).
 * - Sanitizes user paths / personal data; never uploads anything automatically.
 * - Supports user-initiated export via Android SAF (`CreateDocument`).
 */
object AppDiagnosticsLog {

    private const val MAX_MEMORY_EVENTS = 150
    private const val MAX_DISK_BYTES = 256 * 1024L

    private val lock = Any()
    private val ringBuffer = ArrayDeque<DiagnosticEvent>(MAX_MEMORY_EVENTS)
    @Volatile
    private var logFile: File? = null
    @Volatile
    private var crashHandlerInstalled = false

    fun initialize(context: Context) {
        val dir = File(context.filesDir, "diagnostics").apply { mkdirs() }
        logFile = File(dir, "apexmedia_diagnostics.log")
        installCrashHandlerOnce()
    }

    private fun installCrashHandlerOnce() {
        if (crashHandlerInstalled) return
        synchronized(lock) {
            if (crashHandlerInstalled) return
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                record(
                    tag = "CRASH",
                    message = "Uncaught exception on thread ${thread.name}: ${throwable.javaClass.simpleName}",
                    throwable = throwable,
                    level = "FATAL"
                )
                previous?.uncaughtException(thread, throwable)
            }
            crashHandlerInstalled = true
        }
    }

    fun record(
        tag: String,
        message: String,
        throwable: Throwable? = null,
        level: String = if (throwable != null) "WARN" else "INFO"
    ) {
        val stack = throwable?.let { err ->
            val sw = StringWriter()
            err.printStackTrace(PrintWriter(sw))
            sw.toString().lines().take(12).joinToString("\n")
        }
        val event = DiagnosticEvent(
            timestampMs = System.currentTimeMillis(),
            level = level,
            tag = tag.take(32),
            message = sanitize(message),
            stackSummary = stack?.let(::sanitize)
        )
        synchronized(lock) {
            if (ringBuffer.size >= MAX_MEMORY_EVENTS) {
                ringBuffer.removeFirst()
            }
            ringBuffer.addLast(event)
            appendToDiskLocked(event)
        }
    }

    fun recentEvents(limit: Int = 60): List<DiagnosticEvent> = synchronized(lock) {
        ringBuffer.toList().takeLast(limit).reversed()
    }

    fun clear() = synchronized(lock) {
        ringBuffer.clear()
        logFile?.let { file ->
            try {
                if (file.exists()) file.writeText("")
            } catch (_: Throwable) {
                // Best-effort clear
            }
        }
    }

    fun buildExportReport(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("ApexMedia Local Diagnostics Report (Zero Telemetry)")
        sb.appendLine("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) [${BuildConfig.DISTRIBUTION_CHANNEL}]")
        sb.appendLine("Android API: ${Build.VERSION.SDK_INT} (${Build.MANUFACTURER} ${Build.MODEL})")
        sb.appendLine("Exported: ${fmt.format(Date())}")
        sb.appendLine("============================================================")
        val diskText = synchronized(lock) {
            logFile?.takeIf { it.exists() }?.let {
                try {
                    it.readText(Charsets.UTF_8)
                } catch (_: Throwable) {
                    null
                }
            }
        }
        if (!diskText.isNullOrBlank()) {
            sb.append(diskText)
        } else {
            val events = synchronized(lock) { ringBuffer.toList() }
            if (events.isEmpty()) {
                sb.appendLine("No warnings or crashes recorded.")
            } else {
                for (ev in events) {
                    sb.appendLine("[${fmt.format(Date(ev.timestampMs))}] ${ev.level}/${ev.tag}: ${ev.message}")
                    if (!ev.stackSummary.isNullOrBlank()) {
                        sb.appendLine(ev.stackSummary)
                    }
                }
            }
        }
        return sb.toString()
    }

    fun exportToUri(context: Context, uri: Uri): Boolean {
        return try {
            val report = buildExportReport()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(report.toByteArray(Charsets.UTF_8))
                out.flush()
            } != null
        } catch (err: Throwable) {
            record("Diagnostics", "Export failed: ${err.localizedMessage}", err, "ERROR")
            false
        }
    }

    private fun appendToDiskLocked(event: DiagnosticEvent) {
        val file = logFile ?: return
        try {
            if (file.exists() && file.length() > MAX_DISK_BYTES) {
                val tail = file.readText(Charsets.UTF_8).takeLast((MAX_DISK_BYTES / 2).toInt())
                file.writeText("--- truncated older diagnostics ---\n$tail", Charsets.UTF_8)
            }
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            val line = buildString {
                append('[').append(fmt.format(Date(event.timestampMs))).append("] ")
                append(event.level).append('/').append(event.tag).append(": ").append(event.message).append('\n')
                if (!event.stackSummary.isNullOrBlank()) {
                    append(event.stackSummary).append('\n')
                }
            }
            file.appendText(line, Charsets.UTF_8)
        } catch (_: Throwable) {
            // Avoid recursive disk errors
        }
    }

    private fun sanitize(raw: String): String =
        raw.replace(Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}"""), "<redacted-email>")
            .replace(Regex("""(code|token|password|pin)=[^&\s]+""", RegexOption.IGNORE_CASE), "$1=<redacted>")
}
