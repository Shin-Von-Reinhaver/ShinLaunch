package id.shinlaunch.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import id.shinlaunch.domain.CardConfig
import id.shinlaunch.domain.HomeLayout
import id.shinlaunch.domain.LauncherSettings
import id.shinlaunch.domain.PanelCards
import id.shinlaunch.domain.SettingsCodec
import id.shinlaunch.domain.TaskItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "shinlaunch_settings")

/** Pengaturan kecil (DataStore). Semua nilai disimpan sebagai string agar identik dengan format backup. */
class SettingsStore(private val context: Context) {
    private val cardsKey = stringPreferencesKey("cards")

    private fun Preferences.toStringMap(): Map<String, String> =
        asMap().entries.associate { it.key.name to it.value.toString() }

    val settings: Flow<LauncherSettings> =
        context.settingsDataStore.data.map { SettingsCodec.fromMap(it.toStringMap()) }

    val cards: Flow<List<CardConfig>> =
        context.settingsDataStore.data.map { PanelCards.decode(it[cardsKey]) }

    suspend fun update(transform: (LauncherSettings) -> LauncherSettings) {
        context.settingsDataStore.edit { prefs ->
            val updated = transform(SettingsCodec.fromMap(prefs.toStringMap()))
            for ((k, v) in SettingsCodec.toMap(updated)) prefs[stringPreferencesKey(k)] = v
        }
    }

    suspend fun setCards(cards: List<CardConfig>) {
        context.settingsDataStore.edit { it[cardsKey] = PanelCards.encode(cards) }
    }

    /** Mengganti seluruh pengaturan dan urutan kartu (restore / reset). */
    suspend fun replaceAll(settings: LauncherSettings, cards: List<CardConfig>) {
        context.settingsDataStore.edit { prefs ->
            prefs.clear()
            for ((k, v) in SettingsCodec.toMap(settings)) prefs[stringPreferencesKey(k)] = v
            prefs[cardsKey] = PanelCards.encode(cards)
        }
    }
}

/** Data terstruktur sebagai file JSON dengan penulisan atomik (tulis ke file sementara lalu rename). */
class JsonFileStore<T>(
    private val file: File,
    private val serializer: KSerializer<T>,
    private val default: () -> T,
) {
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** File rusak tidak membuat aplikasi crash: dipindah ke .corrupt lalu kembali ke default. */
    suspend fun read(): T = mutex.withLock {
        if (!file.exists()) return default()
        try {
            json.decodeFromString(serializer, file.readText())
        } catch (e: Exception) {
            runCatching { file.renameTo(File(file.parentFile, file.name + ".corrupt")) }
            default()
        }
    }

    suspend fun write(value: T) = mutex.withLock {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json.encodeToString(serializer, value))
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }
}

class LocalStores(context: Context) {
    val settings = SettingsStore(context)
    val layout = JsonFileStore(File(context.filesDir, "layout.json"), HomeLayout.serializer()) { HomeLayout() }
    val tasks = JsonFileStore(File(context.filesDir, "tasks.json"), ListSerializer(TaskItem.serializer())) { emptyList() }
    val widgets = JsonFileStore(File(context.filesDir, "widgets.json"), ListSerializer(WidgetEntry.serializer())) { emptyList() }
}

@kotlinx.serialization.Serializable
data class WidgetEntry(
    val appWidgetId: Int,
    val provider: String,
    val heightDp: Int = 160,
    /** "PANEL" = kartu Widget, "WEATHER" = kartu Cuaca. Widget di grid Home disimpan di layout, bukan di sini. */
    val slot: String = "PANEL",
)
