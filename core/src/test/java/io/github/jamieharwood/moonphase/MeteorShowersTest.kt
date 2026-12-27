package io.github.jamieharwood.moonphase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MeteorShowersTest {
    @Test fun moonRatingBands() {
        assertEquals("excellent", MeteorShowers.moonRating(0))
        assertEquals("excellent", MeteorShowers.moonRating(20))
        assertEquals("good", MeteorShowers.moonRating(21))
        assertEquals("fair", MeteorShowers.moonRating(46))
        assertEquals("poor", MeteorShowers.moonRating(71))
    }

    @Test fun geminidsArePeakingSoonOn12December() {
        val report = MeteorShowers.report(LocalDate.of(2026, 12, 12))
        val geminids = report.showers.first { it.id == "geminids" }
        assertEquals("geminids", report.highlightId)
        assertEquals("peaking_soon", geminids.status)
        assertEquals("2026-12-04", geminids.activeStart)
        assertEquals("2026-12-17", geminids.activeEnd)
        assertEquals("2026-12-14", geminids.peakDate)
        assertEquals(2, geminids.daysToPeak)
    }

    @Test fun quadrantidsCrossTheNewYear() {
        val report = MeteorShowers.report(LocalDate.of(2026, 12, 30))
        val q = report.showers.first { it.id == "quadrantids" }
        assertEquals("active", q.status)
        assertEquals("2026-12-28", q.activeStart)
        assertEquals("2027-01-12", q.activeEnd)
        assertEquals("2027-01-03", q.peakDate)
    }

    @Test fun reportListsEveryShower() {
        val report = MeteorShowers.report(LocalDate.of(2026, 8, 1))
        assertEquals(12, report.showers.size)
        assertTrue(report.showers.any { it.id == "perseids" })
    }
}
