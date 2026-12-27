package io.github.jamieharwood.moonphase.ui

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.jamieharwood.moonphase.MeteorShowers
import io.github.jamieharwood.moonphase.Snapshot
import io.github.jamieharwood.moonphase.Tides
import io.github.jamieharwood.moonphase.data.SkyFeeds
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/** Hosts the web app's own canvas renderer for one card. */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun WebCard(card: String, payload: WebPayload, height: Dp) {
    val maximized = LocalMaximized.current
    val screenH = LocalConfiguration.current.screenHeightDp.dp
    val tall = if (maximized) (screenH * 0.82f).coerceAtLeast(height) else height
    val key = remember(card, payload) { payload }
    AndroidView(
        modifier = Modifier.fillMaxWidth().height(tall),
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                        assetResponse(view, request)
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                        android.util.Log.d("OrbitlyWeb", "${message.messageLevel()} ${message.sourceId()}:${message.lineNumber()} ${message.message()}")
                        return true
                    }
                }
                setOnTouchListener { view, event ->
                    if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
                        view.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    false
                }
                addJavascriptInterface(key.bridge(), "OrbitlyBridge")
                tag = stamp(card, key, maximized)
                loadUrl(pageUrl(card, maximized))
            }
        },
        update = { view ->
            val next = stamp(card, key, maximized)
            if (view.tag != next) {
                view.tag = next
                view.removeJavascriptInterface("OrbitlyBridge")
                view.addJavascriptInterface(key.bridge(), "OrbitlyBridge")
                view.loadUrl(pageUrl(card, maximized))
            }
        },
    )
}

/** Serves bundled renderers over https so targetSdk 36 WebView file rules cannot block scripts. */
private fun assetResponse(view: WebView, request: WebResourceRequest): WebResourceResponse? {
    val url = request.url
    if (url.host != "appassets.androidplatform.net") return null
    val path = url.path?.removePrefix("/assets/") ?: return null
    if (path.contains("..")) return null
    val mime = when {
        path.endsWith(".js") -> "application/javascript"
        path.endsWith(".css") -> "text/css"
        path.endsWith(".html") -> "text/html"
        path.endsWith(".json") -> "application/json"
        else -> "application/octet-stream"
    }
    return try {
        WebResourceResponse(mime, "utf-8", view.context.assets.open(path))
    } catch (_: Exception) {
        null
    }
}

private fun stamp(card: String, payload: WebPayload, maximized: Boolean) = "$card:${System.identityHashCode(payload)}:$maximized"

private fun pageUrl(card: String, maximized: Boolean) =
    "https://appassets.androidplatform.net/assets/orbitly/host.html?card=$card&max=${if (maximized) 1 else 0}"

class WebPayload(
    private val apis: Map<String, String>,
    private val moon: String,
    private val location: String,
    private val theme: String,
    private val night: Boolean,
) {
    fun bridge() = Bridge(apis, moon, location, theme, night)

    class Bridge(
        private val apis: Map<String, String>,
        private val moon: String,
        private val location: String,
        private val theme: String,
        private val night: Boolean,
    ) {
        @JavascriptInterface fun api(path: String): String {
            val clean = path.substringBefore('?')
            return apis[clean] ?: apis.entries.firstOrNull { path.startsWith(it.key) }?.value ?: ""
        }
        @JavascriptInterface fun moonJson(): String = moon
        @JavascriptInterface fun locationJson(): String = location
        @JavascriptInterface fun theme(): String = theme
        @JavascriptInterface fun night(): String = if (night) "on" else "off"
    }
}

fun webPayload(
    snapshot: Snapshot,
    sky: SkyFeeds.SkyLive,
    theme: String,
    night: Boolean,
): WebPayload {
    val tides = Tides.report(snapshot.timestamp)
    val showers = MeteorShowers.report(snapshot.timestamp.toLocalDate())
    return WebPayload(
        apis = mapOf(
            "/api/tides" to tidesJson(tides),
            "/api/meteor-showers" to showersJson(showers),
            "/api/satellites/elements" to elementsJson(sky),
            "/api/asteroids" to asteroidsJson(sky),
            "/api/space-weather" to weatherJson(sky),
            "/api/solar-activity" to solarJson(sky),
            "/api/aurora/oval" to """{"data":{"coordinates":[]}}""",
            "/api/sky-events" to "[]",
        ),
        moon = JSONObject()
            .put("moonIlluminationPercent", snapshot.moonIlluminationPercent)
            .put("moonAgeDays", snapshot.moonAgeDays)
            .put("moonPhaseName", snapshot.moonPhaseName)
            .toString(),
        location = JSONObject()
            .put("lat", snapshot.latitude)
            .put("lon", snapshot.longitude)
            .put("source", "manual")
            .put("savedAt", Instant.now().toString())
            .toString(),
        theme = if (theme == "light") "light" else "dark",
        night = night,
    )
}

private fun sampleJson(s: Tides.Sample) = JSONObject()
    .put("offsetDays", s.offsetDays)
    .put("epochMillis", s.epochMillis)
    .put("elongationDeg", s.elongationDeg)
    .put("moonDistanceKm", s.moonDistanceKm)
    .put("sunDistanceKm", s.sunDistanceKm)
    .put("illuminated", s.illuminated)
    .put("lunarForce", s.lunarForce)
    .put("solarForce", s.solarForce)
    .put("amplitude", s.amplitude)
    .put("regime", s.regime)
    .put("alignment", s.alignment)
    .put("alignmentScore", s.alignmentScore)
    .put("phaseKey", s.phaseKey)
    .put("distanceClass", s.distanceClass)
    .put("moonLongitudeDeg", s.moonLongitudeDeg)
    .put("sunLongitudeDeg", s.sunLongitudeDeg)

private fun tidesJson(report: Tides.Report): String {
    val samples = JSONArray()
    report.samples.forEach { samples.put(sampleJson(it)) }
    return JSONObject()
        .put("calculatedAt", report.calculatedAt)
        .put("siderealDays", report.siderealDays)
        .put("synodicDays", report.synodicDays)
        .put("nowIndex", report.nowIndex)
        .put("nowFraction", report.nowFraction)
        .put("current", sampleJson(report.current))
        .put("nextSpring", report.nextSpring)
        .put("nextNeap", report.nextNeap)
        .put("samples", samples)
        .toString()
}

private fun showersJson(report: MeteorShowers.Report): String {
    val showers = JSONArray()
    report.showers.forEach { sh ->
        val stars = JSONArray()
        sh.guideStars.forEach { star ->
            stars.put(JSONObject().put("name", star.name).put("raDeg", star.raDeg).put("decDeg", star.decDeg).put("magnitude", star.magnitude))
        }
        showers.put(
            JSONObject()
                .put("id", sh.id).put("name", sh.name).put("constellation", sh.constellation)
                .put("status", sh.status).put("activeStart", sh.activeStart).put("activeEnd", sh.activeEnd)
                .put("peakDate", sh.peakDate).put("daysToPeak", sh.daysToPeak)
                .put("daysUntilActive", sh.daysUntilActive).put("daysRemaining", sh.daysRemaining)
                .put("zhr", sh.zhr).put("velocityKmS", sh.velocityKmS).put("parentBody", sh.parentBody)
                .put("radiantRaDeg", sh.radiantRaDeg).put("radiantDecDeg", sh.radiantDecDeg)
                .put("radiantRaHours", sh.radiantRaHours).put("viewingHint", sh.viewingHint)
                .put("moonIlluminationPercent", sh.moonIlluminationPercent).put("moonRating", sh.moonRating)
                .put("peakMoonIlluminationPercent", sh.peakMoonIlluminationPercent)
                .put("peakMoonRating", sh.peakMoonRating).put("guideStars", stars),
        )
    }
    val data = JSONObject().put("asOf", report.asOf).put("highlightId", report.highlightId).put("showers", showers)
    return JSONObject().put("data", data).toString()
}

private fun elementsJson(sky: SkyFeeds.SkyLive): String {
    val sats = JSONArray()
    sky.elements.forEach { el ->
        val craft = when (el.norad) {
            25544 -> "iss"
            48274 -> "tiangong"
            20580 -> "hubble"
            else -> el.name.lowercase()
        }
        sats.put(
            JSONObject().put("noradId", el.norad).put("craft", craft).put("name", el.name)
                .put("source", "tle").put("line1", el.line1).put("line2", el.line2),
        )
    }
    return JSONObject().put("data", JSONObject().put("satellites", sats)).put("fetchedAt", Instant.now().toString()).toString()
}

private fun asteroidsJson(sky: SkyFeeds.SkyLive): String {
    val list = JSONArray()
    sky.approaches.forEach { a ->
        list.put(
            JSONObject().put("name", a.name).put("time", a.time).put("distanceLd", a.lunarDistances)
                .put("speedKmS", a.speedKmS ?: JSONObject.NULL)
                .put("sizeMinKm", a.diameterMinKm ?: JSONObject.NULL)
                .put("sizeMaxKm", a.diameterMaxKm ?: JSONObject.NULL),
        )
    }
    return JSONObject().put("data", JSONObject().put("approaches", list)).toString()
}

/** JSON rejects NaN and infinities. Offline feeds use NaN until the first fetch. */
private fun finiteOrNull(value: Double): Any = if (value.isFinite()) value else JSONObject.NULL

private fun weatherJson(sky: SkyFeeds.SkyLive): String {
    val kp = JSONArray()
    sky.weather.bars.forEach { bar ->
        if (!bar.kp.isFinite()) return@forEach
        kp.put(
            JSONObject().put("time", bar.time).put("kp", bar.kp)
                .put("kind", if (bar.forecast) "predicted" else "observed")
                .put("current", false),
        )
    }
    val wind = JSONObject()
        .put("bzGsm", finiteOrNull(sky.weather.bz))
        .put("speed", finiteOrNull(sky.weather.speed))
        .put("density", finiteOrNull(sky.weather.density))
    val data = JSONObject().put("kp", kp).put("gScale", JSONObject().put("current", sky.weather.gScale.toString())).put("solarWind", wind)
    return JSONObject().put("data", data).put("fetchedAt", Instant.now().toString()).toString()
}

private fun solarJson(sky: SkyFeeds.SkyLive): String {
    val series = JSONArray()
    sky.solar.spark.forEachIndexed { i, flux ->
        if (!flux.isFinite()) return@forEachIndexed
        series.put(JSONObject().put("time", Instant.ofEpochMilli(sky.solar.fetchedAt - (sky.solar.spark.size - i) * 60_000L).toString()).put("flux", flux))
    }
    val xray = JSONObject()
        .put("currentClass", sky.solar.flareClass)
        .put("peak24hClass", sky.solar.peakClass)
        .put("series", series)
    val spots = JSONObject().put("ssn", finiteOrNull(sky.solar.sunspots)).put("cadence", "monthly")
    return JSONObject().put("data", JSONObject().put("xray", xray).put("sunspots", spots).put("donkiConfigured", false))
        .put("fetchedAt", Instant.now().toString()).toString()
}
