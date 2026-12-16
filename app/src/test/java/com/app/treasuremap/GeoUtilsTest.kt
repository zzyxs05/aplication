package com.app.treasuremap

import com.app.treasuremap.contract.model.GeoPoint
import com.app.treasuremap.core.util.formatDistance
import com.app.treasuremap.core.util.haversineMeters
import com.app.treasuremap.core.util.offsetMeters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoUtilsTest {

    @Test
    fun haversine_samePoint_isZero() {
        val p = GeoPoint(25.04, 102.70)
        assertEquals(0.0, haversineMeters(p, p), 1e-9)
    }

    @Test
    fun haversine_oneThousandthDegreeLat_isAbout111Meters() {
        val a = GeoPoint(25.040, 102.700)
        val b = GeoPoint(25.041, 102.700)
        // 子午线 1° ≈ 111.19 km（R = 6371 km）
        assertEquals(111.19, haversineMeters(a, b), 0.2)
    }

    @Test
    fun haversine_isSymmetric() {
        val a = GeoPoint(25.040, 102.700)
        val b = GeoPoint(25.045, 102.710)
        assertEquals(haversineMeters(a, b), haversineMeters(b, a), 1e-9)
    }

    @Test
    fun offsetMeters_north_isAboutRequestedMeters() {
        val center = GeoPoint(25.040, 102.700)
        val moved = offsetMeters(center, 100.0, 0.0)
        assertTrue(moved.lat > center.lat)
        assertEquals(center.lng, moved.lng, 1e-9)
        assertEquals(100.0, haversineMeters(center, moved), 0.5)
    }

    @Test
    fun offsetMeters_east_isAboutRequestedMeters() {
        val center = GeoPoint(25.040, 102.700)
        val moved = offsetMeters(center, 100.0, 90.0)
        assertTrue(moved.lng > center.lng)
        assertEquals(center.lat, moved.lat, 1e-9)
        assertEquals(100.0, haversineMeters(center, moved), 0.5)
    }

    @Test
    fun formatDistance_underOneKm_showsMeters() {
        assertEquals("0m", formatDistance(0.0))
        assertEquals("500m", formatDistance(500.7))
        assertEquals("999m", formatDistance(999.9))
    }

    @Test
    fun formatDistance_betweenOneAndTenKm_keepsOneDecimal() {
        assertEquals("1.0km", formatDistance(1000.0))
        assertEquals("1.5km", formatDistance(1500.0))
    }

    @Test
    fun formatDistance_tenKmAndAbove_showsWholeKm() {
        assertEquals("12km", formatDistance(12345.0))
    }
}
