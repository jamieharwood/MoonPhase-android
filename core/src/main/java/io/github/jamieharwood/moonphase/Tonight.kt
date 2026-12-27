package io.github.jamieharwood.moonphase

import java.time.ZonedDateTime
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Planets and the Moon for the night ahead, calculated on the device from the same
 * JPL Keplerian elements and lunar ephemeris as the rest of Orbitly.
 */
object Tonight {
    data class Body(
        val name: String,
        val altitudeDeg: Double,
        val azimuthDeg: Double,
        val raHours: Double,
        val decDeg: Double,
        val elongationDeg: Double,
        val distanceAu: Double,
        val visible: Boolean,
    )

    data class Report(
        val bodies: List<Body>,
        val moon: Body,
        val sunAltitudeDeg: Double,
        val dark: Boolean,
    )

    private val PLANETS = listOf(
        Astro.MERCURY, Astro.VENUS, Astro.MARS, Astro.JUPITER, Astro.SATURN,
        Astro.URANUS, Astro.NEPTUNE,
    )

    fun report(whenAt: ZonedDateTime, latitude: Double, longitude: Double): Report {
        val sun = sunAltAz(whenAt, latitude, longitude)
        val bodies = PLANETS.map { planetBody(it, whenAt, latitude, longitude) }
        val moon = moonBody(whenAt, latitude, longitude)
        return Report(bodies, moon, sun.first, sun.first < -6.0)
    }

    fun planetBody(planet: Astro.Planet, whenAt: ZonedDateTime, lat: Double, lon: Double): Body {
        val earth = Astro.EARTH.heliocentricPosition(whenAt)
        val pos = planet.heliocentricPosition(whenAt)
        val geo = doubleArrayOf(pos[0] - earth[0], pos[1] - earth[1], pos[2] - earth[2])
        val dist = sqrt(geo[0] * geo[0] + geo[1] * geo[1] + geo[2] * geo[2])
        val (ra, dec) = eclipticToEquatorial(geo, Astro.axialTiltDeg(whenAt))
        val (alt, az) = equatorialToHorizontal(ra, dec, whenAt, lat, lon)
        val sun = Astro.EARTH.heliocentricPosition(whenAt) // unused; elongation from Earth-Sun-planet
        val sunGeo = doubleArrayOf(-earth[0], -earth[1], -earth[2])
        val elong = angleBetween(geo, sunGeo)
        return Body(planet.name, alt, az, Math.toDegrees(ra) / 15.0, Math.toDegrees(dec), elong, dist, alt > 0)
    }

    fun moonBody(whenAt: ZonedDateTime, lat: Double, lon: Double): Body {
        val pos = Astro.moonSunPosition(Astro.julianDate(whenAt))
        val lonR = Math.toRadians(pos.moonLon)
        val latR = Math.toRadians(pos.moonLat)
        val geo = doubleArrayOf(
            cos(latR) * cos(lonR),
            cos(latR) * sin(lonR),
            sin(latR),
        )
        val (ra, dec) = eclipticToEquatorial(geo, Astro.axialTiltDeg(whenAt))
        val (alt, az) = equatorialToHorizontal(ra, dec, whenAt, lat, lon)
        return Body("Moon", alt, az, Math.toDegrees(ra) / 15.0, Math.toDegrees(dec), pos.elongationLongitude, pos.moonDistanceKm / Astro.KM_PER_AU, alt > 0)
    }

    fun radiantAltAz(raDeg: Double, decDeg: Double, whenAt: ZonedDateTime, lat: Double, lon: Double): Pair<Double, Double> =
        equatorialToHorizontal(Math.toRadians(raDeg), Math.toRadians(decDeg), whenAt, lat, lon)

    fun sunAltAz(whenAt: ZonedDateTime, lat: Double, lon: Double): Pair<Double, Double> {
        val (dec, eqTimeMin) = Astro.solarPosition(whenAt)
        val utc = whenAt.withZoneSameInstant(java.time.ZoneOffset.UTC)
        val minutes = utc.hour * 60.0 + utc.minute + utc.second / 60.0
        val trueSolar = minutes + eqTimeMin + 4.0 * lon
        val hourAngle = Math.toRadians(trueSolar / 4.0 - 180.0)
        val latR = Math.toRadians(lat)
        val sinAlt = sin(latR) * sin(dec) + cos(latR) * cos(dec) * cos(hourAngle)
        val alt = Math.toDegrees(asin(sinAlt.coerceIn(-1.0, 1.0)))
        val az = Math.toDegrees(
            atan2(
                -sin(hourAngle),
                tanCompat(dec) * cos(latR) - sin(latR) * cos(hourAngle),
            ),
        )
        return alt to Astro.normalizeAngle(az)
    }

    private fun tanCompat(x: Double) = sin(x) / cos(x)

    private fun eclipticToEquatorial(ecl: DoubleArray, obliquityDeg: Double): Pair<Double, Double> {
        val eps = Math.toRadians(obliquityDeg)
        val x = ecl[0]
        val y = ecl[1] * cos(eps) - ecl[2] * sin(eps)
        val z = ecl[1] * sin(eps) + ecl[2] * cos(eps)
        val ra = atan2(y, x)
        val dec = atan2(z, sqrt(x * x + y * y))
        return ra to dec
    }

    private fun equatorialToHorizontal(
        raRad: Double, decRad: Double, whenAt: ZonedDateTime, lat: Double, lon: Double,
    ): Pair<Double, Double> {
        val jd = Astro.julianDate(whenAt)
        val lst = Math.toRadians(Astro.normalizeAngle(Tides.greenwichSiderealDeg(jd) + lon))
        val ha = lst - raRad
        val latR = Math.toRadians(lat)
        val sinAlt = sin(latR) * sin(decRad) + cos(latR) * cos(decRad) * cos(ha)
        val alt = Math.toDegrees(asin(sinAlt.coerceIn(-1.0, 1.0)))
        val az = Math.toDegrees(atan2(-sin(ha), tanCompat(decRad) * cos(latR) - sin(latR) * cos(ha)))
        return alt to Astro.normalizeAngle(az)
    }

    private fun angleBetween(a: DoubleArray, b: DoubleArray): Double {
        val na = sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2])
        val nb = sqrt(b[0] * b[0] + b[1] * b[1] + b[2] * b[2])
        if (na < 1e-12 || nb < 1e-12) return 0.0
        val c = ((a[0] * b[0] + a[1] * b[1] + a[2] * b[2]) / (na * nb)).coerceIn(-1.0, 1.0)
        return Math.toDegrees(kotlin.math.acos(c))
    }
}
