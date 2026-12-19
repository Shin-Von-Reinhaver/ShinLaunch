package id.shinlaunch.domain

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class IconShape { CIRCLE, SQUIRCLE, ROUNDED, SQUARE }
enum class DrawerSort { NAME, USAGE }
enum class GestureSlot { SWIPE_UP, SWIPE_DOWN, SWIPE_LEFT, DOUBLE_TAP }

/** Mesin pencari web untuk baris "Cari di web". SYSTEM memakai pencarian bawaan perangkat (ACTION_WEB_SEARCH). */
enum class SearchEngine(val label: String, private val template: String?) {
    SYSTEM("Bawaan sistem", null),
    GOOGLE("Google", "https://www.google.com/search?q=%s"),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    BING("Bing", "https://www.bing.com/search?q=%s"),
    BRAVE("Brave Search", "https://search.brave.com/search?q=%s"),
    ECOSIA("Ecosia", "https://www.ecosia.org/search?q=%s");

    fun urlFor(query: String): String? = template?.replace("%s", java.net.URLEncoder.encode(query.trim(), "UTF-8"))
}

/** Aksi gestur. OPEN_APP membawa argumen kunci komponen, disimpan sebagai "OPEN_APP:pkg/cls". */
enum class GestureKind { NONE, OPEN_SEARCH, OPEN_DRAWER, OPEN_SETTINGS, OPEN_PANEL, LOCK_SCREEN, OPEN_APP, OPEN_NOTIFICATIONS, OPEN_QUICK_SETTINGS, TOGGLE_FLASHLIGHT, OPEN_RECENTS, TAKE_SCREENSHOT }

data class GestureAction(val kind: GestureKind, val arg: String? = null) {
    fun encode(): String = if (kind == GestureKind.OPEN_APP && arg != null) "OPEN_APP:$arg" else kind.name

    companion object {
        fun decode(raw: String?): GestureAction {
            if (raw == null) return GestureAction(GestureKind.NONE)
            val kindName = raw.substringBefore(':')
            val kind = GestureKind.values().firstOrNull { it.name == kindName } ?: return GestureAction(GestureKind.NONE)
            val arg = if (raw.contains(':')) raw.substringAfter(':').ifEmpty { null } else null
            return if (kind == GestureKind.OPEN_APP && arg == null) GestureAction(GestureKind.NONE) else GestureAction(kind, arg)
        }
    }
}

data class LauncherSettings(
    // Tema
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val accentColor: Long = 0xFF0F6CBD,
    val cardOpacity: Float = 0.94f,
    val cornerRadiusDp: Int = 16,
    val customTextColor: Long = 0L,      // 0 = ikuti tema
    // Grid Home
    val rows: Int = 5,
    val cols: Int = 4,
    val dockSlots: Int = 4,
    val iconSizeDp: Int = 54,
    val labelSizeSp: Int = 11,
    val showLabels: Boolean = true,
    val showSearchBar: Boolean = true,
    val showHomeClock: Boolean = true,
    val lockLayout: Boolean = false,     // kunci tata letak Home (cegah seret/hapus tak sengaja)
    val iconSpacingDp: Int = 4,
    val marginStartDp: Int = 8,
    val marginEndDp: Int = 8,
    val marginTopDp: Int = 8,
    val marginBottomDp: Int = 8,
    val iconShape: IconShape = IconShape.SQUIRCLE,
    val badgeMode: BadgeMode = BadgeMode.DOT,
    // Folder
    val folderCols: Int = 3,
    val folderPreviewCount: Int = 4,     // 4 atau 9
    // Drawer
    val drawerSort: DrawerSort = DrawerSort.NAME,
    val drawerCols: Int = 4,
    val hiddenApps: Set<String> = emptySet(),
    val appLabels: Map<String, String> = emptyMap(),   // nama aplikasi buatan pengguna: kunci komponen -> nama
    val panelApps: List<String> = emptyList(),   // aplikasi pilihan untuk kartu Aplikasi Terpasang
    // Gestur & animasi
    val gestures: Map<GestureSlot, GestureAction> = mapOf(
        GestureSlot.SWIPE_UP to GestureAction(GestureKind.OPEN_DRAWER),
        GestureSlot.SWIPE_DOWN to GestureAction(GestureKind.OPEN_SEARCH),
        GestureSlot.SWIPE_LEFT to GestureAction(GestureKind.NONE),
        GestureSlot.DOUBLE_TAP to GestureAction(GestureKind.NONE),
    ),
    val animationSpeed: Float = 1.25f,      // 0.5 (lambat) .. 2 (cepat)
    val reduceMotion: Boolean = false,
    // Panel
    val displayName: String = "",
    val profileStatus: String = "",
    val avatarColor: Long = 0L,          // 0 = ikuti warna aksen
    val autoSync: Boolean = false,       // unggah perubahan otomatis saat aplikasi dibuka (setelah login)
    val agendaRangeWeek: Boolean = false,
    val agendaCount: Int = 5,
    // Pencarian
    val smartSearch: Boolean = true,     // jawaban cepat: kalkulator dan konversi satuan
    val searchEngine: SearchEngine = SearchEngine.SYSTEM,
)

private inline fun <reified E : Enum<E>> enumOf(m: Map<String, String>, k: String, def: E): E =
    enumValues<E>().firstOrNull { it.name == m[k] } ?: def

/** Konversi pengaturan <-> Map<String,String> (dipakai DataStore dan backup). Toleran terhadap data rusak. */
object SettingsCodec {
    fun toMap(s: LauncherSettings): Map<String, String> = buildMap {
        put("themeMode", s.themeMode.name)
        put("dynamicColor", s.dynamicColor.toString())
        put("accentColor", s.accentColor.toString())
        put("cardOpacity", s.cardOpacity.toString())
        put("cornerRadiusDp", s.cornerRadiusDp.toString())
        put("customTextColor", s.customTextColor.toString())
        put("rows", s.rows.toString())
        put("cols", s.cols.toString())
        put("dockSlots", s.dockSlots.toString())
        put("iconSizeDp", s.iconSizeDp.toString())
        put("labelSizeSp", s.labelSizeSp.toString())
        put("showLabels", s.showLabels.toString())
        put("showSearchBar", s.showSearchBar.toString())
        put("showHomeClock", s.showHomeClock.toString())
        put("iconSpacingDp", s.iconSpacingDp.toString())
        put("marginStartDp", s.marginStartDp.toString())
        put("marginEndDp", s.marginEndDp.toString())
        put("marginTopDp", s.marginTopDp.toString())
        put("marginBottomDp", s.marginBottomDp.toString())
        put("iconShape", s.iconShape.name)
        put("badgeMode", s.badgeMode.name)
        put("folderCols", s.folderCols.toString())
        put("folderPreviewCount", s.folderPreviewCount.toString())
        put("drawerSort", s.drawerSort.name)
        put("drawerCols", s.drawerCols.toString())
        put("hiddenApps", s.hiddenApps.joinToString(","))
        put("appLabels", AppLabels.encode(s.appLabels))
        put("panelApps", s.panelApps.joinToString(","))
        for (slot in GestureSlot.values()) put("gesture_${slot.name}", (s.gestures[slot] ?: GestureAction(GestureKind.NONE)).encode())
        put("animationSpeed", s.animationSpeed.toString())
        put("reduceMotion", s.reduceMotion.toString())
        put("displayName", s.displayName)
        put("profileStatus", s.profileStatus)
        put("avatarColor", s.avatarColor.toString())
        put("autoSync", s.autoSync.toString())
        put("agendaRangeWeek", s.agendaRangeWeek.toString())
        put("agendaCount", s.agendaCount.toString())
        put("lockLayout", s.lockLayout.toString())
        put("smartSearch", s.smartSearch.toString())
        put("searchEngine", s.searchEngine.name)
    }

    fun fromMap(m: Map<String, String>): LauncherSettings {
        val d = LauncherSettings()
        fun int(k: String, def: Int, lo: Int, hi: Int) = (m[k]?.toIntOrNull() ?: def).coerceIn(lo, hi)
        fun flt(k: String, def: Float, lo: Float, hi: Float) = (m[k]?.toFloatOrNull() ?: def).coerceIn(lo, hi)
        fun bool(k: String, def: Boolean) = m[k]?.toBooleanStrictOrNull() ?: def
        val gestures = GestureSlot.values().associateWith { slot ->
            m["gesture_${slot.name}"]?.let { GestureAction.decode(it) } ?: d.gestures[slot] ?: GestureAction(GestureKind.NONE)
        }
        return LauncherSettings(
            themeMode = enumOf(m, "themeMode", d.themeMode),
            dynamicColor = bool("dynamicColor", d.dynamicColor),
            accentColor = m["accentColor"]?.toLongOrNull() ?: d.accentColor,
            cardOpacity = flt("cardOpacity", d.cardOpacity, 0.3f, 1f),
            cornerRadiusDp = int("cornerRadiusDp", d.cornerRadiusDp, 0, 36),
            customTextColor = m["customTextColor"]?.toLongOrNull() ?: d.customTextColor,
            rows = int("rows", d.rows, 3, 8),
            cols = int("cols", d.cols, 3, 7),
            dockSlots = int("dockSlots", d.dockSlots, 3, 6),
            iconSizeDp = int("iconSizeDp", d.iconSizeDp, 32, 80),
            labelSizeSp = int("labelSizeSp", d.labelSizeSp, 8, 16),
            showLabels = bool("showLabels", d.showLabels),
            showSearchBar = bool("showSearchBar", d.showSearchBar),
            showHomeClock = bool("showHomeClock", d.showHomeClock),
            iconSpacingDp = int("iconSpacingDp", d.iconSpacingDp, 0, 24),
            marginStartDp = int("marginStartDp", d.marginStartDp, 0, 48),
            marginEndDp = int("marginEndDp", d.marginEndDp, 0, 48),
            marginTopDp = int("marginTopDp", d.marginTopDp, 0, 96),
            marginBottomDp = int("marginBottomDp", d.marginBottomDp, 0, 96),
            iconShape = enumOf(m, "iconShape", d.iconShape),
            badgeMode = enumOf(m, "badgeMode", d.badgeMode),
            folderCols = int("folderCols", d.folderCols, 2, 5),
            folderPreviewCount = if (m["folderPreviewCount"] == "9") 9 else 4,
            drawerSort = enumOf(m, "drawerSort", d.drawerSort),
            drawerCols = int("drawerCols", d.drawerCols, 3, 6),
            hiddenApps = m["hiddenApps"].orEmpty().split(",").filter { it.isNotBlank() }.toSet(),
            appLabels = AppLabels.decode(m["appLabels"]),
            panelApps = m["panelApps"].orEmpty().split(",").filter { it.isNotBlank() }.distinct(),
            gestures = gestures,
            animationSpeed = flt("animationSpeed", d.animationSpeed, 0.5f, 2f),
            reduceMotion = bool("reduceMotion", d.reduceMotion),
            displayName = m["displayName"].orEmpty().take(ProfileLogic.MAX_NAME),
            profileStatus = m["profileStatus"].orEmpty().take(ProfileLogic.MAX_STATUS),
            avatarColor = m["avatarColor"]?.toLongOrNull() ?: d.avatarColor,
            autoSync = bool("autoSync", d.autoSync),
            agendaRangeWeek = bool("agendaRangeWeek", d.agendaRangeWeek),
            agendaCount = int("agendaCount", d.agendaCount, 1, 10),
            lockLayout = bool("lockLayout", d.lockLayout),
            smartSearch = bool("smartSearch", d.smartSearch),
            searchEngine = enumOf(m, "searchEngine", d.searchEngine),
        )
    }
}

data class ThemePreset(val name: String, val mode: ThemeMode, val accent: Long, val cardOpacity: Float, val cornerRadiusDp: Int)

object ThemePresets {
    val all = listOf(
        ThemePreset("Biru Fluent", ThemeMode.DARK, 0xFF0F6CBD, 0.94f, 16),
        ThemePreset("Terang Bersih", ThemeMode.LIGHT, 0xFF0F6CBD, 0.96f, 16),
        ThemePreset("Hutan Malam", ThemeMode.DARK, 0xFF2E7D32, 0.85f, 16),
        ThemePreset("Senja", ThemeMode.LIGHT, 0xFFEF6C00, 0.95f, 28),
        ThemePreset("Ungu Kaca", ThemeMode.DARK, 0xFF7C4DFF, 0.60f, 24),
        ThemePreset("Tegas", ThemeMode.LIGHT, 0xFF212121, 1.0f, 4),
        ThemePreset("Nord", ThemeMode.DARK, 0xFF88C0D0, 0.92f, 16),
        ThemePreset("Dracula", ThemeMode.DARK, 0xFFBD93F9, 0.94f, 18),
        ThemePreset("AMOLED Hitam", ThemeMode.DARK, 0xFF8AB4F8, 1.0f, 20),
        ThemePreset("Samudra", ThemeMode.DARK, 0xFF26C6DA, 0.90f, 16),
        ThemePreset("Sakura", ThemeMode.LIGHT, 0xFFD81B60, 0.95f, 28),
        ThemePreset("Matcha", ThemeMode.LIGHT, 0xFF558B2F, 0.95f, 20),
        ThemePreset("Lavender", ThemeMode.LIGHT, 0xFF6A48C9, 0.95f, 24),
    )

    fun apply(s: LauncherSettings, p: ThemePreset) = s.copy(
        themeMode = p.mode, accentColor = p.accent, cardOpacity = p.cardOpacity,
        cornerRadiusDp = p.cornerRadiusDp, dynamicColor = false,
    )

    /** Reset hanya bagian tema; grid, gestur, dan lainnya dipertahankan. */
    fun resetTheme(s: LauncherSettings): LauncherSettings {
        val d = LauncherSettings()
        return s.copy(
            themeMode = d.themeMode, dynamicColor = d.dynamicColor, accentColor = d.accentColor,
            cardOpacity = d.cardOpacity, cornerRadiusDp = d.cornerRadiusDp, customTextColor = d.customTextColor,
        )
    }
}

/**
 * Nama aplikasi buatan pengguna ("Ubah nama"). Hanya mengubah tampilan di ShinLaunch; nama asli di sistem tidak berubah.
 * Disimpan sebagai pasangan komponen=nama yang di-URL-encode agar aman untuk karakter apa pun, dan toleran terhadap data rusak.
 */
object AppLabels {
    const val MAX_LENGTH = 40

    /** Bersihkan masukan pengguna: buang karakter kontrol, rapikan spasi, batasi panjang. Kosong berarti "pakai nama asli". */
    fun sanitize(raw: String): String? {
        val cleaned = raw.filter { !it.isISOControl() }.trim().replace(Regex("\\s+"), " ").take(MAX_LENGTH).trim()
        return cleaned.ifEmpty { null }
    }

    /** Pasang atau hapus nama kustom. Nama yang sama dengan nama asli atau kosong menghapus entri. */
    fun with(labels: Map<String, String>, component: String, raw: String, original: String): Map<String, String> {
        val clean = sanitize(raw)
        return if (clean == null || clean == original) labels - component else labels + (component to clean)
    }

    fun labelFor(labels: Map<String, String>, component: String, original: String): String = labels[component] ?: original

    fun encode(labels: Map<String, String>): String = labels.entries.joinToString(",") { (k, v) ->
        java.net.URLEncoder.encode(k, "UTF-8") + "=" + java.net.URLEncoder.encode(v, "UTF-8")
    }

    fun decode(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (part in raw.split(",")) {
            val i = part.indexOf('=')
            if (i <= 0) continue
            val key = runCatching { java.net.URLDecoder.decode(part.substring(0, i), "UTF-8") }.getOrNull() ?: continue
            val value = runCatching { java.net.URLDecoder.decode(part.substring(i + 1), "UTF-8") }.getOrNull() ?: continue
            val clean = sanitize(value) ?: continue
            if (key.isNotBlank()) out[key] = clean
        }
        return out
    }
}
