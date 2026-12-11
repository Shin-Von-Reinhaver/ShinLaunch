package id.shinlaunch.domain

import kotlinx.serialization.Serializable

/**
 * Rencana widget untuk backup. ID widget bersifat khusus perangkat, jadi yang disimpan hanya provider + posisi;
 * saat restore, widget dipasang ulang (bind) satu per satu dan ditaruh di posisi semula bila masih kosong.
 * slot: "HOME" (grid Home), "PANEL" (kartu Widget), "WEATHER" (kartu Cuaca).
 */
@Serializable
data class WidgetBackup(
    val provider: String,
    val slot: String,
    val page: Int = 0,
    val row: Int = 0,
    val col: Int = 0,
    val spanCols: Int = 1,
    val spanRows: Int = 1,
    val heightDp: Int = 160,
)

object WidgetBackups {
    fun fromLayout(l: HomeLayout): List<WidgetBackup> = l.items.filter { it.type == ItemType.WIDGET }.mapNotNull {
        val p = it.component ?: return@mapNotNull null
        WidgetBackup(p, "HOME", it.page, it.row, it.col, it.spanCols, it.spanRows)
    }
}
