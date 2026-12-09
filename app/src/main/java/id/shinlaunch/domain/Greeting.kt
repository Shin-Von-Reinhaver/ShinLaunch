package id.shinlaunch.domain

enum class DayPart { PAGI, SIANG, SORE, MALAM }

object Greeting {
    const val DEFAULT_NAME = "Pengguna"

    fun dayPart(hour: Int): DayPart = when (hour) {
        in 4..10 -> DayPart.PAGI
        in 11..14 -> DayPart.SIANG
        in 15..17 -> DayPart.SORE
        else -> DayPart.MALAM
    }

    fun text(hour: Int, name: String?): String {
        val part = when (dayPart(hour)) {
            DayPart.PAGI -> "Selamat pagi"
            DayPart.SIANG -> "Selamat siang"
            DayPart.SORE -> "Selamat sore"
            DayPart.MALAM -> "Selamat malam"
        }
        val who = name?.trim().takeUnless { it.isNullOrEmpty() } ?: DEFAULT_NAME
        return "$part, $who"
    }
}
