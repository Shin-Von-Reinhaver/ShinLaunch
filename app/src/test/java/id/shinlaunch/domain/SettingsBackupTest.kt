package id.shinlaunch.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsCodecTest {
    @Test fun roundTripDefaults() {
        val s = LauncherSettings()
        assertEquals(s, SettingsCodec.fromMap(SettingsCodec.toMap(s)))
    }

    @Test fun roundTripCustom() {
        val s = LauncherSettings(
            themeMode = ThemeMode.DARK, rows = 6, cols = 5, showLabels = false,
            hiddenApps = setOf("a/b", "c/d"),
            gestures = mapOf(
                GestureSlot.SWIPE_UP to GestureAction(GestureKind.OPEN_APP, "com.x/com.x.Main"),
                GestureSlot.DOUBLE_TAP to GestureAction(GestureKind.LOCK_SCREEN),
                GestureSlot.SWIPE_DOWN to GestureAction(GestureKind.NONE),
                GestureSlot.SWIPE_LEFT to GestureAction(GestureKind.NONE),
            ),
        )
        assertEquals(s, SettingsCodec.fromMap(SettingsCodec.toMap(s)))
    }

    @Test fun badValuesFallBackAndClamp() {
        val s = SettingsCodec.fromMap(mapOf("rows" to "999", "cols" to "abc", "themeMode" to "NEON", "cardOpacity" to "-4"))
        assertEquals(8, s.rows)
        assertEquals(LauncherSettings().cols, s.cols)
        assertEquals(LauncherSettings().themeMode, s.themeMode)
        assertEquals(0.3f, s.cardOpacity)
    }

    @Test fun gestureDecode() {
        assertEquals(GestureAction(GestureKind.NONE), GestureAction.decode("OPEN_APP")) // app tanpa argumen
        assertEquals(GestureAction(GestureKind.NONE), GestureAction.decode("HACK"))
        assertEquals(GestureAction(GestureKind.OPEN_APP, "p/c"), GestureAction.decode("OPEN_APP:p/c"))
    }

    @Test fun presetsAndReset() {
        val p = ThemePresets.all.first { it.mode == ThemeMode.DARK && it.name != "Biru Fluent" }
        val s = ThemePresets.apply(LauncherSettings(rows = 7), p)
        assertEquals(ThemeMode.DARK, s.themeMode)
        assertEquals(7, s.rows)
        val r = ThemePresets.resetTheme(s)
        assertEquals(LauncherSettings().accentColor, r.accentColor)
        assertEquals(7, r.rows)
        assertTrue(ThemePresets.all.map { it.name }.toSet().size == ThemePresets.all.size)
    }
}
