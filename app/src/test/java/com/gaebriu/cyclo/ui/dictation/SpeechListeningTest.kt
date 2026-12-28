package com.gaebriu.cyclo.ui.dictation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechListeningTest {
    private val pause = 2_000L

    @Test
    fun aNaturalPauseDoesNotEndTheSpeech() {
        // "acorda-me às 7... às terças e quintas": segundo e meio calado, com o texto já parado.
        assertFalse(speechEnded(5_000, sinceVoice = 1_500, sinceText = 1_200, pauseMs = pause))
        assertTrue(speechEnded(5_500, sinceVoice = 2_000, sinceText = 1_700, pauseMs = pause))
        // Calou-se, mas o texto ainda está a chegar.
        assertFalse(speechEnded(5_500, sinceVoice = 2_100, sinceText = 300, pauseMs = pause))
    }

    @Test
    fun silenceNoiseAndLongSpeechAllEnd() {
        assertFalse(speechEnded(6_000, null, null, pause))
        assertTrue(speechEnded(7_000, null, null, pause))
        // Falou, mas não veio texto nenhum.
        assertFalse(speechEnded(9_000, sinceVoice = 2_500, sinceText = null, pauseMs = pause))
        assertTrue(speechEnded(9_000, sinceVoice = 3_500, sinceText = null, pauseMs = pause))
        // Barulho que nunca pára: acaba pelo texto.
        assertFalse(speechEnded(9_000, sinceVoice = 0, sinceText = 3_000, pauseMs = pause))
        assertTrue(speechEnded(9_000, sinceVoice = 0, sinceText = 4_500, pauseMs = pause))
        assertTrue(speechEnded(MaxListeningMs, sinceVoice = 0, sinceText = 0, pauseMs = pause))
    }

    @Test
    fun theMeterTellsVoiceFromRoomNoise() {
        val meter = VoiceMeter()
        repeat(100) { meter.feed(-52f, 0.02f) }
        assertFalse(meter.speaking)
        assertEquals(0f, meter.level, 0.01f)
        repeat(5) { meter.feed(-25f, 0.02f) }
        assertTrue(meter.speaking)
        assertTrue(meter.level > 0.5f)
        // Uma ventoinha que começa a meio passa a ser o ruído da sala.
        repeat(1_500) { meter.feed(-40f, 0.02f) }
        assertFalse(meter.speaking)
    }

    @Test
    fun pcmVolume() {
        assertEquals(-96f, pcmDb(ByteArray(640), 640), 0f)
        val loud = ByteArray(640) { if (it % 2 == 0) 0 else 0x40 } // 16384 = metade do máximo
        assertEquals(-6f, pcmDb(loud, 640), 0.1f)
    }

    @Test
    fun transcriptKeepsWhatWasSettled() {
        val t = Transcript()
        t.hear("acorda-me às")
        t.hear("")
        assertEquals("acorda-me às", t.text)
        t.settle("acorda-me às 7")
        t.hear("às terças")
        assertEquals("acorda-me às 7 às terças", t.text)
        t.settle("")
        assertEquals("acorda-me às 7 às terças", t.text)
    }

    @Test
    fun anotherRecogniserNeverMakesTheTextShrink() {
        val t = Transcript()
        t.settle("acorda-me às 7")
        t.hear("às terças e quintas")
        t.listenAgain()
        t.hear("às")
        assertEquals("acorda-me às 7 às terças e quintas", t.text)
        t.hear("às terças e às quintas")
        t.hear("às terças")
        assertEquals("acorda-me às 7 às terças", t.text)
    }

    /** Meia frase não chega: dava uma rotina com a hora certa e os dias errados. */
    @Test
    fun aSentenceThatLosesItsEndIsCutShort() {
        fun cut(vararg partials: String, final: String) = Transcript().apply {
            partials.forEach { hear(it) }
            settle(final)
        }.cutShort
        assertTrue(cut("wake me up at 7:45 every Monday and Friday", final = "Wake me up at 7:45"))
        assertTrue(cut("acorda-me às 7 às terças", "acorda-me às 7", final = ""))
        assertFalse(cut("acorda-me às 7 às terças", final = "acorda-me às 7 às terças e quintas"))
        assertFalse(cut("acorda-me às 7 às terças e", final = "acorda-me às 7 às terças"))
        // A hora passa a algarismos no texto final: menos palavras, a mesma frase.
        assertFalse(cut("acorda-me às sete e meia da manhã", final = "acorda-me às 7:30"))
        assertFalse(cut(final = "às 7"))
    }

    @Test
    fun languages() {
        val pt = java.util.Locale.forLanguageTag("pt-PT")
        val en = java.util.Locale.forLanguageTag("en-GB")
        val fr = java.util.Locale.FRANCE
        assertEquals("pt-PT", speechLanguage(pt, en))
        assertEquals("en-GB", speechLanguage(en, pt))
        // Um telemóvel em francês ouve na língua da app.
        assertEquals("pt-PT", speechLanguage(fr, pt))
        assertEquals("en-US", speechLanguage(fr, java.util.Locale.ENGLISH))
        assertEquals("pt-BR", speechLanguage(java.util.Locale.forLanguageTag("pt-BR"), en))
        assertEquals(listOf("pt-PT", "pt-BR"), offlineLanguages("pt-PT"))
        assertEquals(listOf("en-US"), offlineLanguages("en-US"))
    }
}
