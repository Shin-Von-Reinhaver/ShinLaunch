package id.shinlaunch.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.shinlaunch.LauncherViewModel
import id.shinlaunch.SettingsScreen
import id.shinlaunch.domain.*

@Composable
fun avatarColorOf(s: LauncherSettings): Color =
    if (s.avatarColor != 0L) Color(s.avatarColor) else MaterialTheme.colorScheme.primary

/** Foto profil bulat; bila belum ada foto, tampil inisial di atas warna pilihan. */
@Composable
fun Avatar(name: String, bitmap: ImageBitmap?, color: Color, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(color).semantics { contentDescription = "Foto profil $name" },
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(ProfileLogic.initial(name), color = if (color.luminance() > 0.5f) Color.Black else Color.White, fontSize = (size.value * 0.42f).sp)
        }
    }
}

fun syncLabel(status: SyncStatus, nowMillis: Long): String = when (status) {
    SyncStatus.NotAvailable -> "Sinkronisasi aktif setelah masuk dengan Google"
    SyncStatus.Idle -> "Sinkronisasi siap"
    SyncStatus.Syncing -> "Menyinkronkan…"
    is SyncStatus.Synced -> "Tersinkron ${TimeFormat.relative(nowMillis, status.atMillis)}"
    is SyncStatus.Failed -> "Sinkronisasi gagal: ${status.reason}"
}

private val AvatarSwatches = listOf(0L to "Ikuti aksen", 0xFF3D5AFE to "Biru", 0xFF2E7D32 to "Hijau", 0xFFEF6C00 to "Oranye", 0xFF7C4DFF to "Ungu", 0xFFD32F2F to "Merah", 0xFF00897B to "Teal", 0xFF424242 to "Abu gelap")

@Composable
fun ProfileSettings(vm: LauncherViewModel, host: HostActions) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val account by vm.account.collectAsStateWithLifecycle()
    val avatar by vm.avatar.collectAsStateWithLifecycle()
    val sync by vm.syncStatus.collectAsStateWithLifecycle()
    val name = ProfileLogic.displayName(s.displayName, account)
    var photoMenu by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var setupInfo by remember { mutableStateOf(false) }
    var nameText by remember(s.displayName) { mutableStateOf(s.displayName) }
    var statusText by remember(s.profileStatus) { mutableStateOf(s.profileStatus) }
    val now = System.currentTimeMillis()

    // Kepala profil: ketuk foto untuk mengubahnya.
    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(112.dp).clickable(onClickLabel = "Ubah foto profil") { photoMenu = true }) {
            Avatar(name, avatar, avatarColorOf(s), 112.dp)
            Box(
                Modifier.align(Alignment.BottomEnd).size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Default.PhotoCamera, contentDescription = null, Modifier.size(20.dp)) }
        }
        Spacer(Modifier.height(12.dp))
        Text(name, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        if (s.profileStatus.isNotBlank()) Text(s.profileStatus, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        when (val a = account) {
            is AccountState.SignedIn -> Text(a.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            AccountState.LocalOnly -> Text("Mode lokal • tanpa login", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    Text("Kustomisasi profil", Modifier.padding(start = 16.dp, top = 8.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    OutlinedTextField(
        nameText, { nameText = ProfileLogic.clampName(it) }, singleLine = true, label = { Text("Nama tampilan") },
        supportingText = { Text("Kosongkan untuk memakai nama akun Google atau nama bawaan") },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    )
    OutlinedTextField(
        statusText, { statusText = ProfileLogic.clampStatus(it) }, singleLine = true, label = { Text("Status singkat") },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    )
    TextButton({ vm.setProfileName(nameText); vm.setProfileStatus(statusText) }, Modifier.padding(horizontal = 8.dp)) { Text("Simpan nama dan status") }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text("Warna avatar (saat tanpa foto)")
        Row(Modifier.horizontalScrollCompat().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AvatarSwatches.forEach { (c, label) ->
                val shown = if (c == 0L) MaterialTheme.colorScheme.primary else Color(c)
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(shown)
                        .border(if (s.avatarColor == c) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                        .clickable { vm.setAvatarColor(c) }
                        .semantics { contentDescription = if (s.avatarColor == c) "$label, dipilih" else label },
                )
            }
        }
    }

    Text("Akun Google", Modifier.padding(start = 16.dp, top = 20.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    when (val a = account) {
        is AccountState.SignedIn -> {
            Text("Masuk sebagai ${a.displayName} (${a.email}). Login hanya dipakai untuk identitas dan sinkronisasi; launcher tetap berfungsi tanpanya.", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyMedium)
            TextButton({ confirmSignOut = true }, Modifier.padding(horizontal = 8.dp)) { Text("Keluar") }
        }
        AccountState.LocalOnly -> {
            Text("Login bersifat opsional. Dengan login Anda mendapat identitas akun dan sinkronisasi pengaturan, layout, dan tugas ke Google Drive Anda sendiri (folder data aplikasi yang tersembunyi).", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyMedium)
            Button({ if (vm.googleConfigured) vm.signInWithGoogle() else setupInfo = true }, Modifier.padding(16.dp)) { Text("Login dengan Google") }
        }
    }

    Text("Sinkronisasi", Modifier.padding(start = 16.dp, top = 12.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    Text(syncLabel(sync, now), Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium)
    Text(
        "Yang disinkronkan: pengaturan, urutan kartu, layout Home, tugas, dan rencana widget. Token Google tidak disimpan. Jika data cloud berbeda dengan perangkat ini, Anda yang memilih mana yang dipakai.",
        Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val signedIn = account is AccountState.SignedIn
    Row(Modifier.padding(horizontal = 8.dp)) {
        TextButton({ vm.syncNow() }, enabled = signedIn && sync !is SyncStatus.Syncing) { Text("Sinkronkan sekarang") }
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(enabled = signedIn) { vm.updateSettings { it.copy(autoSync = !it.autoSync) } }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Sinkronkan otomatis saat aplikasi dibuka")
            Text("Mengunggah perubahan; bila ada perbedaan Anda tetap ditanya", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(s.autoSync, null, enabled = signedIn)
    }

    Text("Pintasan", Modifier.padding(start = 16.dp, top = 12.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    TextButton({ vm.openSettings(SettingsScreen.BACKUP) }, Modifier.padding(horizontal = 8.dp)) { Text("Backup dan restore ke file") }
    TextButton({ vm.openSettings(SettingsScreen.PERMISSIONS) }, Modifier.padding(horizontal = 8.dp)) { Text("Izin dan akses") }

    if (photoMenu) {
        AlertDialog(
            onDismissRequest = { photoMenu = false },
            title = { Text("Foto profil") },
            text = {
                Column {
                    TextButton({ photoMenu = false; host.pickAvatar() }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Pilih dari galeri", Modifier.fillMaxWidth()) }
                    if (vm.profileRepo.hasCustom()) {
                        TextButton({ photoMenu = false; vm.removeCustomAvatar() }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(if (vm.profileRepo.hasGoogle()) "Hapus foto kustom (pakai foto Google)" else "Hapus foto kustom", Modifier.fillMaxWidth())
                        }
                    }
                    Text("Foto disimpan hanya di perangkat ini dan dipotong menjadi persegi.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton({ photoMenu = false }) { Text("Tutup") } },
        )
    }
    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Keluar dari akun Google?") },
            text = { Text("Data, layout, dan backup di perangkat ini tidak dihapus. Data di cloud juga tetap ada.") },
            confirmButton = { TextButton({ confirmSignOut = false; vm.signOut() }) { Text("Keluar") } },
            dismissButton = { TextButton({ confirmSignOut = false }) { Text("Batal") } },
        )
    }
    if (setupInfo) {
        AlertDialog(
            onDismissRequest = { setupInfo = false },
            title = { Text("Login Google belum dikonfigurasi") },
            text = {
                Text("Build ini belum punya Client ID Google. Buat proyek di Google Cloud, daftarkan aplikasi (id.shinlaunch + SHA-1 keystore debug di repo), lalu isi GOOGLE_WEB_CLIENT_ID. Langkah lengkap ada di docs/GOOGLE_SETUP.md. Sampai itu selesai, semua fitur lain, termasuk profil kustom di atas, tetap berfungsi tanpa login.")
            },
            confirmButton = { TextButton({ setupInfo = false }) { Text("Mengerti") } },
        )
    }
}

@Composable
private fun Modifier.horizontalScrollCompat(): Modifier =
    this.then(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()))
