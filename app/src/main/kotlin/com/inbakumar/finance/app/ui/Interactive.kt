package com.inbakumar.finance.app.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * True when the phone's "Remove animations" setting is on (animator scale 0). Aagaaru's charts and
 * meter then appear at once, as items 15 and 22 ask.
 */
@Composable
fun reduceMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}

/**
 * A 0 to 1 progress that runs once when [key] first shows (charts drawing in, the meter filling),
 * or is 1 straight away when animations are off.
 */
@Composable
fun rememberIntro(key: Any?, durationMillis: Int = 700): Float {
    val reduce = reduceMotion()
    val progress = remember(key) { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(key, reduce) {
        if (reduce) progress.snapTo(1f) else progress.animateTo(1f, tween(durationMillis, easing = FastOutSlowInEasing))
    }
    return progress.value
}

/**
 * Touch handling shared by the charts (#83, #88): pressing picks the item under the finger, sliding
 * sideways moves the pick, and a tap without a slide also calls [onTap]. A vertical drag is left to
 * the screen, so the page still scrolls over a chart.
 */
fun Modifier.chartTouch(
    key: Any?,
    indexAt: (x: Float, width: Float) -> Int,
    onIndex: (Int) -> Unit,
    onTap: (Int) -> Unit = {},
): Modifier = pointerInput(key) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var index = indexAt(down.position.x, size.width.toFloat())
        // #125: nothing is picked on touch-down, so a finger that scrolls the page past a chart
        // leaves no month picked. A tap or a sideways slide picks.
        var sliding = false
        var cancelled = false
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                // Keep the lift for the chart, so a card that opens on tap doesn't open too.
                if (!cancelled) change.consume()
                break
            }
            val dx = abs(change.position.x - down.position.x)
            val dy = abs(change.position.y - down.position.y)
            if (!sliding && change.isConsumed) { cancelled = true; break }
            if (!sliding && dy > viewConfiguration.touchSlop && dy > dx) { cancelled = true; break }
            if (!sliding && dx > viewConfiguration.touchSlop) { sliding = true; onIndex(index) }
            if (sliding) {
                change.consume()
                val next = indexAt(change.position.x, size.width.toFloat())
                if (next != index) { index = next; onIndex(next) }
            }
        }
        if (!sliding && !cancelled) { onIndex(index); onTap(index) }
    }
}

/**
 * The line under a chart that shows what the finger is on: a title, its figures, and an action
 * that opens the matching list, so every chart leads somewhere (#88, #89).
 */
@Composable
fun ChartReadout(
    title: String,
    figures: List<Pair<String, String>>,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    /** #125: closes the readout, so it can't be read as the screen's header. */
    onClose: (() -> Unit)? = null,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).testTag("chart-readout"),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (action != null && onAction != null) {
                TextButton(onClick = onAction, modifier = Modifier.heightIn(min = Space.minTouch)) { Text(action) }
            }
            if (onClose != null) {
                TextButton(onClick = onClose, modifier = Modifier.heightIn(min = Space.minTouch)) { Text(tr("Close")) }
            }
        }
        figures.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth()) {
                pair.forEach { (label, value) ->
                    Row(Modifier.weight(1f)) {
                        Text("$label ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(value, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (pair.size == 1) Row(Modifier.weight(1f)) {}
            }
        }
    }
}
