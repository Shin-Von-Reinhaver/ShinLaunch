package id.shinlaunch.ui

import android.app.SearchManager
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.shinlaunch.LauncherViewModel
import id.shinlaunch.domain.QuickAnswer

@Composable
fun SearchScreen(vm: LauncherViewModel, host: HostActions) {
    val query by vm.searchQuery.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val st by vm.settings.collectAsStateWithLifecycle()
    val quick = remember(query, st.smartSearch) { if (st.smartSearch) QuickAnswer.evaluate(query) else null }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val style = LocalShin.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background.copy(alpha = 0.97f)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ vm.closeOverlay() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Tutup pencarian") }
                TextField(
                    value = query, onValueChange = { vm.onSearchQuery(it) }, singleLine = true,
                    placeholder = { Text("Cari aplikasi, kontak, pengaturan, web") },
                    trailingIcon = { if (query.isNotEmpty()) IconButton({ vm.onSearchQuery("") }) { Icon(Icons.Default.Close, "Hapus teks") } },
                    shape = RoundedCornerShape(28.dp),
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
            }
            if (query.isBlank()) {
                Text(
                    "Ketik untuk mencari. Pencarian aplikasi, kontak, dan pengaturan berjalan di perangkat ini; kueri baru dikirim ke web hanya saat Anda memilihnya.",
                    Modifier.padding(24.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (quick != null) item {
                        Section("Jawaban cepat") {
                            ResultRow(quick.answer, "${quick.expression}  \u2022  ketuk untuk menyalin", icon = Icons.Default.Calculate) {
                                clipboard.setText(androidx.compose.ui.text.AnnotatedString(quick.answer))
                                vm.emit("Disalin: ${quick.answer}")
                            }
                        }
                    }
                    if (results.apps.isNotEmpty()) item {
                        Section("Aplikasi") {
                            results.apps.forEach { a ->
                                ResultRow(a.label, null, leading = { AppIcon(a.component, 36.dp) }) { vm.launch(a.component); vm.closeOverlay() }
                            }
                        }
                    }
                    if (!vm.contactsRepo.hasPermission()) {
                        item {
                            Section("Kontak") {
                                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                    Text("Izin Kontak dipakai hanya untuk mencocokkan nama di perangkat ini; kueri tidak dikirim ke mana pun.", style = MaterialTheme.typography.bodySmall)
                                    TextButton(host.requestContactsPermission) { Text("Izinkan akses Kontak") }
                                }
                            }
                        }
                    } else if (results.contacts.isNotEmpty()) item {
                        Section("Kontak") {
                            results.contacts.forEach { c ->
                                ResultRow(c.name, null, icon = Icons.Default.Person) { host.startIntent(vm.contactsRepo.openIntent(c)); vm.closeOverlay() }
                            }
                        }
                    }
                    if (results.settings.isNotEmpty()) item {
                        Section("Pengaturan sistem") {
                            results.settings.forEach { s ->
                                ResultRow(s.title, "Buka pengaturan Android", icon = Icons.Default.Settings) {
                                    host.startIntent(Intent(s.action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); vm.closeOverlay()
                                }
                            }
                        }
                    }
                    item {
                        Section("Web") {
                            results.url?.let { url ->
                                ResultRow("Buka $url", "Dibuka di browser Anda", icon = Icons.Default.Language) {
                                    host.startIntent(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); vm.closeOverlay()
                                }
                            }
                            ResultRow("Cari \"$query\" di web", "Kueri baru dikirim ke ${st.searchEngine.label} saat Anda mengetuk ini", icon = Icons.Default.Search) {
                                val engineUrl = st.searchEngine.urlFor(query)
                                val intent = if (engineUrl != null) Intent(Intent.ACTION_VIEW, Uri.parse(engineUrl))
                                else Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query)
                                host.startIntent(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                vm.closeOverlay()
                            }
                        }
                    }
                    if (results.isEmpty && quick == null) item {
                        Text("Tidak ada hasil di perangkat untuk \"$query\".", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(title, Modifier.padding(start = 8.dp, bottom = 6.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(content = content)
        }
    }
}

@Composable
private fun ResultRow(title: String, subtitle: String?, icon: ImageVector? = null, leading: @Composable (() -> Unit)? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(14.dp)) }
        else if (icon != null) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(14.dp)) }
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
