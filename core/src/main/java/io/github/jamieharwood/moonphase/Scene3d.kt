package io.github.jamieharwood.moonphase

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Shared 3-D camera used by the web Near Earth globe, close-approach flyby and
 * orrery. Screen y grows downward; negative depth is the near side.
 */
object Scene3d {
    data class Vec3(val x: Double, val y: Double, val z: Double)
    data class Screen(val x: Double, val y: Double, val depth: Double)
    data class View(val azimuth: Double, val tilt: Double, val zoom: Double)

    const val NEO_ZOOM_MIN = 0.7
    const val NEO_ZOOM_MAX = 3.6
    const val ENC_ZOOM_MIN = 0.45
    const val ENC_ZOOM_MAX = 3.4
    const val ORRERY_ZOOM_MIN = 0.48
    const val ORRERY_ZOOM_MAX = 4.5
    const val MOTION_SCALE = 48.0
    const val CYCLE_MS = 7000.0
    const val EARTH_RADIUS_KM = 6371.0
    private const val OBLIQUITY = 23.439291 * PI / 180.0

    private val ANCHORS = arrayOf(
        200.0 to 1.18, 390.0 to 1.40, 420.0 to 1.56, 535.0 to 1.78,
        550.0 to 1.96, 610.0 to 2.12, 630.0 to 2.24, 900.0 to 2.55,
    )

    fun clamp(v: Double, lo: Double, hi: Double) = max(lo, min(hi, v))

    fun project(x: Double, y: Double, z: Double, azimuth: Double, tilt: Double): Screen {
        val ca = cos(azimuth)
        val sa = sin(azimuth)
        val xr = x * ca - y * sa
        val yr = x * sa + y * ca
        val ct = cos(tilt)
        val st = sin(tilt)
        return Screen(xr, -(yr * ct - z * st), yr * st + z * ct)
    }

    fun applyPointerDrag(azimuth: Double, tilt: Double, dx: Double, dy: Double) =
        View(azimuth + dx * 0.0075, clamp(tilt - dy * 0.0055, 0.0, 1.2), 1.0)

    fun pinchZoom(zoom: Double, scale: Double, lo: Double, hi: Double): Double {
        if (scale <= 0) return clamp(zoom, lo, hi)
        return clamp(zoom * scale, lo, hi)
    }

    fun wheelZoom(zoom: Double, deltaY: Double, lo: Double, hi: Double) =
        clamp(zoom * exp(-deltaY * 0.0016), lo, hi)

    fun neoHome() = View(-0.42, 0.78, 1.0)
    fun encounterHome() = View(-0.62, 0.96, 1.0)
    fun orreryHome(angled: Boolean) = View(-0.62, if (angled) 0.96 else 0.0, 1.0)

    fun visualRadius(altKm: Double): Double {
        val alt = if (altKm.isFinite()) altKm else 400.0
        if (alt <= ANCHORS[0].first) return ANCHORS[0].second
        val last = ANCHORS.last()
        if (alt >= last.first) return last.second
        for (i in 1 until ANCHORS.size) {
            val b = ANCHORS[i]
            val a = ANCHORS[i - 1]
            if (alt <= b.first) {
                val t = (alt - a.first) / (b.first - a.first)
                return a.second + (b.second - a.second) * t
            }
        }
        return last.second
    }

    fun orbitPoint(altKm: Double, incDeg: Double, raanDeg: Double, angle: Double): Vec3 {
        val r = EARTH_RADIUS_KM + if (altKm.isFinite()) altKm else 400.0
        val inc = incDeg * PI / 180.0
        val raan = raanDeg * PI / 180.0
        val x = r * cos(angle)
        val y = r * sin(angle) * cos(inc)
        val z = r * sin(angle) * sin(inc)
        val c = cos(raan)
        val s = sin(raan)
        return Vec3(x * c - y * s, x * s + y * c, z)
    }

    fun place(p: Vec3, altKm: Double): Vec3 {
        val mag = hypot(p.x, hypot(p.y, p.z)).let { if (it < 1e-9) 1.0 else it }
        val radius = visualRadius(altKm)
        return Vec3(p.x / mag * radius, p.y / mag * radius, p.z / mag * radius)
    }

    fun ring(altKm: Double, incDeg: Double, raanDeg: Double, count: Int = 96): List<Vec3> {
        val n = max(8, count)
        return List(n) { i ->
            val p = orbitPoint(altKm, incDeg, raanDeg, i.toDouble() / n * PI * 2)
            place(p, altKm)
        }
    }

    fun sunVector(ms: Long): Vec3 {
        val n = ms / 86_400_000.0 + 2440587.5 - 2451545.0
        val L = (280.460 + 0.9856474 * n) * PI / 180.0
        val g = (357.528 + 0.9856003 * n) * PI / 180.0
        val lambda = L + (1.915 * sin(g) + 0.020 * sin(2 * g)) * PI / 180.0
        val x = cos(lambda)
        val y = cos(OBLIQUITY) * sin(lambda)
        val z = sin(OBLIQUITY) * sin(lambda)
        val mag = hypot(x, hypot(y, z)).let { if (it < 1e-9) 1.0 else it }
        return Vec3(x / mag, y / mag, z / mag)
    }

    fun gmstRad(ms: Long): Double {
        val jd = ms / 86_400_000.0 + 2440587.5
        val centuries = (jd - 2451545.0) / 36525.0
        val sec = 67310.54841 +
            (876600 * 3600 + 8640184.812866) * centuries +
            0.093104 * centuries * centuries -
            6.2e-6 * centuries * centuries * centuries
        val wrapped = ((sec % 86400) + 86400) % 86400
        return wrapped / 86400.0 * PI * 2
    }

    fun surfacePoint(latDeg: Double, lonDeg: Double, gmst: Double): Vec3 {
        val lat = latDeg * PI / 180.0
        val lon = lonDeg * PI / 180.0
        val ang = lon + gmst
        val cl = cos(lat)
        return Vec3(cl * cos(ang), cl * sin(ang), sin(lat))
    }

    fun litAmount(point: Vec3, sun: Vec3) = point.x * sun.x + point.y * sun.y + point.z * sun.z

    fun occluded(depth: Double, sx: Double, sy: Double, cx: Double, cy: Double, earthR: Double): Boolean {
        if (depth <= 0 || earthR <= 0) return false
        val dx = sx - cx
        val dy = sy - cy
        return dx * dx + dy * dy <= earthR * earthR * 0.96
    }

    fun sceneRadius(missLd: Double): Double {
        val miss = if (missLd.isFinite() && missLd > 0) missLd else 1.0
        val rings = referenceRings(miss)
        val outer = rings.last()
        val padded = miss * 1.28
        return if (padded > outer) padded else outer
    }

    fun referenceRings(missLd: Double): List<Double> {
        val miss = if (missLd.isFinite() && missLd > 0) missLd else 1.0
        val outer = outerRing(miss)
        if (outer <= 1) {
            val inner = mutableListOf<Double>()
            if (miss < 0.4) inner += 0.25
            if (miss < 0.85) inner += 0.5
            inner += 1.0
            return inner
        }
        if (outer == 2.0) return listOf(1.0, 2.0)
        val steps = listOf(1.0, 5.0, 10.0, 15.0, 20.0, 30.0, 50.0)
        val rings = steps.filter { it < outer }.toMutableList()
        rings += outer
        if (rings.size <= 4) return rings
        return listOf(1.0, 5.0, 10.0, outer).filter { it <= outer }.distinct()
    }

    private fun outerRing(miss: Double): Double {
        val steps = listOf(1.0, 2.0, 5.0, 10.0, 15.0, 20.0, 30.0, 50.0)
        if (miss <= 1) return 1.0
        val need = miss * 1.05
        return steps.firstOrNull { it >= need } ?: steps.last()
    }

    fun flybySamples(missLd: Double, count: Int = 96): List<Vec3> {
        val miss = if (missLd.isFinite() && missLd > 0) missLd else 1.0
        val n = max(2, count)
        val room = sceneRadius(miss)
        val rMax = room * 0.94
        val ecc = 1.45
        var cosEdge = (miss * (1 + ecc) / rMax - 1) / ecc
        if (cosEdge < -0.92) cosEdge = -0.92
        if (cosEdge > 0.92) cosEdge = 0.92
        val span = acos(cosEdge)
        val incl = 0.62
        val inclCos = cos(incl)
        val inclSin = sin(incl)
        return List(n) { i ->
            val t = i.toDouble() / (n - 1)
            val theta = -span + t * 2 * span
            val radius = miss * (1 + ecc) / (1 + ecc * cos(theta))
            val x = radius * cos(theta)
            val y = radius * sin(theta)
            Vec3(x, y * inclCos, y * inclSin)
        }
    }

    fun sampleAt(samples: List<Vec3>, phase: Double): Vec3 {
        if (samples.isEmpty()) return Vec3(0.0, 0.0, 0.0)
        val p = clamp(phase, 0.0, 1.0)
        val last = samples.lastIndex
        val f = p * last
        val i = f.toInt().coerceAtMost(last)
        if (i >= last) return samples[last]
        val t = f - i
        val a = samples[i]
        val b = samples[i + 1]
        return Vec3(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t)
    }

    fun flybyPhase(elapsed: Double, period: Double = CYCLE_MS): Double {
        if (period <= 0) return 0.5
        var u = elapsed % period
        if (u < 0) u += period
        u /= period
        val phase = u + 0.08 * sin(PI * 2 * u)
        return clamp(phase, 0.0, 1.0)
    }

    fun moonAngle(ms: Long) = (ms / 90000.0) * PI * 2

    fun compressRadius(r: Double, inner: Boolean): Double {
        if (r < 1e-9) return 0.0
        val fullRim = 1.7
        val plutoReach = 40.0
        val plutoExtra = 0.22
        if (inner) return r
        if (r <= fullRim) {
            val t = r / fullRim
            return 0.16 + min(t, 1.0) * 0.84
        }
        var extra = ln(r / fullRim) / ln(plutoReach / fullRim)
        if (extra > 1.25) extra = 1.25
        return 1 + extra * plutoExtra
    }

    fun scalePoint(x: Double, y: Double, z: Double, inner: Boolean): Vec3 {
        val r = hypot(x, y)
        if (r < 1e-9) return Vec3(0.0, 0.0, 0.0)
        val c = compressRadius(r, inner)
        val s = c / r
        return Vec3(x * s, y * s, z * s)
    }

    fun viewUnit(minSide: Double, inner: Boolean, zoom: Double): Double {
        val base = if (inner) 0.44 else 0.4
        return minSide * base * clamp(zoom, ORRERY_ZOOM_MIN, ORRERY_ZOOM_MAX)
    }

    fun domePoint(az: Double, el: Double, cx: Double, cy: Double, radius: Double): Screen? {
        if (el < 0) return null
        val rho = radius * (1.0 - el / 90.0)
        val rad = ((az % 360) + 360) % 360 * PI / 180.0
        return Screen(cx + rho * sin(rad), cy - rho * cos(rad), 0.0)
    }
}
