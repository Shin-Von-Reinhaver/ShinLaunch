package id.shinlaunch.domain

import java.util.Locale

/** Format angka untuk kartu Perangkat. Murni Kotlin agar bisa diuji. */
object DeviceFormat {
    private val units = listOf("B", "KB", "MB", "GB", "TB")

    fun bytes(b: Long): String {
        if (b < 1024) return "${maxOf(b, 0)} B"
        var v = b.toDouble()
        var i = 0
        while (v >= 1024 && i < units.lastIndex) { v /= 1024; i++ }
        return String.format(Locale.forLanguageTag("id-ID"), "%.1f %s", v, units[i])
    }
}
