package id.shinlaunch.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.shinlaunch.LauncherViewModel
import id.shinlaunch.Overlay
import id.shinlaunch.UiEvent
import id.shinlaunch.domain.GestureKind
import id.shinlaunch.domain.GestureSlot
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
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
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        vm.events.collect { if (it is UiEvent.Message) snackbar.showSnackbar(it.text) }
    }

    // ---- Drawer yang mengikuti jari: progress 0 (tertutup) .. 1 (terbuka penuh) ----
    // Sumber nilai sinkron (bukan Animatable) agar keputusan saat jari lepas selalu membaca posisi terbaru.
    val progress = remember { mutableFloatStateOf(0f) }
    val animJob = remember { arrayOfNulls<Job>(1) }
    var heightPx by remember { mutableFloatStateOf(1f) }
    val openSpec = tween<Float>(style.ms(240), easing = FastOutSlowInEasing)
    val closeSpec = tween<Float>(style.ms(190), easing = FastOutLinearInEasing)
    val dragRange = { heightPx * 0.55f } // geser 55% tinggi layar = terbuka penuh

    fun setProgress(v: Float) {
        animJob[0]?.cancel()
        progress.floatValue = v.coerceIn(0f, 1f)
    }

    fun animateProgress(target: Float, spec: AnimationSpec<Float>) {
        animJob[0]?.cancel()
        animJob[0] = scope.launch { animate(progress.floatValue, target, animationSpec = spec) { v, _ -> progress.floatValue = v } }
    }

    fun settle(open: Boolean) {
        if (open) vm.openDrawer() else vm.closeOverlay()
        animateProgress(if (open) 1f else 0f, if (open) openSpec else closeSpec)
    }

    // Perubahan dari luar gestur (tombol, Back, gestur yang dipetakan ke drawer): animasikan ke status baru.
    LaunchedEffect(overlay) {
        if (overlay == Overlay.DRAWER) animateProgress(1f, openSpec)
        else if (progress.floatValue > 0f) animateProgress(0f, closeSpec)
    }

    val drawerController = remember(vm) {
        DrawerController(
            follows = { vm.settings.value.gestures[GestureSlot.SWIPE_UP]?.kind == GestureKind.OPEN_DRAWER },
            onDrag = { dist -> setProgress(dist / dragRange()) },
            onRelease = { v -> settle(progress.floatValue > 0.3f || v < -900f) },
        )
    }
    val sheet = remember(vm) {
        SheetControl(
            onPull = { dy -> setProgress(progress.floatValue - dy / dragRange()) },
            onSettle = { v -> settle(!(progress.floatValue < 0.72f || v > 1200f)) },
            isFullyOpen = { progress.floatValue >= 0.999f },
            close = { settle(false) },
            progress = { progress.floatValue },
        )
    }
    val drawerVisible by remember { derivedStateOf { progress.floatValue > 0.001f } }
    val drawerMostlyOpen by remember { derivedStateOf { progress.floatValue > 0.9f } }

    BackHandler(enabled = (overlay != Overlay.NONE || drawerVisible) && screen == null) {
        if (overlay == Overlay.SEARCH) vm.closeOverlay() else settle(false)
    }

    // Ikon status gelap saat permukaan terang (drawer, pengaturan, pencarian pada tema terang).
    val view = LocalView.current
    val lightSurface = !style.dark && (screen != null || drawerMostlyOpen || overlay == Overlay.SEARCH)
    SideEffect {
        val w = (view.context as? Activity)?.window ?: return@SideEffect
        val c = WindowCompat.getInsetsController(w, view)
        c.isAppearanceLightStatusBars = lightSurface
        c.isAppearanceLightNavigationBars = lightSurface
    }

    val enterFade: EnterTransition = if (style.reduceMotion) EnterTransition.None else fadeIn(tween(style.ms(160)))
    val exitFade: ExitTransition = if (style.reduceMotion) ExitTransition.None else fadeOut(tween(style.ms(120)))
    val enterSlide: EnterTransition =
        if (style.reduceMotion) EnterTransition.None
        else slideInHorizontally(tween(style.ms(200), easing = FastOutSlowInEasing)) { it / 6 } + fadeIn(tween(style.ms(160)))
    val exitSlide: ExitTransition =
        if (style.reduceMotion) ExitTransition.None
        else slideOutHorizontally(tween(style.ms(150))) { it / 6 } + fadeOut(tween(style.ms(120)))

    CompositionLocalProvider(LocalBadges provides badges) {
        Box(Modifier.fillMaxSize().onSizeChanged { heightPx = it.height.toFloat().coerceAtLeast(1f) }) {
            HomeScreen(vm, host, drawerController)

            if (drawerVisible) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = progress.floatValue * 0.55f }.background(Color.Black))
                Box(Modifier.fillMaxSize().graphicsLayer { translationY = (1f - progress.floatValue) * heightPx }) {
                    DrawerScreen(vm, host, sheet)
                }
            }
            AnimatedVisibility(overlay == Overlay.SEARCH, enter = enterFade, exit = exitFade) { SearchScreen(vm, host) }
            AnimatedVisibility(screen != null, enter = enterSlide, exit = exitSlide) { SettingsHost(vm, host) }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.systemBars).padding(bottom = 8.dp))
        }
    }

    if (showPrompt) {
        Dialog(onDismissRequest = { vm.dismissAccessPrompt() }) {
            Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.padding(20.dp)) {
                    Text("Aktifkan fitur tambahan", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Opsional. ShinLaunch tetap berfungsi penuh tanpa ini, dan akses bisa dicabut kapan saja.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    if (!access.notifications) {
                        AccessCard(Icons.Default.Notifications, "Badge notifikasi", "Hanya menghitung notifikasi per aplikasi; isinya tidak dibaca.", "Aktifkan") { vm.openNotificationAccessSettings() }
                        Spacer(Modifier.height(10.dp))
                    }
                    if (!access.accessibility) {
                        AccessCard(Icons.Default.Accessibility, "Gestur sistem", "Buka panel notifikasi dan kunci layar lewat gestur. Tidak membaca layar.", "Aktifkan") { vm.openAccessibilitySettings() }
                        Spacer(Modifier.height(10.dp))
                    }
                    if (!access.notifications || !access.accessibility) {
                        Text(
                            "Tombol abu-abu? Buka Info aplikasi > ⋮ > Izinkan setelan terbatas (Android 13+).",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton({ vm.openOwnAppInfo() }) { Text("Buka info aplikasi") }
                    } else Text("Semua akses sudah aktif.")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton({ vm.dismissAccessPrompt() }) { Text("Selesai") }
                    }
                }
            }
        }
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

@Composable
private fun AccessCard(icon: ImageVector, title: String, desc: String, action: String, onAction: () -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onAction) { Text(action) }
        }
    }
}
