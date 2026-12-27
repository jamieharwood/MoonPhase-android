package io.github.jamieharwood.moonphase.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jamieharwood.moonphase.data.Point
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val TAU = 2 * PI

/** True when the red night-vision theme is active. */
val LocalNightMode = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Red-on-black palette for stargazing: no blue or green light, so dark-adapted eyes keep their sensitivity. */
val NightColorScheme = androidx.compose.material3.darkColorScheme(
    primary = Color(0xFFFF5252), onPrimary = Color(0xFF200000),
    secondary = Color(0xFFD84343), onSecondary = Color(0xFF200000),
    tertiary = Color(0xFFB83030),
    background = Color(0xFF000000), onBackground = Color(0xFFE04040),
    surface = Color(0xFF000000), onSurface = Color(0xFFE04040),
    surfaceVariant = Color(0xFF2A0505), onSurfaceVariant = Color(0xFFB03030),
    surfaceContainerLowest = Color(0xFF000000), surfaceContainerLow = Color(0xFF140000),
    surfaceContainer = Color(0xFF1A0000), surfaceContainerHigh = Color(0xFF220303),
    surfaceContainerHighest = Color(0xFF2A0505),
    outline = Color(0xFF7F1D1D), outlineVariant = Color(0xFF450A0A),
    error = Color(0xFFFF8A80), onError = Color(0xFF200000),
    primaryContainer = Color(0xFF4A0A0A), onPrimaryContainer = Color(0xFFFF8A80),
    secondaryContainer = Color(0xFF3A0808), onSecondaryContainer = Color(0xFFE04040),
)

/** Maps any colour to a dim red of the same brightness when night mode is on. */
@Composable
private fun nightTone(c: Color): Color {
    if (!LocalNightMode.current) return c
    val l = (0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue).coerceIn(0f, 1f)
    return Color(red = 0.15f + 0.65f * l, green = 0f, blue = 0f, alpha = c.alpha)
}

/** Animated moon matching the web `drawAnimatedMoon` routine: glow, maria, craters, terminator, base and landing rocket. */
@Composable
fun MoonGraphic(phase: Double, size: Dp = 220.dp) {
    val features = remember { moonFeatures() }
    var nowMs by remember { mutableStateOf(0L) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val start = android.os.SystemClock.uptimeMillis()
        while (true) {
            nowMs = android.os.SystemClock.uptimeMillis() - start
            kotlinx.coroutines.delay(16)
        }
    }
    val now = nowMs.toFloat()
    val night = LocalNightMode.current
    Canvas(Modifier.size(size)) {
        val cssW = this.size.width
        val cssH = this.size.height
        drawRect(if (night) Color.Black else Color(0xFF050A1A))
        features.stars.forEach { star ->
            val twinkle = 0.25f + 0.75f * abs(sin(now / 700f * star.v + star.p))
            val x = ((star.x + now / 90000f) % 1f) * cssW
            drawCircle(Color.White.copy(alpha = twinkle * 0.9f), star.s, Offset(x, star.y * cssH))
        }
        val cx = cssW / 2f
        val cy = cssH / 2f + sin(now / 2400f) * 2f
        val radius = minOf(cssW, cssH) * 0.36f
        val pulse = 0.65f + 0.35f * sin(now / 1100f)
        drawCircle(
            androidx.compose.ui.graphics.Brush.radialGradient(
                listOf(Color(0x73F0E68C).copy(alpha = 0.55f + 0.45f * pulse), Color.Transparent),
                Offset(cx, cy), radius * 1.7f,
            ),
            radius * 1.7f, Offset(cx, cy),
        )
        val disc = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(cx, cy), radius)) }
        clipPath(disc) {
            val lightX = sin(phase * TAU).toFloat() * radius * 0.42f
            drawRect(
                androidx.compose.ui.graphics.Brush.radialGradient(
                    listOf(Color(0xFFFFFDF8), Color(0xFFE7DCC0), Color(0xFFB6A684)),
                    Offset(cx + lightX * 0.3f, cy - radius * 0.28f), radius,
                ),
            )
            val rot = sin(now / 4200f) * 0.28f
            val tilt = sin(now / 6100f) * 0.08f
            fun project(lon: Float, lat: Float): Triple<Float, Float, Float> {
                val x = cos(lat) * sin(lon + rot)
                val y = sin(lat + tilt)
                val z = cos(lat) * cos(lon + rot)
                return Triple(cx + x * radius, cy - y * radius, z)
            }
            features.maria.forEach { mare ->
                val p = project(mare.lon, mare.lat)
                if (p.third > 0.05f) {
                    drawOval(
                        Color(0x47786E60),
                        Offset(p.first - mare.r * radius * p.third, p.second - mare.r * radius * 0.72f * p.third),
                        androidx.compose.ui.geometry.Size(mare.r * radius * p.third * 2f, mare.r * radius * 0.72f * p.third * 2f),
                    )
                }
            }
            features.craters.forEach { crater ->
                val p = project(crater.lon, crater.lat)
                if (p.third > 0.08f) {
                    val cr = crater.r * radius * p.third
                    drawCircle(Color(0x595A5246).copy(alpha = 0.35f * crater.shade), cr, Offset(p.first, p.second))
                    drawCircle(Color(0x2EFFFAEC), cr * 0.55f, Offset(p.first - cr * 0.2f, p.second - cr * 0.2f))
                }
            }
            val sheen = now / 2600f
            drawCircle(Color(0x38FFFFFF), radius * 0.09f, Offset(cx + cos(sheen) * radius * 0.34f, cy + sin(sheen * 0.8f) * radius * 0.18f))
            drawPath(phaseShadow(cx, cy, radius, phase.toFloat()), Color(0xD6070A14))
            drawCircle(
                androidx.compose.ui.graphics.Brush.radialGradient(
                    listOf(Color.Transparent, Color(0x61000000)), Offset(cx, cy), radius,
                ),
                radius, Offset(cx, cy),
            )
            val base = project(0.22f, -0.38f)
            val baseScale = radius * 0.34f * maxOf(base.third, 0.35f)
            drawMoonBase(base.first, base.second, baseScale, now)
            val shipH = maxOf(26f, radius * 0.46f)
            val groundedY = base.second - shipH * 0.4f
            val fromX = minOf(cssW - 18f, cx + radius * 0.95f)
            val fromY = maxOf(14f, cy - radius * 0.95f)
            val pose = landingPose(((now % 8000f) / 8000f), base.first, fromX, fromY, groundedY, shipH)
            drawRocket(pose.x, pose.y, shipH, pose.angle, pose.thrust, now)
        }
        drawCircle(Color(0x59FFF8E6), radius, Offset(cx, cy), style = Stroke(1.2f))
    }
}

private data class MoonStar(val x: Float, val y: Float, val s: Float, val p: Float, val v: Float)
private data class MoonFeature(val lon: Float, val lat: Float, val r: Float, val shade: Float = 1f)
private data class MoonScene(val stars: List<MoonStar>, val craters: List<MoonFeature>, val maria: List<MoonFeature>)

private fun moonFeatures(): MoonScene {
    var a = 0x5eed
    fun rand(): Float {
        a = a + 0x6D2B79F5
        var t = (a xor (a ushr 15)) * (1 or a)
        t = (t + ((t xor (t ushr 7)) * (61 or t))) xor t
        return ((t xor (t ushr 14)).toLong() and 0xffffffffL) / 4294967296f
    }
    val craters = List(36) {
        MoonFeature(rand() * TAU.toFloat(), (rand() - 0.5f) * PI.toFloat() * 0.82f, 0.018f + rand() * 0.055f, 0.72f + rand() * 0.28f)
    }
    val maria = List(5) {
        MoonFeature(rand() * TAU.toFloat(), (rand() - 0.5f) * PI.toFloat() * 0.55f, 0.12f + rand() * 0.16f)
    }
    val stars = List(42) { MoonStar(rand(), rand(), 0.4f + rand() * 1.4f, rand() * TAU.toFloat(), 0.6f + rand() * 1.8f) }
    return MoonScene(stars, craters, maria)
}

private fun phaseShadow(cx: Float, cy: Float, r: Float, phase: Float): Path {
    val c = cos(phase * TAU).toFloat()
    val rx = maxOf(abs(c) * r, 0.5f)
    return Path().apply {
        if (phase <= 0.5f) {
            arcTo(androidx.compose.ui.geometry.Rect(Offset(cx, cy), r), -90f, -180f, true)
        } else {
            arcTo(androidx.compose.ui.geometry.Rect(Offset(cx, cy), r), -90f, 180f, true)
        }
        // Terminator ellipse, matching the web fillPhaseShadow.
        val steps = 28
        for (i in 0..steps) {
            val t = PI.toFloat() / 2f - PI.toFloat() * i / steps
            val x = cx + rx * cos(t) * if (phase <= 0.5f) 1f else -1f
            val y = cy + r * sin(t)
            lineTo(x, y)
        }
        close()
    }
}

private data class Pose(val x: Float, val y: Float, val angle: Float, val thrust: Float)

private fun landingPose(t: Float, padX: Float, fromX: Float, fromY: Float, groundedY: Float, shipH: Float): Pose {
    val keys = listOf(
        Pose(fromX, fromY, 0.62f, 0.65f) to 0f,
        Pose(fromX * 0.62f + padX * 0.38f, fromY * 0.62f + (groundedY - shipH) * 0.38f, 0.3f, 0.8f) to 0.18f,
        Pose(padX, groundedY - shipH * 0.95f, 0.05f, 1f) to 0.36f,
        Pose(padX, groundedY, 0f, 0.9f) to 0.54f,
        Pose(padX, groundedY, 0f, 0f) to 0.62f,
        Pose(padX, groundedY, 0f, 0f) to 0.8f,
        Pose(padX + shipH * 0.15f, groundedY - shipH * 1.15f, -0.22f, 1f) to 0.9f,
        Pose(fromX, fromY, 0.62f, 0.65f) to 1f,
    )
    var i = 0
    while (i < keys.size - 2 && t > keys[i + 1].second) i++
    val a = keys[i]
    val b = keys[i + 1]
    val u = ((t - a.second) / (b.second - a.second)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    fun mix(x: Float, y: Float) = x + (y - x) * u
    return Pose(mix(a.first.x, b.first.x), mix(a.first.y, b.first.y), mix(a.first.angle, b.first.angle), mix(a.first.thrust, b.first.thrust))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMoonBase(x: Float, y: Float, scale: Float, now: Float) {
    if (scale < 6f) return
    drawOval(Color(0x473E4450), Offset(x - scale * 0.46f, y - scale * 0.16f), androidx.compose.ui.geometry.Size(scale * 0.92f, scale * 0.32f))
    drawOval(Color(0xFFE7EEF5), Offset(x - scale * 0.96f, y - scale * 0.21f), androidx.compose.ui.geometry.Size(scale * 0.48f, scale * 0.22f))
    val beacon = sin(now / 260f) > 0f
    drawCircle(if (beacon) Color(0xFFFF3B3B) else Color(0xFF6E2424), scale * 0.04f, Offset(x + scale * 0.2f, y - scale * 0.42f))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRocket(x: Float, y: Float, height: Float, angle: Float, thrust: Float, now: Float) {
    rotate(Math.toDegrees(angle.toDouble()).toFloat(), Offset(x, y)) {
        val w = height * 0.28f
        if (thrust > 0.04f) {
            val flicker = 0.72f + 0.28f * sin(now / 37f)
            val plume = height * (0.28f + 0.9f * thrust) * flicker
            drawRect(
                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xF2FFF8E6), Color(0x00FF4610))),
                Offset(x - w * 0.5f, y + height * 0.42f),
                androidx.compose.ui.geometry.Size(w, plume),
            )
        }
        val body = Path().apply {
            moveTo(x - w * 0.5f, y + height * 0.42f)
            lineTo(x - w * 0.4f, y - height * 0.2f)
            quadraticTo(x, y - height * 0.58f, x + w * 0.4f, y - height * 0.2f)
            lineTo(x + w * 0.5f, y + height * 0.42f)
            close()
        }
        drawPath(body, Color(0xFFF7F9FC))
    }
}

/** Minimal line chart for history points. */
@Composable
fun HistoryChart(points: List<Point>, modifier: Modifier = Modifier, emptyText: String = "No history yet") {
    val measurer = rememberTextMeasurer()
    val fg = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val style = TextStyle(fontSize = 11.sp, color = fg.copy(alpha = 0.7f))
    val dateFmt = remember { DateTimeFormatter.ofPattern("d MMM yy").withZone(ZoneId.systemDefault()) }
    Canvas(modifier.fillMaxWidth().height(240.dp)) {
        if (points.isEmpty()) {
            val l = measurer.measure(emptyText, style)
            drawText(l, topLeft = Offset((size.width - l.size.width) / 2, size.height / 2))
            return@Canvas
        }
        var lo = points.minOf { it.value }
        var hi = points.maxOf { it.value }
        if (abs(hi - lo) < 1e-12) {
            val pad = if (lo == 0.0) 1.0 else abs(lo) * 0.01
            lo -= pad; hi += pad
        }
        val left = 64.dp.toPx(); val right = 8.dp.toPx(); val top = 8.dp.toPx(); val bottom = 26.dp.toPx()
        val pw = size.width - left - right
        val ph = size.height - top - bottom
        val t0 = points.first().time.epochSecond.toDouble()
        val span = (points.last().time.epochSecond - t0).takeIf { it > 0 } ?: 1.0
        fun xy(p: Point) = Offset(
            (if (points.size > 1) left + ((p.time.epochSecond - t0) / span * pw) else left + pw / 2.0).toFloat(),
            (top + (hi - p.value) / (hi - lo) * ph).toFloat(),
        )
        for (i in 0..4) {
            val v = lo + (hi - lo) * i / 4
            val y = (top + (hi - v) / (hi - lo) * ph).toFloat()
            drawLine(fg.copy(alpha = 0.12f), Offset(left, y), Offset(left + pw, y))
            val l = measurer.measure(fmtAxis(v), style)
            drawText(l, topLeft = Offset(left - 6.dp.toPx() - l.size.width, y - l.size.height / 2))
        }
        for (i in setOf(0, points.size / 2, points.size - 1)) {
            val l = measurer.measure(dateFmt.format(points[i].time), style)
            val x = (xy(points[i]).x - l.size.width / 2).coerceIn(left, left + pw - l.size.width)
            drawText(l, topLeft = Offset(x, size.height - l.size.height))
        }
        val line = Path().apply {
            points.forEachIndexed { i, p -> xy(p).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
        }
        val area = Path().apply {
            addPath(line)
            lineTo(xy(points.last()).x, top + ph)
            lineTo(xy(points.first()).x, top + ph)
            close()
        }
        drawPath(area, accent.copy(alpha = 0.15f))
        drawPath(line, accent, style = Stroke(2.dp.toPx()))
        if (points.size <= 60) points.forEach { drawCircle(accent, 2.5.dp.toPx(), xy(it)) }
    }
}

private fun fmtAxis(v: Double): String = when {
    abs(v) >= 100_000 -> "%,.0f".format(v)
    abs(v) >= 100 -> "%.1f".format(v)
    abs(v) >= 1 -> "%.3f".format(v)
    else -> "%.4f".format(v)
}
