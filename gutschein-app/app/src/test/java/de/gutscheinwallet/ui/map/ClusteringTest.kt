package de.gutscheinwallet.ui.map

import org.junit.Assert.assertEquals
import org.junit.Test

class ClusteringTest {
    @Test
    fun nearbyPointsAreGroupedFarOnesStaySingle() {
        val points = listOf(
            ClusterPoint("a", 100.0, 100.0),
            ClusterPoint("b", 120.0, 110.0),
            ClusterPoint("c", 400.0, 400.0),
            ClusterPoint("d", 105.0, 140.0),
        )
        val clusters = clusterPoints(points, radiusPx = 50.0)
        assertEquals(2, clusters.size)
        assertEquals(listOf("a", "b", "d"), clusters[0].items)
        assertEquals(listOf("c"), clusters[1].items)
        assertEquals(325.0 / 3, clusters[0].x, 0.001)
    }

    @Test
    fun mercatorDoublesPerZoomLevel() {
        val (x1, y1) = mercatorPixels(52.52, 13.405, 10.0)
        val (x2, y2) = mercatorPixels(52.52, 13.405, 11.0)
        assertEquals(x1 * 2, x2, 0.001)
        assertEquals(y1 * 2, y2, 0.001)
        // Berlin liegt bei Zoom 0 etwas rechts der Mitte und oberhalb
        val (x0, y0) = mercatorPixels(52.52, 13.405, 0.0)
        assertEquals(137.53, x0, 0.01)
        assertEquals(83.9, y0, 0.1)
    }
}
