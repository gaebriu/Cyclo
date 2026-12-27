package com.gaebriu.cyclo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gaebriu.cyclo.ui.components.CycloMeter
import com.gaebriu.cyclo.ui.effects.ProvideVisualEffects
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.hypot

/** A bola do medidor (emoções e sono) fica sempre inteira dentro dele: a puxar para fora e ao largar com força. */
@RunWith(AndroidJUnit4::class)
class MeterBoundsTest {
    @get:Rule
    val rule = createComposeRule()

    private val picked = ArrayList<Float>()
    private val meter get() = rule.onNodeWithTag("meter")

    @Before
    fun setUp() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            ProvideVisualEffects {
                Box(Modifier.fillMaxWidth().background(Color.Black).testTag("root").padding(48.dp)) {
                    CycloMeter(0.5f, List(5) { "$it" }, "meter", { picked += it }, Modifier.testTag("meter"))
                }
            }
        }
        rule.mainClock.advanceTimeBy(500)
    }

    /** Fora da pílula do medidor não há nada desenhado; devolve a coluna mais à direita da bola. */
    private fun assertInside(moment: String): Int {
        val image = rule.onNodeWithTag("root").captureToImage().asAndroidBitmap()
        val pixels = IntArray(image.width * image.height)
        image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        val pad = with(rule.density) { 48.dp.toPx() }
        val radius = (image.height - pad * 2) / 2
        val middle = image.height / 2f
        var ball = -1
        for (y in 0 until image.height) for (x in 0 until image.width) {
            val pixel = pixels[y * image.width + x]
            val darkest = minOf(pixel shr 16 and 0xFF, pixel shr 8 and 0xFF, pixel and 0xFF)
            if (darkest > 242) ball = maxOf(ball, x)
            if (pixel and 0xF0F0F0 == 0) continue
            val nearest = (x + 0.5f).coerceIn(pad + radius, image.width - pad - radius)
            val away = hypot(x + 0.5f - nearest, y + 0.5f - middle) - radius
            assertTrue("$moment: ($x, $y) está $away px fora", away <= 1f)
        }
        assertTrue("$moment: a bola vê-se", ball >= 0)
        return ball
    }

    private fun frames(moment: String, count: Int) = List(count) {
        rule.mainClock.advanceTimeByFrame()
        assertInside("$moment, fotograma $it")
    }

    @Test
    fun pullingPastBothEndsKeepsTheBallInside() {
        meter.performTouchInput { down(center) }
        for (side in listOf(1f, -1f)) {
            repeat(12) {
                meter.performTouchInput { moveBy(Offset(side * width / 8f, 0f)) }
                rule.mainClock.advanceTimeByFrame()
                assertInside("a puxar para $side, passo $it")
            }
            frames("parada para lá da ponta $side", 6)
            repeat(12) { meter.performTouchInput { moveBy(Offset(-side * width / 8f, 0f)) } }
        }
        meter.performTouchInput { up() }
        frames("a assentar", 40)
    }

    @Test
    fun aHardThrowKeepsTheBallInsideAndPicksTheEnd() {
        meter.performTouchInput {
            down(center)
            repeat(5) { moveBy(Offset(width / 12f, 0f), 8) }
            up()
        }
        val rights = frames("depois de largar com força", 60)
        assertEquals(listOf(0f), picked)
        // Passa um pouco do último ponto e volta: não bate num muro nem fica presa à borda.
        assertTrue("passa do ponto e volta: $rights", rights.max() > rights.last())
    }
}
