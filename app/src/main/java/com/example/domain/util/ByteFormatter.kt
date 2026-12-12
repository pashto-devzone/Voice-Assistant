package com.example.domain.util

import java.util.Locale

object ByteFormatter {
    private const val KIB = 1024.0
    private const val MIB = 1024.0 * 1024.0
    private const val GIB = 1024.0 * 1024.0 * 1024.0

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L).toDouble()
        return when {
            safe >= GIB -> String.format(Locale.US, "%.2f GB", safe / GIB)
            safe >= MIB -> String.format(Locale.US, "%.0f MB", safe / MIB)
            safe >= KIB -> String.format(Locale.US, "%.0f KB", safe / KIB)
            else -> "$bytes B"
        }
    }

    fun formatRamGb(bytes: Long): String {
        val gb = bytes.coerceAtLeast(0L).toDouble() / GIB
        return String.format(Locale.US, "%.1f GB", gb)
    }

    fun formatRamFromMb(megabytes: Long): String {
        return if (megabytes >= 1024L) {
            String.format(Locale.US, "%.1f GB", megabytes.toDouble() / 1024.0)
        } else {
            "$megabytes MB"
        }
    }
}
