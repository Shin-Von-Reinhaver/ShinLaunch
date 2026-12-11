package id.shinlaunch.domain

import java.time.Instant

enum class SyncDecision { NOTHING, UPLOAD, DOWNLOAD, CONFLICT }

/** Keputusan sinkronisasi. Tidak pernah menimpa data tanpa konfirmasi pada [DOWNLOAD] dan [CONFLICT]. */
object SyncMath {
    /**
     * @param cloudModified waktu ubah file di cloud (null bila belum ada)
     * @param lastCloudModified waktu ubah cloud yang tercatat saat sinkronisasi terakhir (0 = belum pernah)
     * @param localModifiedAt kapan data lokal terakhir berubah
     * @param lastSyncLocalAt kapan sinkronisasi terakhir selesai (jam lokal; 0 = belum pernah)
     */
    fun decide(cloudModified: Long?, lastCloudModified: Long, localModifiedAt: Long, lastSyncLocalAt: Long): SyncDecision {
        if (cloudModified == null) return SyncDecision.UPLOAD
        if (lastSyncLocalAt == 0L) return SyncDecision.CONFLICT // perangkat baru / belum pernah sinkron: pengguna memilih
        val cloudChanged = cloudModified != lastCloudModified
        val localChanged = localModifiedAt > lastSyncLocalAt
        return when {
            cloudChanged && localChanged -> SyncDecision.CONFLICT
            cloudChanged -> SyncDecision.DOWNLOAD
            localChanged -> SyncDecision.UPLOAD
            else -> SyncDecision.NOTHING
        }
    }

    /** Waktu RFC 3339 dari Google Drive (mis. 2026-12-09T12:42:22.123Z) -> milidetik epoch; 0 bila tidak valid. */
    fun parseRfc3339(s: String?): Long = runCatching { Instant.parse(s).toEpochMilli() }.getOrDefault(0L)
}
