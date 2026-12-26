package com.kan9774.musicapp.ui

import java.util.Locale

fun formatMillis(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0) / 1000)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

fun formatTrackDuration(seconds: Double?): String {
    if (seconds == null || seconds.isNaN() || seconds <= 0) return ""
    return formatMillis((seconds * 1000).toLong())
}
