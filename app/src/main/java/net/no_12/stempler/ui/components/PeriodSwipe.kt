package net.no_12.stempler.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

private val MIN_DISTANCE = 72.dp
private val MIN_FLING_VELOCITY = 500.dp // per second

/** How far the content follows the finger. */
private const val FOLLOW = 0.3f

/**
 * Swiping sideways shows the next (to the left) or previous period, like the arrows of [PeriodSwitcher].
 * The content follows the finger a bit, so that the gesture can be noticed and taken back.
 *
 * @param onMove gets 1 for the next period and -1 for the previous one
 */
@Composable
fun Modifier.swipePeriods(onMove: (step: Int) -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var distance by remember { mutableFloatStateOf(0f) }
    val (minDistance, minVelocity) = with(LocalDensity.current) { MIN_DISTANCE.toPx() to MIN_FLING_VELOCITY.toPx() }

    return draggable(
        state = rememberDraggableState { delta ->
            distance += delta
            scope.launch { offset.snapTo(distance * FOLLOW) }
        },
        orientation = Orientation.Horizontal,
        onDragStarted = { distance = 0f },
        onDragStopped = { velocity ->
            val isFling = abs(velocity) >= minVelocity
            // Moving back quickly at the end takes the gesture back
            val isTakenBack = isFling && velocity.sign != distance.sign
            if (!isTakenBack && (isFling || abs(distance) >= minDistance)) onMove(if (distance < 0) 1 else -1)
            offset.animateTo(0f)
        }
    ).graphicsLayer { translationX = offset.value }
}
