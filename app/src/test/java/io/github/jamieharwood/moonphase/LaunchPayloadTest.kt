package io.github.jamieharwood.moonphase

import io.github.jamieharwood.moonphase.data.CardLayout
import io.github.jamieharwood.moonphase.data.SkyFeeds
import io.github.jamieharwood.moonphase.ui.webPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchPayloadTest {
    @Test fun freshLaunchWithOfflineFeedsBuildsPayload() {
        val snap = Astro.compute()
        val payload = webPayload(snap, SkyFeeds.SkyLive(), "system", false)
        assertTrue(payload.bridge().api("/api/space-weather").contains("solarWind"))
        assertTrue(payload.bridge().api("/api/solar-activity").contains("xray"))
        assertTrue(payload.bridge().moonJson().contains("moonPhaseName"))
    }

    @Test fun upgradedFrom120CardOrderStillLaunches() {
        // 1.2.0 saved the visible order and could keep an id this build no longer knows.
        val saved = "history,moon,radiant,tides,tonight,solar,earth,swx,near,passes,deep,events,sky,launches,asteroids,comets,retired-card"
        val order = CardLayout.normalize(saved)
        assertEquals("history", order.first())
        assertTrue(order.containsAll(CardLayout.DEFAULT))
        assertFalse(order.contains("retired-card"))
        val hidden = CardLayout.parseHidden("sky,retired-card")
        assertEquals(setOf("sky"), hidden)
        val snap = Astro.compute()
        webPayload(snap, SkyFeeds.SkyLive(), "dark", false)
    }
}
