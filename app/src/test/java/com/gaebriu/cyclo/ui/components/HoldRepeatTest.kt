package com.gaebriu.cyclo.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HoldRepeatTest {
    @Test
    fun `segurar acelera ate um limite`() {
        val delays = (0..100).map(::holdStepDelay)
        // Os primeiros passos são lentos e iguais: dá para largar no 3.
        assertEquals(List(4) { 300L }, delays.take(4))
        assertEquals(120L, delays.last())
        assertTrue(delays.zipWithNext().all { (a, b) -> b <= a })
    }
}
