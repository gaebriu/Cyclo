package com.gaebriu.cyclo.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SlowRenderingTest {
    private val slow = SlowRendering()
    private var now = 0L

    /** [seconds] a desenhar sem parar, com cada fotograma a demorar [ms]. */
    private fun draw(seconds: Int, ms: Long, deadlineMs: Long = 17) {
        val end = now + seconds * 1_000_000_000L
        while (now < end) {
            slow.frame(now, ms * 1_000_000, deadlineMs * 1_000_000)
            now += maxOf(ms, deadlineMs) * 1_000_000
        }
    }

    private fun warmUp() {
        slow.begin()
        draw(8, 10)
    }

    @Test
    fun repeatedSlownessIsDetected() {
        warmUp()
        draw(40, 40)
        assertEquals(true, slow.verdict.value)
    }

    @Test
    fun aSlowStartAndASingleHiccupAreIgnored() {
        slow.begin()
        draw(7, 80)
        draw(5, 60)
        draw(200, 10)
        assertEquals(false, slow.verdict.value)
    }

    @Test
    fun missingAShortDeadlineIsNotSlowness() {
        warmUp()
        draw(200, 15, deadlineMs = 8)
        assertEquals(false, slow.verdict.value)
    }

    @Test
    fun samplesSurviveLeavingTheAppButNotTurningTexturesOff() {
        repeat(2) {
            warmUp()
            draw(9, 40)
        }
        assertEquals(null, slow.verdict.value)
        warmUp()
        draw(9, 40)
        assertEquals(true, slow.verdict.value)

        slow.reset()
        assertEquals(null, slow.verdict.value)
        warmUp()
        draw(9, 40)
        assertEquals(null, slow.verdict.value)
    }

    @Test
    fun framesAfterAPauseDoNotCount() {
        warmUp()
        // Um toque de vez em quando: cada fotograma chega com o ecrã parado há meio segundo.
        repeat(1_000) {
            slow.frame(now, 60_000_000, 17_000_000)
            now += 560_000_000
        }
        assertEquals(null, slow.verdict.value)
    }
}
