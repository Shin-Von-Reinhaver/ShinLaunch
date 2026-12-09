package id.shinlaunch.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {
    private fun sample() = BackupFile(
        createdAt = 123L,
        settings = SettingsCodec.toMap(LauncherSettings(rows = 6)),
        cards = PanelCards.encode(PanelCards.defaults()),
        layout = HomeLayout(1, listOf(HomeItem("1", ItemType.APP, 0, 0, 0, component = "a/b"))),
        tasks = listOf(TaskItem("t", "Tes", false, 1L)),
    )

    @Test fun roundTrip() {
        val r = BackupCodec.decode(BackupCodec.encode(sample()))
        assertTrue(r is BackupResult.Ok)
        assertEquals(sample(), (r as BackupResult.Ok).backup)
    }

    @Test fun rejectsGarbageAndEmpty() {
        assertTrue(BackupCodec.decode("") is BackupResult.Invalid)
        assertTrue(BackupCodec.decode("bukan json") is BackupResult.Invalid)
        assertTrue(BackupCodec.decode("{\"a\":1}") is BackupResult.Invalid)
    }

    @Test fun rejectsNewerVersionAndWrongFormat() {
        val text = BackupCodec.encode(sample())
        assertTrue(BackupCodec.decode(text.replace("\"version\": 1", "\"version\": 99")) is BackupResult.Invalid)
        assertTrue(BackupCodec.decode(text.replace("shinlaunch-backup", "lain")) is BackupResult.Invalid)
    }

    @Test fun backupContainsNoCredentialFields() {
        val text = BackupCodec.encode(sample()).lowercase()
        assertTrue(!text.contains("token") && !text.contains("password") && !text.contains("secret"))
    }
}
