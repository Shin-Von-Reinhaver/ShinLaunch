package id.shinlaunch.platform

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZoneId

data class UsageEntry(val packageName: String, val foregroundMillis: Long, val lastUsed: Long)

/** Memakai UsageStatsManager resmi. Tanpa izin Usage Access, semua fungsi mengembalikan null / false. */
class UsageRepository(private val context: Context) {
    private val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    @Suppress("DEPRECATION")
    fun hasAccess(): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun accessSettingsIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Penggunaan sejak [sinceMillis], diurutkan dari yang terlama dipakai di foreground. Null bila tanpa izin. */
    suspend fun usageSince(sinceMillis: Long): List<UsageEntry>? = withContext(Dispatchers.IO) {
        if (!hasAccess()) return@withContext null
        val now = System.currentTimeMillis()
        runCatching {
            usm.queryAndAggregateUsageStats(sinceMillis, now).values
                .filter { it.totalTimeInForeground > 0 }
                .map { UsageEntry(it.packageName, it.totalTimeInForeground, it.lastTimeUsed) }
                .sortedByDescending { it.foregroundMillis }
        }.getOrNull()
    }

    suspend fun today(): List<UsageEntry>? {
        val start = java.time.LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return usageSince(start)
    }

    suspend fun lastDays(days: Long): List<UsageEntry>? =
        usageSince(System.currentTimeMillis() - days * 24L * 3600_000L)
}
