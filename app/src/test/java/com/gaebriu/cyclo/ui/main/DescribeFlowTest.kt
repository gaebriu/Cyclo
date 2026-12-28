package com.gaebriu.cyclo.ui.main

import com.gaebriu.cyclo.data.parseSpokenRoutine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import kotlin.random.Random

class DescribeFlowTest {
    private val routine = parseSpokenRoutine("acorda-me às 7", LocalDateTime.of(2026, 12, 28, 12, 0))!!

    private fun hearing() = DescribeFlow().apply {
        listen()
        hear("acorda-me às 7")
    }

    private fun understanding() = hearing().apply { finishSpeaking() }

    @Test
    fun `percebeu, 1-2-3 e so cria no fim da espera`() {
        val flow = DescribeFlow()
        flow.listen()
        assertEquals(DescribePhase.Waiting, flow.phase)
        flow.hear("acorda-me")
        assertEquals(DescribePhase.Hearing, flow.phase)
        flow.finishSpeaking()
        assertEquals(DescribePhase.Understanding, flow.phase)
        assertNull(flow.settle())
        assertEquals(DescribePhase.Understanding, flow.phase)
        flow.understood("acorda-me às 7", routine)
        assertEquals(DescribePhase.Understanding, flow.phase)
        assertEquals(routine, flow.settle())
        assertFalse(flow.isOpen)
        assertEquals(DescribePhase.Understanding, flow.shown)
    }

    @Test
    fun `nao percebeu, passa pela espera antes de falhar`() {
        val flow = hearing()
        flow.understood("olá", null)
        assertEquals(DescribePhase.Hearing, flow.phase)
        flow.finishSpeaking()
        assertNull(flow.settle())
        assertEquals(DescribePhase.Failed, flow.phase)
    }

    @Test
    fun `silencio, do 1 para o 4`() {
        val flow = DescribeFlow()
        flow.listen()
        flow.finishSpeaking()
        assertEquals(DescribePhase.Waiting, flow.phase)
        flow.fail(offline = false)
        assertEquals(DescribePhase.Failed, flow.phase)
    }

    @Test
    fun `tentar outra vez volta ao 1 sem nada do que houve`() {
        val flow = understanding()
        flow.fail(offline = true)
        flow.settle()
        assertTrue(flow.offline)
        flow.listen()
        assertEquals(DescribePhase.Waiting, flow.phase)
        assertEquals("", flow.transcript)
        assertFalse(flow.answered)
        flow.fail(offline = false)
        assertFalse(flow.offline)
    }

    @Test
    fun `cancelar em cada estado fecha sem falhar nem criar`() {
        val states = listOf(
            DescribeFlow().apply { listen() },
            hearing(),
            understanding(),
            understanding().apply { understood("acorda-me às 7", routine) },
            understanding().apply { fail(offline = false); settle() },
        )
        states.forEach { flow ->
            val was = flow.phase
            flow.cancel()
            assertEquals(DescribePhase.Closed, flow.phase)
            assertEquals(was, flow.shown)
            // O que ainda chegar do reconhecedor já não conta.
            flow.hear("mais texto")
            flow.understood("acorda-me às 7", routine)
            flow.fail(offline = false)
            assertNull(flow.settle())
            assertEquals(DescribePhase.Closed, flow.phase)
        }
    }

    @Test
    fun `a espera fica sempre entre 1,5 e 2,5 segundos`() {
        val waits = (0 until 500).map { seed ->
            DescribeFlow(Random(seed)).apply {
                listen()
                hear("a")
                finishSpeaking()
            }.breathMs
        }
        assertTrue(waits.all { it in 1_500L..2_500L })
        assertTrue(waits.toSet().size > 100)
    }

    @Test
    fun `a respiracao comeca e acaba em repouso`() {
        assertEquals(0f, breathAt(0, 2_000), 0.001f)
        assertEquals(1f, breathAt(1_000, 2_000), 0.001f)
        assertEquals(0f, breathAt(1_999, 2_000), 0.001f)
        assertEquals(breathAt(300, 2_000), breathAt(2_300, 2_000), 0.001f)
    }
}
