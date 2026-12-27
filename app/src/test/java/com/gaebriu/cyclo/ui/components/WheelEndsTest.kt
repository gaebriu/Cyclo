package com.gaebriu.cyclo.ui.components

import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** As rodas da hora (Cyclo 3.4.3): a resistência das pontas do AM/PM e a velocidade ao largar. */
class WheelEndsTest {
    /** Metade do que sobra da caixa (48 dp) à volta do texto (17 dp), em caixas. */
    private val room = (48f - 17f) / 2f / 48f

    @Test
    fun insideItIsTheFingerAndPastTheEndsItResists() {
        for (i in 0..10) assertEquals(i / 10f, wheelDrag(0f, i / 10f, 1), 1e-6f)
        var x = 1f
        var y = 0f
        for (i in 1..60) {
            val next = wheelDrag(x, 0.05f, 1)
            assertTrue("a andar em $i", next > x)
            assertTrue("o texto não sai da caixa em $i", next < 1f + room)
            x = next
            y = wheelDrag(y, -0.05f, 1)
            assertEquals("igual nas duas pontas", 1f - x, y, 1e-4f)
        }
        // Muitos passos pequenos ou um grande dão o mesmo; e o dedo que volta atrás traz a roda.
        assertEquals(wheelDrag(1f, 3f, 1), x, 1e-3f)
        assertEquals(1f, wheelDrag(x, -3f, 1), 0.02f)
    }

    @Test
    fun anyThrowSettlesInTheSameTimeInsideTheBox() {
        val inside = listOf(0.5f, 0.67f, 0.8f, 1f)
        val outside = listOf(0.2f, 0.5f, 1f, 2f, 5f, 10f).map { wheelDrag(1f, it, 1) }
        for (from in inside + outside) for (finger in listOf(0f, 14f, 40f, 120f)) {
            val spring = TargetBasedAnimation(WheelEndSpring, Float.VectorConverter, from, 1f, wheelEndSpeed(from, finger, 1))
            val path = (0..1_000L).map { spring.getValueFromNanos(it * 1_000_000L) }
            assertTrue("$from, $finger/s: passa ${path.max() - 1f}", path.max() < 1f + room)
            val settled = path.indexOfLast { abs(it - 1f) > 0.007f }
            assertTrue("$from, $finger/s: demora $settled ms", settled < 480)
        }
    }

    @Test
    fun aHardThrowOfTheHoursHasACeiling() {
        assertEquals("devagar é o dedo", 5f, wheelSpeed(5f), 0.15f)
        var last = 0f
        for (v in 1..200) {
            val speed = wheelSpeed(v.toFloat())
            assertTrue(speed > last && speed < 24f)
            assertEquals(-speed, wheelSpeed(-v.toFloat()), 1e-5f)
            last = speed
        }
    }
}
