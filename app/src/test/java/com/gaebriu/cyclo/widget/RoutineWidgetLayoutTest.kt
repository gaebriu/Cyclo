package com.gaebriu.cyclo.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineWidgetLayoutTest {
    private fun check(w: Float, h: Float, tall: Boolean, columns: Int, oneUi: Boolean = false) = RoutineWidgetLayout.of(w, h, oneUi).also {
        assertEquals("linhas em $w x $h", tall, it.tall)
        assertEquals("colunas em $w x $h", columns, it.columns)
    }

    @Test
    fun `os seis desenhos do Figma`() {
        check(345f, 176f, tall = true, columns = 4).run {
            assertEquals(listOf(1f, 15f, 64f, 98f, 122f), listOf(scale, nameTop, wakeTop, repeatTop, buttonsTop))
            assertEquals(listOf(291f, 237f, 183f), listOf(toggleLeft, actionLeft(0, 1), actionLeft(0, 2)))
            assertTrue(separator)
        }
        check(345f, 83f, tall = false, columns = 4).run {
            assertEquals(listOf(1f, 15f, 49f, 22f), listOf(scale, nameTop, wakeTop, buttonsTop))
            // O nome acaba 15 antes do primeiro botão.
            assertEquals(listOf(276f, 222f, 168f), listOf(textRight(0), textRight(1), textRight(2)))
            assertFalse(separator)
        }
        check(255f, 176f, tall = true, columns = 3).run {
            assertEquals(listOf(1f, 15f, 49f, 83f, 122f), listOf(scale, nameTop, wakeTop, repeatTop, buttonsTop))
            assertEquals(listOf(201f, 147f, 93f), listOf(toggleLeft, actionLeft(0, 1), actionLeft(0, 2)))
            assertFalse(separator)
        }
        check(255f, 83f, tall = false, columns = 3).run {
            assertEquals(listOf(1f, 15f, 49f, 22f), listOf(scale, nameTop, wakeTop, buttonsTop))
            assertEquals(listOf(186f, 132f), listOf(textRight(0), textRight(1)))
        }
        check(165f, 176f, tall = true, columns = 2).run {
            assertEquals(listOf(1f, 15f, 49f, 83f, 122f), listOf(scale, nameTop, wakeTop, repeatTop, buttonsTop))
            assertEquals(listOf(111f, 57f), listOf(toggleLeft, actionLeft(0, 1)))
            assertFalse(separator)
        }
        check(165f, 83f, tall = false, columns = 2).run {
            assertEquals(listOf(1f, 15f, 49f, 22f, 111f, 96f), listOf(scale, nameTop, wakeTop, buttonsTop, toggleLeft, textRight(0)))
            // "06:00 AM" acaba em 105,1: a hora vai até ao botão, para nunca se cortar.
            assertEquals(111f, wakeRight(0), 0.001f)
        }
    }

    @Test
    fun `quantos botoes do cartao cabem em cada tamanho`() {
        fun room(w: Float) = RoutineWidgetLayout.of(w, 176f).maxActions to RoutineWidgetLayout.of(w, 83f).maxActions
        assertEquals(2 to 2, room(345f))
        assertEquals(2 to 1, room(255f))
        assertEquals(1 to 0, room(165f))
    }

    @Test
    fun `enche sempre a moldura toda, sem deformar`() {
        for (w in 110..620 step 7) for (h in 60..320 step 7) {
            val at = RoutineWidgetLayout.of(w.toFloat(), h.toFloat())
            assertEquals(w.toFloat(), at.width * at.scale, 0.01f)
            assertEquals(h.toFloat(), at.height * at.scale, 0.01f)
            // Nada sai do cartão nem se sobrepõe, com todos os botões que cabem ao lado da pausa.
            val first = at.actionLeft(0, at.maxActions)
            assertTrue("$w x $h", first - at.touchOutset >= 0f)
            assertTrue("$w x $h", at.toggleLeft + 39f <= at.width - 14.9f)
            assertTrue("$w x $h", at.buttonsTop + 39f <= at.height - 14.4f)
            // Numa linha só, a margem de cima e de baixo pode descer até metade antes de as letras encolherem.
            assertTrue("$w x $h", at.wakeTop + 19f <= at.height - if (at.tall) 14.9f else 7.4f)
            if (at.tall) assertTrue("$w x $h", at.buttonsTop >= 116.9f)
            assertTrue("$w x $h", at.touchOutset * 2 <= 15f)
        }
    }

    @Test
    fun `os tamanhos que os lancadores dao`() {
        // Pixel com 4 e com 5 colunas; o mesmo 4 x 2 deitado.
        check(356f, 210f, tall = true, columns = 4)
        check(284f, 196f, tall = true, columns = 4)
        check(210f, 196f, tall = true, columns = 3)
        check(263f, 98f, tall = false, columns = 3)
        check(172f, 98f, tall = false, columns = 2)
        check(138f, 196f, tall = true, columns = 2)
        check(340f, 88f, tall = false, columns = 4)
        check(520f, 110f, tall = false, columns = 4)
    }

    /** As proporções vêm das capturas de um Galaxy: 803 x 421, 588 x 421 e 588 x 183 píxeis. */
    @Test
    fun `num Galaxy as letras, os botoes e os cantos nao mudam de tamanho`() {
        for (threeColumns in 276..328 step 4) {
            val dp = threeColumns / 588f
            fun at(w: Int, h: Int) = RoutineWidgetLayout.of(w * dp, h * dp, oneUi = true)
            val full = at(803, 421)
            assertTrue(full.columns == 4 && full.tall)
            listOf(at(588, 421), at(588, 183), at(803, 183)).forEach {
                assertEquals("com 3 colunas de $threeColumns dp", 1f, it.scale / full.scale, 0.012f)
            }
            assertEquals(listOf(3, 3, 4), listOf(at(588, 421), at(588, 183), at(803, 183)).map { it.columns })
        }
    }

    @Test
    fun `num Pixel tambem nao mudam`() {
        val full = RoutineWidgetLayout.of(356f, 210f)
        listOf(263f to 210f, 263f to 98f, 356f to 98f, 170f to 210f, 170f to 98f).forEach { (w, h) ->
            assertEquals("$w x $h", 1f, RoutineWidgetLayout.of(w, h).scale / full.scale, 0.012f)
        }
    }

    @Test
    fun `a zona de toque tem 48 dp`() {
        listOf(345f to 176f, 255f to 176f, 165f to 176f, 165f to 83f, 345f to 83f, 310f to 160f, 400f to 210f).forEach { (w, h) ->
            val at = RoutineWidgetLayout.of(w, h)
            assertTrue("$w x $h", (39f + at.touchOutset * 2) * at.scale >= 47.9f)
        }
        assertFalse(RoutineWidgetLayout.of(200f, 60f).tall)
    }
}
