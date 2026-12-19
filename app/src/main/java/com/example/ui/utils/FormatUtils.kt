package com.example.ui.utils

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FormatUtils {
    fun formatDurationMs(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.2f MB", mb)
    }

    fun estimateDurationMs(text: String, speed: Float): Long {
        val words = countWords(text)
        if (words == 0) return 0L
        val wordsPerSecond = (2.35f * speed.coerceIn(0.5f, 2.0f))
        return ((words / wordsPerSecond) * 1000f).toLong()
    }

    fun countWords(text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        return trimmed.split(Regex("\\s+")).count { it.isNotBlank() }
    }

    fun formatTimestamp(millis: Long): String {
        val now = System.currentTimeMillis()
        val diff = now - millis
        return when {
            diff < 60_000L -> "Baru saja"
            diff < 3_600_000L -> "${diff / 60_000L} mnt lalu"
            diff < 86_400_000L -> "${diff / 3_600_000L} jam lalu"
            else -> SimpleDateFormat("dd MMM, HH:mm", Locale.forLanguageTag("id-ID")).format(Date(millis))
        }
    }

    fun buildTitleFromText(text: String): String {
        val singleLine = text.trim().replace(Regex("\\s+"), " ")
        if (singleLine.isEmpty()) return "Rekaman SuaraNusa"
        return if (singleLine.length <= 36) singleLine else singleLine.take(36).trimEnd() + "…"
    }

    fun formatMultiplier(value: Float): String =
        String.format(Locale.US, "%.2fx", value).replace(".00x", ".0x")
}
