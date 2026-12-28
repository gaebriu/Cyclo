package com.gaebriu.cyclo.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineWidgetLayoutTest {
    private fun check(w: Float, h: Float, tall: Boolean, wide: Boolean) = RoutineWidgetLayout.of(w, h).also {
        assertEquals("linhas em $w x $h", tall, it.tall)
        assertEquals("botões em $w x $h", wide, it.wide)
    }

    @Test
    fun `os quatro desenhos do Figma`() {
        check(345f, 176f, tall = true, wide = true).run {
            assertEquals(1f, scale, 0.001f)
            assertEquals(listOf(15f, 64f, 122f, 291f, 237f), listOf(nameTop, wakeTop, buttonsTop, toggleLeft, actionLeft(0, 1)))
        }
        check(255f, 176f, tall = true, wide = false).run {
            assertEquals(1f, scale, 0.001f)
            assertEquals(listOf(122f, 201f), listOf(buttonsTop, toggleLeft))
        }
        check(345f, 83f, tall = false, wide = true).run {
            assertEquals(1f, scale, 0.001f)
            assertEquals(listOf(15f, 49f, 22f, 291f, 237f), listOf(nameTop, wakeTop, buttonsTop, toggleLeft, actionLeft(0, 1)))
            // O nome acaba 15 antes do primeiro botão.
            assertEquals(222f, textRight(1), 0.001f)
        }
        check(255f, 83f, tall = false, wide = false).run {
            assertEquals(listOf(15f, 49f, 22f, 201f, 186f), listOf(nameTop, wakeTop, buttonsTop, toggleLeft, textRight(0)))
        }
    }

    @Test
    fun `enche sempre a moldura toda, sem deformar`() {
        for (w in 180..620 step 7) for (h in 60..320 step 7) {
            val at = RoutineWidgetLayout.of(w.toFloat(), h.toFloat())
            assertEquals(w.toFloat(), at.width * at.scale, 0.01f)
            assertEquals(h.toFloat(), at.height * at.scale, 0.01f)
            // Nada sai do cartão nem se sobrepõe, com os dois botões possíveis ao lado da pausa.
            val first = at.actionLeft(0, if (at.wide) 2 else 0)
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
        // Pixel com 4 e com 5 colunas; um Galaxy; o mesmo 4 x 2 deitado.
        check(356f, 210f, tall = true, wide = true)
        check(284f, 196f, tall = true, wide = true)
        check(210f, 196f, tall = true, wide = false)
        check(263f, 98f, tall = false, wide = false)
        check(340f, 88f, tall = false, wide = true)
        check(520f, 110f, tall = false, wide = true)
    }

    /** As proporções vêm das capturas de um Galaxy: 803 x 421, 588 x 421 e 588 x 183 píxeis. */
    @Test
    fun `num Galaxy as letras, os botoes e os cantos nao mudam de tamanho`() {
        for (threeColumns in 276..328 step 4) {
            val dp = threeColumns / 588f
            fun at(w: Int, h: Int) = RoutineWidgetLayout.of(w * dp, h * dp, oneUi = true)
            val full = at(803, 421)
            assertTrue(full.wide && full.tall)
            listOf(at(588, 421), at(588, 183), at(803, 183)).forEach {
                assertEquals("com 3 colunas de $threeColumns dp", 1f, it.scale / full.scale, 0.012f)
            }
            assertFalse(at(588, 421).wide)
            assertFalse(at(588, 183).wide)
            assertTrue(at(803, 183).wide)
        }
    }

    @Test
    fun `num Pixel tambem nao mudam`() {
        val full = RoutineWidgetLayout.of(356f, 210f)
        listOf(263f to 210f, 263f to 98f, 356f to 98f).forEach { (w, h) ->
            assertEquals("$w x $h", 1f, RoutineWidgetLayout.of(w, h).scale / full.scale, 0.012f)
        }
    }

    @Test
    fun `a zona de toque tem 48 dp`() {
        listOf(345f to 176f, 255f to 176f, 345f to 83f, 310f to 160f, 400f to 210f).forEach { (w, h) ->
            val at = RoutineWidgetLayout.of(w, h)
            assertTrue("$w x $h", (39f + at.touchOutset * 2) * at.scale >= 47.9f)
        }
        assertFalse(RoutineWidgetLayout.of(200f, 60f).tall)
    }
}
