package io.github.jamieharwood.moonphase

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * Annual meteor showers for the Radiant sky card. Windows, peaks, rates, radiants and
 * guide stars follow the IMO working list and the IAU Meteor Data Center, matching the
 * web app's MeteorShowerCalendar.
 */
object MeteorShowers {
    val FIRST: LocalDate = LocalDate.of(1900, 1, 1)
    val LAST: LocalDate = LocalDate.of(2100, 12, 31)
    const val PEAKING_SOON_DAYS = 3

    const val ACTIVE = "active"
    const val PEAKING = "peaking"
    const val PEAKING_SOON = "peaking_soon"
    const val UPCOMING = "upcoming"

    const val MOON_EXCELLENT = "excellent"
    const val MOON_GOOD = "good"
    const val MOON_FAIR = "fair"
    const val MOON_POOR = "poor"

    data class GuideStar(val name: String, val raDeg: Double, val decDeg: Double, val magnitude: Double)

    data class Shower(
        val id: String,
        val name: String,
        val constellation: String,
        val status: String,
        val activeStart: String,
        val activeEnd: String,
        val peakDate: String,
        val daysToPeak: Long,
        val daysUntilActive: Long,
        val daysRemaining: Long,
        val zhr: Int,
        val velocityKmS: Int,
        val parentBody: String,
        val radiantRaDeg: Double,
        val radiantDecDeg: Double,
        val radiantRaHours: Double,
        val viewingHint: String,
        val moonIlluminationPercent: Int,
        val moonRating: String,
        val peakMoonIlluminationPercent: Int,
        val peakMoonRating: String,
        val guideStars: List<GuideStar>,
    )

    data class Report(val asOf: String, val highlightId: String, val showers: List<Shower>)

    private data class Def(
        val id: String, val name: String,
        val startMonth: Int, val startDay: Int, val endMonth: Int, val endDay: Int,
        val peakMonth: Int, val peakDay: Int,
        val zhr: Int, val velocityKmS: Int, val parentBody: String, val constellation: String,
        val raDeg: Double, val decDeg: Double, val viewingHint: String, val guideStars: List<GuideStar>,
    )

    private data class Span(val start: LocalDate, val peak: LocalDate, val end: LocalDate)

    private fun star(name: String, raDeg: Double, decDeg: Double, magnitude: Double) =
        GuideStar(name, raDeg, decDeg, magnitude)

    private val SHOWERS = listOf(
        Def("quadrantids", "Quadrantids", 12, 28, 1, 12, 1, 3, 110, 41, "2003 EH1", "bootes", 230.0, 49.0, "pre_dawn", listOf(
            star("Arcturus", 213.92, 19.18, -0.05), star("Izar", 221.25, 27.07, 2.37),
            star("Nekkar", 225.49, 40.39, 3.49), star("Seginus", 218.02, 38.31, 3.03),
            star("Alkaid", 206.89, 49.31, 1.86), star("Mizar", 200.98, 54.93, 2.23))),
        Def("lyrids", "Lyrids", 4, 14, 4, 30, 4, 22, 18, 49, "C/1861 G1 (Thatcher)", "lyra", 271.0, 34.0, "after_midnight", listOf(
            star("Vega", 279.23, 38.78, 0.03), star("Sheliak", 282.52, 33.36, 3.52),
            star("Sulafat", 284.74, 32.69, 3.25), star("Deneb", 310.36, 45.28, 1.25),
            star("Altair", 297.70, 8.87, 0.76))),
        Def("eta_aquariids", "Eta Aquariids", 4, 19, 5, 28, 5, 6, 50, 66, "1P/Halley", "aquarius", 338.0, -1.0, "pre_dawn_south", listOf(
            star("Sadalmelik", 331.45, -0.32, 2.94), star("Sadalsuud", 322.89, -5.57, 2.90),
            star("Skat", 343.66, -15.82, 3.27), star("Fomalhaut", 344.41, -29.62, 1.16),
            star("Markab", 346.19, 15.21, 2.49))),
        Def("delta_aquariids", "Southern Delta Aquariids", 7, 12, 8, 23, 7, 30, 25, 41, "96P/Machholz", "aquarius", 340.0, -16.0, "pre_dawn_south", listOf(
            star("Skat", 343.66, -15.82, 3.27), star("Fomalhaut", 344.41, -29.62, 1.16),
            star("Sadalmelik", 331.45, -0.32, 2.94), star("Sadalsuud", 322.89, -5.57, 2.90),
            star("Deneb Algedi", 326.76, -16.13, 2.85))),
        Def("perseids", "Perseids", 7, 17, 8, 24, 8, 12, 100, 59, "109P/Swift-Tuttle", "perseus", 48.0, 58.0, "after_midnight", listOf(
            star("Mirfak", 51.08, 49.86, 1.79), star("Algol", 47.04, 40.96, 2.12),
            star("Capella", 79.17, 45.99, 0.08), star("Aldebaran", 68.98, 16.51, 0.87),
            star("Schedar", 10.13, 56.54, 2.24), star("Almach", 30.97, 42.33, 2.10))),
        Def("draconids", "Draconids", 10, 6, 10, 10, 10, 8, 10, 21, "21P/Giacobini-Zinner", "draco", 262.0, 54.0, "evening", listOf(
            star("Rastaban", 262.61, 52.30, 2.79), star("Eltanin", 269.15, 51.49, 2.24),
            star("Vega", 279.23, 38.78, 0.03), star("Deneb", 310.36, 45.28, 1.25),
            star("Kochab", 222.68, 74.16, 2.07))),
        Def("orionids", "Orionids", 10, 2, 11, 7, 10, 21, 20, 66, "1P/Halley", "orion", 95.0, 16.0, "after_midnight", listOf(
            star("Betelgeuse", 88.79, 7.41, 0.45), star("Bellatrix", 81.28, 6.35, 1.64),
            star("Alnilam", 84.05, -1.20, 1.69), star("Alnitak", 85.19, -1.94, 1.74),
            star("Rigel", 78.63, -8.20, 0.13), star("Saiph", 86.94, -9.67, 2.06),
            star("Alhena", 99.43, 16.40, 1.90))),
        Def("s_taurids", "Southern Taurids", 9, 10, 11, 20, 11, 5, 5, 27, "2P/Encke", "taurus", 52.0, 15.0, "all_night", listOf(
            star("Aldebaran", 68.98, 16.51, 0.87), star("Alcyone", 56.87, 24.11, 2.87),
            star("Elnath", 81.57, 28.61, 1.65), star("Capella", 79.17, 45.99, 0.08),
            star("Hamal", 31.79, 23.46, 2.01))),
        Def("n_taurids", "Northern Taurids", 10, 20, 12, 10, 11, 12, 5, 29, "2P/Encke", "taurus", 58.0, 22.0, "all_night", listOf(
            star("Aldebaran", 68.98, 16.51, 0.87), star("Alcyone", 56.87, 24.11, 2.87),
            star("Elnath", 81.57, 28.61, 1.65), star("Capella", 79.17, 45.99, 0.08),
            star("Hamal", 31.79, 23.46, 2.01))),
        Def("leonids", "Leonids", 11, 6, 11, 30, 11, 17, 15, 71, "55P/Tempel-Tuttle", "leo", 152.0, 22.0, "pre_dawn", listOf(
            star("Regulus", 152.09, 11.97, 1.36), star("Algieba", 154.99, 19.84, 2.08),
            star("Zosma", 168.53, 20.52, 2.56), star("Denebola", 177.26, 14.57, 2.14))),
        Def("geminids", "Geminids", 12, 4, 12, 17, 12, 14, 150, 35, "3200 Phaethon", "gemini", 112.0, 33.0, "all_night", listOf(
            star("Pollux", 116.33, 28.03, 1.14), star("Castor", 113.65, 31.89, 1.58),
            star("Betelgeuse", 88.79, 7.41, 0.45), star("Rigel", 78.63, -8.20, 0.13),
            star("Alnilam", 84.05, -1.20, 1.69), star("Procyon", 114.83, 5.22, 0.37),
            star("Capella", 79.17, 45.99, 0.08))),
        Def("ursids", "Ursids", 12, 17, 12, 26, 12, 22, 10, 33, "8P/Tuttle", "ursa_minor", 217.0, 76.0, "all_night", listOf(
            star("Polaris", 37.95, 89.26, 1.98), star("Kochab", 222.68, 74.16, 2.07),
            star("Pherkad", 230.18, 71.83, 3.00))),
    )

    fun clamp(date: LocalDate): LocalDate = when {
        date.isBefore(FIRST) -> FIRST
        date.isAfter(LAST) -> LAST
        else -> date
    }

    fun moonRating(illuminationPercent: Int): String {
        val lit = illuminationPercent.coerceIn(0, 100)
        return when {
            lit <= 20 -> MOON_EXCELLENT
            lit <= 45 -> MOON_GOOD
            lit <= 70 -> MOON_FAIR
            else -> MOON_POOR
        }
    }

    fun moonIllumination(date: LocalDate): Int =
        Astro.MoonPhase.at(ZonedDateTime.of(date, LocalTime.NOON, ZoneOffset.UTC)).illuminationPercent

    fun report(today: LocalDate): Report {
        val day = clamp(today)
        val todayLit = moonIllumination(day)
        val todayRating = moonRating(todayLit)
        val showers = SHOWERS.map { view(it, day, todayLit, todayRating) }
            .sortedWith(compareBy<Shower> { LocalDate.parse(it.peakDate) }.thenBy { it.id })
        val highlight = showers.minWith(::compareHighlight).id
        return Report(day.toString(), highlight, showers)
    }

    fun compareHighlight(a: Shower, b: Shower): Int {
        val rank = statusRank(a.status).compareTo(statusRank(b.status))
        if (rank != 0) return rank
        val within = when (a.status) {
            PEAKING -> 0
            PEAKING_SOON, UPCOMING -> a.daysToPeak.compareTo(b.daysToPeak)
            ACTIVE -> compareActive(a, b)
            else -> 0
        }
        if (within != 0) return within
        val zhr = b.zhr.compareTo(a.zhr)
        if (zhr != 0) return zhr
        return a.id.compareTo(b.id)
    }

    private fun compareActive(a: Shower, b: Shower): Int {
        val aAhead = a.daysToPeak >= 0
        val bAhead = b.daysToPeak >= 0
        if (aAhead != bAhead) return if (aAhead) -1 else 1
        return if (aAhead) a.daysToPeak.compareTo(b.daysToPeak) else b.daysToPeak.compareTo(a.daysToPeak)
    }

    private fun statusRank(status: String) = when (status) {
        PEAKING -> 0
        PEAKING_SOON -> 1
        ACTIVE -> 2
        UPCOMING -> 3
        else -> 4
    }

    private fun status(today: LocalDate, span: Span): String {
        val open = !today.isBefore(span.start) && !today.isAfter(span.end)
        if (!open) return UPCOMING
        val days = ChronoUnit.DAYS.between(today, span.peak)
        return when {
            days == 0L -> PEAKING
            days in 1..PEAKING_SOON_DAYS.toLong() -> PEAKING_SOON
            else -> ACTIVE
        }
    }

    private fun view(def: Def, today: LocalDate, todayLit: Int, todayRating: String): Shower {
        val span = relevant(def, today)
        val open = !today.isBefore(span.start) && !today.isAfter(span.end)
        val peakLit = moonIllumination(span.peak)
        return Shower(
            def.id, def.name, def.constellation, status(today, span),
            span.start.toString(), span.end.toString(), span.peak.toString(),
            ChronoUnit.DAYS.between(today, span.peak),
            if (today.isBefore(span.start)) ChronoUnit.DAYS.between(today, span.start) else 0,
            if (open) ChronoUnit.DAYS.between(today, span.end) else 0,
            def.zhr, def.velocityKmS, def.parentBody,
            def.raDeg, def.decDeg, raHours(def.raDeg), def.viewingHint,
            todayLit, todayRating, peakLit, moonRating(peakLit),
            def.guideStars,
        )
    }

    private fun relevant(def: Def, today: LocalDate): Span {
        var best: Span? = null
        for (year in today.year - 1..today.year + 1) {
            val span = spanForPeakYear(def, year)
            if (span.end.isBefore(today)) continue
            if (best == null || span.peak.isBefore(best.peak)) best = span
        }
        return best ?: spanForPeakYear(def, today.year + 1)
    }

    private fun spanForPeakYear(def: Def, peakYear: Int): Span {
        val peak = LocalDate.of(peakYear, def.peakMonth, def.peakDay)
        var start = LocalDate.of(peakYear, def.startMonth, def.startDay)
        var end = LocalDate.of(peakYear, def.endMonth, def.endDay)
        if (start.isAfter(peak)) start = start.minusYears(1)
        if (end.isBefore(peak)) end = end.plusYears(1)
        return Span(start, peak, end)
    }

    fun raHours(raDeg: Double) = Math.round((raDeg / 15.0) * 10000.0) / 10000.0
}
