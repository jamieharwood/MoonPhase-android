package io.github.jamieharwood.moonphase

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin

/**
 * Equilibrium tide of the Earth–Moon–Sun system, ported from the web app's TidalMechanics.
 * A tidal index of 1 is the Moon at its mean distance. This is a calculated open-ocean
 * amplitude, not a coastal tide prediction.
 */
object Tides {
    const val MEAN_MOON_DISTANCE_KM = 384_400.0
    const val MEAN_SUN_DISTANCE_KM = 149_597_870.7
    const val SOLAR_TO_LUNAR = 0.460
    const val SIDEREAL_MONTH_DAYS = 27.321661
    const val SAMPLE_COUNT = 121
    const val PERIGEE_BELOW_KM = 370_000.0
    const val APOGEE_ABOVE_KM = 400_000.0
    const val REGIME_THRESHOLD = 0.5
    const val HOUR_ANGLE_DEG_PER_HOUR =
        (360.98564736629 - 360.0 / SIDEREAL_MONTH_DAYS) / 24.0

    private const val JD_UNIX_EPOCH = 2440587.5
    private val NEAR_TIDE = cos(Math.PI / 4.0)

    data class Sample(
        val offsetDays: Double,
        val epochMillis: Long,
        val elongationDeg: Double,
        val moonDistanceKm: Double,
        val sunDistanceKm: Double,
        val illuminated: Double,
        val lunarForce: Double,
        val solarForce: Double,
        val amplitude: Double,
        val regime: String,
        val alignment: String,
        val alignmentScore: Double,
        val phaseKey: String,
        val distanceClass: String,
        val moonLongitudeDeg: Double,
        val sunLongitudeDeg: Double,
    )

    data class Report(
        val calculatedAt: String,
        val siderealDays: Double,
        val synodicDays: Double,
        val nowIndex: Int,
        val nowFraction: Double,
        val current: Sample,
        val nextSpring: String,
        val nextNeap: String,
        val samples: List<Sample>,
    )

    data class Upcoming(val kind: String, val hoursAhead: Double)
    data class HighAndLow(val high: Upcoming, val low: Upcoming)
    data class DayTide(val kind: String, val epochMillis: Long)

    data class LocalPlace(
        val latitudeDeg: Double,
        val longitudeDeg: Double,
        val hourAngleDeg: Double,
        val state: String,
        val relativeHeight: Double,
        val semidiurnalFactor: Double,
        val upcoming: HighAndLow,
        val dayTides: List<DayTide>,
    )

    fun tidalIndex(whenMs: Long): Double {
        val pos = Astro.moonSunPosition(whenMs / 86_400_000.0 + JD_UNIX_EPOCH)
        return amplitude(lunarForce(pos.moonDistanceKm), solarForce(pos.sunDistanceKm), pos.elongationLongitude)
    }

    fun tidalIndex(whenAt: ZonedDateTime): Double = tidalIndex(whenAt.toInstant().toEpochMilli())

    fun lunarForce(moonDistanceKm: Double): Double {
        val ratio = MEAN_MOON_DISTANCE_KM / moonDistanceKm
        return ratio * ratio * ratio
    }

    fun solarForce(sunDistanceKm: Double): Double {
        val ratio = MEAN_SUN_DISTANCE_KM / sunDistanceKm
        return SOLAR_TO_LUNAR * ratio * ratio * ratio
    }

    fun alignmentScore(elongationDeg: Double) = cos(Math.toRadians(2.0 * elongationDeg))

    fun amplitude(lunarForce: Double, solarForce: Double, elongationDeg: Double) =
        max(0.0, lunarForce + solarForce * alignmentScore(elongationDeg))

    fun regime(alignmentScore: Double) = when {
        alignmentScore > REGIME_THRESHOLD -> "spring"
        alignmentScore < -REGIME_THRESHOLD -> "neap"
        else -> "moderate"
    }

    fun alignment(alignmentScore: Double) = when {
        alignmentScore > REGIME_THRESHOLD -> "syzygy"
        alignmentScore < -REGIME_THRESHOLD -> "quadrature"
        else -> "intermediate"
    }

    fun phaseKey(elongationDeg: Double): String {
        val e = Astro.normalizeAngle(elongationDeg)
        return when {
            e < 22.5 || e >= 337.5 -> "phase_new_moon"
            e < 67.5 -> "phase_waxing_crescent"
            e < 112.5 -> "phase_first_quarter"
            e < 157.5 -> "phase_waxing_gibbous"
            e < 202.5 -> "phase_full_moon"
            e < 247.5 -> "phase_waning_gibbous"
            e < 292.5 -> "phase_last_quarter"
            else -> "phase_waning_crescent"
        }
    }

    fun distanceClass(moonDistanceKm: Double) = when {
        moonDistanceKm < PERIGEE_BELOW_KM -> "perigee"
        moonDistanceKm > APOGEE_ABOVE_KM -> "apogee"
        else -> "mean"
    }

    fun greenwichSiderealDeg(jd: Double): Double {
        val t = (jd - 2451545.0) / 36525.0
        val gmst = 280.46061837 +
            360.98564736629 * (jd - 2451545.0) +
            0.000387933 * t * t -
            t * t * t / 38_710_000.0
        return Astro.normalizeAngle(gmst)
    }

    fun sublunarLongitudeDeg(moonLongitudeDeg: Double, jd: Double) =
        Astro.normalizeAngle(moonLongitudeDeg - greenwichSiderealDeg(jd))

    fun lunarHourAngleDeg(longitudeDeg: Double, moonLongitudeDeg: Double, jd: Double) =
        Astro.normalizeAngle(longitudeDeg - sublunarLongitudeDeg(moonLongitudeDeg, jd))

    fun markerAngleDeg(elongationDeg: Double, hourAngleDeg: Double) =
        Astro.normalizeAngle(elongationDeg + hourAngleDeg)

    fun relativeLevel(hourAngleDeg: Double) =
        cos(Math.toRadians(2.0 * Astro.normalizeAngle(hourAngleDeg)))

    fun relativeHeight(hourAngleDeg: Double) = (relativeLevel(hourAngleDeg) + 1.0) / 2.0

    fun semidiurnalFactor(latitudeDeg: Double): Double {
        val c = cos(Math.toRadians(latitudeDeg))
        return c * c
    }

    fun localTideState(hourAngleDeg: Double): String {
        val level = relativeLevel(hourAngleDeg)
        if (level >= NEAR_TIDE - 1e-9) return "high"
        if (level <= -NEAR_TIDE + 1e-9) return "low"
        val rad = Math.toRadians(2.0 * Astro.normalizeAngle(hourAngleDeg))
        return if (sin(rad) < 0) "rising" else "falling"
    }

    fun nextHighAndLow(hourAngleDeg: Double) = HighAndLow(
        Upcoming("high", min(hoursUntil(hourAngleDeg, 0.0, true), hoursUntil(hourAngleDeg, 180.0, true))),
        Upcoming("low", min(hoursUntil(hourAngleDeg, 90.0, true), hoursUntil(hourAngleDeg, 270.0, true))),
    )

    fun tidesOnLocalDay(hourAngleDeg: Double, epochMillis: Long, zone: ZoneId): List<DayTide> {
        val zdt = Instant.ofEpochMilli(epochMillis).atZone(zone)
        val start = zdt.toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
        val end = zdt.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val period = 360.0 / HOUR_ANGLE_DEG_PER_HOUR
        val events = ArrayList<DayTide>()
        collectDay(events, "high", doubleArrayOf(0.0, 180.0), hourAngleDeg, epochMillis, start, end, period)
        collectDay(events, "low", doubleArrayOf(90.0, 270.0), hourAngleDeg, epochMillis, start, end, period)
        events.sortBy { it.epochMillis }
        val unique = ArrayList<DayTide>()
        for (event in events) {
            val prev = unique.lastOrNull()
            if (prev != null && event.kind == prev.kind && event.epochMillis - prev.epochMillis < 60_000) continue
            unique += event
        }
        return unique
    }

    fun localPlace(
        latitudeDeg: Double,
        longitudeDeg: Double,
        moonLongitudeDeg: Double,
        epochMillis: Long,
        zone: ZoneId,
    ): LocalPlace {
        val jd = epochMillis / 86_400_000.0 + JD_UNIX_EPOCH
        val hour = lunarHourAngleDeg(longitudeDeg, moonLongitudeDeg, jd)
        return LocalPlace(
            latitudeDeg, longitudeDeg, hour, localTideState(hour), relativeHeight(hour),
            semidiurnalFactor(latitudeDeg), nextHighAndLow(hour),
            tidesOnLocalDay(hour, epochMillis, zone),
        )
    }

    fun report(whenAt: ZonedDateTime): Report {
        val utc = whenAt.withZoneSameInstant(ZoneOffset.UTC)
        val jd = Astro.julianDate(utc)
        var start = Astro.previousPhaseJd(jd, 0.0)
        var end = Astro.nextPhaseJd(jd, 0.0)
        if (!(end > start + 1.0)) end = Astro.nextPhaseJd(start + 1.0, 0.0)
        val span = end - start
        var nowFraction = if (span <= 0) 0.0 else (jd - start) / span
        if (nowFraction < 0) nowFraction = 0.0
        if (nowFraction > 1) nowFraction = 1.0

        val samples = ArrayList<Sample>(SAMPLE_COUNT)
        var nowIndex = 0
        var best = Double.POSITIVE_INFINITY
        for (i in 0 until SAMPLE_COUNT) {
            val t = start + span * i / (SAMPLE_COUNT - 1.0)
            samples += sampleAt(t, jd)
            val miss = abs(t - jd)
            if (miss < best) {
                best = miss
                nowIndex = i
            }
        }
        val nextSpring = min(Astro.nextPhaseJd(jd, 0.0), Astro.nextPhaseJd(jd, 180.0))
        val nextNeap = min(Astro.nextPhaseJd(jd, 90.0), Astro.nextPhaseJd(jd, 270.0))
        return Report(
            utc.toInstant().toString(),
            SIDEREAL_MONTH_DAYS,
            Astro.SYNODIC_MONTH,
            nowIndex,
            nowFraction,
            sampleAt(jd, jd),
            Instant.ofEpochMilli(epochMillis(nextSpring)).toString(),
            Instant.ofEpochMilli(epochMillis(nextNeap)).toString(),
            samples,
        )
    }

    fun sampleAt(jd: Double, jdNow: Double = jd): Sample {
        val pos = Astro.moonSunPosition(jd)
        val elong = pos.elongationLongitude
        val lunar = lunarForce(pos.moonDistanceKm)
        val solar = solarForce(pos.sunDistanceKm)
        val score = alignmentScore(elong)
        return Sample(
            jd - jdNow,
            epochMillis(jd),
            elong,
            pos.moonDistanceKm,
            pos.sunDistanceKm,
            pos.illuminatedFraction,
            lunar,
            solar,
            amplitude(lunar, solar, elong),
            regime(score),
            alignment(score),
            score,
            phaseKey(elong),
            distanceClass(pos.moonDistanceKm),
            pos.moonLon,
            pos.sunLon,
        )
    }

    /** Interpolate two samples for the scrubber. */
    fun mix(a: Sample, b: Sample, t: Double): Sample {
        val u = t.coerceIn(0.0, 1.0)
        fun lerp(x: Double, y: Double) = x + (y - x) * u
        fun lerpAngle(x: Double, y: Double): Double {
            var d = y - x
            if (d > 180) d -= 360
            if (d < -180) d += 360
            return Astro.normalizeAngle(x + d * u)
        }
        val elong = lerpAngle(a.elongationDeg, b.elongationDeg)
        val score = alignmentScore(elong)
        return Sample(
            lerp(a.offsetDays, b.offsetDays),
            lerp(a.epochMillis.toDouble(), b.epochMillis.toDouble()).roundToLong(),
            elong,
            lerp(a.moonDistanceKm, b.moonDistanceKm),
            lerp(a.sunDistanceKm, b.sunDistanceKm),
            lerp(a.illuminated, b.illuminated),
            lerp(a.lunarForce, b.lunarForce),
            lerp(a.solarForce, b.solarForce),
            lerp(a.amplitude, b.amplitude),
            regime(score),
            alignment(score),
            score,
            phaseKey(elong),
            distanceClass(lerp(a.moonDistanceKm, b.moonDistanceKm)),
            lerpAngle(a.moonLongitudeDeg, b.moonLongitudeDeg),
            lerpAngle(a.sunLongitudeDeg, b.sunLongitudeDeg),
        )
    }

    fun sampleAtFraction(report: Report, fraction: Double): Sample {
        val samples = report.samples
        if (samples.isEmpty()) return report.current
        val f = fraction.coerceIn(0.0, 1.0) * (samples.size - 1)
        val i = f.toInt().coerceIn(0, samples.lastIndex)
        val j = (i + 1).coerceAtMost(samples.lastIndex)
        return mix(samples[i], samples[j], f - i)
    }

    private fun collectDay(
        events: MutableList<DayTide>,
        kind: String,
        targets: DoubleArray,
        hourAngleDeg: Double,
        epochMillis: Long,
        start: Long,
        end: Long,
        periodHours: Double,
    ) {
        for (target in targets) {
            val first = hoursUntil(hourAngleDeg, target, false)
            for (k in -3..3) {
                val hours = first + k * periodHours
                val ms = epochMillis + (hours * 3_600_000.0).roundToLong()
                if (ms in start until end) events += DayTide(kind, ms)
            }
        }
    }

    private fun hoursUntil(hourAngleDeg: Double, targetDeg: Double, strictFuture: Boolean): Double {
        var delta = Astro.normalizeAngle(targetDeg - hourAngleDeg)
        if (strictFuture && delta < 1e-4) delta = 360.0
        return delta / HOUR_ANGLE_DEG_PER_HOUR
    }

    private fun epochMillis(jd: Double) = ((jd - JD_UNIX_EPOCH) * 86_400_000.0).roundToLong()
}
