package com.gaebriu.cyclo.ui.dictation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceLevelTest {
    @Test
    fun silenceIsZeroAndLoudIsOne() {
        assertEquals(0f, voiceLevel(-2f), 0f)
        assertEquals(0f, voiceLevel(1f), 0f)
        assertEquals(0.5f, voiceLevel(5f), 0.001f)
        assertEquals(1f, voiceLevel(10f), 0f)
    }

    @Test
    fun risesFasterThanItFalls() {
        val up = followVoice(0f, 1f, 0.05f)
        val down = 1f - followVoice(1f, 0f, 0.05f)
        assertTrue(up > 0.5f)
        assertTrue(down < 0.2f)
    }

    @Test
    fun neverPassesTheGoalAndIgnoresTheFrameRate() {
        assertEquals(1f, followVoice(0f, 1f, 10f), 0.001f)
        var at120 = 0f
        repeat(12) { at120 = followVoice(at120, 1f, 1f / 120f) }
        assertEquals(followVoice(0f, 1f, 0.1f), at120, 0.001f)
    }
}
