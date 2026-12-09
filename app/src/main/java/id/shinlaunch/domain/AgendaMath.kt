package id.shinlaunch.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Baris mentah dari CalendarContract.Instances (waktu all-day disimpan sebagai tengah malam UTC). */
data class RawEvent(
    val id: Long, val title: String?, val begin: Long, val end: Long,
    val allDay: Boolean, val location: String? = null,
)

data class AgendaEvent(
    val id: Long, val title: String, val startMillis: Long, val endMillis: Long,
    val allDay: Boolean, val location: String?,
)

object AgendaMath {
    /** Awal hari ini sampai awal hari berikutnya (atau +7 hari) di zona lokal; benar saat DST (hari 23/25 jam). */
    fun range(nowMillis: Long, zone: ZoneId, week: Boolean): Pair<Long, Long> {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = today.plusDays(if (week) 7 else 1).atStartOfDay(zone).toInstant().toEpochMilli()
        return start to end
    }

    /** Acara all-day dipetakan ke tanggal lokal yang sama dengan tanggal UTC-nya, bukan digeser zona. */
    fun normalize(raw: RawEvent, zone: ZoneId): AgendaEvent {
        val (s, e) = if (raw.allDay) {
            val sd = Instant.ofEpochMilli(raw.begin).atZone(ZoneOffset.UTC).toLocalDate()
            val ed = Instant.ofEpochMilli(raw.end).atZone(ZoneOffset.UTC).toLocalDate()
            sd.atStartOfDay(zone).toInstant().toEpochMilli() to ed.atStartOfDay(zone).toInstant().toEpochMilli()
        } else raw.begin to raw.end
        return AgendaEvent(raw.id, raw.title?.takeIf { it.isNotBlank() } ?: "(Tanpa judul)", s, e, raw.allDay, raw.location)
    }

    /** Hanya acara yang beririsan dengan [from, to) dan belum selesai; all-day di atas; maksimal [limit]. */
    fun select(raws: List<RawEvent>, zone: ZoneId, from: Long, to: Long, now: Long, limit: Int): List<AgendaEvent> =
        raws.map { normalize(it, zone) }
            .filter { it.startMillis < to && it.endMillis > from && it.endMillis > now }
            .sortedWith(compareBy({ !it.allDay }, { it.startMillis }, { it.id }))
            .distinctBy { it.id to it.startMillis }
            .take(limit)

    fun localDate(millis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
}
