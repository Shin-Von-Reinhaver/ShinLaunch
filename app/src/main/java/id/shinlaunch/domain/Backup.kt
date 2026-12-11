package id.shinlaunch.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Isi file backup. Sengaja tidak ada kredensial, token, atau data akun. */
@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val version: Int = CURRENT_VERSION,
    val createdAt: Long,
    val settings: Map<String, String>,
    val cards: String,
    val layout: HomeLayout,
    val tasks: List<TaskItem>,
    val widgets: List<WidgetBackup> = emptyList(),
) {
    companion object {
        const val FORMAT = "shinlaunch-backup"
        const val CURRENT_VERSION = 1
    }
}

sealed interface BackupResult {
    data class Ok(val backup: BackupFile) : BackupResult
    data class Invalid(val reason: String) : BackupResult
}

object BackupCodec {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(b: BackupFile): String = json.encodeToString(BackupFile.serializer(), b)

    /** Validasi format, versi, dan struktur. Tidak pernah melempar exception. */
    fun decode(text: String): BackupResult {
        if (text.isBlank()) return BackupResult.Invalid("File kosong")
        val b = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (e: Exception) {
            return BackupResult.Invalid("File backup rusak atau bukan backup ShinLaunch")
        }
        if (b.format != BackupFile.FORMAT) return BackupResult.Invalid("Format file tidak dikenali")
        if (b.version > BackupFile.CURRENT_VERSION) return BackupResult.Invalid("Backup dibuat oleh versi ShinLaunch yang lebih baru (v${b.version})")
        if (b.version < 1) return BackupResult.Invalid("Versi backup tidak valid")
        if (b.layout.pageCount < 1) return BackupResult.Invalid("Layout backup tidak valid")
        return BackupResult.Ok(b)
    }
}
