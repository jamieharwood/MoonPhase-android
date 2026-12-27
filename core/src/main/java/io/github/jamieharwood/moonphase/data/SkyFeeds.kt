package io.github.jamieharwood.moonphase.data

import android.util.Log
import io.github.jamieharwood.moonphase.Orbit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.sqrt

/**
 * Live feeds the web dashboard uses for space weather, solar activity, launches,
 * close approaches, comets and station elements. Failures return empty lists.
 */
object SkyFeeds {
    private const val TAG = "SkyFeeds"
    private const val UA = "Orbitly-Android/1.2 (https://getorbitly.app)"

    const val KP_OBSERVED = "https://services.swpc.noaa.gov/products/noaa-planetary-k-index.json"
    const val KP_FORECAST = "https://services.swpc.noaa.gov/products/noaa-planetary-k-index-forecast.json"
    const val SCALES = "https://services.swpc.noaa.gov/products/noaa-scales.json"
    const val MAG = "https://services.swpc.noaa.gov/json/rtsw/rtsw_mag_1m.json"
    const val WIND = "https://services.swpc.noaa.gov/json/rtsw/rtsw_wind_1m.json"
    const val XRAYS = "https://services.swpc.noaa.gov/json/goes/primary/xrays-1-day.json"
    const val SUNSPOTS = "https://services.swpc.noaa.gov/json/solar-cycle/observed-solar-cycle-indices.json"
    const val LAUNCHES = "https://ll.thespacedevs.com/2.2.0/launch/upcoming/?mode=normal&limit=10"
    const val ASTEROIDS =
        "https://ssd-api.jpl.nasa.gov/cad.api?dist-max=0.05&date-min=now&date-max=%2B60&sort=date&diameter=true&fullname=true"
    const val COMETS = "https://cobs.si/api/comet_list.api"
    const val CELESTRAK = "https://celestrak.org/NORAD/elements/gp.php?CATNR=%d&FORMAT=json"
    const val TLE_API = "https://tle.ivanstanojevic.me/api/tle/%d"

    private const val WX_TTL = 15 * 60 * 1000L
    private const val SOLAR_TTL = 10 * 60 * 1000L
    private const val LAUNCH_TTL = 30 * 60 * 1000L
    private const val AST_TTL = 12 * 60 * 60 * 1000L
    private const val COMET_TTL = 6 * 60 * 60 * 1000L
    private const val SAT_TTL = 6 * 60 * 60 * 1000L

    data class KpBar(val time: String, val kp: Double, val forecast: Boolean)
    data class SpaceWeather(
        val kp: Double = -1.0,
        val gScale: Int = 0,
        val bars: List<KpBar> = emptyList(),
        val bz: Double = Double.NaN,
        val speed: Double = Double.NaN,
        val density: Double = Double.NaN,
        val fetchedAt: Long = 0,
    )

    data class SolarActivity(
        val flux: Double = Double.NaN,
        val flareClass: String = "—",
        val peakClass: String = "—",
        val spark: List<Double> = emptyList(),
        val sunspots: Double = Double.NaN,
        val fetchedAt: Long = 0,
    )

    data class Launch(
        val name: String,
        val net: String,
        val provider: String,
        val rocket: String,
        val pad: String,
        val status: String,
        val crewed: Boolean,
    )

    data class Approach(
        val name: String,
        val time: String,
        val lunarDistances: Double,
        val speedKmS: Double?,
        val diameterMinKm: Double?,
        val diameterMaxKm: Double?,
    )

    data class Comet(
        val name: String,
        val magnitude: Double,
        val eventDate: String,
        val perihelion: String?,
        val peak: String?,
    )

    data class SkyLive(
        val weather: SpaceWeather = SpaceWeather(),
        val solar: SolarActivity = SolarActivity(),
        val launches: List<Launch> = emptyList(),
        val nextCrewed: Launch? = null,
        val approaches: List<Approach> = emptyList(),
        val comets: List<Comet> = emptyList(),
        val elements: List<Orbit.Elements> = emptyList(),
    )

    private val mutex = Mutex()
    private var cache: Pair<SkyLive, Long>? = null

    suspend fun clear() = mutex.withLock { cache = null }

    suspend fun fetch(): SkyLive = mutex.withLock {
        val now = System.currentTimeMillis()
        cache?.takeIf { now - it.second < WX_TTL }?.first?.let { return it }
        val live = coroutineScope {
            val weather = async { loadWeather() }
            val solar = async { loadSolar() }
            val launches = async { loadLaunches() }
            val approaches = async { loadApproaches() }
            val comets = async { loadComets() }
            val elements = async { loadElements() }
            val launchList = launches.await()
            SkyLive(
                weather.await(), solar.await(), launchList,
                launchList.firstOrNull { it.crewed },
                approaches.await(), comets.await(), elements.await(),
            )
        }
        cache = live to now
        live
    }

    private suspend fun loadWeather(): SpaceWeather = withContext(Dispatchers.IO) {
        val observed = parseKp(get(KP_OBSERVED), forecast = false)
        val forecast = parseKp(get(KP_FORECAST), forecast = true)
        val bars = (observed.takeLast(8) + forecast.take(16)).take(24)
        val latest = observed.lastOrNull()?.kp ?: -1.0
        val g = parseG(get(SCALES))
        val mag = latestObject(get(MAG))
        val wind = latestObject(get(WIND))
        SpaceWeather(
            kp = latest,
            gScale = g,
            bars = bars,
            bz = mag?.optDouble("bz_gsm", Double.NaN) ?: Double.NaN,
            speed = wind?.optDouble("proton_speed", Double.NaN) ?: Double.NaN,
            density = wind?.optDouble("proton_density", Double.NaN) ?: Double.NaN,
            fetchedAt = System.currentTimeMillis(),
        )
    }

    private suspend fun loadSolar(): SolarActivity = withContext(Dispatchers.IO) {
        val xrays = parseXrays(get(XRAYS))
        val spots = parseSunspots(get(SUNSPOTS))
        xrays.copy(sunspots = spots, fetchedAt = System.currentTimeMillis())
    }

    private suspend fun loadLaunches(): List<Launch> = withContext(Dispatchers.IO) {
        parseLaunches(get(LAUNCHES, 20_000))
    }

    private suspend fun loadApproaches(): List<Approach> = withContext(Dispatchers.IO) {
        parseApproaches(get(ASTEROIDS, 20_000)).take(5)
    }

    private suspend fun loadComets(): List<Comet> = withContext(Dispatchers.IO) {
        parseComets(get(COMETS, 25_000), LocalDate.now(ZoneOffset.UTC), 10.0).take(5)
    }

    private suspend fun loadElements(): List<Orbit.Elements> = withContext(Dispatchers.IO) {
        listOf(25544 to "ISS", 48274 to "Tiangong", 20580 to "Hubble").mapNotNull { (id, name) ->
            parseElements(name, id, get(CELESTRAK.format(id)))
                ?: parseTleApi(name, get(TLE_API.format(id)))
        }
    }

    fun parseKp(json: String?, forecast: Boolean): List<KpBar> = try {
        val arr = JSONArray(json ?: return emptyList())
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val kp = when {
                    o.has("Kp") -> o.optDouble("Kp", Double.NaN)
                    o.has("kp") -> o.optDouble("kp", Double.NaN)
                    else -> o.optDouble("estimated_kp", Double.NaN)
                }
                if (!kp.isFinite()) continue
                val time = o.optString("time_tag", o.optString("timeTag", ""))
                val observed = o.optString("observed", "")
                val isForecast = forecast || observed.equals("predicted", true)
                add(KpBar(time, kp, isForecast))
            }
        }
    } catch (_: Exception) {
        emptyList()
    }

    fun parseG(json: String?): Int = try {
        val root = JSONObject(json ?: return 0)
        val current = root.optJSONObject("0") ?: root
        val g = current.optJSONObject("G") ?: return 0
        g.optString("Scale", "0").filter { it.isDigit() }.toIntOrNull() ?: 0
    } catch (_: Exception) {
        0
    }

    fun parseXrays(json: String?): SolarActivity = try {
        val arr = JSONArray(json ?: return SolarActivity())
        val longBand = ArrayList<Pair<String, Double>>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("energy") != "0.1-0.8nm") continue
            val flux = o.optDouble("flux", Double.NaN)
            if (flux.isFinite() && flux > 0) longBand += o.optString("time_tag") to flux
        }
        if (longBand.isEmpty()) SolarActivity()
        else {
            val current = longBand.last().second
            val peak = longBand.maxOf { it.second }
            val spark = longBand.takeLast(288).map { it.second }
            SolarActivity(current, flareClass(current), flareClass(peak), spark)
        }
    } catch (_: Exception) {
        SolarActivity()
    }

    fun flareClass(flux: Double): String {
        if (!flux.isFinite() || flux <= 0) return "—"
        val (letter, scale) = when {
            flux >= 1e-4 -> "X" to 1e-4
            flux >= 1e-5 -> "M" to 1e-5
            flux >= 1e-6 -> "C" to 1e-6
            flux >= 1e-7 -> "B" to 1e-7
            else -> "A" to 1e-8
        }
        return "%s%.1f".format(Locale.US, letter, flux / scale)
    }

    fun parseSunspots(json: String?): Double = try {
        val arr = JSONArray(json ?: return Double.NaN)
        if (arr.length() == 0) Double.NaN
        else arr.getJSONObject(arr.length() - 1).optDouble("ssn", Double.NaN)
    } catch (_: Exception) {
        Double.NaN
    }

    fun parseLaunches(json: String?): List<Launch> = try {
        val results = JSONObject(json ?: return emptyList()).optJSONArray("results") ?: return emptyList()
        buildList {
            for (i in 0 until results.length()) {
                val o = results.optJSONObject(i) ?: continue
                val name = o.optString("name")
                if (name.isBlank()) continue
                val provider = o.optJSONObject("launch_service_provider")?.optString("name").orEmpty()
                val rocket = o.optJSONObject("rocket")?.optJSONObject("configuration")?.optString("name").orEmpty()
                val pad = o.optJSONObject("pad")?.optString("name").orEmpty()
                val status = o.optJSONObject("status")?.optString("name").orEmpty()
                val mission = o.optJSONObject("mission")
                val type = mission?.optString("type").orEmpty().lowercase()
                val crew = mission?.optJSONArray("crew")
                val crewed = (crew != null && crew.length() > 0) ||
                    type.contains("human") || type.contains("crew")
                add(Launch(name, o.optString("net"), provider, rocket, pad, status, crewed))
            }
        }
    } catch (_: Exception) {
        emptyList()
    }

    fun parseApproaches(json: String?): List<Approach> = try {
        val root = JSONObject(json ?: return emptyList())
        val fields = root.optJSONArray("fields") ?: return emptyList()
        val data = root.optJSONArray("data") ?: return emptyList()
        val col = HashMap<String, Int>()
        for (i in 0 until fields.length()) col[fields.getString(i)] = i
        val now = Instant.now()
        buildList {
            for (i in 0 until data.length()) {
                val row = data.optJSONArray(i) ?: continue
                val name = displayName(cell(row, col, "fullname"), cell(row, col, "des")) ?: continue
                val whenAt = parseCadTime(cell(row, col, "cd")) ?: continue
                if (whenAt.isBefore(now)) continue
                val dist = cell(row, col, "dist")?.toDoubleOrNull() ?: continue
                val speed = cell(row, col, "v_rel")?.toDoubleOrNull()
                val size = diameterKm(cell(row, col, "diameter")?.toDoubleOrNull(), cell(row, col, "h")?.toDoubleOrNull())
                add(Approach(name, whenAt.toString(), dist / 0.0025696, speed, size?.first, size?.second))
            }
        }.sortedBy { it.time }
    } catch (_: Exception) {
        emptyList()
    }

    fun parseComets(json: String?, today: LocalDate, maxMag: Double): List<Comet> = try {
        val objects = JSONObject(json ?: return emptyList()).optJSONArray("objects") ?: return emptyList()
        buildList {
            for (i in 0 until objects.length()) {
                val o = objects.optJSONObject(i) ?: continue
                if (!o.optBoolean("is_active", true)) continue
                val name = o.optString("fullname")
                if (name.isBlank()) continue
                val peri = calendarDay(o.optString("perihelion_date"))
                val peak = calendarDay(o.optString("peak_mag_date"))
                val futurePeri = peri != null && !peri.isBefore(today)
                val futurePeak = peak != null && !peak.isBefore(today)
                val event = when {
                    futurePeri && futurePeak -> if (peri!! <= peak) peri else peak
                    futurePeri -> peri
                    futurePeak -> peak
                    else -> null
                } ?: continue
                val mag = listOfNotNull(
                    o.optString("peak_mag").toDoubleOrNull()?.takeIf { futurePeak && it >= 0 },
                    o.optString("current_mag").toDoubleOrNull()?.takeIf { it >= 0 },
                ).minOrNull() ?: continue
                if (mag > maxMag) continue
                add(Comet(name, mag, event.toString(), peri?.toString(), peak?.toString()))
            }
        }.sortedBy { it.eventDate }
    } catch (_: Exception) {
        emptyList()
    }

    private fun parseElements(name: String, id: Int, json: String?): Orbit.Elements? = try {
        val arr = JSONArray(json ?: return null)
        if (arr.length() == 0) null else Orbit.parseOmm(name, arr.getJSONObject(0))
    } catch (_: Exception) {
        null
    }

    private fun parseTleApi(name: String, json: String?): Orbit.Elements? = try {
        val o = JSONObject(json ?: return null)
        Orbit.parseTle(name, o.getString("line1"), o.getString("line2"))
    } catch (_: Exception) {
        null
    }

    private fun latestObject(json: String?): JSONObject? = try {
        val arr = JSONArray(json ?: return null)
        if (arr.length() == 0) null else arr.getJSONObject(arr.length() - 1)
    } catch (_: Exception) {
        null
    }

    private fun cell(row: JSONArray, col: Map<String, Int>, key: String): String? {
        val i = col[key] ?: return null
        if (i >= row.length() || row.isNull(i)) return null
        return row.optString(i).takeIf { it.isNotBlank() && it != "null" }
    }

    private fun displayName(fullname: String?, des: String?): String? {
        val full = fullname?.trim().orEmpty()
        if (full.isNotEmpty()) return full
        return des?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun parseCadTime(text: String?): Instant? = try {
        val raw = text ?: return null
        val fmt = if (raw.length > 17) DateTimeFormatter.ofPattern("uuuu-MMM-dd HH:mm:ss", Locale.ENGLISH)
        else DateTimeFormatter.ofPattern("uuuu-MMM-dd HH:mm", Locale.ENGLISH)
        LocalDateTime.parse(raw, fmt).toInstant(ZoneOffset.UTC)
    } catch (_: Exception) {
        null
    }

    private fun diameterKm(diameter: Double?, h: Double?): Pair<Double, Double>? {
        if (diameter != null && diameter > 0) return diameter to diameter
        if (h == null || !h.isFinite()) return null
        val min = 1329.0 / sqrt(0.25) * Math.pow(10.0, -h / 5.0)
        val max = 1329.0 / sqrt(0.05) * Math.pow(10.0, -h / 5.0)
        return min to max
    }

    private fun calendarDay(text: String?): LocalDate? = try {
        val raw = text?.trim().orEmpty()
        if (raw.length < 10) null else LocalDate.parse(raw.take(10))
    } catch (_: Exception) {
        null
    }

    private suspend fun get(url: String, timeoutMs: Int = 15_000): String? = withContext(Dispatchers.IO) {
        repeat(2) { attempt ->
            try {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 10_000
                c.readTimeout = timeoutMs
                c.setRequestProperty("User-Agent", UA)
                c.setRequestProperty("Accept", "application/json")
                try {
                    if (c.responseCode in 200..299) return@withContext c.inputStream.bufferedReader().readText()
                } finally {
                    c.disconnect()
                }
            } catch (e: Exception) {
                if (attempt == 1) Log.w(TAG, "fetch failed $url: $e")
            }
            if (attempt == 0) delay(1200)
        }
        null
    }
}
