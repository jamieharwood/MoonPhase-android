package io.github.jamieharwood.moonphase

import io.github.jamieharwood.moonphase.data.SkyFeeds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SkyFeedsParseTest {
    @Test fun flareClasses() {
        assertEquals("X1.0", SkyFeeds.flareClass(1e-4))
        assertEquals("M5.0", SkyFeeds.flareClass(5e-5))
        assertEquals("C2.0", SkyFeeds.flareClass(2e-6))
        assertEquals("B3.0", SkyFeeds.flareClass(3e-7))
    }

    @Test fun cadApproachesSkipBadRowsAndPastDates() {
        val json = """
        {"fields":["des","orbit_id","jd","cd","dist","dist_min","dist_max","v_rel","v_inf","t_sigma_f","h","diameter","diameter_sigma","fullname"],
         "data":[
           ["2010 VQ","21","2461386.704","2026-Dec-12 04:54","0.050","0.049","0.051","5.0","4.9","< 00:01","20.0",null,null,"       (2010 VQ)"],
           ["NOT A DATE","1","0","not-a-date","0.010","0.010","0.010","1.0","1.0","00:01","21",null,null,"(skip me)"],
           ["2099 ZZ","2","2480000","2099-Jan-23 21:17","0.015","0.014","0.016","3.3","3.2","< 00:01","25.5",null,null,"(2099 ZZ)"]
         ]}
        """.trimIndent()
        val list = SkyFeeds.parseApproaches(json)
        assertTrue(list.any { it.name.contains("2099") })
        assertTrue(list.none { it.name.contains("skip") })
    }

    @Test fun cometsKeepUpcomingBrightOnes() {
        val json = """
        {"objects":[
          {"fullname":"C/2025 B2 (Bright)","current_mag":"5.5","is_active":true,"peak_mag":"4.0","peak_mag_date":"2026-04-02","perihelion_date":"2026-04-10"},
          {"fullname":"C/2020 Z1 (Dim)","current_mag":"12.0","is_active":true,"peak_mag":"11","peak_mag_date":"2026-01-01","perihelion_date":"2026-01-01"},
          {"fullname":"C/2019 Y1 (Inactive)","current_mag":"4.0","is_active":false,"peak_mag":"3","peak_mag_date":"2026-01-01","perihelion_date":"2026-01-01"}
        ]}
        """.trimIndent()
        val list = SkyFeeds.parseComets(json, LocalDate.of(2026, 3, 1), 10.0)
        assertEquals(1, list.size)
        assertEquals("C/2025 B2 (Bright)", list[0].name)
    }

    @Test fun launchesReadCrewedFlag() {
        val json = """
        {"results":[
          {"name":"Falcon 9 | Starlink","net":"2026-12-28T00:00:00Z","launch_service_provider":{"name":"SpaceX"},
           "rocket":{"configuration":{"name":"Falcon 9"}},"pad":{"name":"SLC-40"},"status":{"name":"Go"},
           "mission":{"type":"Communications","crew":[]}},
          {"name":"Crew Dragon","net":"2026-12-29T00:00:00Z","launch_service_provider":{"name":"SpaceX"},
           "rocket":{"configuration":{"name":"Falcon 9"}},"pad":{"name":"LC-39A"},"status":{"name":"Go"},
           "mission":{"type":"Human Exploration","crew":[{"role":"Commander"}]}}
        ]}
        """.trimIndent()
        val list = SkyFeeds.parseLaunches(json)
        assertEquals(2, list.size)
        assertTrue(list[1].crewed)
        assertTrue(!list[0].crewed)
    }
}
