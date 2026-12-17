package id.shinlaunch.domain

/**
 * Kartu panel. Kartu WEATHER hanya menampung widget cuaca pilihan pengguna (dari aplikasi cuaca mana pun);
 * ShinLaunch tidak memanggil API cuaca sendiri dan tidak meminta lokasi.
 */
enum class CardId { GREETING, WEATHER, CALENDAR, TASKS, SCREEN_TIME, FREQUENT_APPS, INSTALLED_APPS, NEW_ACTIVITY, WIDGETS, DEVICE, CALCULATOR }

data class CardConfig(val id: CardId, val visible: Boolean = true)

object PanelCards {
    fun defaults(): List<CardConfig> = CardId.values().map { CardConfig(it, visible = true) }

    /** Format simpan: "GREETING:1,CALENDAR:0". */
    fun encode(cards: List<CardConfig>): String =
        cards.joinToString(",") { "${it.id.name}:${if (it.visible) 1 else 0}" }

    /** Toleran: id tak dikenal dibuang, duplikat diabaikan, kartu yang hilang ditambahkan di akhir. */
    fun decode(raw: String?): List<CardConfig> {
        val parsed = raw.orEmpty().split(",").mapNotNull { part ->
            val bits = part.split(":")
            val id = CardId.values().firstOrNull { it.name == bits.getOrNull(0) } ?: return@mapNotNull null
            CardConfig(id, visible = bits.getOrNull(1) != "0")
        }.distinctBy { it.id }
        val missing = CardId.values().filter { id -> parsed.none { it.id == id } }.map { CardConfig(it) }
        return parsed + missing
    }

    fun move(cards: List<CardConfig>, id: CardId, delta: Int): List<CardConfig> {
        val from = cards.indexOfFirst { it.id == id }
        if (from < 0) return cards
        val to = (from + delta).coerceIn(0, cards.lastIndex)
        if (to == from) return cards
        val m = cards.toMutableList()
        m.add(to, m.removeAt(from))
        return m
    }

    fun setVisible(cards: List<CardConfig>, id: CardId, visible: Boolean): List<CardConfig> =
        cards.map { if (it.id == id) it.copy(visible = visible) else it }

    fun visibleOrdered(cards: List<CardConfig>): List<CardId> = cards.filter { it.visible }.map { it.id }
}
