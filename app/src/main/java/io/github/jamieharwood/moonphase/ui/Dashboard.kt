package io.github.jamieharwood.moonphase.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.AssistChip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import io.github.jamieharwood.moonphase.data.CardLayout
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.jamieharwood.moonphase.Astro
import io.github.jamieharwood.moonphase.Loc
import io.github.jamieharwood.moonphase.R
import io.github.jamieharwood.moonphase.SkyEvents
import io.github.jamieharwood.moonphase.RANGES
import io.github.jamieharwood.moonphase.Snapshot
import io.github.jamieharwood.moonphase.UiState
import io.github.jamieharwood.moonphase.data.METRICS
import io.github.jamieharwood.moonphase.data.Units
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** A Solar System or Deep Space distance stored in AU. Planets use 3 decimals in AU, probes 1. */
fun distAu(au: Double, u: Units, decimals: Int = 3): String = when {
    au <= 0 -> "—"
    u == Units.KM -> "%,.0f km".format(au * Astro.KM_PER_AU)
    u == Units.MI -> "%,.0f mi".format(au * Astro.KM_PER_AU / Astro.KM_PER_MILE)
    else -> "%.${decimals}f AU".format(au)
}

/**
 * A near-Earth distance stored in km (the Moon, orbit altitudes, James Webb). Never shown in
 * AU, where 0.000003 AU means nothing: the AU setting falls back to km.
 */
fun distKm(km: Double, u: Units): String = when {
    km <= 0 -> "—"
    u == Units.MI -> "%,.0f mi".format(km / Astro.KM_PER_MILE)
    else -> "%,.0f km".format(km)
}

private fun num(v: Int) = if (v <= 0) "—" else "%,d".format(v)

/** Moon colour for the illumination figure, phase name, cycle bar and phase strip. */
@Composable
private fun moonColor(): Color = when {
    LocalNightMode.current -> MaterialTheme.colorScheme.primary
    else -> LocalPalette.current?.moon ?: MaterialTheme.colorScheme.primary
}

@Composable
fun Dashboard(
    state: UiState,
    contentPadding: PaddingValues,
    onToggleAscii: () -> Unit,
    onMetric: (Int) -> Unit,
    onRange: (Int) -> Unit,
    onExport: () -> Unit,
    pro: Boolean,
    onUnlock: () -> Unit,
    onReorder: (List<String>) -> Unit = {},
) {
    val s = state.snapshot
    val u = state.settings.units
    val widthDp = LocalConfiguration.current.screenWidthDp
    val minCard = when {
        widthDp >= 1000 -> 300.dp
        widthDp >= 700 -> 320.dp
        else -> 340.dp
    }
    val visible = state.settings.cardOrder.filter { it !in state.settings.hiddenCards }
    val grid = rememberLazyStaggeredGridState()
    var dragId by remember { mutableStateOf<String?>(null) }
    var maximized by remember { mutableStateOf<String?>(null) }
    var infoCard by remember { mutableStateOf<String?>(null) }
    val payload = remember(s, state.sky, state.settings.theme, state.settings.nightMode) {
        runCatching { webPayload(s, state.sky, state.settings.theme, state.settings.nightMode && pro) }
            .getOrElse { WebPayload(emptyMap(), "{}", "{}", "dark", false) }
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalCardChrome provides CardChrome(maximized, { maximized = if (maximized == it) null else it }, { infoCard = it }),
        LocalMaximized provides (maximized != null),
        LocalWebPayload provides payload,
    ) {
    if (maximized != null) {
        androidx.activity.compose.BackHandler { maximized = null }
        Column(Modifier.fillMaxSize().padding(contentPadding).padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { maximized = null }) { Text(stringResource(R.string.src_close)) }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                CardBody(maximized!!, state, s, u, onToggleAscii, onMetric, onRange, onExport, pro, onUnlock)
            }
        }
    } else {
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Adaptive(minCard),
        state = grid,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 12.dp, end = 12.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalItemSpacing = 12.dp,
    ) {
        visible.forEach { id ->
            val span = if (id == "history") StaggeredGridItemSpan.FullLine else StaggeredGridItemSpan.SingleLane
            item(key = id, span = span) {
                Column(
                    Modifier.pointerInput(id, state.settings.cardOrder) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { dragId = id },
                            onDragEnd = { dragId = null },
                            onDragCancel = { dragId = null },
                            onDrag = { change, _ ->
                                change.consume()
                                val info = grid.layoutInfo.visibleItemsInfo
                                val hit = info.minByOrNull { item ->
                                    val cy = item.offset.y + item.size.height / 2f
                                    kotlin.math.abs(cy - change.position.y)
                                }
                                val target = hit?.key as? String
                                if (target != null && target != id) {
                                    onReorder(CardLayout.dropBefore(state.settings.cardOrder, id, target))
                                }
                            },
                        )
                    },
                ) {
                    CardBody(id, state, s, u, onToggleAscii, onMetric, onRange, onExport, pro, onUnlock)
                }
            }
        }
        item(span = StaggeredGridItemSpan.FullLine) { DashboardFooter() }
    }
    }
    }
    infoCard?.let { key ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { infoCard = null },
            title = { Text(stringResource(R.string.src_title)) },
            text = { Text(cardSource(key)) },
            confirmButton = { TextButton(onClick = { infoCard = null }) { Text(stringResource(R.string.src_close)) } },
        )
    }
}

@Composable
private fun CardBody(
    id: String,
    state: UiState,
    s: Snapshot,
    u: Units,
    onToggleAscii: () -> Unit,
    onMetric: (Int) -> Unit,
    onRange: (Int) -> Unit,
    onExport: () -> Unit,
    pro: Boolean,
    onUnlock: () -> Unit,
) {
    androidx.compose.runtime.CompositionLocalProvider(LocalCardKey provides id) {
    when (id) {
        "moon" -> MoonCard(s, u, state.settings.asciiMoon, onToggleAscii)
        "radiant" -> RadiantCard(s)
        "tides" -> TidesCard(s, u)
        "tonight" -> TonightCard(s)
        "solar" -> OrreryBlock(s, u)
        "earth" -> EarthCard(s, u)
        "swx" -> SpaceWeatherCard(s, state.sky)
        "solar-activity" -> SolarActivityCard(state.sky)
        "near" -> NearEarthCard(s, u, state.refreshing, state.sky)
        "passes" -> PassesCard(s, state.sky)
        "deep" -> DeepSpaceCard(s, u)
        "events" -> EventsCard(s)
        "sky" -> if (pro) SkyCalendarCard(s) else LockedCard(stringResource(R.string.card_sky_calendar), stringResource(R.string.pro_calendar_teaser), onUnlock)
        "launches" -> LaunchesCard(state.sky)
        "asteroids" -> AsteroidsCard(state.sky)
        "comets" -> CometsCard(state.sky)
        "history" -> if (!state.settings.historyEnabled) Spacer(Modifier.height(0.dp))
        else if (pro) HistoryCard(state, onMetric, onRange, onExport)
        else LockedCard(stringResource(R.string.card_history), stringResource(R.string.pro_history_teaser), onUnlock)
        else -> Spacer(Modifier.height(0.dp))
    }
    }
}

internal data class CardChrome(
    val maximized: String?,
    val onMaximize: (String) -> Unit,
    val onInfo: (String) -> Unit,
)
internal val LocalCardChrome = androidx.compose.runtime.staticCompositionLocalOf { CardChrome(null, {}, {}) }
internal val LocalCardKey = androidx.compose.runtime.staticCompositionLocalOf { "" }
internal val LocalMaximized = androidx.compose.runtime.staticCompositionLocalOf { false }
internal val LocalWebPayload = androidx.compose.runtime.staticCompositionLocalOf<WebPayload?> { null }

@Composable
internal fun HostedCard(card: String, height: androidx.compose.ui.unit.Dp) {
    val payload = LocalWebPayload.current ?: return
    WebCard(card, payload, height)
}

private fun cardSource(id: String): String = when (id) {
    "moon" -> "Moon phase, illumination, distance, the next new and full moon, and the next moonrise and moonset, from Paul Schlyter's lunar and solar elements."
    "radiant" -> "Active windows, peak dates, zenithal hourly rates, entry speeds, parent bodies and radiant positions from the International Meteor Organization working list. Shower parameters cross-checked with the IAU Meteor Data Center."
    "tides" -> "Relative tidal strength from the equilibrium tide. Lunar and solar forces scale with mass over distance cubed, using Paul Schlyter's lunar and solar elements."
    "tonight" -> "Planets and the Moon for the night ahead, calculated on this device with astronomy-engine."
    "solar" -> "The moving view uses the same JPL Keplerian elements as the distance table."
    "earth" -> "Daylight, sunrise and sunset from the NOAA solar calculator."
    "swx" -> "Planetary Kp, the three-day outlook, solar-wind speed, density and Bz, and the OVATION aurora oval, from NOAA SWPC."
    "solar-activity" -> "GOES X-ray flux and the sunspot number from NOAA SWPC."
    "near" -> "Altitudes of the ISS, Tiangong and Hubble, and Starlink and Kuiper counts, from the TLE catalogue. Station positions use satellite.js."
    "passes" -> "Ground tracks and passes above 10° are calculated on this device with satellite.js, from the latest orbital elements."
    "deep" -> "Voyager 1, Voyager 2 and New Horizons are propagated from JPL Horizons state vectors. James Webb's distance is fetched from JPL Horizons."
    "events" -> "Solstices use average calendar dates. Perihelion and aphelion use the usual early-January and early-July dates."
    "sky" -> "Meteor-shower peaks from the IMO working list. Eclipses through 2030 from the NASA eclipse catalogue."
    "launches" -> "Upcoming launches from Launch Library 2, published by The Space Devs."
    "asteroids" -> "Close approaches from the NASA/JPL CNEOS close-approach API."
    "comets" -> "Bright comets from the Comet Observation Database (COBS)."
    "history" -> "Each point is an Orbitly snapshot of the same calculations as the dashboard cards."
    else -> "Orbitly calculations."
}

@Composable
internal fun DashCard(title: String, action: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    val palette = LocalPalette.current
    Card(
        Modifier.fillMaxWidth(),
        shape = palette?.let { RoundedCornerShape(it.radius) } ?: CardDefaults.shape,
        border = palette?.let { BorderStroke(1.dp, it.border) },
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    color = palette?.accent ?: Color.Unspecified, modifier = Modifier.weight(1f))
                action?.invoke()
                val chrome = LocalCardChrome.current
                val cardKey = LocalCardKey.current
                if (cardKey.isNotEmpty()) {
                    androidx.compose.material3.IconButton(onClick = { chrome.onInfo(cardKey) }, modifier = Modifier.size(36.dp)) {
                        Text("i", fontWeight = FontWeight.Bold)
                    }
                    androidx.compose.material3.IconButton(onClick = { chrome.onMaximize(cardKey) }, modifier = Modifier.size(36.dp)) {
                        Text(if (chrome.maximized == cardKey) "⤡" else "⤢")
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            content()
        }
    }
}

@Composable
internal fun KV(key: String, value: String, extra: String? = null, header: Boolean = false, highlight: Boolean = false) {
    val keyStyle = if (header) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium
    Row(Modifier.fillMaxWidth()) {
        Text(key, style = keyStyle, modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (header) FontWeight.Bold else null)
        Text(value, style = keyStyle, textAlign = TextAlign.End,
            fontWeight = if (header || highlight) FontWeight.Bold else null,
            color = if (highlight) MaterialTheme.colorScheme.error
            else if (header) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
        if (extra != null) {
            Text(extra, style = keyStyle, textAlign = TextAlign.End, modifier = Modifier.width(80.dp),
                color = if (header) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (header) FontWeight.Bold else null)
        }
    }
}

/** "24 Dec · in 26 days", "25 Dec · tomorrow" or "Tonight", in the device's time zone. */
private fun moonDate(ctx: android.content.Context, at: ZonedDateTime, now: ZonedDateTime): String {
    val zone = ZoneId.systemDefault()
    val days = Math.round(Duration.between(now, at).seconds / 86_400.0)
    if (days <= 0) return ctx.getString(R.string.stat_tonight)
    val date = at.withZoneSameInstant(zone).format(DateTimeFormatter.ofPattern("d MMM"))
    return "$date · ${Loc.daysText(ctx, days)}"
}

/** Phase strip, New → Full → New, as Moon − Sun longitude fractions. */
private val PHASE_STRIP = List(8) { it / 8.0 }
private val STRIP_INDEX = listOf(
    "New Moon", "Waxing Crescent", "First Quarter", "Waxing Gibbous",
    "Full Moon", "Waning Gibbous", "Last Quarter", "Waning Crescent",
)

@Composable
private fun MoonCard(s: Snapshot, u: Units, ascii: Boolean, onToggle: () -> Unit) {
    val ctx = LocalContext.current
    val moon = moonColor()
    DashCard(stringResource(R.string.card_moon), action = {
        FilterChip(selected = ascii, onClick = onToggle, label = { Text("ASCII") })
    }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            if (ascii) {
                Text(s.moonAscii.joinToString("\n"), fontFamily = FontFamily.Monospace, fontSize = 15.sp,
                    modifier = Modifier.padding(vertical = 24.dp))
            } else {
                HostedCard("moon", 240.dp)
            }
        }
        Text("${s.moonIlluminationPercent}%", style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.ExtraBold, color = moon, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text(stringResource(R.string.moon_illuminated).uppercase(), style = MaterialTheme.typography.labelSmall,
            letterSpacing = 2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text(Loc.phaseName(ctx, s.moonPhaseName), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            color = moon, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        val badges = moonBadges(s)
        if (badges.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                badges.forEach { id ->
                    AssistChip(onClick = {}, label = { Text(stringResource(id)) }, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        KV(stringResource(R.string.moon_lunar_cycle),
            stringResource(R.string.moon_cycle_day, s.moonAgeDays, "%.1f".format(Astro.SYNODIC_MONTH)))
        LinearProgressIndicator(
            progress = { (s.moonAgeDays / Astro.SYNODIC_MONTH).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = moon, trackColor = MaterialTheme.colorScheme.outlineVariant, gapSize = 0.dp, drawStopIndicator = {},
        )
        val current = STRIP_INDEX.indexOf(s.moonPhaseName)
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            PHASE_STRIP.forEachIndexed { i, f -> PhaseIcon(f, i == current, moon) }
        }
        KV(stringResource(R.string.moon_next_new), moonDate(ctx, s.nextNewMoon, s.timestamp))
        KV(stringResource(R.string.moon_next_full), moonDate(ctx, s.nextFullMoon, s.timestamp))
        KV(stringResource(R.string.stat_distance), distKm(s.moonDistanceKm, u))
        val zone = ZoneId.systemDefault()
        KV(stringResource(R.string.stat_moonrise), Astro.formatMoonEvent(s.moonrise, s.timestamp, zone))
        KV(stringResource(R.string.stat_moonset), Astro.formatMoonEvent(s.moonset, s.timestamp, zone))
    }
}

/** One small moon in the lunar-cycle strip; [current] gets a ring. Waxing lights the right limb. */
@Composable
private fun PhaseIcon(phase: Double, current: Boolean, lit: Color) {
    val dark = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
    val ring = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(26.dp)) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = size.minDimension * 0.31f
        drawCircle(dark, r, c)
        when {
            abs(phase - 0.5) < 1e-6 -> drawCircle(lit, r, c)
            phase > 1e-6 -> {
                val tx = cos(2 * PI * phase).toFloat()
                val side = if (phase < 0.5) 1f else -1f
                val path = Path()
                val n = 32
                for (i in 0..n) { // limb, top -> bottom on the lit side
                    val t = -PI / 2 + PI * i / n
                    val x = c.x + side * r * cos(t).toFloat()
                    val y = c.y + r * sin(t).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                for (i in 0..n) { // terminator, bottom -> top
                    val t = PI / 2 - PI * i / n
                    path.lineTo(c.x + side * tx * r * cos(t).toFloat(), c.y + r * sin(t).toFloat())
                }
                path.close()
                drawPath(path, lit)
            }
        }
        if (current) drawCircle(ring, size.minDimension * 0.44f, c, style = Stroke(1.5.dp.toPx()))
    }
}

@Composable
private fun SolarCard(s: Snapshot, u: Units) = DashCard(stringResource(R.string.card_solar)) {
    val ctx = LocalContext.current
    KV(stringResource(R.string.col_sun_from), stringResource(R.string.col_distance), stringResource(R.string.col_light), header = true)
    s.heliocentricAu.forEach { (p, au) -> KV(Labels.planet(ctx, p), distAu(au, u), s.lightTimes[p]) }
}

@Composable
private fun EarthCard(s: Snapshot, u: Units) = DashCard(stringResource(R.string.card_earth)) {
    val kp = s.live.kp
    val ctx = LocalContext.current
    if (u == Units.MI) {
        KV(stringResource(R.string.earth_orbital_speed), "%.2f mi/s".format(s.earthSpeedKmPerSec / Astro.KM_PER_MILE))
        KV(stringResource(R.string.earth_speed), "%,.0f mph".format(s.earthSpeedKmPerHour / Astro.KM_PER_MILE))
    } else {
        KV(stringResource(R.string.earth_orbital_speed), "%.2f km/s".format(s.earthSpeedKmPerSec))
        KV(stringResource(R.string.earth_speed), "%,.0f km/h".format(s.earthSpeedKmPerHour))
    }
    KV(stringResource(R.string.earth_daylight), "%.2f h".format(s.daylightHours))
    KV(stringResource(R.string.earth_sunrise), s.sunriseTime)
    KV(stringResource(R.string.earth_sunset), s.sunsetTime)
    KV(stringResource(R.string.earth_axial_tilt), "%.3f°".format(s.earthAxialTiltDegrees))
    KV(stringResource(R.string.earth_aurora_kp), if (kp < 0) "—" else "%.2f (%s)".format(kp, Loc.kpActivity(ctx, kp)), highlight = kp >= 5)
    KV(stringResource(R.string.earth_location), "%.4f°, %.4f°".format(s.latitude, s.longitude))
}

/** Stations and telescopes, satellite constellations and the people in space. */
@Composable
private fun NearEarthCard(s: Snapshot, u: Units, loading: Boolean, sky: io.github.jamieharwood.moonphase.data.SkyFeeds.SkyLive) = DashCard(stringResource(R.string.card_near)) {
    val l = s.live
    HostedCard("near", 340.dp)
    KV(stringResource(R.string.near_stations), stringResource(R.string.near_altitude), header = true)
    KV("ISS", distKm(l.issAltitudeKm, u))
    KV("Tiangong", distKm(l.tiangongAltitudeKm, u))
    KV("Hubble", distKm(l.hubbleAltitudeKm, u))
    Spacer(Modifier.height(4.dp))
    KV(stringResource(R.string.near_constellations), stringResource(R.string.near_satellites), header = true)
    KV("Starlink", num(l.starlink))
    KV(stringResource(R.string.leo_kuiper), num(l.kuiper))
    if (l.totalInOrbit > 0) KV(stringResource(R.string.leo_total), num(l.totalInOrbit))
    Spacer(Modifier.height(4.dp))
    KV(stringResource(R.string.near_people), num(l.peopleInSpace), header = true)
    if (l.crafts.isEmpty()) {
        Text(stringResource(if (loading) R.string.waiting_live else R.string.unavailable), style = MaterialTheme.typography.bodyMedium)
    } else {
        l.crafts.forEach { (c, n) -> KV(c, n.toString()) }
    }
    if (l.issCrew > 0) {
        Text(pluralStringResource(R.plurals.near_iss_note, l.issCrew, l.issCrew), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    sky.nextCrewed?.let {
        Text(stringResource(R.string.launch_next_crew), style = MaterialTheme.typography.labelSmall)
        Text("${it.name} · ${it.net.take(16).replace('T', ' ')}", style = MaterialTheme.typography.bodyMedium)
    }
    if (loading) Text(stringResource(R.string.fetching_live), style = MaterialTheme.typography.labelSmall)
}

/** Distances from Earth. James Webb is live from JPL Horizons; the probes are calculated. */
@Composable
private fun DeepSpaceCard(s: Snapshot, u: Units) = DashCard(stringResource(R.string.card_deep)) {
    KV("James Webb (L2)", distKm(s.live.jwstKm, u))
    KV("Voyager 1", distAu(s.voyager1DistanceAu, u, 1))
    KV("Voyager 2", distAu(s.voyager2DistanceAu, u, 1))
    KV("New Horizons", distAu(s.newHorizonsDistanceAu, u, 1))
}

/** Solstices, perihelion and aphelion, soonest first (the full moon is on the Moon card). */
@Composable
private fun EventsCard(s: Snapshot) = DashCard(stringResource(R.string.card_events)) {
    val ctx = LocalContext.current
    listOf(
        R.string.ev_summer_solstice to s.daysUntilSummerSolstice,
        R.string.ev_winter_solstice to s.daysUntilWinterSolstice,
        R.string.ev_perihelion to s.daysUntilPerihelion,
        R.string.ev_aphelion to s.daysUntilAphelion,
    ).sortedBy { it.second }.forEach { (n, d) ->
        KV(stringResource(n), Loc.daysCount(ctx, d))
    }
}

@Composable
private fun SkyCalendarCard(s: Snapshot) = DashCard(stringResource(R.string.card_sky_calendar)) {
    val ctx = LocalContext.current
    val today = s.timestamp.toLocalDate()
    SkyEvents.upcoming(today, 8).forEach { e ->
        Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            KV("${e.icon} ${Loc.eventName(ctx, e)}", "${e.date.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy"))} · ${Loc.daysText(ctx, e.daysFrom(today))}")
            Text(Loc.eventDetail(ctx, e), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            e.radiantConstellation?.let {
                Text(stringResource(R.string.sky_radiant, it.replace('_', ' ')), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            e.bestViewingHint?.let { hint ->
                val res = when (hint) {
                    "pre_dawn" -> R.string.sky_hint_pre_dawn
                    "after_midnight" -> R.string.sky_hint_after_midnight
                    "evening" -> R.string.sky_hint_evening
                    "all_night" -> R.string.sky_hint_all_night
                    "pre_dawn_south" -> R.string.sky_hint_pre_dawn_south
                    else -> null
                }
                if (res != null) Text(stringResource(res), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun HistoryCard(state: UiState, onMetric: (Int) -> Unit, onRange: (Int) -> Unit, onExport: () -> Unit) =
    DashCard(stringResource(R.string.card_history), action = { TextButton(onClick = onExport) { Text("↓ CSV") } }) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val ctx = LocalContext.current
            Picker(METRICS.map { Labels.metric(ctx, it) }, state.metricIndex, onMetric, Modifier.weight(1f))
            Picker(
                RANGES.map { r -> r.first?.let { d -> ctx.getString(R.string.range_days, d) } ?: ctx.getString(R.string.range_all) },
                state.rangeIndex, onRange,
            )
        }
        HistoryChart(state.points, emptyText = stringResource(R.string.history_no_data))
        Text(stringResource(R.string.history_points, state.points.size, state.stored),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

@Composable
private fun moonBadges(s: Snapshot): List<Int> {
    val km = s.moonDistanceKm
    if (km <= 0) return emptyList()
    val full = s.moonPhaseName.equals("Full Moon", ignoreCase = true)
    val nearPerigee = km <= 370_400
    val nearApogee = km >= 404_000
    return buildList {
        if (full && nearPerigee) add(R.string.moon_badge_supermoon)
        if (nearPerigee) add(R.string.moon_badge_perigee)
        else if (nearApogee) add(R.string.moon_badge_apogee)
    }
}

fun cardTitle(id: String): Int = when (id) {
    "moon" -> R.string.card_moon
    "radiant" -> R.string.rad_card
    "tides" -> R.string.card_tides
    "tonight" -> R.string.card_tonight
    "solar" -> R.string.card_solar_motion
    "earth" -> R.string.card_earth
    "swx" -> R.string.swx_title
    "solar-activity" -> R.string.sol_title
    "near" -> R.string.card_near
    "passes" -> R.string.card_passes
    "deep" -> R.string.card_deep
    "events" -> R.string.card_events
    "sky" -> R.string.card_sky_calendar
    "launches" -> R.string.card_launches
    "asteroids" -> R.string.card_asteroids
    "comets" -> R.string.card_comets
    "history" -> R.string.card_history
    else -> R.string.app_name
}

@Composable
fun Picker(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        OutlinedButton(onClick = { open = true }) { Text(options[selected], maxLines = 1) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { i, o ->
                DropdownMenuItem(text = { Text(o) }, onClick = { open = false; onSelect(i) })
            }
        }
    }
}
