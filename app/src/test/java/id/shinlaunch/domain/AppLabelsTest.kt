package id.shinlaunch.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLabelsTest {
    @Test fun sanitizeTrimsCollapsesAndLimits() {
        assertEquals("Peta Saya", AppLabels.sanitize("  Peta \n  Saya  "))
        assertEquals(AppLabels.MAX_LENGTH, AppLabels.sanitize("x".repeat(200))!!.length)
        assertNull(AppLabels.sanitize("   "))
        assertNull(AppLabels.sanitize("\u0000\u0007"))
    }

    @Test fun blankOrOriginalRemovesTheCustomLabel() {
        val m = mapOf("a/b" to "Kustom")
        assertEquals(emptyMap<String, String>(), AppLabels.with(m, "a/b", "  ", "Asli"))
        assertEquals(emptyMap<String, String>(), AppLabels.with(m, "a/b", "Asli", "Asli"))
        assertEquals(mapOf("a/b" to "Baru"), AppLabels.with(m, "a/b", "Baru", "Asli"))
    }

    @Test fun labelForFallsBackToOriginal() {
        assertEquals("Asli", AppLabels.labelFor(emptyMap(), "a/b", "Asli"))
        assertEquals("Kustom", AppLabels.labelFor(mapOf("a/b" to "Kustom"), "a/b", "Asli"))
    }

    @Test fun roundTripKeepsSpecialCharacters() {
        val m = mapOf("com.x/com.x.Main" to "Toko, \"Sehat\" = 100% & ya", "id.y/.A" to "日本語 ñ")
        assertEquals(m, AppLabels.decode(AppLabels.encode(m)))
    }

    @Test fun corruptedDataIsSkippedNotCrashing() {
        val d = AppLabels.decode("bukan-pasangan,%ZZ=abc,=kosong,a%2Fb=Ok,c%2Fd=")
        assertEquals(mapOf("a/b" to "Ok"), d)
        assertTrue(AppLabels.decode(null).isEmpty())
        assertTrue(AppLabels.decode("").isEmpty())
    }

    @Test fun settingsCodecRoundTripsLabels() {
        val s = LauncherSettings(appLabels = mapOf("a/b" to "Nama Baru"))
        assertEquals(s, SettingsCodec.fromMap(SettingsCodec.toMap(s)))
        assertEquals(emptyMap<String, String>(), SettingsCodec.fromMap(mapOf("appLabels" to "###")).appLabels)
    }
}
