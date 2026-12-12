package id.shinlaunch.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GridMathTest {
    @Test fun cellAtMapsCoordinates() {
        assertEquals(0 to 0, GridMath.cellAt(1f, 1f, 400f, 800f, rows = 4, cols = 4))
        assertEquals(3 to 3, GridMath.cellAt(399f, 799f, 400f, 800f, rows = 4, cols = 4))
        assertEquals(1 to 2, GridMath.cellAt(250f, 250f, 400f, 800f, rows = 4, cols = 4))
    }

    @Test fun cellAtOutsideIsNull() {
        assertNull(GridMath.cellAt(-1f, 10f, 400f, 800f, 4, 4))
        assertNull(GridMath.cellAt(400f, 10f, 400f, 800f, 4, 4))
        assertNull(GridMath.cellAt(10f, 10f, 0f, 800f, 4, 4))
    }
}

class GreetingTest {
    @Test fun dayParts() {
        assertEquals(DayPart.PAGI, Greeting.dayPart(4))
        assertEquals(DayPart.PAGI, Greeting.dayPart(10))
        assertEquals(DayPart.SIANG, Greeting.dayPart(11))
        assertEquals(DayPart.SORE, Greeting.dayPart(17))
        assertEquals(DayPart.MALAM, Greeting.dayPart(18))
        assertEquals(DayPart.MALAM, Greeting.dayPart(3))
        assertEquals(DayPart.MALAM, Greeting.dayPart(0))
    }

    @Test fun textUsesNameOrDefault() {
        assertEquals("Selamat pagi, Shin", Greeting.text(8, " Shin "))
        assertEquals("Selamat malam, Pengguna", Greeting.text(22, null))
        assertEquals("Selamat sore, Pengguna", Greeting.text(16, "  "))
    }
}

class PanelCardsTest {
    @Test fun roundTrip() {
        val cards = PanelCards.setVisible(PanelCards.defaults(), CardId.TASKS, false)
        assertEquals(cards, PanelCards.decode(PanelCards.encode(cards)))
    }

    @Test fun decodeIsTolerant() {
        val d = PanelCards.decode("TASKS:1,BOGUS:1,TASKS:0,GREETING:0")
        assertEquals(CardId.values().size, d.size)
        assertEquals(CardId.TASKS, d[0].id)
        assertTrue(d[0].visible)
        assertEquals(CardId.GREETING, d[1].id)
        assertTrue(!d[1].visible)
        assertEquals(CardId.values().size, PanelCards.decode(null).size)
    }

    @Test fun moveAndHide() {
        val d = PanelCards.defaults()
        val moved = PanelCards.move(d, CardId.GREETING, 2)
        assertEquals(CardId.GREETING, moved[2].id)
        assertEquals(d, PanelCards.move(d, CardId.GREETING, -5)) // sudah di paling atas
        val hidden = PanelCards.setVisible(d, CardId.CALENDAR, false)
        assertTrue(CardId.CALENDAR !in PanelCards.visibleOrdered(hidden))
    }
}

class TaskOpsTest {
    private var n = 0
    private fun id() = "t${n++}"

    @Test fun addEditToggleDelete() {
        var l = TaskOps.add(emptyList(), "  Beli susu ", 1L, ::id)
        assertEquals("Beli susu", l.single().title)
        assertEquals(l, TaskOps.add(l, "   ", 2L, ::id)) // judul kosong ditolak
        val tid = l.single().id
        l = TaskOps.edit(l, tid, "Beli kopi")
        assertEquals("Beli kopi", l.single().title)
        l = TaskOps.toggle(l, tid)
        assertTrue(l.single().done)
        l = TaskOps.delete(l, tid)
        assertTrue(l.isEmpty())
    }

    @Test fun sortedPutsDoneLast() {
        var l = TaskOps.add(emptyList(), "a", 1L, ::id)
        l = TaskOps.add(l, "b", 2L, ::id)
        l = TaskOps.toggle(l, l[0].id)
        assertEquals(listOf("b", "a"), TaskOps.sorted(l).map { it.title })
    }
}

class LayoutOpsTest {
    private val grid = GridSpec(rows = 2, cols = 2, dockSlots = 3)
    private var n = 0
    private fun id() = "id${n++}"

    private fun layoutOf(vararg comps: String): HomeLayout {
        var l = HomeLayout()
        for (c in comps) l = LayoutOps.addApp(l, c, grid, newId = ::id)
        return l
    }

    @Test fun addFillsFirstFreeCellThenNewPage() {
        val l = layoutOf("a", "b", "c", "d", "e")
        assertEquals(2, l.pageCount)
        val e = l.items.first { it.component == "e" }
        assertEquals(Triple(1, 0, 0), Triple(e.page, e.row, e.col))
    }

    @Test fun addIgnoresDuplicates() {
        val l = layoutOf("a")
        assertEquals(l, LayoutOps.addApp(l, "a", grid, newId = ::id))
    }

    @Test fun moveToEmptyCell() {
        val l = layoutOf("a")
        val a = l.items.single()
        val m = LayoutOps.move(l, a.id, 0, 1, 1, grid, ::id)
        assertEquals(1 to 1, m.items.single().row to m.items.single().col)
    }

    @Test fun moveOutOfBoundsIsRejected() {
        val l = layoutOf("a")
        assertEquals(l, LayoutOps.move(l, l.items.single().id, 0, 5, 5, grid, ::id))
        assertEquals(l, LayoutOps.move(l, l.items.single().id, 7, 0, 0, grid, ::id))
    }

    @Test fun dropAppOnAppCreatesFolder() {
        val l = layoutOf("a", "b")
        val a = l.items[0]; val b = l.items[1]
        val m = LayoutOps.move(l, a.id, b.page, b.row, b.col, grid, ::id)
        val folder = m.items.single()
        assertEquals(ItemType.FOLDER, folder.type)
        assertEquals(listOf("b", "a"), folder.children)
        assertEquals(LayoutOps.DEFAULT_FOLDER_NAME, folder.label)
    }

    @Test fun dropAppOnFolderAddsToIt() {
        var l = layoutOf("a", "b", "c")
        l = LayoutOps.move(l, l.items[0].id, l.items[1].page, l.items[1].row, l.items[1].col, grid, ::id)
        val folder = l.items.first { it.type == ItemType.FOLDER }
        val c = l.items.first { it.component == "c" }
        l = LayoutOps.move(l, c.id, folder.page, folder.row, folder.col, grid, ::id)
        assertEquals(3, l.items.single().children.size)
    }

    @Test fun removeFromFolderCollapsesSingleChild() {
        var l = layoutOf("a", "b")
        l = LayoutOps.move(l, l.items[0].id, l.items[1].page, l.items[1].row, l.items[1].col, grid, ::id)
        val folder = l.items.single()
        l = LayoutOps.removeFromFolder(l, folder.id, "a", grid, ::id)
        assertEquals(2, l.items.size)
        assertTrue(l.items.all { it.type == ItemType.APP })
        assertNotNull(l.items.firstOrNull { it.component == "a" })
        assertNotNull(l.items.firstOrNull { it.component == "b" })
    }

    @Test fun uninstallRemovesEverywhere() {
        var l = layoutOf("a", "b", "c")
        l = LayoutOps.move(l, l.items[0].id, l.items[1].page, l.items[1].row, l.items[1].col, grid, ::id)
        l = LayoutOps.removeComponent(l, "a")
        assertTrue(l.items.none { it.component == "a" || "a" in it.children })
        assertTrue(l.items.none { it.type == ItemType.FOLDER }) // folder tinggal 1 -> jadi app
    }

    @Test fun renameFolderFallsBackToDefault() {
        var l = layoutOf("a", "b")
        l = LayoutOps.move(l, l.items[0].id, l.items[1].page, l.items[1].row, l.items[1].col, grid, ::id)
        val f = l.items.single()
        assertEquals("Kerja", LayoutOps.renameFolder(l, f.id, " Kerja ").items.single().label)
        assertEquals(LayoutOps.DEFAULT_FOLDER_NAME, LayoutOps.renameFolder(l, f.id, "  ").items.single().label)
    }

    @Test fun dockSlotsAreSeparate() {
        val l = layoutOf("a")
        val m = LayoutOps.move(l, l.items.single().id, DOCK_PAGE, 0, 2, grid, ::id)
        assertEquals(DOCK_PAGE, m.items.single().page)
        assertEquals(l, LayoutOps.move(l, l.items.single().id, DOCK_PAGE, 0, 3, grid, ::id)) // slot 3 tidak ada
    }

    @Test fun fitRelocatesItemsWhenGridShrinks() {
        val big = GridSpec(4, 4, 4)
        var l = HomeLayout()
        for (c in listOf("a", "b", "c", "d", "e", "f", "g", "h", "i")) l = LayoutOps.addApp(l, c, big, newId = ::id)
        val fitted = LayoutOps.fit(l, GridSpec(2, 2, 4), ::id)
        assertEquals(9, fitted.items.size)
        assertTrue(fitted.items.all { it.row < 2 && it.col < 2 })
        assertEquals(fitted.items.size, fitted.items.map { Triple(it.page, it.row, it.col) }.toSet().size)
    }

    @Test fun trimPagesKeepsAtLeastOne() {
        assertEquals(1, LayoutOps.trimPages(HomeLayout(pageCount = 5)).pageCount)
        val l = layoutOf("a", "b", "c", "d", "e")
        assertEquals(2, LayoutOps.trimPages(l.copy(pageCount = 6)).pageCount)
    }
}

class AgendaMathTest {
    private val jakarta = java.time.ZoneId.of("Asia/Jakarta")
    private val ny = java.time.ZoneId.of("America/New_York")
    private fun ms(z: java.time.ZoneId, y: Int, mo: Int, d: Int, h: Int = 0, mi: Int = 0) =
        java.time.ZonedDateTime.of(y, mo, d, h, mi, 0, 0, z).toInstant().toEpochMilli()

    @Test fun rangeHandlesDstShortDay() {
        // 8 Maret 2026: New York maju satu jam -> hari itu hanya 23 jam.
        val (s, e) = AgendaMath.range(ms(ny, 2026, 3, 8, 12), ny, week = false)
        assertEquals(23L * 3600_000L, e - s)
        val (ws, we) = AgendaMath.range(ms(ny, 2026, 3, 8, 12), ny, week = true)
        assertEquals(s, ws)
        assertEquals(ms(ny, 2026, 3, 15), we)
    }

    @Test fun allDayEventStaysOnItsOwnDate() {
        // All-day 10 Des disimpan UTC 10 Des 00:00 .. 11 Des 00:00; di Jakarta harus tetap 10 Des lokal.
        val utc = java.time.ZoneOffset.UTC
        val begin = java.time.ZonedDateTime.of(2026, 12, 10, 0, 0, 0, 0, utc).toInstant().toEpochMilli()
        val end = java.time.ZonedDateTime.of(2026, 12, 11, 0, 0, 0, 0, utc).toInstant().toEpochMilli()
        val ev = AgendaMath.normalize(RawEvent(1, "Libur", begin, end, true), jakarta)
        assertEquals(ms(jakarta, 2026, 12, 10), ev.startMillis)
        assertEquals(ms(jakarta, 2026, 12, 11), ev.endMillis)
    }

    @Test fun selectFiltersSortsAndLimits() {
        val now = ms(jakarta, 2026, 12, 9, 10)
        val (from, to) = AgendaMath.range(now, jakarta, week = false)
        val raws = listOf(
            RawEvent(1, "Selesai", ms(jakarta, 2026, 12, 9, 8), ms(jakarta, 2026, 12, 9, 9), false),
            RawEvent(2, "Nanti", ms(jakarta, 2026, 12, 9, 15), ms(jakarta, 2026, 12, 9, 16), false),
            RawEvent(3, "Sekarang", ms(jakarta, 2026, 12, 9, 9, 30), ms(jakarta, 2026, 12, 9, 11), false),
            RawEvent(4, "Besok", ms(jakarta, 2026, 12, 10, 9), ms(jakarta, 2026, 12, 10, 10), false),
            RawEvent(5, null, ms(jakarta, 2026, 12, 9, 20), ms(jakarta, 2026, 12, 9, 21), false),
        )
        val r = AgendaMath.select(raws, jakarta, from, to, now, limit = 3)
        assertEquals(listOf("Sekarang", "Nanti", "(Tanpa judul)"), r.map { it.title })
        assertEquals(1, AgendaMath.select(raws, jakarta, from, to, now, limit = 1).size)
    }
}

class SearchLogicTest {
    @Test fun urlDetection() {
        assertTrue(SearchLogic.looksLikeUrl("example.com"))
        assertTrue(SearchLogic.looksLikeUrl("https://a.b.co/path?q=1"))
        assertTrue(!SearchLogic.looksLikeUrl("halo dunia"))
        assertTrue(!SearchLogic.looksLikeUrl("kalkulator"))
        assertEquals("https://example.com", SearchLogic.normalizeUrl(" example.com "))
        assertEquals("http://x.id", SearchLogic.normalizeUrl("http://x.id"))
    }

    @Test fun rankPrefersPrefixThenWordStart() {
        val apps = listOf("Peta Google", "Kamera", "Kalender", "Pengaturan Kamera Lama", "Galeri")
        assertEquals(listOf("Kalender", "Kamera", "Pengaturan Kamera Lama"), SearchLogic.rank(apps, "ka") { it })
        assertEquals(listOf("Kamera", "Pengaturan Kamera Lama"), SearchLogic.rank(apps, "kamera") { it })
        assertTrue(SearchLogic.rank(apps, "  ") { it }.isEmpty())
    }

    @Test fun settingsMatchByKeyword() {
        assertTrue(SearchLogic.matchSettings("wifi").any { it.title == "Wi-Fi" })
        assertTrue(SearchLogic.matchSettings("zzzz").isEmpty())
    }
}

class TimeFormatTest {
    @Test fun durations() {
        assertEquals("< 1 m", TimeFormat.duration(59_000))
        assertEquals("45 m", TimeFormat.duration(45 * 60_000L))
        assertEquals("2 j", TimeFormat.duration(120 * 60_000L))
        assertEquals("2 j 15 m", TimeFormat.duration(135 * 60_000L))
    }

    @Test fun relative() {
        val now = 10_000_000_000L
        assertEquals("baru saja", TimeFormat.relative(now, now - 30_000))
        assertEquals("5 menit lalu", TimeFormat.relative(now, now - 5 * 60_000L))
        assertEquals("3 jam lalu", TimeFormat.relative(now, now - 3 * 3600_000L))
        assertEquals("2 hari lalu", TimeFormat.relative(now, now - 2 * 86400_000L))
        assertEquals("baru saja", TimeFormat.relative(now, now + 5000)) // jam perangkat bergeser
    }
}

class WidgetLayoutTest {
    private val grid = GridSpec(rows = 4, cols = 4, dockSlots = 4)
    private var n = 0
    private fun id() = "w${n++}"

    @Test fun widgetOccupiesItsWholeRect() {
        var l = LayoutOps.addWidget(HomeLayout(), 7, "p/Weather", spanCols = 2, spanRows = 2, grid = grid, newId = ::id)
        val w = l.items.single()
        assertEquals(Triple(0, 0, 0), Triple(w.page, w.row, w.col))
        assertEquals(w.id, LayoutOps.itemAt(l, 0, 1, 1)?.id)
        assertNull(LayoutOps.itemAt(l, 0, 2, 2))
        // app berikutnya melewati sel yang tertutup widget
        l = LayoutOps.addApp(l, "a/b", grid, newId = ::id)
        val app = l.items.first { it.type == ItemType.APP }
        assertEquals(0 to 2, app.row to app.col)
    }

    @Test fun widgetSpansAreClampedToGrid() {
        val l = LayoutOps.addWidget(HomeLayout(), 1, "p/W", spanCols = 9, spanRows = 9, grid = grid, newId = ::id)
        assertEquals(4 to 4, l.items.single().spanCols to l.items.single().spanRows)
    }

    @Test fun widgetGoesToNewPageWhenNoRoom() {
        var l = HomeLayout()
        l = LayoutOps.addWidget(l, 1, "p/A", 4, 4, grid, newId = ::id)
        l = LayoutOps.addWidget(l, 2, "p/B", 2, 2, grid, newId = ::id)
        assertEquals(2, l.pageCount)
        assertEquals(1, l.items.last().page)
    }

    @Test fun moveWidgetRejectsOverlapAndOutOfBounds() {
        var l = LayoutOps.addWidget(HomeLayout(), 1, "p/W", 2, 2, grid, newId = ::id)
        l = LayoutOps.addApp(l, "a/b", grid, newId = ::id) // di (0,2)
        val w = l.items.first { it.type == ItemType.WIDGET }
        assertEquals(l, LayoutOps.move(l, w.id, 0, 0, 1, grid, ::id)) // menimpa app di (0,2)
        assertEquals(l, LayoutOps.move(l, w.id, 0, 3, 3, grid, ::id))  // keluar batas
        assertEquals(l, LayoutOps.move(l, w.id, DOCK_PAGE, 0, 0, grid, ::id)) // tidak boleh di dock
        val ok = LayoutOps.move(l, w.id, 0, 2, 0, grid, ::id)
        val moved = ok.items.first { it.type == ItemType.WIDGET }
        assertEquals(2 to 0, moved.row to moved.col)
    }

    @Test fun appDroppedOnWidgetIsRejected() {
        var l = LayoutOps.addWidget(HomeLayout(), 1, "p/W", 2, 2, grid, newId = ::id)
        l = LayoutOps.addApp(l, "a/b", grid, newId = ::id)
        val app = l.items.first { it.type == ItemType.APP }
        assertEquals(l, LayoutOps.move(l, app.id, 0, 1, 1, grid, ::id))
    }

    @Test fun resizeInPlaceOrRelocate() {
        var l = LayoutOps.addWidget(HomeLayout(), 1, "p/W", 1, 1, grid, newId = ::id)
        val id = l.items.single().id
        l = LayoutOps.resizeWidget(l, id, 3, 2, grid)
        assertEquals(3 to 2, l.items.single().spanCols to l.items.single().spanRows)
        // app di (0,3) menghalangi pelebaran ke 4 kolom pada baris 0 -> widget pindah ke posisi bebas
        l = LayoutOps.addApp(l, "a/b", grid, newId = ::id)
        val resized = LayoutOps.resizeWidget(l, id, 4, 1, grid)
        val w = resized.items.first { it.type == ItemType.WIDGET }
        assertEquals(1, w.row)
        assertEquals(4, w.spanCols)
    }

    @Test fun fitRelocatesWidgetWhenGridShrinks() {
        var l = LayoutOps.addWidget(HomeLayout(), 1, "p/W", 3, 3, grid, newId = ::id)
        l = LayoutOps.move(l, l.items.single().id, 0, 1, 1, grid, ::id)
        val fitted = LayoutOps.fit(l, GridSpec(3, 3, 4), ::id)
        val w = fitted.items.single()
        assertEquals(0 to 0, w.row to w.col)
        assertEquals(3, w.spanCols)
    }

    @Test fun withoutWidgetsKeepsApps() {
        var l = LayoutOps.addWidget(HomeLayout(), 1, "p/W", 2, 2, grid, newId = ::id)
        l = LayoutOps.addApp(l, "a/b", grid, newId = ::id)
        assertEquals(listOf("a/b"), LayoutOps.withoutWidgets(l).items.map { it.component })
    }

    @Test fun widgetComponentDoesNotCountAsInstalledApp() {
        val l = LayoutOps.addWidget(HomeLayout(), 1, "p/Same", 1, 1, grid, newId = ::id)
        assertTrue(!LayoutOps.containsComponent(l, "p/Same"))
    }

    @Test fun spanForRoundsUp() {
        assertEquals(1, GridMath.spanFor(40f, 80f))
        assertEquals(2, GridMath.spanFor(110f, 80f))
        assertEquals(3, GridMath.spanFor(160.5f, 80f))
        assertEquals(1, GridMath.spanFor(0f, 80f))
    }
}

class BadgeMathTest {
    @Test fun countsPerPackageIgnoringOngoingAndOwn() {
        val list = listOf(
            NotifInfo("chat", false, false), NotifInfo("chat", false, false), NotifInfo("chat", false, true),
            NotifInfo("music", true, false),
            NotifInfo("mail", false, true),               // hanya ringkasan -> 1
            NotifInfo("id.shinlaunch", false, false),
        )
        val r = BadgeMath.compute(list, ownPackage = "id.shinlaunch")
        assertEquals(mapOf("chat" to 2, "mail" to 1), r)
    }

    @Test fun helpers() {
        assertEquals("com.x", BadgeMath.packageOf("com.x/.Main"))
        assertEquals("99+", BadgeMath.label(150))
        assertEquals("7", BadgeMath.label(7))
    }
}

class WidgetSuggestTest {
    @Test fun detectsWeatherWidgets() {
        assertTrue(WidgetSuggest.isWeather("Cuaca", "com.x"))
        assertTrue(WidgetSuggest.isWeather("Clock", "com.google.android.apps.weather"))
        assertTrue(WidgetSuggest.isWeather("Forecast 4x2", "a.b"))
        assertTrue(!WidgetSuggest.isWeather("Kalender", "com.cal"))
    }
}

class SyncMathTest {
    @Test fun decisions() {
        assertEquals(SyncDecision.UPLOAD, SyncMath.decide(null, 0, 5, 0))           // belum ada di cloud
        assertEquals(SyncDecision.CONFLICT, SyncMath.decide(100, 0, 5, 0))          // perangkat baru, cloud sudah ada
        assertEquals(SyncDecision.NOTHING, SyncMath.decide(100, 100, 50, 60))       // tidak ada yang berubah
        assertEquals(SyncDecision.UPLOAD, SyncMath.decide(100, 100, 70, 60))        // hanya lokal berubah
        assertEquals(SyncDecision.DOWNLOAD, SyncMath.decide(200, 100, 50, 60))      // hanya cloud berubah
        assertEquals(SyncDecision.CONFLICT, SyncMath.decide(200, 100, 70, 60))      // keduanya berubah
    }

    @Test fun rfc3339() {
        assertEquals(1_000L, SyncMath.parseRfc3339("1970-01-01T00:00:01.000Z"))
        assertEquals(0L, SyncMath.parseRfc3339("bukan waktu"))
        assertEquals(0L, SyncMath.parseRfc3339(null))
    }
}

class ProfileLogicTest {
    @Test fun displayNamePriority() {
        val g = AccountState.SignedIn("Budi G", "b@x.id", null)
        assertEquals("Shin", ProfileLogic.displayName(" Shin ", g))
        assertEquals("Budi G", ProfileLogic.displayName("", g))
        assertEquals(Greeting.DEFAULT_NAME, ProfileLogic.displayName("  ", AccountState.LocalOnly))
    }

    @Test fun initialsAndClamp() {
        assertEquals("S", ProfileLogic.initial("shin"))
        assertEquals("1", ProfileLogic.initial("  1abc"))
        assertEquals("?", ProfileLogic.initial("  "))
        assertEquals(ProfileLogic.MAX_NAME, ProfileLogic.clampName("x".repeat(100)).length)
    }

    @Test fun profileSettingsRoundTrip() {
        val s = LauncherSettings(displayName = "Shin", profileStatus = "Sedang fokus", avatarColor = 0xFF00897B, autoSync = true)
        assertEquals(s, SettingsCodec.fromMap(SettingsCodec.toMap(s)))
    }
}

class WidgetRestoreTest {
    private val grid = GridSpec(4, 4, 4)
    private var n = 0
    private fun id() = "r${n++}"

    @Test fun restoredWidgetKeepsPositionWhenFree() {
        val l = LayoutOps.addWidgetAt(HomeLayout(), 9, "p/W", 0, 2, 1, 2, 2, grid, ::id)
        val w = l.items.single()
        assertEquals(Triple(0, 2, 1), Triple(w.page, w.row, w.col))
    }

    @Test fun restoredWidgetFallsBackWhenOccupied() {
        var l = LayoutOps.addApp(HomeLayout(), "a/b", grid, newId = ::id) // (0,0)
        l = LayoutOps.addWidgetAt(l, 9, "p/W", 0, 0, 0, 2, 2, grid, ::id)
        val w = l.items.first { it.type == ItemType.WIDGET }
        assertTrue(!(w.row == 0 && w.col == 0))
        assertEquals(2, w.spanCols)
    }

    @Test fun widgetBackupsFromLayout() {
        val l = LayoutOps.addWidget(HomeLayout(), 1, "p/W", 2, 1, grid, newId = ::id)
        val b = WidgetBackups.fromLayout(l).single()
        assertEquals(WidgetBackup("p/W", "HOME", 0, 0, 0, 2, 1), b)
    }
}

class AppSectionsTest {
    @Test fun lettersAndGrouping() {
        assertEquals("C", AppSections.letterOf("  camera"))
        assertEquals("E", AppSections.letterOf("Édit"))
        assertEquals("#", AppSections.letterOf("1Password"))
        assertEquals("#", AppSections.letterOf(""))
        val g = AppSections.group(listOf("Zoom", "1Pass", "apple", "Alpha", "Beta"), { it })
        assertEquals(listOf("A", "B", "Z", "#"), g.map { it.first })
        assertEquals(listOf("Alpha", "apple"), g.first().second)
    }
}
