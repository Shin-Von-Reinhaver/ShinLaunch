package id.shinlaunch.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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

/**
 * Mengamati gestur geser tanpa mengonsumsi event, sehingga HorizontalPager dan drag ikon tetap bekerja.
 * Gestur diabaikan bila [isBlocked] bernilai true selama sentuhan (mis. sedang drag ikon).
 */
fun Modifier.observeSwipes(thresholdPx: Float, isBlocked: () -> Boolean, onSwipe: (SwipeDir) -> Unit): Modifier =
    pointerInput(thresholdPx) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var last = down.position
            var blocked = false
            var multiTouch = false
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                if (isBlocked()) blocked = true
                if (ev.changes.size > 1) multiTouch = true
                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                last = c.position
                if (c.changedToUpIgnoreConsumed()) break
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
