package io.github.jamieharwood.moonphase.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.jamieharwood.moonphase.Astro
import io.github.jamieharwood.moonphase.Orbit
import io.github.jamieharwood.moonphase.R
import io.github.jamieharwood.moonphase.Scene3d
import io.github.jamieharwood.moonphase.Tonight
import io.github.jamieharwood.moonphase.data.SkyFeeds
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private val LAND = listOf(
    listOf(72.0 to -78.0, 70.0 to -92.0, 68.0 to -118.0, 66.0 to -168.0, 58.0 to -164.0, 54.0 to -132.0, 48.0 to -125.0, 40.0 to -124.0, 32.0 to -117.0, 23.0 to -110.0, 16.0 to -92.0, 21.0 to -87.0, 26.0 to -80.0, 30.0 to -81.0, 36.0 to -76.0, 41.0 to -70.0, 45.0 to -67.0, 47.0 to -56.0, 53.0 to -56.0, 58.0 to -64.0, 64.0 to -78.0, 68.0 to -70.0),
    listOf(12.0 to -73.0, 8.0 to -77.0, 0.0 to -80.0, -5.0 to -81.0, -15.0 to -76.0, -22.0 to -70.0, -40.0 to -73.0, -52.0 to -68.0, -41.0 to -65.0, -23.0 to -43.0, -8.0 to -35.0, 2.0 to -50.0, 8.0 to -60.0, 11.0 to -74.0),
    listOf(71.0 to 28.0, 70.0 to 42.0, 60.0 to 30.0, 55.0 to 8.0, 48.0 to -4.0, 43.0 to -8.0, 36.0 to -6.0, 43.0 to 3.0, 45.0 to 14.0, 54.0 to 20.0, 60.0 to 28.0, 65.0 to 25.0),
    listOf(36.0 to -6.0, 32.0 to -8.0, 22.0 to -17.0, 8.0 to -13.0, 5.0 to 2.0, 6.0 to 12.0, 12.0 to 16.0, 4.0 to 26.0, -10.0 to 34.0, -26.0 to 33.0, -34.0 to 20.0, -22.0 to 14.0, -5.0 to 12.0, 10.0 to 15.0, 24.0 to 16.0, 31.0 to 32.0, 36.0 to 10.0),
    listOf(72.0 to 60.0, 70.0 to 80.0, 60.0 to 140.0, 50.0 to 140.0, 35.0 to 128.0, 22.0 to 114.0, 10.0 to 106.0, 8.0 to 98.0, 20.0 to 92.0, 8.0 to 78.0, 20.0 to 72.0, 28.0 to 48.0, 36.0 to 36.0, 46.0 to 48.0, 60.0 to 28.0, 70.0 to 60.0),
    listOf(-12.0 to 130.0, -22.0 to 114.0, -35.0 to 118.0, -38.0 to 140.0, -28.0 to 154.0, -16.0 to 146.0),
)

@Composable
fun stageHeight(): androidx.compose.ui.unit.Dp {
    val w = LocalConfiguration.current.screenWidthDp
    val h = LocalConfiguration.current.screenHeightDp
    return when {
        w >= 1000 && h < 900 -> 220.dp
        w >= 700 -> 280.dp
        w <= 360 -> 210.dp
        else -> 248.dp
    }
}

@Composable
fun NearEarthGlobe(sky: SkyFeeds.SkyLive, altitudes: Map<String, Double>) {
    val home = Scene3d.neoHome()
    var azimuth by remember { mutableDoubleStateOf(home.azimuth) }
    var tilt by remember { mutableDoubleStateOf(home.tilt) }
    var zoom by remember { mutableDoubleStateOf(home.zoom) }
    var paused by remember { mutableStateOf(false) }
    var shells by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf<String?>(null) }
    var simMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val night = LocalNightMode.current
    LaunchedEffect(paused) {
        while (!paused) {
            delay(32)
            simMs += (32 * Scene3d.MOTION_SCALE).toLong()
        }
    }
    Column {
        Canvas(
            Modifier.fillMaxWidth().height(stageHeight())
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoomChange, _ ->
                        val next = Scene3d.applyPointerDrag(azimuth, tilt, pan.x.toDouble(), pan.y.toDouble())
                        azimuth = next.azimuth
                        tilt = next.tilt
                        zoom = Scene3d.pinchZoom(zoom, zoomChange.toDouble(), Scene3d.NEO_ZOOM_MIN, Scene3d.NEO_ZOOM_MAX)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = {
                        val reset = Scene3d.neoHome()
                        azimuth = reset.azimuth
                        tilt = reset.tilt
                        zoom = reset.zoom
                        selected = null
                    })
                },
        ) {
            drawNearEarth(simMs, azimuth, tilt, zoom, shells, selected, sky, altitudes, night)
        }
        Text(stringResource(R.string.neo_hint), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
            FilterChip(paused, { paused = !paused }, { Text(stringResource(if (paused) R.string.neo_play else R.string.neo_pause)) })
            FilterChip(shells, { shells = !shells }, { Text(stringResource(R.string.neo_shells)) })
            TextButton(onClick = {
                val reset = Scene3d.neoHome()
                azimuth = reset.azimuth; tilt = reset.tilt; zoom = reset.zoom; selected = null
                simMs = System.currentTimeMillis()
            }) { Text(stringResource(R.string.neo_reset)) }
        }
        selected?.let { id ->
            val alt = altitudes[id] ?: catalogAlt(id)
            Text("${id.replaceFirstChar { it.uppercase() }} · ${"%.0f".format(alt)} km", style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun catalogAlt(id: String) = when (id) {
    "iss" -> 420.0
    "tiangong" -> 390.0
    "hubble" -> 535.0
    "starlink" -> 550.0
    else -> 620.0
}

private fun DrawScope.drawNearEarth(
    simMs: Long, azimuth: Double, tilt: Double, zoom: Double, shells: Boolean, selected: String?,
    sky: SkyFeeds.SkyLive, altitudes: Map<String, Double>, night: Boolean,
) {
    drawRect(Color.Black)
    stars(64).forEach { drawCircle(Color(0xB8D6E0EE), it[2], Offset(it[0] * size.width, it[1] * size.height)) }
    val sun = Scene3d.sunVector(simMs)
    val outer = 2.55
    val px = (min(size.width, size.height) * 0.46f * zoom.toFloat()) / outer.toFloat()
    val cx = size.width / 2
    val cy = size.height / 2 + 2
    fun screen(p: Scene3d.Vec3): Pair<Offset, Double> {
        val s = Scene3d.project(p.x, p.y, p.z, azimuth, tilt)
        return Offset(cx + (s.x * px).toFloat(), cy + (s.y * px).toFloat()) to s.depth
    }
    val tracks = stationTracks(simMs, sky, altitudes)
    val shellRings = if (shells) shellTracks() else emptyList()
    shellRings.forEach { (color, pts) -> strokeTrack(pts, ::screen, color, back = true) }
    tracks.forEach { (id, color, pts) -> strokeTrack(pts, ::screen, color, back = true, dim = selected != null && selected != id) }
    drawGlobe(cx, cy, px, azimuth, tilt, sun, simMs, night)
    shellRings.forEach { (color, pts) -> strokeTrack(pts, ::screen, color, back = false) }
    tracks.forEach { (id, color, pts) -> strokeTrack(pts, ::screen, color, back = false, dim = selected != null && selected != id) }
    tracks.forEach { (id, color, pts) ->
        val here = pts.getOrNull(((simMs / 1000) % 90).toInt().coerceIn(0, pts.lastIndex)) ?: return@forEach
        val (at, depth) = screen(here)
        if (!Scene3d.occluded(depth, at.x.toDouble(), at.y.toDouble(), cx.toDouble(), cy.toDouble(), px.toDouble())) {
            drawCircle(color, if (selected == id) 5.5f else 4.2f, at)
        }
    }
}

private fun stationTracks(simMs: Long, sky: SkyFeeds.SkyLive, altitudes: Map<String, Double>): List<Triple<String, Color, List<Scene3d.Vec3>>> {
    val colors = mapOf("iss" to Color(0xFF7FD0FF), "tiangong" to Color(0xFFFFC14D), "hubble" to Color(0xFFE7EEF8))
    val names = mapOf(25544 to "iss", 48274 to "tiangong", 20580 to "hubble")
    return listOf("iss", "tiangong", "hubble").map { id ->
        val el = sky.elements.firstOrNull { names[it.norad] == id }
        val alt = altitudes[id]?.takeIf { it > 0 } ?: catalogAlt(id)
        val pts = if (el != null) {
            List(96) { i ->
                val xyz = Orbit.eciKm(el, simMs + i * 60_000L)
                Scene3d.place(Scene3d.Vec3(xyz[0], xyz[1], xyz[2]), alt)
            }
        } else {
            val spec = when (id) {
                "iss" -> Triple(51.6, 28.0, 0.35)
                "tiangong" -> Triple(41.5, 128.0, 1.7)
                else -> Triple(28.5, 214.0, 3.1)
            }
            Scene3d.ring(alt, spec.first, spec.second)
        }
        Triple(id, colors.getValue(id), pts)
    }
}

private fun shellTracks(): List<Pair<Color, List<Scene3d.Vec3>>> = listOf(
    Color(0xD9BACEE0) to Scene3d.ring(550.0, 53.0, 12.0),
    Color(0xD9BACEE0) to Scene3d.ring(550.0, 53.0, 72.0),
    Color(0xD9BACEE0) to Scene3d.ring(550.0, 53.0, 132.0),
    Color(0xD9D6BA8C) to Scene3d.ring(610.0, 33.0, 28.0),
    Color(0xD9D6BA8C) to Scene3d.ring(620.0, 51.9, 88.0),
    Color(0xD9D6BA8C) to Scene3d.ring(630.0, 42.0, 148.0),
)

private fun DrawScope.strokeTrack(
    pts: List<Scene3d.Vec3>,
    screen: (Scene3d.Vec3) -> Pair<Offset, Double>,
    color: Color,
    back: Boolean,
    dim: Boolean = false,
) {
    val path = Path()
    var drawing = false
    pts.forEach { p ->
        val (at, depth) = screen(p)
        val on = if (back) depth >= 0 else depth < 0
        if (!on) {
            drawing = false
        } else if (!drawing) {
            path.moveTo(at.x, at.y)
            drawing = true
        } else path.lineTo(at.x, at.y)
    }
    drawPath(path, color.copy(alpha = if (dim) 0.25f else if (back) 0.35f else 0.9f), style = Stroke(if (back) 1.2f else 1.8f))
}

private fun DrawScope.drawGlobe(
    cx: Float, cy: Float, r: Float, azimuth: Double, tilt: Double, sun: Scene3d.Vec3, simMs: Long, night: Boolean,
) {
    drawCircle(
        Brush.radialGradient(listOf(Color(0x667EBAFF), Color.Transparent), Offset(cx, cy), r * 1.55f),
        r * 1.55f, Offset(cx, cy),
    )
    val light = Scene3d.project(sun.x, sun.y, sun.z, azimuth, tilt)
    var lx = light.x.toFloat()
    var ly = light.y.toFloat()
    val llen = hypot(lx, ly).let { if (it < 1e-3f) 1f else it }
    lx /= llen; ly /= llen
    val disc = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(cx, cy), r)) }
    clipPath(disc) {
        drawRect(
            Brush.linearGradient(
                0f to if (night) Color(0xFF141414) else Color(0xFF07111C),
                0.42f to if (night) Color(0xFF6E6E6E) else Color(0xFF2D6FBE),
                1f to if (night) Color(0xFFDCDCDC) else Color(0xFFD5ECFF),
                start = Offset(cx - lx * r, cy - ly * r),
                end = Offset(cx + lx * r, cy + ly * r),
            ),
        )
        val gmst = Scene3d.gmstRad(simMs)
        LAND.forEach { ring ->
            val path = Path()
            var started = false
            var lightSum = 0.0
            var n = 0
            ring.forEach { (lat, lon) ->
                val p = Scene3d.surfacePoint(lat, lon, gmst)
                val s = Scene3d.project(p.x, p.y, p.z, azimuth, tilt)
                if (s.depth > 0) return@forEach
                val at = Offset(cx + (s.x * r).toFloat(), cy + (s.y * r).toFloat())
                if (!started) {
                    path.moveTo(at.x, at.y); started = true
                } else path.lineTo(at.x, at.y)
                lightSum += Scene3d.litAmount(p, sun); n++
            }
            if (n >= 3) {
                path.close()
                val day = lightSum / n >= -0.02
                drawPath(path, if (night) Color(0xC8D6D6D6) else if (day) Color(0xB8569468) else Color(0x8C122A26))
            }
        }
        for (lon in -180 until 180 step 30) strokeSurface(cx, cy, r, azimuth, tilt, sun, gmst, meridian = lon.toDouble())
        for (lat in -60..60 step 30) strokeSurface(cx, cy, r, azimuth, tilt, sun, gmst, parallel = lat.toDouble())
        drawCircle(
            Brush.radialGradient(listOf(Color.Transparent, Color(0x61000000)), Offset(cx, cy), r),
            r, Offset(cx, cy),
        )
        drawCircle(
            Brush.radialGradient(listOf(Color(0x57FFFFFF), Color.Transparent), Offset(cx + lx * r * 0.42f, cy + ly * r * 0.42f), r * 0.55f),
            r, Offset(cx, cy),
        )
    }
    drawCircle(Color(0x8CE7F4FF), r, Offset(cx, cy), style = Stroke(1.25f))
}

private fun DrawScope.strokeSurface(
    cx: Float, cy: Float, r: Float, azimuth: Double, tilt: Double, sun: Scene3d.Vec3, gmst: Double,
    meridian: Double? = null, parallel: Double? = null,
) {
    val pts = if (meridian != null) (-80..80 step 8).map { Scene3d.surfacePoint(it.toDouble(), meridian, gmst) }
    else (-180 until 180 step 12).map { Scene3d.surfacePoint(parallel ?: 0.0, it.toDouble(), gmst) }
    var drawing = false
    var path = Path()
    var day = true
    pts.forEach { p ->
        val s = Scene3d.project(p.x, p.y, p.z, azimuth, tilt)
        if (s.depth > 0) {
            if (drawing) drawPath(path, if (day) Color(0x61D6E8FF) else Color(0x297896BE), style = Stroke(0.8f))
            drawing = false
            return@forEach
        }
        val lit = Scene3d.litAmount(p, sun) >= -0.05
        val at = Offset(cx + (s.x * r).toFloat(), cy + (s.y * r).toFloat())
        if (!drawing || lit != day) {
            if (drawing) drawPath(path, if (day) Color(0x61D6E8FF) else Color(0x297896BE), style = Stroke(0.8f))
            path = Path().apply { moveTo(at.x, at.y) }
            drawing = true
            day = lit
        } else path.lineTo(at.x, at.y)
    }
    if (drawing) drawPath(path, if (day) Color(0x61D6E8FF) else Color(0x297896BE), style = Stroke(0.8f))
}

@Composable
fun EncounterGlobe(approaches: List<SkyFeeds.Approach>) {
    if (approaches.isEmpty()) return
    val home = Scene3d.encounterHome()
    var azimuth by remember { mutableDoubleStateOf(home.azimuth) }
    var tilt by remember { mutableDoubleStateOf(home.tilt) }
    var zoom by remember { mutableDoubleStateOf(home.zoom) }
    var paused by remember { mutableStateOf(false) }
    var index by remember { mutableStateOf(0) }
    var elapsed by remember { mutableDoubleStateOf(0.0) }
    val night = LocalNightMode.current
    LaunchedEffect(paused, approaches.size) {
        while (!paused && approaches.isNotEmpty()) {
            delay(32)
            elapsed += 32
            if (approaches.size > 1 && elapsed >= Scene3d.CYCLE_MS) {
                index = (index + 1) % approaches.size
                elapsed = 0.0
            }
        }
    }
    val item = approaches[index.coerceIn(0, approaches.lastIndex)]
    Column {
        Canvas(
            Modifier.fillMaxWidth().height(stageHeight())
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoomChange, _ ->
                        val next = Scene3d.applyPointerDrag(azimuth, tilt, pan.x.toDouble(), pan.y.toDouble())
                        azimuth = next.azimuth
                        tilt = next.tilt
                        zoom = Scene3d.pinchZoom(zoom, zoomChange.toDouble(), Scene3d.ENC_ZOOM_MIN, Scene3d.ENC_ZOOM_MAX)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = {
                        val reset = Scene3d.encounterHome()
                        azimuth = reset.azimuth; tilt = reset.tilt; zoom = reset.zoom
                    })
                },
        ) {
            drawEncounter(item.lunarDistances, azimuth, tilt, zoom, elapsed, night)
        }
        Text(stringResource(R.string.enc_hint), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.enc_schematic), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(item.name, style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = { index = (index - 1 + approaches.size) % approaches.size; elapsed = 0.0 }) { Text(stringResource(R.string.enc_prev)) }
            FilterChip(paused, { paused = !paused }, { Text(stringResource(if (paused) R.string.enc_play else R.string.enc_pause_btn)) })
            TextButton(onClick = { index = (index + 1) % approaches.size; elapsed = 0.0 }) { Text(stringResource(R.string.enc_next)) }
        }
        Text("${index + 1} / ${approaches.size}", style = MaterialTheme.typography.labelSmall)
    }
}

private fun DrawScope.drawEncounter(miss: Double, azimuth: Double, tilt: Double, zoom: Double, elapsed: Double, night: Boolean) {
    drawRect(Color.Black)
    stars(42).forEach { drawCircle(Color(0xB8D6E0EE), it[2], Offset(it[0] * size.width, it[1] * size.height)) }
    val room = Scene3d.sceneRadius(miss)
    val px = (min(size.width, size.height) * (if (size.width > size.height * 1.35f) 0.5f else 0.44f) * zoom.toFloat()) / room.toFloat()
    val cx = size.width / 2
    val cy = size.height / 2 + 4
    fun screen(p: Scene3d.Vec3): Pair<Offset, Double> {
        val s = Scene3d.project(p.x, p.y, p.z, azimuth, tilt)
        return Offset(cx + (s.x * px).toFloat(), cy + (s.y * px).toFloat()) to s.depth
    }
    val earthR = min(16f, maxOf(3.2f, px * 0.09f)).coerceAtMost(maxOf(2.6f, px * 0.62f))
    Scene3d.referenceRings(miss).forEach { ring ->
        val path = Path()
        var started = false
        for (i in 0..64) {
            val a = i / 64.0 * PI * 2
            val (at, _) = screen(Scene3d.Vec3(cos(a) * ring, sin(a) * ring, 0.0))
            if (!started) { path.moveTo(at.x, at.y); started = true } else path.lineTo(at.x, at.y)
        }
        drawPath(path, Color(0x8C94A4B8), style = Stroke(1f))
    }
    val samples = Scene3d.flybySamples(miss)
    val path = Path()
    samples.forEachIndexed { i, p ->
        val (at, _) = screen(p)
        if (i == 0) path.moveTo(at.x, at.y) else path.lineTo(at.x, at.y)
    }
    drawPath(path, Color(0xCCB0BEC5), style = Stroke(1.6f))
    val moonA = Scene3d.moonAngle(System.currentTimeMillis())
    val (moonAt, moonDepth) = screen(Scene3d.Vec3(cos(moonA), sin(moonA), 0.0))
    if (moonDepth > 0) drawLitBody(moonAt, maxOf(1.7f, min(earthR * 0.32f, px * 0.2f)), night)
    drawLitBody(Offset(cx, cy), earthR, night)
    if (moonDepth <= 0) drawLitBody(moonAt, maxOf(1.7f, min(earthR * 0.32f, px * 0.2f)), night)
    val phase = Scene3d.flybyPhase(elapsed)
    val here = Scene3d.sampleAt(samples, phase)
    val (obj, _) = screen(here)
    drawCircle(Color(0x66FFE082), 12f, obj)
    drawCircle(Color(0xFFFFF59D), 3.4f, obj)
}

private fun DrawScope.drawLitBody(at: Offset, r: Float, night: Boolean) {
    drawCircle(
        Brush.linearGradient(
            listOf(if (night) Color(0xFF2C2C2C) else Color(0xFF07111C), if (night) Color(0xFFC4C4C4) else Color(0xFFD5ECFF)),
            start = Offset(at.x - r, at.y + r),
            end = Offset(at.x + r, at.y - r),
        ),
        r, at,
    )
}

@Composable
fun OrreryStage(whenAt: ZonedDateTime, inner: Boolean, angled: Boolean) {
    val home = Scene3d.orreryHome(angled)
    var azimuth by remember { mutableDoubleStateOf(home.azimuth) }
    var tilt by remember(angled) { mutableDoubleStateOf(if (angled) 0.96 else 0.0) }
    var zoom by remember { mutableDoubleStateOf(1.0) }
    Canvas(
        Modifier.fillMaxWidth().height(stageHeight())
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    val next = Scene3d.applyPointerDrag(azimuth, tilt, pan.x.toDouble(), pan.y.toDouble())
                    azimuth = next.azimuth
                    tilt = next.tilt
                    zoom = Scene3d.pinchZoom(zoom, zoomChange.toDouble(), Scene3d.ORRERY_ZOOM_MIN, Scene3d.ORRERY_ZOOM_MAX)
                }
            }
            .pointerInput(angled) {
                detectTapGestures(onDoubleTap = {
                    val reset = Scene3d.orreryHome(angled)
                    azimuth = reset.azimuth; tilt = reset.tilt; zoom = reset.zoom
                })
            },
    ) {
        drawRect(Color(0xFF050814))
        stars(80).forEach { drawCircle(Color(0x99D6E0EE), it[2], Offset(it[0] * size.width, it[1] * size.height)) }
        val unit = Scene3d.viewUnit(min(size.width, size.height).toDouble(), inner, zoom).toFloat()
        val cx = size.width / 2
        val cy = size.height / 2
        val planets = listOf(
            "mercury" to Astro.MERCURY, "venus" to Astro.VENUS, "earth" to Astro.EARTH, "mars" to Astro.MARS,
            "jupiter" to Astro.JUPITER, "saturn" to Astro.SATURN, "uranus" to Astro.URANUS,
            "neptune" to Astro.NEPTUNE, "pluto" to Astro.PLUTO,
        ).filter { !inner || it.first in setOf("mercury", "venus", "earth", "mars") }
        val colors = mapOf(
            "mercury" to Color(0xFFD6C4B0), "venus" to Color(0xFFE8C68C), "earth" to Color(0xFF3A7CC6),
            "mars" to Color(0xFFC6603E), "jupiter" to Color(0xFFD8B284), "saturn" to Color(0xFFE2C692),
            "uranus" to Color(0xFF8ED6D2), "neptune" to Color(0xFF4068DC), "pluto" to Color(0xFFC4B09A),
        )
        planets.forEach { (id, planet) ->
            val path = Path()
            for (i in 0..72) {
                val t = whenAt.plusDays((i * 5L) - 180)
                val pos = planet.heliocentricPosition(t)
                val scaled = Scene3d.scalePoint(pos[0], pos[1], pos[2], inner)
                val s = Scene3d.project(scaled.x, scaled.y, scaled.z, azimuth, tilt)
                val at = Offset(cx + (s.x * unit).toFloat(), cy + (s.y * unit).toFloat())
                if (i == 0) path.moveTo(at.x, at.y) else path.lineTo(at.x, at.y)
            }
            drawPath(path, colors.getValue(id).copy(alpha = 0.45f), style = Stroke(1.2f))
        }
        drawCircle(Color(0xFFFFD54F), 8f, Offset(cx, cy))
        planets.map { (id, planet) ->
            val pos = planet.heliocentricPosition(whenAt)
            val scaled = Scene3d.scalePoint(pos[0], pos[1], pos[2], inner)
            val s = Scene3d.project(scaled.x, scaled.y, scaled.z, azimuth, tilt)
            Triple(id, Offset(cx + (s.x * unit).toFloat(), cy + (s.y * unit).toFloat()), s.depth)
        }.sortedByDescending { it.third }.forEach { (id, at, _) ->
            drawCircle(colors.getValue(id), if (id == "jupiter" || id == "saturn") 7f else 5f, at)
        }
    }
}

@Composable
fun SkyDome(s: io.github.jamieharwood.moonphase.Snapshot, sky: SkyFeeds.SkyLive) {
    val now = System.currentTimeMillis()
    val tonight = remember(s.timestamp, s.latitude, s.longitude) { Tonight.report(s.timestamp, s.latitude, s.longitude) }
    Canvas(Modifier.fillMaxWidth().height(stageHeight())) {
        drawRect(Color(0xFF050814))
        val sizeMin = min(size.width, size.height)
        val cx = size.width / 2
        val cy = size.height / 2
        val horizon = sizeMin * 0.38f
        drawCircle(Color(0x334FC3F7), horizon, Offset(cx, cy), style = Stroke(1.5f))
        drawCircle(Color(0x224FC3F7), horizon * 2f / 3f, Offset(cx, cy), style = Stroke(1f))
        drawCircle(Color(0x224FC3F7), horizon / 3f, Offset(cx, cy), style = Stroke(1f))
        listOf("N" to 0.0, "E" to 90.0, "S" to 180.0, "W" to 270.0).forEach { (label, az) ->
            val p = Scene3d.domePoint(az, 0.0, cx.toDouble(), cy.toDouble(), horizon.toDouble()) ?: return@forEach
            drawCircle(Color.White, 2f, Offset(p.x.toFloat(), p.y.toFloat()))
        }
        sky.elements.forEachIndexed { i, el ->
            val look = Orbit.look(Orbit.fix(el, now), s.latitude, s.longitude)
            val p = Scene3d.domePoint(look.azimuthDeg, look.altitudeDeg, cx.toDouble(), cy.toDouble(), horizon.toDouble()) ?: return@forEachIndexed
            val color = listOf(Color(0xFF4FC3F7), Color(0xFFFF8A65), Color(0xFFCE93D8))[i % 3]
            drawCircle(color, 5f, Offset(p.x.toFloat(), p.y.toFloat()))
        }
        (tonight.bodies + tonight.moon).forEach { b ->
            val p = Scene3d.domePoint(b.azimuthDeg, b.altitudeDeg, cx.toDouble(), cy.toDouble(), horizon.toDouble()) ?: return@forEach
            drawCircle(if (b.name == "Moon") Color(0xFFEDE6CC) else Color(0xFFFFF59D), 3.5f, Offset(p.x.toFloat(), p.y.toFloat()))
        }
    }
}

private fun stars(n: Int): List<FloatArray> {
    val r = Random(202612)
    return List(n) { floatArrayOf(r.nextFloat(), r.nextFloat(), if (r.nextFloat() < 0.86f) 0.7f else 1.2f) }
}
