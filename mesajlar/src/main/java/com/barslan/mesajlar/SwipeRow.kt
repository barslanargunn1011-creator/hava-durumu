package com.barslan.mesajlar

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Yana kaydırılan satır. Hazır SwipeToDismissBox hızlı fiskede mesafeye bakmadan işlem yaptığı için kullanılmıyor.
 *  - Parmak önce dikey hareket ederse o dokunuş yalnızca listeyi kaydırır, satır yana hiç oynamaz.
 *  - Yana hareket ancak belirgin biçimde yataysa başlar; liste hâlâ kayıyorsa başlamaz.
 *  - İşlem yalnızca satır genişliğinin [threshold] kadarı çekilip bırakılınca olur; hızın etkisi yoktur.
 */
@Composable
fun SwipeRow(
    listMoving: () -> Boolean, onRight: () -> Unit, onLeft: () -> Unit, threshold: Float = 0.8f,
    background: @Composable BoxScope.(right: Boolean) -> Unit, content: @Composable () -> Unit
) {
    var x by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val moving by rememberUpdatedState(listMoving)
    val toRight by rememberUpdatedState(onRight)
    val toLeft by rememberUpdatedState(onLeft)
    Box(
        Modifier.pointerInput(Unit) {
            var back: Job? = null
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (moving()) return@awaitEachGesture
                val slop = viewConfiguration.touchSlop
                var dx = 0f
                var dy = 0f
                var locked = false
                var released = false
                while (true) {
                    val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) { released = true; break }
                    val d = ch.positionChange()
                    dx += d.x; dy += d.y
                    if (!locked) {
                        if (ch.isConsumed || abs(dy) > slop) break
                        if (abs(dx) > slop * 2.5f && abs(dx) > abs(dy) * 3f) { locked = true; back?.cancel() }
                    }
                    if (locked) { x = dx.coerceIn(-size.width.toFloat(), size.width.toFloat()); ch.consume() }
                }
                if (locked) {
                    if (released && abs(x) >= size.width * threshold) { if (x > 0) toRight() else toLeft() }
                    back = scope.launch { animate(x, 0f) { v, _ -> x = v } }
                }
            }
        }
    ) {
        if (x != 0f) Box(Modifier.matchParentSize()) { background(x > 0) }
        Box(Modifier.offset { IntOffset(x.roundToInt(), 0) }) { content() }
    }
}
