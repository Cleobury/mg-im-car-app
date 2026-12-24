package dev.mgwidget.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// The look: layered waves in the car's blues with a caliper orange one,
// and frosted glass panels over soft patches of colour.

private val Deep = Color(0xFF0E2A47)
private val HeaderText = Color.White

/** Quieter text on the waves. */
val HeaderMuted = Color(0xFFDCEBF9)

/** The background of every screen: soft patches of the palette for the glass to pick up. */
@Composable
fun Backdrop() {
    val dark = !MaterialTheme.colorScheme.isLight
    Canvas(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        fun patch(color: Color, alpha: Float, x: Float, y: Float, r: Float) {
            val c = Offset(size.width * x, size.height * y)
            val radius = size.width * r
            drawCircle(Brush.radialGradient(0f to color.copy(alpha = alpha), 0.45f to color.copy(alpha = alpha * 0.6f), 1f to color.copy(alpha = 0f), center = c, radius = radius), radius, c)
        }
        patch(Color(0xFF2F7FC1), if (dark) 0.62f else 0.55f, 0.08f, 0.64f, 0.58f)
        patch(CarColors.Caliper, if (dark) 0.34f else 0.36f, 0.98f, 0.74f, 0.50f)
        patch(Color(0xFF3FB8A6), if (dark) 0.36f else 0.40f, 0.40f, 0.95f, 0.52f)
        patch(Color(0xFF2F7FC1), if (dark) 0.40f else 0.34f, 0.90f, 0.32f, 0.50f)
    }
}

/** A frosted panel: a see-through sheen with a bright edge where the light catches it. */
fun Modifier.glass(shape: Shape): Modifier = composed {
    val light = MaterialTheme.colorScheme.isLight
    val fill = if (light) listOf(Color.White.copy(alpha = 0.78f), Color.White.copy(alpha = 0.46f))
    else listOf(Color.White.copy(alpha = 0.15f), Color.White.copy(alpha = 0.06f))
    val edge = if (light) listOf(Color.White, Color.White.copy(alpha = 0.7f))
    else listOf(Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0.10f))
    background(Brush.linearGradient(fill), shape).border(1.dp, Brush.verticalGradient(edge), shape)
}

/** The blue of the lock knob and the current tab, in both themes. */
val BlueFill = Brush.linearGradient(listOf(Color(0xFF4A93D2), Color(0xFF23679F)))

/** For heating that is on. */
val SandFill = Brush.linearGradient(listOf(Color(0xFFFFE3B3), Color(0xFFEDB55E)))

/** A filled gradient, for a control that is on. */
fun fillBrush(color: Color) = Brush.linearGradient(listOf(androidx.compose.ui.graphics.lerp(color, Color.White, 0.18f), color))

/**
 * Layered waves behind a header, with a wavy lower edge that hangs a little below the header's own bounds.
 * [tall] is the Home version with the big orange wave behind the car.
 */
fun Modifier.waves(tall: Boolean, scrolled: () -> Int = { 0 }): Modifier = drawBehind {
    // The pale trailing edge fades as soon as content moves up under it, so it never lies across a card.
    val edge = 0.28f * (1f - scrolled() / 16.dp.toPx()).coerceIn(0f, 1f)
    if (tall) tallWaves(edge) else shortWaves(edge)
}

/** The header's lower edge: a crest on the left and a dip on the right, about 28 units apart. */
private fun DrawScope.lowerEdge(drop: Float): Path {
    val k = size.width / 412f
    val b = size.height + drop * k
    return Path().apply {
        lineTo(size.width, 0f)
        lineTo(size.width, b - 26 * k)
        cubicTo(350 * k, b + 9 * k, 285 * k, b, 205 * k, b - 20 * k)
        cubicTo(125 * k, b - 40 * k, 60 * k, b - 40 * k, 0f, b - 14 * k)
        close()
    }
}

/** [points]: start y, then cubic segments, in a 412 wide by [h] high drawing. Closed along the bottom. */
private fun DrawScope.wave(h: Float, startY: Float, vararg points: Float) = Path().apply {
    val kx = size.width / 412f
    val ky = size.height / h
    moveTo(0f, startY * ky)
    points.toList().chunked(6).forEach { (a, b, c, d, e, f) -> cubicTo(a * kx, b * ky, c * kx, d * ky, e * kx, f * ky) }
    val below = size.height + 60 * kx
    lineTo(size.width, below)
    lineTo(0f, below)
    close()
}

private operator fun <T> List<T>.component6(): T = this[5]

private fun DrawScope.diagonal(from: Color, to: Color, end: Color? = null) =
    Brush.linearGradient(listOfNotNull(from, to, end), Offset.Zero, Offset(size.width, size.height))

private fun DrawScope.tallWaves(edge: Float) {
    drawPath(lowerEdge(15f), Color(0xFF6FB1E6).copy(alpha = edge))
    clipPath(lowerEdge(0f)) {
        drawRect(diagonal(Deep, Color(0xFF1C4F7E)), size = size.copy(height = size.height * 1.2f))
        drawPath(wave(428f, 78f, 95f, 40f, 170f, 118f, 262f, 128f, 330f, 135f, 375f, 92f, 412f, 58f), diagonal(Color(0xFF2D74AE), Color(0xFF16426B)), alpha = 0.75f)
        drawPath(wave(428f, 262f, 130f, 206f, 300f, 236f, 412f, 112f), Brush.linearGradient(listOf(Color(0xFFFF9A4D), Color(0xFFF2601A)), Offset(0f, size.height * 0.7f), Offset(size.width, size.height * 0.3f)))
        drawPath(wave(428f, 250f, 70f, 212f, 150f, 222f, 232f, 254f, 305f, 281f, 362f, 264f, 412f, 222f), diagonal(Color(0xFF14395E), Color(0xFF2468A0), Color(0xFF3F8CCB)))
        drawPath(wave(428f, 330f, 90f, 280f, 190f, 300f, 262f, 340f, 322f, 372f, 372f, 362f, 412f, 336f), Color(0xFF8CC4F2).copy(alpha = 0.14f))
    }
}

private fun DrawScope.shortWaves(edge: Float) {
    // Kept to the title strip, so the orange never runs behind figures in a taller header.
    val strip = size.height.coerceAtMost(140.dp.toPx())
    val h = 100f * size.height / strip
    drawPath(lowerEdge(12f), Color(0xFF6FB1E6).copy(alpha = edge))
    clipPath(lowerEdge(0f)) {
        drawRect(diagonal(Deep, Color(0xFF1C4F7E)), size = size.copy(height = size.height * 1.6f))
        drawPath(wave(h, 58f, 110f, 14f, 200f, 86f, 290f, 66f, 345f, 54f, 385f, 26f, 412f, 4f), Brush.linearGradient(listOf(Color(0xFFFF9A4D), Color(0xFFF2601A)), Offset(size.width * 0.5f, 0f), Offset(size.width, 0f)))
        drawPath(wave(h, 48f, 110f, 14f, 200f, 86f, 290f, 82f, 345f, 78f, 385f, 56f, 412f, 34f), diagonal(Color(0xFF1B4D7C), Color(0xFF2468A0), Color(0xFF3F8CCB)))
    }
}

/** A screen under a wave header. The content scrolls beneath the header's edge. */
@Composable
fun Page(title: String, onBack: (() -> Unit)?, hero: (@Composable ColumnScope.() -> Unit)? = null, content: @Composable () -> Unit) {
    val scroll = rememberScrollState()
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        topBar = {
            Box(Modifier.fillMaxWidth().waves(tall = false) { scroll.value }) {
                CompositionLocalProvider(LocalContentColor provides HeaderText) {
                    Column(
                        Modifier.statusBarsPadding().padding(start = 22.dp, end = 22.dp, top = 6.dp, bottom = if (hero == null) 36.dp else 44.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(Modifier.heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (onBack != null) IconButton(onClick = onBack, Modifier.padding(end = 6.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                            Text(title, style = MaterialTheme.typography.headlineMedium)
                        }
                        hero?.invoke(this)
                    }
                }
            }
        },
    ) { padding ->
        CompositionLocalProvider(LocalTopSpace provides padding.calculateTopPadding(), LocalPageScroll provides scroll, content = content)
    }
}

/** A windscreen with warm air rising onto it; Material has no icon for this. */
val DefrostIcon: ImageVector by lazy {
    ImageVector.Builder("Defrost", 24.dp, 24.dp, 24f, 24f).apply {
        listOf(
            "M3.5 7C9 3.7 15 3.7 20.5 7L18 14.5C14 12.8 10 12.8 6 14.5Z",
            "M8.5 21c-1.5-1.3 1.5-2.3 0-4M12 20.5c-1.5-1.3 1.5-2.3 0-4M15.5 21c-1.5-1.3 1.5-2.3 0-4",
        ).forEach {
            addPath(addPathNodes(it), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }
    }.build()
}

/** Home's status bar strip once its header has scrolled away, so the clock stays readable. */
@Composable
fun StatusBarShade(alpha: Float) {
    if (alpha > 0f) Box(Modifier.fillMaxWidth().background(Deep.copy(alpha = alpha)).statusBarsPadding())
}

// ---------------------------------------------------------------- controls
// Every filled control uses one of these fills, so nothing on a screen is a flat block of colour.

/** The header's orange wave, for the action that matters most. The same in both themes. */
val OrangeFill = Brush.linearGradient(listOf(Color(0xFFFF9F55), Color(0xFFF2651F)))
val OnOrange = Color(0xFF2A1200)

/** Tinted glass, for everyday actions. */
@Composable
private fun Modifier.softFill(shape: Shape): Modifier {
    val tint = Color(0xFF4A9BE0)
    val light = MaterialTheme.colorScheme.isLight
    return background(Brush.linearGradient(listOf(tint.copy(alpha = if (light) 0.16f else 0.34f), tint.copy(alpha = if (light) 0.36f else 0.16f))), shape)
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (light) 0.9f else 0.34f), Color.White.copy(alpha = if (light) 0.4f else 0.08f))), shape)
}

@Composable
fun AppButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, accent: Boolean = false, enabled: Boolean = true,
    shape: Shape = CircleShape, content: @Composable RowScope.() -> Unit,
) {
    val text = if (accent) OnOrange else MaterialTheme.colorScheme.onSecondaryContainer
    val base = modifier.heightIn(min = 48.dp).alpha(if (enabled) 1f else 0.5f)
    Button(
        onClick, if (accent) base.background(OrangeFill, shape) else base.softFill(shape), enabled, shape,
        ButtonDefaults.buttonColors(Color.Transparent, text, Color.Transparent, text), content = content,
    )
}

/** A round icon button: tinted glass, or [fill] when it stands for something chosen. */
@Composable
fun AppIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, fill: Brush? = null, icon: @Composable () -> Unit) {
    val base = modifier.alpha(if (enabled) 1f else 0.5f).clip(CircleShape)
    Box(
        (if (fill != null) base.background(fill) else base.softFill(CircleShape)).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (fill != null) Color.White else MaterialTheme.colorScheme.onSecondaryContainer
        CompositionLocalProvider(LocalContentColor provides tint, content = icon)
    }
}

/** A switch with a white knob; sand for heating, blue for the rest. */
@Composable
fun AppSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, warm: Boolean = false) {
    val x by animateDpAsState(if (checked) 24.dp else 4.dp, label = "switch")
    val ink = MaterialTheme.colorScheme.onSurface
    val off = Brush.linearGradient(listOf(ink.copy(alpha = 0.30f), ink.copy(alpha = 0.18f)))
    Box(
        modifier.minimumInteractiveComponentSize().clip(CircleShape)
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .alpha(if (enabled) 1f else 0.5f).size(52.dp, 32.dp)
            .background(if (!checked) off else if (warm) SandFill else BlueFill),
        contentAlignment = Alignment.CenterStart,
    ) { Box(Modifier.offset(x = x).size(24.dp).background(if (checked && warm) OnWarmFill else Color.White, CircleShape)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSlider(value: Float, onValueChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float>, steps: Int) {
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    Slider(
        value, onValueChange, valueRange = range, steps = steps,
        thumb = { Box(Modifier.size(28.dp).shadow(3.dp, CircleShape).background(Color.White, CircleShape).padding(7.dp).background(BlueFill, CircleShape)) },
        track = {
            Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(track)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth((value - range.start) / (range.endInclusive - range.start)).background(BlueFill, CircleShape))
            }
        },
    )
}
