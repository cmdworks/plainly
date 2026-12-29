package dev.plainly.launcher.ui

import java.util.Locale

/** 1.5 KB, 12 MB: decimal units, as Android's own settings show them. */
fun sizeLabel(bytes: Long): String {
    if (bytes < 1000) return "$bytes B"
    var size = bytes.toDouble()
    var unit = -1
    while (size >= 999.5 && unit < 3) { size /= 1000; unit++ }
    return String.format(Locale.getDefault(), if (size < 9.95) "%.1f %s" else "%.0f %s", size, listOf("KB", "MB", "GB", "TB")[unit])
}

/** 0:07, 12:03, 1:00:05 */
fun timeLabel(millis: Long): String {
    val seconds = millis / 1000
    val tail = String.format(Locale.ROOT, "%02d", seconds % 60)
    return if (seconds < 3600) "${seconds / 60}:$tail"
    else "${seconds / 3600}:${String.format(Locale.ROOT, "%02d", seconds / 60 % 60)}:$tail"
}
