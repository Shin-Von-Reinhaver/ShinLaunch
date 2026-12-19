package id.shinlaunch.ui

import androidx.compose.foundation.Image
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import kotlin.math.abs

/** Hitungan notifikasi per paket (diisi di LauncherRoot). */
val LocalBadges = staticCompositionLocalOf<Map<String, Int>> { emptyMap() }

/** Pemuat ikon aplikasi (diisi dari AppRepository di MainActivity). */
val LocalIconLoader = staticCompositionLocalOf<suspend (String) -> ImageBitmap?> { { null } }

@Composable
fun AppIcon(component: String, size: Dp, modifier: Modifier = Modifier) {
    val loader = LocalIconLoader.current
    val bmp by produceState<ImageBitmap?>(null, component) { value = loader(component) }
    Box(modifier.size(size).clip(LocalShin.current.iconShape())) {
        bmp?.let { Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(size)) }
    }
}

enum class SwipeDir { UP, DOWN, LEFT }

/** Jembatan gestur geser-atas di Home ke animasi drawer yang mengikuti jari (diisi LauncherRoot). */
class DrawerController(
    /** True bila gestur "geser ke atas" dipetakan ke App drawer. */
    val follows: () -> Boolean,
    /** Jarak geser ke atas (px) sejak sentuhan dimulai. */
    val onDrag: (Float) -> Unit,
    /** Dipanggil saat jari lepas; velocityY dalam px/detik (negatif = ke atas). */
    val onRelease: (Float) -> Unit,
)

/**
 * Mengamati gestur geser di Home TANPA mengonsumsi event (HorizontalPager dan drag ikon tetap bekerja).
 * - Geser ke atas yang dipetakan ke drawer: drawer mengikuti jari secara langsung ([DrawerController]).
 * - Geser lain (atas/bawah/kiri) dikenali saat jari dilepas dan dikirim lewat [onSwipe].
 * Gestur diabaikan bila [isBlocked] true selama sentuhan (mis. sedang drag ikon).
 */
fun Modifier.observeHomeSwipes(
    thresholdPx: Float,
    slopPx: Float,
    drawer: DrawerController,
    isBlocked: () -> Boolean,
    onSwipe: (SwipeDir) -> Unit,
): Modifier = pointerInput(thresholdPx, slopPx) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var last = down.position
        var blocked = false
        var multiTouch = false
        var draggingDrawer = false
        while (true) {
            val ev = awaitPointerEvent(PointerEventPass.Initial)
            if (isBlocked()) blocked = true
            if (ev.changes.size > 1) multiTouch = true
            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
            tracker.addPosition(c.uptimeMillis, c.position)
            last = c.position
            val dx = last.x - down.position.x
            val dy = last.y - down.position.y
            if (!draggingDrawer && !blocked && !multiTouch && drawer.follows() && -dy > slopPx && -dy > abs(dx) * 1.5f) {
                draggingDrawer = true
            }
            if (draggingDrawer) drawer.onDrag(-dy)
            if (c.changedToUpIgnoreConsumed()) break
        }
        if (draggingDrawer) {
            drawer.onRelease(if (blocked || multiTouch) 0f else tracker.calculateVelocity().y)
            return@awaitEachGesture
        }
        if (blocked || multiTouch) return@awaitEachGesture
        val dx = last.x - down.position.x
        val dy = last.y - down.position.y
        when {
            dy < -thresholdPx && abs(dy) > abs(dx) * 1.5f -> onSwipe(SwipeDir.UP)
            dy > thresholdPx && abs(dy) > abs(dx) * 1.5f -> onSwipe(SwipeDir.DOWN)
            dx < -thresholdPx && abs(dx) > abs(dy) * 1.5f -> onSwipe(SwipeDir.LEFT)
        }
    }
}

/** Kolom pencarian "kaca" di Home dan panel; ketuk membuka pencarian global. */
@Composable
fun SearchPill(hint: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val style = LocalShin.current
    androidx.compose.foundation.layout.Row(
        modifier.height(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
            .background(style.glass(0.80f))
            .clickable(onClickLabel = "Buka pencarian", onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(
            androidx.compose.material.icons.Icons.Default.Search, contentDescription = null,
            tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
        )
        androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
        androidx.compose.material3.Text(
            hint, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
            style = androidx.compose.material3.MaterialTheme.typography.bodyLarge, maxLines = 1,
        )
    }
}

/** Penanda badge notifikasi: titik atau angka (maks "99+"). Tidak tampil bila hitungan 0 atau mode OFF. */
@Composable
fun BadgeMark(count: Int, mode: id.shinlaunch.domain.BadgeMode, modifier: Modifier = Modifier) {
    if (count <= 0 || mode == id.shinlaunch.domain.BadgeMode.OFF) return
    val red = androidx.compose.ui.graphics.Color(0xFFE53935)
    if (mode == id.shinlaunch.domain.BadgeMode.DOT) {
        Box(modifier.size(12.dp).clip(androidx.compose.foundation.shape.CircleShape).background(red))
    } else {
        Box(
            modifier.defaultMinSize(minWidth = 18.dp, minHeight = 18.dp).clip(androidx.compose.foundation.shape.CircleShape).background(red),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.material3.Text(
                id.shinlaunch.domain.BadgeMath.label(count), color = androidx.compose.ui.graphics.Color.White,
                fontSize = 10.sp, modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
fun BadgedIcon(component: String, size: Dp, count: Int, mode: id.shinlaunch.domain.BadgeMode) {
    Box {
        AppIcon(component, size)
        BadgeMark(count, mode, Modifier.align(Alignment.TopEnd))
    }
}

class ActionItem(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val destructive: Boolean = false, val onClick: () -> Unit)

/** Dialog aksi bergaya modern: judul + baris berikon (menggantikan daftar tombol teks biasa). */
@Composable
fun ActionDialog(title: String, actions: List<ActionItem>, onDismiss: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        androidx.compose.material3.Surface(
            shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            color = androidx.compose.material3.MaterialTheme.colorScheme.surface,
        ) {
            androidx.compose.foundation.layout.Column(Modifier.padding(vertical = 12.dp)) {
                androidx.compose.material3.Text(
                    title, style = androidx.compose.material3.MaterialTheme.typography.titleMedium, maxLines = 1,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
                actions.forEach { a ->
                    val tint = if (a.destructive) androidx.compose.material3.MaterialTheme.colorScheme.error
                    else androidx.compose.material3.MaterialTheme.colorScheme.primary
                    androidx.compose.foundation.layout.Row(
                        Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp).clickable { a.onClick() }.padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Icon(a.icon, contentDescription = null, tint = tint)
                        androidx.compose.foundation.layout.Spacer(Modifier.width(16.dp))
                        androidx.compose.material3.Text(
                            a.label, style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
                            color = if (a.destructive) tint else androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}


/**
 * Dialog "Ubah nama" aplikasi. Hanya mengubah tampilan di ShinLaunch. Kosong atau tombol "Nama asli" mengembalikan nama dari sistem.
 */
@Composable
fun RenameAppDialog(currentLabel: String, originalLabel: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember(currentLabel) { mutableStateOf(currentLabel) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { androidx.compose.material3.Text("Ubah nama aplikasi") },
        text = {
            androidx.compose.foundation.layout.Column {
                androidx.compose.material3.OutlinedTextField(
                    value = text, onValueChange = { text = it.take(id.shinlaunch.domain.AppLabels.MAX_LENGTH) }, singleLine = true,
                    label = { androidx.compose.material3.Text("Nama") }, modifier = Modifier.fillMaxWidth(),
                )
                androidx.compose.material3.Text(
                    "Nama asli: $originalLabel. Hanya berubah di ShinLaunch.",
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = { androidx.compose.material3.TextButton({ onSave(text) }) { androidx.compose.material3.Text("Simpan") } },
        dismissButton = {
            androidx.compose.foundation.layout.Row {
                androidx.compose.material3.TextButton({ onSave("") }) { androidx.compose.material3.Text("Nama asli") }
                androidx.compose.material3.TextButton(onDismiss) { androidx.compose.material3.Text("Batal") }
            }
        },
    )
}
