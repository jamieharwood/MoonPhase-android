package io.github.jamieharwood.moonphase.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jamieharwood.moonphase.Astro
import io.github.jamieharwood.moonphase.Loc
import io.github.jamieharwood.moonphase.MeteorShowers
import io.github.jamieharwood.moonphase.Orbit
import io.github.jamieharwood.moonphase.R
import io.github.jamieharwood.moonphase.SkyEvents
import io.github.jamieharwood.moonphase.Snapshot
import io.github.jamieharwood.moonphase.Tides
import io.github.jamieharwood.moonphase.Tonight
import io.github.jamieharwood.moonphase.data.SkyFeeds
import io.github.jamieharwood.moonphase.data.Units
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun TidesCard(s: Snapshot, u: Units) {
    val report = remember(s.timestamp.toLocalDate()) { Tides.report(s.timestamp) }
    var fraction by remember { mutableFloatStateOf(report.nowFraction.toFloat()) }
    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(playing) {
        while (playing) {
            delay(28)
            fraction = (fraction + 1f / 1000f).let { if (it > 1f) 0f else it }
        }
    }
    val sample = Tides.sampleAtFraction(report, fraction.toDouble())
    val zone = ZoneId.systemDefault()
    val whenText = Instant.ofEpochMilli(sample.epochMillis).atZone(zone)
        .format(DateTimeFormatter.ofPattern("d MMM HH:mm"))
    val place = Tides.localPlace(s.latitude, s.longitude, sample.moonLongitudeDeg, sample.epochMillis, zone)
    val regime = when (sample.regime) {
        "spring" -> stringResource(R.string.tides_spring)
        "neap" -> stringResource(R.string.tides_neap)
        else -> stringResource(R.string.tides_moderate)
    }
    DashCard(stringResource(R.string.card_tides)) {
        Text(stringResource(R.string.tides_kicker), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TidesCanvas(sample, s.longitude)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { playing = !playing }) {
                Text(stringResource(if (playing) R.string.tides_pause else R.string.tides_play))
            }
            Slider(fraction, { playing = false; fraction = it }, modifier = Modifier.weight(1f))
            TextButton(onClick = { playing = false; fraction = report.nowFraction.toFloat() }) {
                Text(stringResource(R.string.tides_now))
            }
        }
        Text(whenText, style = MaterialTheme.typography.labelMedium)
        Text(regime, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        KV(stringResource(R.string.tides_index), "%.2f".format(sample.amplitude))
        KV(stringResource(R.string.tides_sidereal), "27.3 d")
        KV(stringResource(R.string.tides_synodic), "29.5 d")
        KV(stringResource(R.string.tides_next_spring), formatIso(report.nextSpring, zone))
        KV(stringResource(R.string.tides_next_neap), formatIso(report.nextNeap, zone))
        KV(stringResource(R.string.tides_distance), distKm(sample.moonDistanceKm, u))
        KV(stringResource(R.string.tides_phase), Loc.phaseName(LocalContext.current, phaseNameFromKey(sample.phaseKey)))
        Text(
            "${stringResource(tideStateRes(place.state))} · ${"%.0f".format(place.relativeHeight * 100)}%",
            fontWeight = FontWeight.Medium,
        )
        place.dayTides.take(4).forEach { t ->
            val label = if (t.kind == "high") stringResource(R.string.tides_high) else stringResource(R.string.tides_low)
            KV(label, Instant.ofEpochMilli(t.epochMillis).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm")))
        }
        TideChart(report, fraction)
        Text(stringResource(R.string.tides_explain), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.tides_place_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.tides_disclaimer), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TidesCanvas(sample: Tides.Sample, longitude: Double) {
    val moonLit = MaterialTheme.colorScheme.tertiary
    val earth = Color(0xFF3A7CA5)
    val bulge = Color(0x664FC3F7)
    Canvas(Modifier.fillMaxWidth().height(200.dp)) {
        val cx = size.width * 0.42f
        val cy = size.height * 0.52f
        val orbitR = min(size.width, size.height) * 0.32f
        val earthR = orbitR * 0.28f
        val moonR = orbitR * 0.12f
        val theta = Math.toRadians(sample.elongationDeg).toFloat()
        val moonX = cx + orbitR * cos(theta)
        val moonY = cy - orbitR * sin(theta)
        val sunX = min(size.width - 16f, cx + orbitR + moonR + 28f)
        val sunY = cy
        drawCircle(Color(0xFFFFD54F), 10f, Offset(sunX, sunY))
        drawLine(Color(0x55FFD54F), Offset(sunX, sunY), Offset(cx, cy), 2f)
        val bulgeAngle = theta
        rotate(Math.toDegrees(bulgeAngle.toDouble()).toFloat() * -1f + 0f, Offset(cx, cy)) {
            drawOval(bulge, Offset(cx - earthR * 1.55f, cy - earthR * 0.85f), androidx.compose.ui.geometry.Size(earthR * 3.1f, earthR * 1.7f))
        }
        drawCircle(earth, earthR, Offset(cx, cy))
        val dx = sunX - moonX
        val dy = sunY - moonY
        val limb = atan2(dy, dx)
        drawMoonFacingSun(Offset(moonX, moonY), moonR, sample.elongationDeg, limb, moonLit)
        val hour = Tides.lunarHourAngleDeg(longitude, sample.moonLongitudeDeg, sample.epochMillis / 86_400_000.0 + 2440587.5)
        val marker = Math.toRadians(Tides.markerAngleDeg(sample.elongationDeg, hour)).toFloat()
        drawCircle(Color.White, 4f, Offset(cx + earthR * cos(marker), cy - earthR * sin(marker)))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMoonFacingSun(
    c: Offset, r: Float, elongationDeg: Double, limbAngle: Float, lit: Color,
) {
    drawCircle(Color(0xFF2A2A2A), r, c)
    val phase = Astro.normalizeAngle(elongationDeg) / 360.0
    rotate(Math.toDegrees(limbAngle.toDouble()).toFloat(), c) {
        val tx = cos(2 * PI * phase).toFloat()
        val side = if (phase < 0.5) 1f else -1f
        if (phase > 0.02 && phase < 0.98) {
            val path = Path()
            val n = 32
            for (i in 0..n) {
                val t = -PI / 2 + PI * i / n
                val x = c.x + side * r * cos(t).toFloat()
                val y = c.y + r * sin(t).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            for (i in 0..n) {
                val t = PI / 2 - PI * i / n
                path.lineTo(c.x + side * tx * r * cos(t).toFloat(), c.y + r * sin(t).toFloat())
            }
            path.close()
            drawPath(path, lit)
        } else if (phase <= 0.02 || phase >= 0.98) {
            // new moon: dark disc already drawn
        } else {
            drawCircle(lit, r, c)
        }
        if (kotlin.math.abs(phase - 0.5) < 0.03) drawCircle(lit, r, c)
    }
}

@Composable
private fun TideChart(report: Tides.Report, fraction: Float) {
    val accent = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(72.dp).padding(vertical = 4.dp)) {
        val samples = report.samples
        if (samples.size < 2) return@Canvas
        val minA = samples.minOf { it.amplitude }
        val maxA = samples.maxOf { it.amplitude }.coerceAtLeast(minA + 0.01)
        val path = Path()
        samples.forEachIndexed { i, s ->
            val x = size.width * i / (samples.size - 1)
            val y = size.height - ((s.amplitude - minA) / (maxA - minA) * size.height).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, accent, style = Stroke(2.dp.toPx()))
        val x = size.width * fraction
        drawLine(Color.White.copy(alpha = 0.7f), Offset(x, 0f), Offset(x, size.height), 2f)
    }
}

@Composable
fun RadiantCard(s: Snapshot) {
    val report = remember(s.timestamp.toLocalDate()) { MeteorShowers.report(s.timestamp.toLocalDate()) }
    var selected by remember { mutableStateOf(report.highlightId) }
    var paused by remember { mutableStateOf(false) }
    val shower = report.showers.first { it.id == selected }
    val ctx = LocalContext.current
    DashCard(stringResource(R.string.rad_card)) {
        RadiantSky(shower, paused)
        TextButton(onClick = { paused = !paused }) {
            Text(stringResource(if (paused) R.string.rad_resume else R.string.rad_pause))
        }
        Text(stringResource(R.string.rad_sketch), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(Loc.eventName(ctx, SkyEvents.upcoming(s.timestamp.toLocalDate(), 40).firstOrNull { it.key == shower.id }
            ?: SkyEvents.meteorShowers(s.timestamp.toLocalDate()).first { it.key == shower.id }),
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(statusLabel(shower.status), color = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.rad_peak, shower.peakDate))
        Text(stringResource(R.string.rad_window, shower.activeStart, shower.activeEnd))
        Text(stringResource(R.string.sky_radiant, shower.constellation.replace('_', ' ')))
        Text(stringResource(R.string.rad_zhr, shower.zhr))
        Text(stringResource(R.string.rad_speed, shower.velocityKmS))
        Text(stringResource(R.string.rad_parent, shower.parentBody))
        Text(stringResource(R.string.rad_moon_now, shower.moonIlluminationPercent, moonWord(shower.moonRating)))
        Text(stringResource(R.string.rad_moon_peak, shower.peakMoonIlluminationPercent, moonWord(shower.peakMoonRating)))
        val alt = Tonight.radiantAltAz(shower.radiantRaDeg, shower.radiantDecDeg, s.timestamp, s.latitude, s.longitude)
        if (alt.first > 0) Text(stringResource(R.string.tonight_alt, alt.first, compass(alt.second)))
        report.showers.forEach { sh ->
            Row(
                Modifier.fillMaxWidth().clickable { selected = sh.id }.padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(sh.name, fontWeight = if (sh.id == selected) FontWeight.Bold else FontWeight.Normal)
                Text(statusLabel(sh.status), style = MaterialTheme.typography.labelSmall)
            }
        }
        Text(stringResource(R.string.rad_attr), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RadiantSky(shower: MeteorShowers.Shower, paused: Boolean) {
    val meteors = remember(shower.id) { mutableListOf<FloatArray>() }
    var spawnAcc by remember(shower.id) { mutableStateOf(0f) }
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(paused, shower.id) {
        var last = android.os.SystemClock.uptimeMillis()
        while (!paused) {
            delay(16)
            val now = android.os.SystemClock.uptimeMillis()
            val dt = (now - last).coerceAtMost(50).toFloat()
            last = now
            spawnAcc += dt
            val every = maxOf(180.0, 2200.0 / shower.zhr.coerceAtLeast(1).toDouble().pow(0.55)).toFloat()
            var guard = 0
            while (spawnAcc >= every && meteors.size < 16 && guard < 4) {
                spawnAcc -= every
                meteors.add(spawnMeteor(shower))
                guard++
            }
            frame++
        }
    }
    val tall = LocalMaximized.current
    Canvas(Modifier.fillMaxWidth().height(if (tall) 360.dp else 180.dp)) {
        val viewW = size.width
        val viewH = size.height
        drawRect(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(Color(0xFF02030A), Color(0xFF07101C), Color(0xFF0B1424)),
            ),
        )
        val field = radiantField(shower.id, viewW, viewH)
        field.forEach { star ->
            drawCircle(Color.White.copy(alpha = star[3]), star[2], Offset(star[0] * viewW, star[1] * viewH))
        }
        val plot = projectRadiant(shower, viewW, viewH)
        val limit = hypot(viewW, viewH) + 40f
        val alive = meteors.toList()
        alive.forEach { m ->
            val x2 = plot.first.x + cos(m[0]) * m[1]
            val y2 = plot.first.y + sin(m[0]) * m[1]
            val x1 = plot.first.x + cos(m[0]) * (m[1] - m[2])
            val y1 = plot.first.y + sin(m[0]) * (m[1] - m[2])
            drawLine(
                androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(Color.Transparent, if (m[4] > 0.5f) Color(0xFAFFF4DC) else Color(0xEBFFFFFF)),
                    Offset(x1, y1), Offset(x2, y2),
                ),
                Offset(x1, y1), Offset(x2, y2),
                strokeWidth = if (m[4] > 0.5f) 2.2f else 1.15f,
            )
        }
        // Advance streaks using the latest frame so the canvas redraws.
        if (frame >= 0) {
            val dt = 16f
            for (i in meteors.indices.reversed()) {
                meteors[i][1] += meteors[i][3] * dt
                if (meteors[i][1] - meteors[i][2] > limit) meteors.removeAt(i)
            }
        }
        plot.second.forEach { star ->
            val alpha = if (star.third < 1.4f) 1f else if (star.third < 2.4f) 0.92f else 0.78f
            val r = when {
                star.third < 0.2f -> 2.15f
                star.third < 1f -> 1.8f
                star.third < 1.6f -> 1.5f
                star.third < 2.5f -> 1.25f
                else -> 1.05f
            }
            drawCircle(Color.White.copy(alpha = alpha), r, Offset(star.first, star.second))
        }
        drawCircle(Color(0xE0FFFFFF), 6.5f, plot.first, style = Stroke(1f))
        drawCircle(Color.White, 1.5f, plot.first)
        val horizon = Path().apply {
            moveTo(0f, viewH)
            var x = 0f
            while (x <= viewW) {
                val y = viewH * 0.905f - sin(x * 0.012f + 0.5f) * viewH * 0.011f - sin(x * 0.0037f) * viewH * 0.018f
                lineTo(x, y)
                x += 8f
            }
            lineTo(viewW, viewH)
            close()
        }
        drawPath(horizon, Color(0xFF04060C))
    }
}

private fun spawnMeteor(shower: MeteorShowers.Shower): FloatArray {
    val fast = ((shower.velocityKmS) / 70.0).coerceIn(0.0, 1.0).toFloat()
    val fireball = if (kotlin.random.Random.nextFloat() < if (shower.zhr >= 40) 0.09f else 0.045f) 1f else 0f
    val ang = if (kotlin.random.Random.nextFloat() < 0.22f) kotlin.random.Random.nextFloat() * (2 * PI).toFloat()
    else (0.08f + kotlin.random.Random.nextFloat() * 0.84f) * PI.toFloat()
    return floatArrayOf(
        ang,
        8f + kotlin.random.Random.nextFloat() * 20f,
        (if (fireball > 0.5f) 76f else 40f) + (1f - fast) * 28f,
        (0.1f + fast * 0.2f) * if (fireball > 0.5f) 0.8f else 1f,
        fireball,
    )
}

private fun radiantField(id: String, w: Float, h: Float): List<FloatArray> {
    var hash = 2166136261u
    id.forEach { ch ->
        hash = hash xor ch.code.toUInt()
        hash *= 16777619u
    }
    var a = hash.toInt()
    fun rand(): Float {
        a = a + 0x6D2B79F5
        var t = (a xor (a ushr 15)) * (1 or a)
        t = (t + ((t xor (t ushr 7)) * (61 or t))) xor t
        return ((t xor (t ushr 14)).toUInt().toLong()) / 4294967296f
    }
    val count = ((w * h) / 2600f).toInt().coerceIn(90, 380)
    return List(count) {
        val r = if (rand() < 0.08f) 1.15f else if (rand() < 0.3f) 0.8f else 0.45f
        floatArrayOf(rand(), rand() * 0.86f, r, 0.25f + rand() * 0.65f)
    }
}

private fun projectRadiant(shower: MeteorShowers.Shower, viewW: Float, viewH: Float): Pair<Offset, List<Triple<Float, Float, Float>>> {
    val centerDec = (shower.radiantDecDeg - 16).coerceIn(-68.0, 68.0)
    val centerRa = shower.radiantRaDeg
    fun tangent(ra: Double, dec: Double): Pair<Double, Double>? {
        val a = Math.toRadians(ra); val d = Math.toRadians(dec)
        val a0 = Math.toRadians(centerRa); val d0 = Math.toRadians(centerDec)
        val cosc = sin(d0) * sin(d) + cos(d0) * cos(d) * cos(a - a0)
        if (cosc <= 0.08) return null
        return cos(d) * sin(a - a0) / cosc to (cos(d0) * sin(d) - sin(d0) * cos(d) * cos(a - a0)) / cosc
    }
    val stars = shower.guideStars.mapNotNull { star ->
        tangent(star.raDeg, star.decDeg)?.let { Triple(star.name, star.magnitude.toFloat(), it) }
    }
    val radiantT = tangent(shower.radiantRaDeg, shower.radiantDecDeg) ?: (0.0 to 0.0)
    var maxX = maxOf(0.18, abs(radiantT.first))
    var maxY = maxOf(0.18, abs(radiantT.second))
    stars.forEach {
        maxX = maxOf(maxX, abs(it.third.first)); maxY = maxOf(maxY, abs(it.third.second))
    }
    val scale = minOf((viewW * 0.5f - 28f) / maxX.toFloat(), (viewH * 0.34f) / maxY.toFloat())
    fun place(t: Pair<Double, Double>) = Offset(viewW * 0.5f + t.first.toFloat() * scale, viewH * 0.5f - t.second.toFloat() * scale)
    return place(radiantT) to stars.map {
        val p = place(it.third)
        Triple(p.x, p.y, it.second)
    }
}

@Composable
fun TonightCard(s: Snapshot) {
    val report = remember(s.timestamp, s.latitude, s.longitude) { Tonight.report(s.timestamp, s.latitude, s.longitude) }
    var more by remember { mutableStateOf(false) }
    val shown = if (more) report.bodies else report.bodies.take(5)
    DashCard(stringResource(R.string.card_tonight)) {
        Text(stringResource(R.string.tonight_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TonightSky(report)
        shown.forEach { b ->
            val where = if (b.altitudeDeg > 0) stringResource(R.string.tonight_alt, b.altitudeDeg, compass(b.azimuthDeg))
            else stringResource(R.string.tonight_below)
            KV(Labels.planet(LocalContext.current, b.name), where)
        }
        TextButton(onClick = { more = !more }) { Text(stringResource(if (more) R.string.tonight_less else R.string.tonight_more)) }
        KV("Moon", if (report.moon.altitudeDeg > 0) stringResource(R.string.tonight_alt, report.moon.altitudeDeg, compass(report.moon.azimuthDeg))
        else stringResource(R.string.tonight_below))
    }
}

@Composable
private fun TonightSky(report: Tonight.Report) {
    Canvas(Modifier.fillMaxWidth().height(90.dp)) {
        drawRect(if (report.dark) Color(0xFF050814) else Color(0xFF1B3A4B))
        (report.bodies + report.moon).forEach { b ->
            if (b.altitudeDeg > -5) {
                val x = (b.azimuthDeg / 360.0).toFloat() * size.width
                val y = size.height - ((b.altitudeDeg + 5) / 95.0).toFloat() * size.height
                drawCircle(if (b.name == "Moon") Color(0xFFEDE6CC) else Color(0xFFFFF59D), 4f, Offset(x, y))
            }
        }
    }
}

@Composable
fun OrreryBlock(s: Snapshot, u: Units) {
    var play by remember { mutableStateOf(false) }
    var inner by remember { mutableStateOf(false) }
    var angled by remember { mutableStateOf(true) }
    var days by remember { mutableFloatStateOf(0f) }
    var speed by remember { mutableIntStateOf(7) }
    LaunchedEffect(play, speed) {
        while (play) {
            delay(1000)
            days += speed
        }
    }
    val whenAt = s.timestamp.plusDays(days.toLong())
    DashCard(stringResource(R.string.card_solar_motion)) {
        OrreryStage(whenAt, inner, angled)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(play, { play = !play }, { Text(stringResource(if (play) R.string.orrery_pause else R.string.orrery_play)) })
            FilterChip(speed == 1, { speed = 1 }, { Text(stringResource(R.string.orrery_day)) })
            FilterChip(speed == 7, { speed = 7 }, { Text(stringResource(R.string.orrery_week)) })
            FilterChip(speed == 30, { speed = 30 }, { Text(stringResource(R.string.orrery_month)) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(inner, { inner = true }, { Text(stringResource(R.string.orrery_inner)) })
            FilterChip(!inner, { inner = false }, { Text(stringResource(R.string.orrery_full)) })
            FilterChip(angled, { angled = true }, { Text(stringResource(R.string.orrery_angled)) })
            FilterChip(!angled, { angled = false }, { Text(stringResource(R.string.orrery_top)) })
            TextButton(onClick = { days = 0f; play = false }) { Text(stringResource(R.string.orrery_today)) }
        }
        Slider(days, { days = it }, valueRange = -180f..180f)
        KV(stringResource(R.string.col_sun_from), stringResource(R.string.col_distance), stringResource(R.string.col_light), header = true)
        val snap = Astro.compute(whenAt, s.latitude, s.longitude)
        snap.heliocentricAu.forEach { (p, au) -> KV(Labels.planet(LocalContext.current, p), distAu(au, u), snap.lightTimes[p]) }
    }
}

@Composable
private fun OrreryCanvas(whenAt: ZonedDateTime, inner: Boolean, angled: Boolean) {
    val planets = listOf(
        Astro.MERCURY, Astro.VENUS, Astro.EARTH, Astro.MARS, Astro.JUPITER,
        Astro.SATURN, Astro.URANUS, Astro.NEPTUNE, Astro.PLUTO,
    )
    val colors = listOf(
        Color(0xFFB0BEC5), Color(0xFFFFCC80), Color(0xFF4FC3F7), Color(0xFFE57373),
        Color(0xFFFFB74D), Color(0xFFFFE082), Color(0xFF80DEEA), Color(0xFF90CAF9), Color(0xFFBCAAA4),
    )
    Canvas(Modifier.fillMaxWidth().height(220.dp)) {
        drawRect(Color(0xFF050814))
        val cx = size.width / 2
        val cy = size.height / 2
        val maxAu = if (inner) 1.8 else 32.0
        val scale = (min(size.width, size.height) * 0.42f) / maxAu.toFloat()
        drawCircle(Color(0xFFFFD54F), 8f, Offset(cx, cy))
        planets.forEachIndexed { i, p ->
            val pos = p.heliocentricPosition(whenAt)
            val x = pos[0]
            val y = if (angled) pos[1] * 0.55 - pos[2] * 0.35 else pos[1]
            if (hypot(x, y) <= maxAu * 1.05) {
                drawCircle(colors[i], 4.5f, Offset(cx + (x * scale).toFloat(), cy - (y * scale).toFloat()))
            }
        }
    }
}

@Composable
fun SpaceWeatherCard(s: Snapshot, sky: SkyFeeds.SkyLive) {
    val w = sky.weather
    val kp = if (w.kp >= 0) w.kp else s.live.kp
    DashCard(stringResource(R.string.swx_title)) {
        Text(
            if (kp < 0) "—" else "Kp %.2f · G%d".format(kp, w.gScale),
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            color = if (kp >= 5) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        KpBars(w.bars)
        KV(stringResource(R.string.swx_bz), if (w.bz.isFinite()) "%.1f nT".format(w.bz) else "—")
        KV(stringResource(R.string.swx_speed), if (w.speed.isFinite()) "%.0f km/s".format(w.speed) else "—")
        KV(stringResource(R.string.swx_density), if (w.density.isFinite()) "%.1f p/cm³".format(w.density) else "—")
        Text(stringResource(R.string.swx_attr), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun KpBars(bars: List<SkyFeeds.KpBar>) {
    Canvas(Modifier.fillMaxWidth().height(56.dp)) {
        if (bars.isEmpty()) return@Canvas
        val w = size.width / bars.size
        bars.forEachIndexed { i, b ->
            val h = (b.kp / 9.0).toFloat() * size.height
            val color = when {
                b.kp >= 5 -> Color(0xFFE53935)
                b.forecast -> Color(0xFF90CAF9)
                else -> Color(0xFF66BB6A)
            }
            drawRect(color, Offset(i * w + 1f, size.height - h), androidx.compose.ui.geometry.Size(w - 2f, h))
        }
    }
}

@Composable
fun SolarActivityCard(sky: SkyFeeds.SkyLive) {
    val sol = sky.solar
    if (sol.flareClass == "—" && sol.spark.isEmpty()) return
    DashCard(stringResource(R.string.sol_title)) {
        KV(stringResource(R.string.sol_current), sol.flareClass)
        if (sol.peakClass != "—") Text(stringResource(R.string.sol_peak, sol.peakClass))
        Spark(sol.spark)
        if (sol.sunspots.isFinite()) Text(stringResource(R.string.sol_sunspots, sol.sunspots))
        Text(stringResource(R.string.sol_attr), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Spark(values: List<Double>) {
    Canvas(Modifier.fillMaxWidth().height(48.dp)) {
        if (values.size < 2) return@Canvas
        val logs = values.map { kotlin.math.ln(max(it, 1e-9)) }
        val lo = logs.min()
        val hi = logs.max().coerceAtLeast(lo + 0.01)
        val path = Path()
        logs.forEachIndexed { i, v ->
            val x = size.width * i / (logs.size - 1)
            val y = size.height - ((v - lo) / (hi - lo) * size.height).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, Color(0xFFFFB74D), style = Stroke(2.dp.toPx()))
    }
}

@Composable
fun PassesCard(s: Snapshot, sky: SkyFeeds.SkyLive) {
    if (sky.elements.isEmpty()) return
    val now = System.currentTimeMillis()
    val passes = sky.elements.flatMap { Orbit.passes(it, s.latitude, s.longitude, now) }
        .sortedBy { it.startMs }.take(8)
    val zone = ZoneId.systemDefault()
    DashCard(stringResource(R.string.card_passes)) {
        Text(stringResource(R.string.passes_calculated), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SkyDome(s, sky)
        GroundMap(sky.elements, s)
        if (passes.isEmpty()) Text(stringResource(R.string.passes_empty))
        passes.forEach { p ->
            val t = Instant.ofEpochMilli(p.startMs).atZone(zone).format(DateTimeFormatter.ofPattern("d MMM HH:mm"))
            KV(p.name, t)
            Text(stringResource(R.string.passes_peak, p.peakAltitudeDeg, compass(p.peakAzimuthDeg)),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(stringResource(R.string.passes_attr), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun GroundMap(elements: List<Orbit.Elements>, s: Snapshot) {
    val now = System.currentTimeMillis()
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        drawRect(Color(0xFF071526))
        fun xy(lat: Double, lon: Double) = Offset(
            ((lon + 180) / 360.0).toFloat() * size.width,
            ((90 - lat) / 180.0).toFloat() * size.height,
        )
        drawCircle(Color.White, 4f, xy(s.latitude, s.longitude))
        val colors = listOf(Color(0xFF4FC3F7), Color(0xFFFF8A65), Color(0xFFCE93D8))
        elements.forEachIndexed { i, el ->
            val path = Path()
            for (m in 0..90) {
                val f = Orbit.fix(el, now + m * 60_000L)
                val p = xy(f.latitudeDeg, f.longitudeDeg)
                if (m == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            drawPath(path, colors[i % colors.size], style = Stroke(2f))
            val here = Orbit.fix(el, now)
            drawCircle(colors[i % colors.size], 5f, xy(here.latitudeDeg, here.longitudeDeg))
        }
    }
}

@Composable
fun LaunchesCard(sky: SkyFeeds.SkyLive) {
    if (sky.launches.isEmpty()) return
    DashCard(stringResource(R.string.card_launches)) {
        sky.nextCrewed?.let {
            Text(stringResource(R.string.launch_next_crew), style = MaterialTheme.typography.labelSmall)
            Text("${it.name} · ${it.net.take(16).replace('T', ' ')}", fontWeight = FontWeight.Medium)
        }
        sky.launches.take(8).forEach { l ->
            Column(Modifier.padding(bottom = 6.dp)) {
                Text(l.name, fontWeight = FontWeight.Medium)
                Text("${l.provider} · ${l.rocket} · ${l.net.take(16).replace('T', ' ')}",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(stringResource(R.string.launch_attr), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun AsteroidsCard(sky: SkyFeeds.SkyLive) {
    if (sky.approaches.isEmpty()) return
    DashCard(stringResource(R.string.card_asteroids)) {
        EncounterGlobe(sky.approaches)
        sky.approaches.forEach { a ->
            KV(a.name, stringResource(R.string.ast_ld, a.lunarDistances))
            Text(a.time.take(16).replace('T', ' '), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(stringResource(R.string.ast_note), style = MaterialTheme.typography.labelSmall)
        Text(stringResource(R.string.ast_attr), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun CometsCard(sky: SkyFeeds.SkyLive) {
    if (sky.comets.isEmpty()) return
    DashCard(stringResource(R.string.card_comets)) {
        sky.comets.forEach { c ->
            KV(c.name, stringResource(R.string.comet_mag, c.magnitude, c.eventDate))
        }
        Text(stringResource(R.string.comet_attr), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun DashboardFooter() {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.footer_orbitly), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.footer_snap),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable {
                    ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://snapcraft.io/orbitly")))
                },
            )
            Column(
                Modifier.clickable {
                    ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/jamieharwood/orbitly-ha-integration")))
                },
            ) {
                Text(stringResource(R.string.footer_hacs_kicker), style = MaterialTheme.typography.labelSmall)
                Text(stringResource(R.string.footer_hacs), fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun formatIso(iso: String, zone: ZoneId) =
    Instant.parse(iso).atZone(zone).format(DateTimeFormatter.ofPattern("d MMM HH:mm"))

private fun phaseNameFromKey(key: String) = when (key) {
    "phase_new_moon" -> "New Moon"
    "phase_waxing_crescent" -> "Waxing Crescent"
    "phase_first_quarter" -> "First Quarter"
    "phase_waxing_gibbous" -> "Waxing Gibbous"
    "phase_full_moon" -> "Full Moon"
    "phase_waning_gibbous" -> "Waning Gibbous"
    "phase_last_quarter" -> "Last Quarter"
    else -> "Waning Crescent"
}

private fun tideStateRes(state: String) = when (state) {
    "high" -> R.string.tides_high
    "low" -> R.string.tides_low
    "rising" -> R.string.tides_rising
    else -> R.string.tides_falling
}

@Composable
private fun statusLabel(status: String) = stringResource(
    when (status) {
        MeteorShowers.PEAKING -> R.string.rad_status_peaking
        MeteorShowers.PEAKING_SOON -> R.string.rad_status_peaking_soon
        MeteorShowers.ACTIVE -> R.string.rad_status_active
        else -> R.string.rad_status_upcoming
    },
)

@Composable
private fun moonWord(rating: String) = stringResource(
    when (rating) {
        MeteorShowers.MOON_EXCELLENT -> R.string.moon_excellent
        MeteorShowers.MOON_GOOD -> R.string.moon_good
        MeteorShowers.MOON_FAIR -> R.string.moon_fair
        else -> R.string.moon_poor
    },
)

@Composable
private fun compass(az: Double): String {
    val dirs = listOf(
        R.string.dir_n, R.string.dir_ne, R.string.dir_e, R.string.dir_se,
        R.string.dir_s, R.string.dir_sw, R.string.dir_w, R.string.dir_nw,
    )
    val i = (((az + 22.5) % 360) / 45.0).toInt().coerceIn(0, 7)
    return stringResource(dirs[i])
}
