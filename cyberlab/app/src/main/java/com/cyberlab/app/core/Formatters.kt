package com.cyberlab.app.core

import com.cyberlab.app.i18n.K
import com.cyberlab.app.i18n.Strings
import java.util.Locale

/**
 * One place that turns machine values into the short strings the UI and the
 * exports both show. Numbers stay Western/LTR everywhere, as requested.
 */
object Fmt {

    fun state(state: SessionState, s: Strings): String = when (state) {
        SessionState.RUNNING -> s[K.stRunning]
        SessionState.DONE -> s[K.stDone]
        SessionState.FAILED -> s[K.stFailedS]
        SessionState.STOPPED -> s[K.stStopped]
        SessionState.TIMEOUT -> s[K.stTimeout]
    }

    /** 950 → "0.9s", 42_000 → "42s", 195_000 → "3m 15s". */
    fun duration(millis: Long): String {
        val ms = millis.coerceAtLeast(0L)
        return when {
            ms < 1_000L -> String.format(Locale.US, "%.1fs", ms / 1000.0)
            ms < 60_000L -> String.format(Locale.US, "%ds", ms / 1000L)
            else -> {
                val totalSec = ms / 1000L
                String.format(Locale.US, "%dm %02ds", totalSec / 60L, totalSec % 60L)
            }
        }
    }

    fun bytes(count: Long): String = when {
        count < 1024L -> "$count B"
        count < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", count / 1024.0)
        count < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", count / (1024.0 * 1024.0))
        else -> String.format(Locale.US, "%.2f GB", count / (1024.0 * 1024.0 * 1024.0))
    }

    /** "12:04:33" style wall clock for the session list. */
    fun clock(millis: Long): String =
        java.text.SimpleDateFormat("HH:mm:ss", Locale.US).format(java.util.Date(millis))

    fun day(millis: Long): String =
        java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(java.util.Date(millis))
}
