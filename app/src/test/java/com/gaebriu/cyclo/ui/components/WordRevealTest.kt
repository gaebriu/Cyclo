package com.gaebriu.cyclo.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/** A transcrição só anima o que mudou: cada palavra que continua fica com o id que tinha. */
class WordRevealTest {
    private var next = 0

    private fun List<SpokenWord>.then(text: String) = reviseWords(this, text) { next++ }
    private fun ids(words: List<SpokenWord>) = words.map { it.id }

    @Test
    fun `palavras novas no fim nao mexem nas outras`() {
        val first = emptyList<SpokenWord>().then("Acorda-me às sete")
        val second = first.then("Acorda-me às sete e meia")
        assertEquals(ids(first), ids(second).take(3))
        assertEquals(listOf(3, 4), ids(second).drop(3))
    }

    @Test
    fun `uma correcao a meio so troca essa palavra`() {
        val first = emptyList<SpokenWord>().then("wake me up at eight on Monday")
        val second = first.then("wake me up at 8:00 on Monday")
        assertEquals(listOf(0, 1, 2, 3, 7, 5, 6), ids(second))
    }

    @Test
    fun `pontuacao e maiusculas nao fazem uma palavra nova, mas ficam escritas`() {
        val first = emptyList<SpokenWord>().then("acorda-me amanhã às sete")
        val second = first.then("Acorda-me amanhã, às sete.")
        assertEquals(ids(first), ids(second))
        assertEquals("Acorda-me amanhã, às sete.", second.joinToString(" ") { it.text })
    }

    @Test
    fun `palavras repetidas nao trocam de id`() {
        val first = emptyList<SpokenWord>().then("às sete às oito")
        val second = first.then("não às sete às oito")
        assertEquals(ids(first), ids(second).drop(1))
    }

    @Test
    fun `apagar tudo e recomecar`() {
        val first = emptyList<SpokenWord>().then("um dois")
        assertEquals(emptyList<SpokenWord>(), first.then("  "))
        assertEquals(listOf(2, 3), ids(first.then("três quatro")))
    }

    @Test
    fun `os ids nunca se repetem`() {
        var words = emptyList<SpokenWord>()
        listOf("a b c", "a c b", "b b a c", "c", "a b c a b c").forEach { text ->
            words = words.then(text)
            assertEquals(text, words.joinToString(" ") { it.text })
            assertEquals(words.size, ids(words).toSet().size)
        }
    }
}
