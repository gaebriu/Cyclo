package com.gaebriu.cyclo.ui.components

import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import com.gaebriu.cyclo.ui.theme.CycloMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** O limite das pontas do medidor (Cyclo 3.4.3): o que passa delas aperta-se no espaço até à borda. */
class MeterLimitTest {
    // O medidor do Feed num ecrã de 393 dp: 11,5 dp de cada ponto da ponta à borda.
    private val track = 292f
    private val inset = 11.5f

    /** O espaço que sobra à bola (16 dp) com este tamanho, em frações do caminho dela. */
    private fun room(size: Float) = (inset - 8f * size) / track

    @Test
    fun aHardThrowStaysInside() {
        for (size in listOf(1f, CycloMotion.MoodBallHeldScale, CycloMotion.MoodBallHeldScale * 1.12f)) {
            for (velocity in listOf(3f, 10f, 40f, 100f)) {
                val spring = TargetBasedAnimation(meterSettleSpring(0.9f, 1f, velocity), Float.VectorConverter, 0.9f, 1f, velocity)
                var furthest = 0f
                for (ms in 0..(spring.durationNanos / 1_000_000L)) {
                    val x = rubberBandFraction(spring.getValueFromNanos(ms * 1_000_000L), room(size), 1f)
                    furthest = maxOf(furthest, x * track + 8f * size)
                }
                assertTrue("tamanho $size, ${velocity}/s: $furthest", furthest < track + inset)
            }
        }
    }

    @Test
    fun theDotsStayPutAndTheEndsResistWithoutAStop() {
        val room = room(CycloMotion.MoodBallHeldScale)
        for (i in 0..4) assertEquals(i / 4f, rubberBandFraction(i / 4f, room, 1f), 0f)
        // Para lá da ponta anda sempre um pouco mais, cada vez menos: nunca pára de repente.
        var last = 1f
        var lastStep = Float.MAX_VALUE
        for (i in 1..12) {
            val x = rubberBandFraction(1f + i * 0.005f, room, 1f)
            assertTrue("a andar em $i", x > last)
            assertTrue("a resistir em $i", x - last < lastStep)
            assertEquals("igual nas duas pontas", 1f - x, rubberBandFraction(-i * 0.005f, room, 1f), 1e-5f)
            lastStep = x - last
            last = x
        }
    }

    @Test
    fun theLastStepBrakesBeforeTheEnd() {
        for (i in 0..4) assertEquals(i / 4f, meterEnds(i / 4f, 4), 1e-6f)
        val e = 0.001f
        var last = 0f
        for (i in 1..1000) {
            val x = meterEnds(i / 1000f, 4)
            assertTrue("sempre a andar em $i", x > last)
            assertEquals("igual nas duas pontas", 1f - x, meterEnds(1f - i / 1000f, 4), 1e-5f)
            last = x
        }
        // Chega à ponta com a resistência que continua para lá dela, e não com a velocidade do dedo.
        val before = (1f - meterEnds(1f - e, 4)) / e
        val after = (rubberBandFraction(1f + e) - 1f) / e
        assertEquals(CycloMotion.MoodRubberBand, before, 0.02f)
        assertEquals(before, after, 0.02f)
    }

    @Test
    fun aThrowAtTheEndArrivesSlowerAndNeverSnaps() {
        for (velocity in listOf(3f, 5f, 8f)) {
            val end = TargetBasedAnimation(meterSettleSpring(0.92f, 1f, velocity), Float.VectorConverter, 0.92f, 1f, velocity)
            val plain = TargetBasedAnimation(CycloMotion.MoodSettleSpring, Float.VectorConverter, 0.92f, 1f, velocity)
            fun furthest(a: TargetBasedAnimation<Float, *>) =
                (0..a.durationNanos / 1_000_000L).maxOf { a.getValueFromNanos(it * 1_000_000L) }
            assertTrue("$velocity/s", furthest(end) < 1f + (furthest(plain) - 1f) * 0.75f)
            for (spring in listOf(end, plain)) {
                val snap = abs(1f - spring.getValueFromNanos(spring.durationNanos - 1_000_000L)) * track
                assertTrue("salta $snap dp no fim", snap < 0.34f)
            }
        }
        // Para os outros pontos, ou devagar, a mola é a de sempre.
        assertEquals(CycloMotion.MoodSettleSpring, meterSettleSpring(0.7f, 0.75f, 8f))
        assertEquals(CycloMotion.MoodSettleSpring, meterSettleSpring(0.8f, 1f, 1f))
        assertEquals(CycloMotion.MoodSettleSpring, meterSettleSpring(0.92f, 1f, -5f))
        assertEquals(CycloMotion.MoodSettleEndSpring, meterSettleSpring(0.08f, 0f, -5f))
    }

    @Test
    fun withoutRoomItStopsAtTheDot() {
        assertEquals(1f, rubberBandFraction(1.2f, -0.01f, 1f), 0f)
    }
}
