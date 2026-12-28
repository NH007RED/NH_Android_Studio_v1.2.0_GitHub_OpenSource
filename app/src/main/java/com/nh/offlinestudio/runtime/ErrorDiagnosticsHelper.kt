package com.nh.offlinestudio.runtime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.nh.offlinestudio.BuildConfig

object ErrorDiagnosticsHelper {

    const val TELEGRAM_SUPPORT_URL = "https://t.me/NHBoxChat"

    fun buildToolErrorReport(
        toolchain: ToolchainStatus,
        logs: List<String>,
        sourceLabel: String,
    ): String {
        val cleaned = logs
            .filterNot { it.startsWith("Picked up JAVA_TOOL_OPTIONS") || it.contains("Daemon will be stopped") }
            .takeLast(45)
        return buildString {
            appendLine("=== NH OFFLINE STUDIO TOOL ERROR REPORT ===")
            appendLine("App: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("ABI: ${Build.SUPPORTED_ABIS.firstOrNull().orEmpty()}")
            appendLine(
                "Toolchain: ${toolchain.completedSteps}/5 core | Cache: ${toolchain.offlineCacheMb} MB | " +
                    "NDK: ${if (toolchain.ndkReady) "${toolchain.ndkVersion} + CMake ${toolchain.cmakeVersion}" else "Not installed"}"
            )
            appendLine("Source: $sourceLabel")
            appendLine()
            appendLine("--- LOGS ---")
            if (cleaned.isEmpty()) {
                appendLine("(No console logs captured)")
            } else {
                cleaned.forEach { appendLine(it) }
            }
        }.trimEnd()
    }

    fun buildAccurateAiErrorPrompt(
        project: LocalProjectInfo?,
        isRelease: Boolean,
        offlineMode: Boolean,
        errorSummary: String,
        logs: List<String>,
    ): String {
        val extracted = extractAccurateProjectErrors(logs, errorSummary)
        val projTitle = project?.let { "${it.name} (${it.packageName})" } ?: "Unknown Project"
        val variant = if (isRelease) "Release" else "Debug"
        val mode = if (offlineMode) "Offline" else "Online Sync"

        return buildString {
            appendLine("Fix this Android Studio project build error.")
            appendLine("Project: $projTitle | Variant: $variant | Mode: $mode")
            appendLine("Build Stack: AGP 8.5.2 | Kotlin 2.0.21 | CompileSDK 35 | JDK 17 | Gradle 8.7")
            appendLine()
            appendLine("=== ACCURATE ERROR LOG ===")
            extracted.forEach { appendLine(it) }
            appendLine()
            appendLine("Give the exact file path, root cause, and corrected code to fix this error.")
        }.trimEnd()
    }

    private fun extractAccurateProjectErrors(logs: List<String>, errorSummary: String): List<String> {
        val out = mutableListOf<String>()
        val seen = mutableSetOf<String>()

        fun addUnique(line: String) {
            val trimmed = line.trimEnd()
            if (trimmed.isNotBlank() && seen.add(trimmed)) {
                out.add(trimmed)
            }
        }

        var inWhatWentWrong = false
        for (raw in logs) {
            val ln = raw.trimEnd()
            val trimmed = ln.trimStart()
            if (trimmed.startsWith("Picked up JAVA_TOOL_OPTIONS") ||
                trimmed.startsWith("To honour the JVM settings") ||
                trimmed.startsWith("Daemon will be stopped") ||
                trimmed.startsWith("For more on this, please refer")
            ) {
                continue
            }

            if (trimmed.startsWith("* What went wrong:")) {
                inWhatWentWrong = true
                addUnique(ln)
                continue
            }
            if (inWhatWentWrong) {
                if (trimmed.startsWith("* Try:") || trimmed.startsWith("* Exception is:") || trimmed.startsWith("BUILD FAILED")) {
                    inWhatWentWrong = false
                } else if (trimmed.isNotBlank()) {
                    addUnique(ln)
                    continue
                }
            }

            val low = trimmed.lowercase()
            val isImportant =
                (trimmed.startsWith("> Task ") && trimmed.endsWith("FAILED")) ||
                    trimmed.startsWith("e: ") ||
                    trimmed.startsWith("ERROR:") ||
                    trimmed.startsWith("Caused by:") ||
                    trimmed.startsWith("FAILURE:") ||
                    low.contains("unresolved reference") ||
                    low.contains("type mismatch") ||
                    low.contains("cannot access") ||
                    low.contains("duplicate class") ||
                    low.contains("manifest merger failed") ||
                    low.contains("could not resolve") ||
                    low.contains("no cached version") ||
                    low.contains("aapt:") ||
                    low.contains("error: resource") ||
                    low.contains("compilation error") ||
                    low.contains("cmake error") ||
                    low.contains("fatal error:") ||
                    low.contains("undefined reference")

            if (isImportant) {
                addUnique(ln)
            }
        }

        if (out.isEmpty() && errorSummary.isNotBlank()) {
            addUnique(errorSummary)
        }
        if (out.size < 4) {
            logs.filterNot { it.startsWith("Picked up JAVA_TOOL_OPTIONS") }
                .takeLast(30)
                .forEach { addUnique(it) }
        }
        return out.take(70)
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun copyAndOpenTelegramSupport(context: Context, reportText: String) {
        copyToClipboard(context, "NH Offline Studio Tool Error", reportText)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(TELEGRAM_SUPPORT_URL)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun shareAiErrorPrompt(context: Context, promptText: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Android Build Error Log")
            putExtra(Intent.EXTRA_TEXT, promptText)
        }
        val chooser = Intent.createChooser(sendIntent, "Send Error Log to AI").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }
}
