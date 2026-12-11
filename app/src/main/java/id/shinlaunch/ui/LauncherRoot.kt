package id.shinlaunch.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.shinlaunch.LauncherViewModel
import id.shinlaunch.Overlay
import id.shinlaunch.UiEvent
import java.text.DateFormat
import java.util.Date

@Composable
fun LauncherRoot(vm: LauncherViewModel, host: HostActions) {
    val overlay by vm.overlay.collectAsStateWithLifecycle()
    val screen by vm.screen.collectAsStateWithLifecycle()
    val pending by vm.pendingRestore.collectAsStateWithLifecycle()
    val badges by vm.badges.collectAsStateWithLifecycle()
    val showPrompt by vm.showAccessPrompt.collectAsStateWithLifecycle()
    val access by vm.access.collectAsStateWithLifecycle()
    val syncPrompt by vm.syncPrompt.collectAsStateWithLifecycle()
    val style = LocalShin.current
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        vm.events.collect { if (it is UiEvent.Message) snackbar.showSnackbar(it.text) }
    }
    BackHandler(enabled = overlay != Overlay.NONE && screen == null) { vm.closeOverlay() }

    val enterUp: EnterTransition =
        if (style.reduceMotion) EnterTransition.None
        else slideInVertically(tween(style.ms(300))) { it / 3 } + fadeIn(tween(style.ms(300)))
    val exitDown: ExitTransition =
        if (style.reduceMotion) ExitTransition.None
        else slideOutVertically(tween(style.ms(220))) { it / 3 } + fadeOut(tween(style.ms(220)))
    val enterFade: EnterTransition = if (style.reduceMotion) EnterTransition.None else fadeIn(tween(style.ms(250)))
    val exitFade: ExitTransition = if (style.reduceMotion) ExitTransition.None else fadeOut(tween(style.ms(200)))

    CompositionLocalProvider(LocalBadges provides badges) {
        Box(Modifier.fillMaxSize()) {
            HomeScreen(vm, host)
            AnimatedVisibility(overlay == Overlay.DRAWER, enter = enterUp, exit = exitDown) { DrawerScreen(vm, host) }
            AnimatedVisibility(overlay == Overlay.SEARCH, enter = enterFade, exit = exitFade) { SearchScreen(vm, host) }
            AnimatedVisibility(screen != null, enter = enterFade, exit = exitFade) { SettingsHost(vm, host) }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.systemBars).padding(bottom = 8.dp))
        }
    }

    if (showPrompt) {
        AlertDialog(
            onDismissRequest = { vm.dismissAccessPrompt() },
            title = { Text("Aktifkan fitur tambahan?") },
            text = {
                Column {
                    Text("ShinLaunch tetap berfungsi tanpa ini. Akses diaktifkan lewat layar pengaturan Android dan bisa dicabut kapan saja. Anda juga bisa mengaturnya nanti di Pengaturan > Izin dan akses.")
                    Spacer(Modifier.height(12.dp))
                    if (!access.notifications) {
                        Text("Badge notifikasi", style = MaterialTheme.typography.titleSmall)
                        Text("Akses Notifikasi dipakai hanya untuk menghitung jumlah notifikasi per aplikasi. Judul dan isi tidak dibaca.", style = MaterialTheme.typography.bodySmall)
                        TextButton({ vm.openNotificationAccessSettings() }) { Text("Aktifkan Akses Notifikasi") }
                    }
                    if (!access.accessibility) {
                        Text("Panel notifikasi dan kunci layar lewat gestur", style = MaterialTheme.typography.titleSmall)
                        Text("Layanan Aksesibilitas minimal: hanya menjalankan tindakan global saat Anda melakukan gestur; tidak membaca isi layar.", style = MaterialTheme.typography.bodySmall)
                        TextButton({ vm.openAccessibilitySettings() }) { Text("Aktifkan Aksesibilitas") }
                    }
                    if (!access.notifications || !access.accessibility) {
                        Text("Tombol di pengaturan sistem abu-abu? Buka Info aplikasi ShinLaunch > ⋮ > Izinkan setelan terbatas (Android 13+).", style = MaterialTheme.typography.bodySmall)
                        TextButton({ vm.openOwnAppInfo() }) { Text("Buka info aplikasi") }
                    }
                    if (access.notifications && access.accessibility) Text("Semua akses sudah aktif.")
                }
            },
            confirmButton = { TextButton({ vm.dismissAccessPrompt() }) { Text("Selesai") } },
        )
    }

    pending?.let { b ->
        AlertDialog(
            onDismissRequest = { vm.cancelRestore() },
            title = { Text("Pulihkan backup?") },
            text = {
                Text("Backup tertanggal ${DateFormat.getDateTimeInstance().format(Date(b.createdAt))} akan menggantikan layout Home, pengaturan, urutan kartu, dan tugas saat ini. Tindakan ini tidak dapat dibatalkan.")
            },
            confirmButton = { TextButton({ vm.confirmRestore() }) { Text("Pulihkan") } },
            dismissButton = { TextButton({ vm.cancelRestore() }) { Text("Batal") } },
        )
    }

    syncPrompt?.let { p ->
        AlertDialog(
            onDismissRequest = { vm.cancelSyncPrompt() },
            title = { Text(if (p.conflict) "Data di perangkat dan cloud berbeda" else "Data cloud lebih baru") },
            text = {
                Text(
                    "Cadangan di Google Drive Anda tertanggal ${DateFormat.getDateTimeInstance().format(Date(p.cloudModified))}. " +
                        "Pilih data yang dipakai; data yang tidak dipilih akan ditimpa. Widget dipasang ulang setelah data cloud diterapkan.",
                )
            },
            confirmButton = { TextButton({ vm.resolveSync(true) }) { Text("Pakai data cloud") } },
            dismissButton = {
                Row {
                    TextButton({ vm.resolveSync(false) }) { Text("Pakai perangkat ini") }
                    TextButton({ vm.cancelSyncPrompt() }) { Text("Batal") }
                }
            },
        )
    }
}
