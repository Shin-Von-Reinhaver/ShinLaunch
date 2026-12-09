package id.shinlaunch.platform

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import id.shinlaunch.domain.AgendaEvent
import id.shinlaunch.domain.AgendaMath
import id.shinlaunch.domain.RawEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZoneId

class CalendarRepository(private val context: Context) {
    fun hasPermission() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Null bila izin belum diberikan. Hasil sudah dinormalisasi zona waktu dan acara selesai disaring. */
    suspend fun upcoming(week: Boolean, limit: Int): List<AgendaEvent>? = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext null
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val (from, to) = AgendaMath.range(now, zone, week)
        // Perluas satu hari ke dua sisi: acara all-day disimpan dalam UTC; penyaringan akhir dilakukan di AgendaMath.
        val day = 24L * 3600_000L
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().let {
            ContentUris.appendId(it, from - day)
            ContentUris.appendId(it, to + day)
            it.build()
        }
        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION,
        )
        val raws = mutableListOf<RawEvent>()
        runCatching {
            context.contentResolver.query(uri, projection, null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                while (c.moveToNext()) {
                    raws += RawEvent(c.getLong(0), c.getString(1), c.getLong(2), c.getLong(3), c.getInt(4) == 1, c.getString(5))
                }
            }
        }.onFailure { return@withContext null }
        AgendaMath.select(raws, zone, from, to, now, limit)
    }

    fun openEventIntent(eventId: Long, begin: Long, end: Long): Intent =
        Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun openCalendarIntent(): Intent {
        val uri: Uri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").let {
            ContentUris.appendId(it, System.currentTimeMillis()); it.build()
        }
        return Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
