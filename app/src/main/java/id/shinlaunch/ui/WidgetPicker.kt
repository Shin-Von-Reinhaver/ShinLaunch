package id.shinlaunch.ui

import android.appwidget.AppWidgetProviderInfo
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.shinlaunch.LauncherViewModel
import id.shinlaunch.domain.WidgetSuggest

private class PickEntry(val info: AppWidgetProviderInfo, val label: String, val pkg: String, val weather: Boolean)

/**
 * Daftar widget yang dipasang di perangkat (semua aplikasi, termasuk aplikasi cuaca).
 * Untuk kartu Cuaca, widget bernuansa cuaca ditampilkan lebih dulu.
 */
@Composable
fun WidgetPickerDialog(vm: LauncherViewModel, weatherFirst: Boolean, onPick: (AppWidgetProviderInfo) -> Unit, onDismiss: () -> Unit) {
    val entries = remember {
        vm.widgetController.providers().map {
            val label = vm.widgetController.label(it)
            PickEntry(it, label, it.provider.packageName, WidgetSuggest.isWeather(label, it.provider.packageName))
        }.let { list -> if (weatherFirst) list.sortedByDescending { it.weather } else list }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (weatherFirst) "Pilih widget cuaca" else "Pilih widget") },
        text = {
            if (entries.isEmpty()) Text("Tidak ada widget yang tersedia di perangkat ini.")
            else LazyColumn(Modifier.heightIn(max = 400.dp)) {
                items(entries.size) { i ->
                    val e = entries[i]
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onPick(e.info) }.padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(e.label, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (weatherFirst && e.weather) "${e.pkg} • disarankan" else e.pkg,
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Batal") } },
    )
}
