package id.shinlaunch.domain

/** Ringkasan sebuah notifikasi aktif. Isi/judul notifikasi sengaja TIDAK dibaca atau disimpan. */
data class NotifInfo(val packageName: String, val ongoing: Boolean, val groupSummary: Boolean)

enum class BadgeMode { OFF, DOT, COUNT }

object BadgeMath {
    /**
     * Jumlah notifikasi per paket. Notifikasi berjalan (ongoing, mis. pemutar musik/layanan foreground) tidak dihitung,
     * ringkasan grup tidak dihitung ganda; paket yang hanya punya ringkasan dihitung 1.
     */
    fun compute(list: List<NotifInfo>, ownPackage: String? = null): Map<String, Int> {
        val result = mutableMapOf<String, Int>()
        for ((pkg, items) in list.filter { !it.ongoing && it.packageName != ownPackage }.groupBy { it.packageName }) {
            val children = items.count { !it.groupSummary }
            val n = if (children > 0) children else 1
            result[pkg] = n
        }
        return result
    }

    /** Paket dari kunci komponen "pkg/cls". */
    fun packageOf(component: String): String = component.substringBefore('/')

    fun label(count: Int): String = if (count > 99) "99+" else count.toString()
}

object WidgetSuggest {
    private val weatherWords = listOf("weather", "cuaca", "forecast", "accuweather", "clima", "wetter", "meteo", "météo", "bmkg")

    /** Dipakai agar widget cuaca tampil di atas daftar saat memilih widget untuk kartu Cuaca. */
    fun isWeather(label: String, packageName: String): Boolean {
        val t = "$label $packageName".lowercase()
        return weatherWords.any { t.contains(it) }
    }
}
