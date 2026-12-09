package id.shinlaunch.domain

data class SystemSetting(val title: String, val action: String, val keywords: List<String>)

object SearchLogic {
    val systemSettings = listOf(
        SystemSetting("Wi-Fi", "android.settings.WIFI_SETTINGS", listOf("wifi", "wi-fi", "internet", "jaringan")),
        SystemSetting("Bluetooth", "android.settings.BLUETOOTH_SETTINGS", listOf("bluetooth", "headset")),
        SystemSetting("Layar", "android.settings.DISPLAY_SETTINGS", listOf("layar", "display", "kecerahan", "brightness")),
        SystemSetting("Suara", "android.settings.SOUND_SETTINGS", listOf("suara", "volume", "sound", "nada")),
        SystemSetting("Baterai", "android.settings.BATTERY_SAVER_SETTINGS", listOf("baterai", "battery", "hemat daya")),
        SystemSetting("Aplikasi", "android.settings.APPLICATION_SETTINGS", listOf("aplikasi", "apps")),
        SystemSetting("Lokasi", "android.settings.LOCATION_SOURCE_SETTINGS", listOf("lokasi", "gps", "location")),
        SystemSetting("Penyimpanan", "android.settings.INTERNAL_STORAGE_SETTINGS", listOf("penyimpanan", "storage", "memori")),
        SystemSetting("Bahasa", "android.settings.LOCALE_SETTINGS", listOf("bahasa", "language")),
        SystemSetting("Tanggal & waktu", "android.settings.DATE_SETTINGS", listOf("tanggal", "waktu", "jam", "date", "time")),
        SystemSetting("Aksesibilitas", "android.settings.ACCESSIBILITY_SETTINGS", listOf("aksesibilitas", "accessibility", "talkback")),
        SystemSetting("Pengaturan", "android.settings.SETTINGS", listOf("pengaturan", "settings")),
    )

    private val urlRegex = Regex("^(https?://)?([a-z0-9-]+\\.)+[a-z]{2,}(:\\d+)?(/\\S*)?$", RegexOption.IGNORE_CASE)

    fun looksLikeUrl(q: String): Boolean {
        val t = q.trim()
        return t.isNotEmpty() && !t.contains(' ') && urlRegex.matches(t)
    }

    fun normalizeUrl(q: String): String {
        val t = q.trim()
        return if (t.startsWith("http://", true) || t.startsWith("https://", true)) t else "https://$t"
    }

    /** Cocok awalan kata diprioritaskan di atas cocok sebagian; urut alfabet di dalam kelompok. */
    fun <T> rank(items: List<T>, query: String, label: (T) -> String): List<T> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val scored = items.mapNotNull { item ->
            val l = label(item).lowercase()
            val score = when {
                l.startsWith(q) -> 0
                l.split(' ', '-', '.').any { it.startsWith(q) } -> 1
                l.contains(q) -> 2
                else -> return@mapNotNull null
            }
            Triple(score, l, item)
        }
        return scored.sortedWith(compareBy({ it.first }, { it.second })).map { it.third }
    }

    fun matchSettings(query: String): List<SystemSetting> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return systemSettings.filter { s -> s.title.lowercase().contains(q) || s.keywords.any { it.contains(q) } }
    }
}
