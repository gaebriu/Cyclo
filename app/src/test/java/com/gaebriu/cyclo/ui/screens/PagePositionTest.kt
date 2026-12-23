package com.gaebriu.cyclo.ui.screens

import androidx.compose.runtime.BroadcastFrameClock
import com.gaebriu.cyclo.ui.theme.CycloMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** A passagem do dedo para a mola e de volta: sem fotogramas parados nem saltos. */
class PagePositionTest {
    private val clock = BroadcastFrameClock()
    private val pages = PagePosition(2f, CoroutineScope(Dispatchers.Unconfined + clock))
    private var now = 0L

    private fun frame(): Float {
        now += 8_333_333L
        clock.sendFrame(now)
        return pages.value
    }

    private fun release(target: Float, velocity: Float) {
        pages.springTo(target, CycloMotion.ScreenRiseSpring, velocity)
        // Depois de largar: o primeiro fotograma mede o tempo desde aí.
        now = System.nanoTime()
    }

    @Test
    fun theSpringMovesOnTheFrameAfterTheFinger() {
        pages.grab()
        pages.moveTo(2.2f)
        release(target = 3f, velocity = 4f)
        val first = frame() - 2.2f
        // 4 páginas/s durante um fotograma: o movimento do dedo continua, nem parado nem aos saltos.
        assertTrue("andou $first no primeiro fotograma", first in 0.02f..0.05f)
        var last = pages.value
        repeat(400) {
            val value = frame()
            assertTrue("recuou ou saltou: $last para $value", value >= last - 0.0001f && value - last < 0.06f)
            last = value
        }
        assertEquals(3f, pages.value, 0f)
        assertFalse(pages.running)
    }

    @Test
    fun theFingerStopsItMidwayAndItCanGoBack() {
        release(target = 3f, velocity = 0f)
        repeat(12) { frame() }
        val caught = pages.value
        assertTrue("a meio: $caught", caught in 2.1f..2.9f)
        pages.grab()
        repeat(5) { assertEquals(caught, frame(), 0f) }
        release(target = 2f, velocity = 0f)
        assertTrue(abs(frame() - caught) < 0.02f)
        repeat(400) { frame() }
        assertEquals(2f, pages.value, 0f)
    }

    @Test
    fun aNewTargetKeepsTheSpeed() {
        release(target = 3f, velocity = 0f)
        repeat(12) { frame() }
        val before = pages.value
        val speed = pages.velocity
        assertTrue(speed > 0f)
        // Outro "Next" a meio: a mola nova continua com a velocidade que as páginas já tinham.
        release(target = 4f, velocity = pages.velocity)
        assertTrue(frame() > before)
        repeat(400) { frame() }
        assertEquals(4f, pages.value, 0f)
    }
}
