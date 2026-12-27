package io.github.jamieharwood.moonphase

import java.time.Instant
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Ground positions and overhead passes from two-line elements. Propagation uses
 * Kepler's equation plus the main J2 secular rates, enough to place ISS, Tiangong
 * and Hubble over a couple of days. Positions are calculated from the latest elements.
 */
object Orbit {
    private const val MU = 398600.4418
    private const val RE = 6378.137
    private const val J2 = 1.08262668e-3
    private const val DEG = Math.PI / 180.0

    data class Elements(
        val norad: Int,
        val name: String,
        val epochJd: Double,
        val inclinationDeg: Double,
        val raanDeg: Double,
        val eccentricity: Double,
        val argPerigeeDeg: Double,
        val meanAnomalyDeg: Double,
        val meanMotion: Double,
        val line1: String,
        val line2: String,
    )

    data class Fix(
        val latitudeDeg: Double,
        val longitudeDeg: Double,
        val altitudeKm: Double,
        val speedKmS: Double,
    )

    data class Look(
        val altitudeDeg: Double,
        val azimuthDeg: Double,
        val rangeKm: Double,
    )

    data class Pass(
        val name: String,
        val norad: Int,
        val startMs: Long,
        val peakMs: Long,
        val endMs: Long,
        val peakAltitudeDeg: Double,
        val startAzimuthDeg: Double,
        val peakAzimuthDeg: Double,
    )

    fun parseTle(name: String, line1: String, line2: String): Elements? = try {
        val norad = line1.substring(2, 7).trim().toInt()
        val epochYear = line1.substring(18, 20).trim().toInt()
        val epochDay = line1.substring(20, 32).trim().toDouble()
        val year = if (epochYear < 57) 2000 + epochYear else 1900 + epochYear
        val epochJd = Astro.julianDayNumber(1, 1, year) - 0.5 + epochDay
        Elements(
            norad, name, epochJd,
            line2.substring(8, 16).trim().toDouble(),
            line2.substring(17, 25).trim().toDouble(),
            ("0." + line2.substring(26, 33).trim()).toDouble(),
            line2.substring(34, 42).trim().toDouble(),
            line2.substring(43, 51).trim().toDouble(),
            line2.substring(52, 63).trim().toDouble(),
            line1, line2,
        )
    } catch (_: Exception) {
        null
    }

    fun parseOmm(name: String, json: org.json.JSONObject): Elements? = try {
        val epoch = json.getString("EPOCH")
        val zdt = java.time.LocalDateTime.parse(epoch.take(19)).atZone(java.time.ZoneOffset.UTC)
        Elements(
            json.optInt("NORAD_CAT_ID", 0),
            name,
            Astro.julianDate(zdt),
            json.getDouble("INCLINATION"),
            json.getDouble("RA_OF_ASC_NODE"),
            json.getDouble("ECCENTRICITY"),
            json.getDouble("ARG_OF_PERICENTER"),
            json.getDouble("MEAN_ANOMALY"),
            json.getDouble("MEAN_MOTION"),
            "",
            "",
        )
    } catch (_: Exception) {
        null
    }

    fun fix(el: Elements, epochMs: Long): Fix {
        val jd = 2440587.5 + epochMs / 86_400_000.0
        val dtMin = (jd - el.epochJd) * 1440.0
        val n = el.meanMotion * 2.0 * Math.PI / 1440.0 // rad/min
        val a = Math.cbrt(MU / (n / 60.0 * n / 60.0))
        val e = el.eccentricity
        val i = el.inclinationDeg * DEG
        val p = a * (1 - e * e)
        val n0 = el.meanMotion * 2.0 * Math.PI / 86400.0
        val factor = 1.5 * J2 * (RE / p) * (RE / p) * n0
        val raan = (el.raanDeg * DEG - factor * cos(i) * (dtMin * 60.0) + 8 * Math.PI) % (2 * Math.PI)
        val argp = (el.argPerigeeDeg * DEG + factor * (2.0 - 2.5 * sin(i) * sin(i)) * (dtMin * 60.0) + 8 * Math.PI) % (2 * Math.PI)
        val m = (el.meanAnomalyDeg * DEG + n * dtMin + 8 * Math.PI) % (2 * Math.PI)
        val ea = Astro.solveKepler(m, e)
        val xv = a * (cos(ea) - e)
        val yv = a * sqrt(1 - e * e) * sin(ea)
        val v = atan2(yv, xv)
        val r = sqrt(xv * xv + yv * yv)
        val u = v + argp
        val x = r * (cos(u) * cos(raan) - sin(u) * sin(raan) * cos(i))
        val y = r * (cos(u) * sin(raan) + sin(u) * cos(raan) * cos(i))
        val z = r * (sin(u) * sin(i))
        val gmst = Tides.greenwichSiderealDeg(jd) * DEG
        val xe = x * cos(gmst) + y * sin(gmst)
        val ye = -x * sin(gmst) + y * cos(gmst)
        val lon = atan2(ye, xe)
        val hyp = sqrt(xe * xe + ye * ye)
        val lat = atan2(z, hyp)
        val speed = sqrt(MU * (2.0 / r - 1.0 / a))
        return Fix(Math.toDegrees(lat), ((Math.toDegrees(lon) + 540) % 360) - 180, r - RE, speed)
    }

    /** Inertial position in kilometres, for the Near Earth globe. */
    fun eciKm(el: Elements, epochMs: Long): DoubleArray {
        val jd = 2440587.5 + epochMs / 86_400_000.0
        val dtMin = (jd - el.epochJd) * 1440.0
        val n = el.meanMotion * 2.0 * Math.PI / 1440.0
        val a = Math.cbrt(MU / (n / 60.0 * n / 60.0))
        val e = el.eccentricity
        val i = el.inclinationDeg * DEG
        val p = a * (1 - e * e)
        val n0 = el.meanMotion * 2.0 * Math.PI / 86400.0
        val factor = 1.5 * J2 * (RE / p) * (RE / p) * n0
        val raan = (el.raanDeg * DEG - factor * cos(i) * (dtMin * 60.0) + 8 * Math.PI) % (2 * Math.PI)
        val argp = (el.argPerigeeDeg * DEG + factor * (2.0 - 2.5 * sin(i) * sin(i)) * (dtMin * 60.0) + 8 * Math.PI) % (2 * Math.PI)
        val m = (el.meanAnomalyDeg * DEG + n * dtMin + 8 * Math.PI) % (2 * Math.PI)
        val ea = Astro.solveKepler(m, e)
        val xv = a * (cos(ea) - e)
        val yv = a * sqrt(1 - e * e) * sin(ea)
        val v = atan2(yv, xv)
        val r = sqrt(xv * xv + yv * yv)
        val u = v + argp
        return doubleArrayOf(
            r * (cos(u) * cos(raan) - sin(u) * sin(raan) * cos(i)),
            r * (cos(u) * sin(raan) + sin(u) * cos(raan) * cos(i)),
            r * (sin(u) * sin(i)),
        )
    }

    fun look(fix: Fix, lat: Double, lon: Double): Look {
        val lat1 = lat * DEG
        val lat2 = fix.latitudeDeg * DEG
        val dLon = (fix.longitudeDeg - lon) * DEG
        val rSat = RE + fix.altitudeKm
        val xs = rSat * cos(lat2) * cos(dLon)
        val ys = rSat * cos(lat2) * sin(dLon)
        val zs = rSat * sin(lat2)
        val xo = RE * cos(lat1)
        val zo = RE * sin(lat1)
        val dx = xs - xo
        val dy = ys
        val dz = zs - zo
        val range = sqrt(dx * dx + dy * dy + dz * dz)
        val up = cos(lat1) * dx + sin(lat1) * dz
        val alt = Math.toDegrees(asin((up / range).coerceIn(-1.0, 1.0)))
        val east = -sin(0.0) * dx + cos(0.0) * dy
        val north = -sin(lat1) * dx + cos(lat1) * dz
        val az = Astro.normalizeAngle(Math.toDegrees(atan2(east, north)))
        return Look(alt, az, range)
    }

    fun passes(
        el: Elements,
        lat: Double,
        lon: Double,
        fromMs: Long,
        hours: Int = 48,
        minAlt: Double = 10.0,
        stepSec: Int = 30,
    ): List<Pass> {
        val end = fromMs + hours * 3_600_000L
        val out = ArrayList<Pass>()
        var t = fromMs
        var inPass = false
        var start = 0L
        var startAz = 0.0
        var peakAlt = -90.0
        var peakMs = 0L
        var peakAz = 0.0
        while (t <= end) {
            val look = look(fix(el, t), lat, lon)
            if (look.altitudeDeg >= minAlt) {
                if (!inPass) {
                    inPass = true
                    start = t
                    startAz = look.azimuthDeg
                    peakAlt = look.altitudeDeg
                    peakMs = t
                    peakAz = look.azimuthDeg
                } else if (look.altitudeDeg > peakAlt) {
                    peakAlt = look.altitudeDeg
                    peakMs = t
                    peakAz = look.azimuthDeg
                }
            } else if (inPass) {
                out += Pass(el.name, el.norad, start, peakMs, t, peakAlt, startAz, peakAz)
                inPass = false
            }
            t += stepSec * 1000L
        }
        if (inPass) out += Pass(el.name, el.norad, start, peakMs, end, peakAlt, startAz, peakAz)
        return out
    }
}
