package io.github.jamieharwood.moonphase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class TidesTest {
    @Test fun tidalIndexMatchesTheReportCurve() {
        val whenAt = ZonedDateTime.parse("2026-12-12T12:00:00Z")
        val report = Tides.report(whenAt)
        assertEquals(report.current.amplitude, Tides.tidalIndex(whenAt), 1e-9)
        for (sample in report.samples) {
            assertEquals(sample.amplitude, Tides.tidalIndex(sample.epochMillis), 1e-6)
        }
        assertEquals(Tides.SAMPLE_COUNT, report.samples.size)
    }

    @Test fun tidalIndexRunsFromNeapToSpringOverAMonth() {
        val start = ZonedDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC)
        var lo = Double.POSITIVE_INFINITY
        var hi = Double.NEGATIVE_INFINITY
        for (hour in 0 until 30 * 24 step 6) {
            val index = Tides.tidalIndex(start.plusHours(hour.toLong()))
            lo = minOf(lo, index)
            hi = maxOf(hi, index)
        }
        assertTrue("neap $lo", lo > 0.3 && lo < 0.75)
        assertTrue("spring $hi", hi > 1.3 && hi < 1.9)
    }

    @Test fun meanDistancesAreTheUnitOfTheIndex() {
        assertEquals(1.0, Tides.lunarForce(Tides.MEAN_MOON_DISTANCE_KM), 1e-12)
        assertEquals(Tides.SOLAR_TO_LUNAR, Tides.solarForce(Tides.MEAN_SUN_DISTANCE_KM), 1e-12)
    }

    @Test fun springAtSyzygyAndNeapAtQuadrature() {
        assertEquals("spring", Tides.regime(Tides.alignmentScore(0.0)))
        assertEquals("spring", Tides.regime(Tides.alignmentScore(180.0)))
        assertEquals("neap", Tides.regime(Tides.alignmentScore(90.0)))
        assertEquals("quadrature", Tides.alignment(Tides.alignmentScore(90.0)))
    }
}
