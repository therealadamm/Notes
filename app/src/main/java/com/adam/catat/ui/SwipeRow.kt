package com.adam.catat.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class Swipe(val name: String, val run: () -> Unit)

/** Swipe left or right past a short distance and let go to run that side's action. */
@Composable
fun SwipeRow(modifier: Modifier, background: Color, onLeft: Swipe, onRight: Swipe? = null, content: @Composable () -> Unit) {
    val x = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val far = with(LocalDensity.current) { 88.dp.toPx() }
    val drag = rememberDraggableState { d ->
        scope.launch { x.snapTo((x.value + d).let { if (onRight == null) it.coerceAtMost(0f) else it }) }
    }
    Box(
        modifier.background(if (x.value > 0) C.Accent else if (x.value < 0) C.Danger else Color.Transparent)
            .semantics {
                customActions = listOfNotNull(onLeft, onRight).map { s -> CustomAccessibilityAction(s.name) { s.run(); true } }
            },
    ) {
        val shown = if (x.value > 0) onRight else if (x.value < 0) onLeft else null
        if (shown != null) {
            Text(
                shown.name, color = C.Bg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(if (x.value > 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 20.dp),
            )
        }
        Box(
            Modifier.offset { IntOffset(x.value.roundToInt(), 0) }
                .draggable(drag, Orientation.Horizontal, onDragStopped = {
                    val at = x.value
                    if (at <= -far) onLeft.run() else if (at >= far) onRight?.run?.invoke()
                    x.animateTo(0f)
                })
                .background(background),
        ) { content() }
    }
}
