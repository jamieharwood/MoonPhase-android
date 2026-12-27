package io.github.jamieharwood.moonphase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Scene3dTest {
    @Test fun projectKeepsOrigin() {
        val p = Scene3d.project(0.0, 0.0, 0.0, -0.42, 0.78)
        assertEquals(0.0, p.x, 1e-9)
        assertEquals(0.0, p.y, 1e-9)
    }

    @Test fun dragChangesAzimuthAndClampsTilt() {
        val v = Scene3d.applyPointerDrag(0.0, 0.1, 40.0, 80.0)
        assertTrue(v.azimuth > 0)
        assertEquals(0.0, v.tilt, 1e-9)
    }

    @Test fun visualRadiusGrowsWithAltitude() {
        assertTrue(Scene3d.visualRadius(420.0) > Scene3d.visualRadius(200.0))
        assertTrue(Scene3d.visualRadius(900.0) > Scene3d.visualRadius(550.0))
    }

    @Test fun flybyClosestApproachIsTheMissDistance() {
        val samples = Scene3d.flybySamples(2.5, 65)
        val mid = samples[samples.size / 2]
        val r = kotlin.math.hypot(mid.x, kotlin.math.hypot(mid.y, mid.z))
        assertEquals(2.5, r, 0.15)
    }

    @Test fun pinchZoomStaysInRange() {
        assertEquals(Scene3d.NEO_ZOOM_MAX, Scene3d.pinchZoom(3.0, 4.0, Scene3d.NEO_ZOOM_MIN, Scene3d.NEO_ZOOM_MAX), 1e-9)
        assertEquals(Scene3d.NEO_ZOOM_MIN, Scene3d.pinchZoom(1.0, 0.1, Scene3d.NEO_ZOOM_MIN, Scene3d.NEO_ZOOM_MAX), 1e-9)
    }

    @Test fun domeZenithIsCentre() {
        val p = Scene3d.domePoint(0.0, 90.0, 100.0, 100.0, 50.0)!!
        assertEquals(100.0, p.x, 1e-6)
        assertEquals(100.0, p.y, 1e-6)
    }
}
