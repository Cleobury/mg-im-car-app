package dev.mgwidget.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.mgwidget.CarSnapshot
import dev.mgwidget.CommandCatalog
import dev.mgwidget.CommandInfo
import dev.mgwidget.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Size of res/drawable-nodpi/car_im6_side.png: a side view facing left, on a transparent background
 * cropped to rows 105-390 so the car sits at the top.
 */
private const val IMAGE_ASPECT = 800f / 285f

/**
 * Hotspot dots on the photo. Off since 0.5: the official iSmart app can't control the windows on the
 * IM6, so the windows dot (the last one) is hidden. Set to true to bring it back.
 */
private const val SHOW_HOTSPOTS = false

/** Hold time that counts as confirmation. */
private const val HOLD_MS = 1500

/** Open/closed as far as the last saved status knows. null = unknown. */
private enum class Part(val label: String, val x: Float, val y: Float) {
    // Fractions of the image width/height, checked against the photo (car faces left): rear door glass.
    // Only the windows: the IM6 has no remote boot opening or charge flap control (not even in iSmart).
    WINDOWS("Windows", 0.64f, 0.19f),
}

private fun Part.isOpen(s: CarSnapshot): Boolean? = when (this) {
    Part.WINDOWS -> s.windows.values.filterNotNull().takeIf { it.isNotEmpty() }?.any { it == 1 }
}

/**
 * Command to send to toggle, or null when there's no counterpart for that direction.
 */
private fun Part.toggleCommand(open: Boolean): CommandInfo? = when (this) {
    Part.WINDOWS -> if (open) CommandCatalog.windowsClose else CommandCatalog.windowsOpen
}

/**
 * The car photo, floating on the background, with a hold-to-toggle dot on the windows.
 * Holding it for 1.5 s is the confirmation.
 */
@Composable
fun CarWithHotspots(vm: CarViewModel) {
    var message by remember { mutableStateOf<Pair<String, Boolean>?>(null) } // text, ok
    val s = vm.snapshot

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .aspectRatio(IMAGE_ASPECT),
        ) {
            Image(
                painterResource(R.drawable.car_im6_side),
                contentDescription = vm.vehicleName,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth(),
            )
            val w = maxWidth
            val h = maxHeight
            if (SHOW_HOTSPOTS) Part.entries.forEach { part ->
                val open = part.isOpen(s)
                // Unknown state: the hold is the confirmation, so send "open".
                val cmd = part.toggleCommand(open ?: false)
                val dot = 36.dp
                Hotspot(
                    label = part.label,
                    open = open,
                    running = cmd != null && vm.commandRunning(cmd.key),
                    modifier = Modifier.offset(x = w * part.x - dot / 2, y = h * part.y - dot / 2).size(dot),
                    onFire = {
                        when {
                            !vm.configured -> message = "Sign in first" to false
                            cmd == null -> message = "${part.label}: the IM6 has no remote close for this, so nothing was sent." to false
                            else -> {
                                message = "${part.label}: sending ${cmd.label.lowercase()}" +
                                    (if (open == null) " (state unknown, so opening)…" else "…") to true
                                vm.runCommand(cmd.key) { r ->
                                    message = (if (r.ok) "${part.label}: ${cmd.label.lowercase()} sent" else "${part.label}: ${r.summary}") to r.ok
                                }
                            }
                        }
                    },
                )
            }
        }
        val m = message
        if (SHOW_HOTSPOTS) Text(
            m?.first ?: "Hold the dot on the windows for 1.5 s to open or close them (experimental).",
            style = MaterialTheme.typography.bodySmall,
            color = when {
                m == null -> MaterialTheme.colorScheme.onSurfaceVariant
                m.second -> MaterialTheme.colorScheme.onSurface
                else -> MaterialTheme.colorScheme.error
            },
        )
    }
}

@Composable
private fun Hotspot(label: String, open: Boolean?, running: Boolean, modifier: Modifier, onFire: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val fire by rememberUpdatedState(onFire)
    val color = when (open) {
        true -> CarColors.Caliper
        false -> CarColors.PaintMid
        null -> Color(0xFF8A939C)
    }
    val state = when (open) { true -> "open"; false -> "closed"; null -> "unknown" }

    Box(
        modifier
            .semantics { contentDescription = "$label, $state. Press and hold to toggle." }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    var job: Job? = null
                    job = scope.launch {
                        progress.snapTo(0f)
                        progress.animateTo(1f, tween(HOLD_MS, easing = LinearEasing))
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        fire()
                        progress.animateTo(0f, tween(250))
                    }
                    tryAwaitRelease()
                    if (progress.value < 1f) {
                        job.cancel()
                        scope.launch { progress.animateTo(0f, tween(150)) }
                    }
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        if (running) {
            CircularProgressIndicator(Modifier.size(32.dp), color = color, strokeWidth = 3.dp)
        } else if (progress.value > 0f) {
            CircularProgressIndicator(
                progress = { progress.value },
                modifier = Modifier.size(32.dp),
                color = color,
                strokeWidth = 3.dp,
                trackColor = Color.White.copy(alpha = 0.25f),
            )
        }
        Box(
            Modifier
                .size(16.dp)
                .background(color, CircleShape)
                .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape),
        )
    }
}
