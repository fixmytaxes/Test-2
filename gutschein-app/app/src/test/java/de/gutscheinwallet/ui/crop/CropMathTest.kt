package de.gutscheinwallet.ui.crop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CropMathTest {
    private val rect = CropRect(0.2f, 0.2f, 0.8f, 0.8f)
    private val tol = 0.05f

    @Test
    fun hitTestPrefersCornersThenEdgesThenMove() {
        assertEquals(CropHandle.TOP_LEFT, hitTest(rect, 0.21f, 0.19f, tol, tol))
        assertEquals(CropHandle.BOTTOM_RIGHT, hitTest(rect, 0.8f, 0.82f, tol, tol))
        assertEquals(CropHandle.LEFT, hitTest(rect, 0.18f, 0.5f, tol, tol))
        assertEquals(CropHandle.BOTTOM, hitTest(rect, 0.5f, 0.79f, tol, tol))
        assertEquals(CropHandle.MOVE, hitTest(rect, 0.5f, 0.5f, tol, tol))
        assertEquals(CropHandle.NONE, hitTest(rect, 0.05f, 0.5f, tol, tol))
    }

    @Test
    fun dragKeepsBoundsAndMinimumSize() {
        val grown = rect.drag(CropHandle.TOP_LEFT, -0.5f, -0.5f)
        assertEquals(0f, grown.left, 1e-6f)
        assertEquals(0f, grown.top, 1e-6f)
        val shrunk = rect.drag(CropHandle.RIGHT, -1f, 0f)
        assertEquals(CropRect.MIN_SIZE, shrunk.width, 1e-6f)
        val moved = rect.drag(CropHandle.MOVE, 0.5f, -0.5f)
        assertEquals(1f, moved.right, 1e-6f)
        assertEquals(0f, moved.top, 1e-6f)
        assertEquals(rect.width, moved.width, 1e-6f)
        assertEquals(rect.height, moved.height, 1e-6f)
        assertEquals(rect, rect.drag(CropHandle.NONE, 0.3f, 0.3f))
    }

    @Test
    fun fullDetection() {
        assertTrue(CropRect.FULL.isFull)
        assertFalse(rect.isFull)
    }
}
