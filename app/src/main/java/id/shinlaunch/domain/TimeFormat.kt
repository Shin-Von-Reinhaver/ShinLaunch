package id.shinlaunch.domain

object TimeFormat {
    /** 8_100_000 -> "2 j 15 m"; di bawah semenit -> "< 1 m". */
    fun duration(millis: Long): String {
        val totalMin = millis / 60_000L
        if (totalMin < 1) return "< 1 m"
        val h = totalMin / 60
        val m = totalMin % 60
        return when {
            h == 0L -> "$m m"
            m == 0L -> "$h j"
            else -> "$h j $m m"
        }
    }

    fun relative(nowMillis: Long, thenMillis: Long): String {
        val diff = nowMillis - thenMillis
        if (diff < 0) return "baru saja"
        val min = diff / 60_000L
        val hour = min / 60
        val day = hour / 24
        return when {
            min < 1 -> "baru saja"
            min < 60 -> "$min menit lalu"
            hour < 24 -> "$hour jam lalu"
            day < 30 -> "$day hari lalu"
            day < 365 -> "${day / 30} bulan lalu"
            else -> "${day / 365} tahun lalu"
        }
    }
}
