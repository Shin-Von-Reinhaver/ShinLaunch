package id.shinlaunch.ui

import android.app.SearchManager
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.shinlaunch.LauncherViewModel

@Composable
fun SearchScreen(vm: LauncherViewModel, host: HostActions) {
    val query by vm.searchQuery.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val style = LocalShin.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background.copy(alpha = style.settings.cardOpacity)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).imePadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ vm.closeOverlay() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Tutup pencarian") }
                OutlinedTextField(
                    value = query, onValueChange = { vm.onSearchQuery(it) }, singleLine = true,
                    placeholder = { Text("Cari aplikasi, kontak, pengaturan, atau alamat web") },
                    trailingIcon = { if (query.isNotEmpty()) IconButton({ vm.onSearchQuery("") }) { Icon(Icons.Default.Close, "Hapus teks") } },
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
            }
            if (query.isBlank()) {
                Text("Ketik untuk mencari. Pencarian aplikasi, kontak, dan pengaturan berjalan di perangkat ini.", Modifier.padding(24.dp), style = MaterialTheme.typography.bodyMedium)
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (results.apps.isNotEmpty()) {
                        item { SectionTitle("Aplikasi") }
                        items(results.apps.size) { i ->
                            val a = results.apps[i]
                            ResultRow(a.label, null, leading = { AppIcon(a.component, 36.dp) }) { vm.launch(a.component); vm.closeOverlay() }
                        }
                    }
                    if (!vm.contactsRepo.hasPermission()) {
                        item {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                Text("Ingin mencari kontak? Izin Kontak dipakai hanya untuk mencocokkan nama di perangkat ini; kueri tidak dikirim ke mana pun.", style = MaterialTheme.typography.bodySmall)
                                TextButton(host.requestContactsPermission) { Text("Izinkan akses Kontak") }
                            }
                        }
                    } else if (results.contacts.isNotEmpty()) {
                        item { SectionTitle("Kontak") }
                        items(results.contacts.size) { i ->
                            val c = results.contacts[i]
                            ResultRow(c.name, null) { host.startIntent(vm.contactsRepo.openIntent(c)); vm.closeOverlay() }
                        }
                    }
                    if (results.settings.isNotEmpty()) {
                        item { SectionTitle("Pengaturan sistem") }
                        items(results.settings.size) { i ->
                            val s = results.settings[i]
                            ResultRow(s.title, "Buka pengaturan Android") {
                                host.startIntent(Intent(s.action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); vm.closeOverlay()
                            }
                        }
                    }
                    item { SectionTitle("Web") }
                    val url = results.url
                    if (url != null) {
                        item {
                            ResultRow("Buka $url", "Dibuka di browser Anda") {
                                host.startIntent(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); vm.closeOverlay()
                            }
                        }
                    }
                    item {
                        ResultRow("Cari \"$query\" di web", "Kueri baru dikirim saat Anda mengetuk ini, lewat mesin pencari pilihan Anda") {
                            host.startIntent(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            vm.closeOverlay()
                        }
                    }
                    if (results.isEmpty) {
                        item { Text("Tidak ada hasil di perangkat untuk \"$query\".", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun ResultRow(title: String, subtitle: String?, leading: @Composable (() -> Unit)? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(12.dp)) }
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
