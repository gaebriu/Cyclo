package com.gaebriu.cyclo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gaebriu.cyclo.ui.components.CycloTimeUnitPicker
import com.gaebriu.cyclo.ui.effects.ProvideVisualEffects
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/** A roda do AM/PM nas pontas (Cyclo 3.4.3): passa-as um pouco e volta, como o scroll das páginas. */
@RunWith(AndroidJUnit4::class)
class PeriodWheelTest {
    @get:Rule
    val rule = createComposeRule()

    private var period by mutableIntStateOf(0)
    private val wheel get() = rule.onNodeWithContentDescription("period")

    /** O topo do texto [label], em dp (contra o do repouso). */
    private fun top(label: String) = rule.onNodeWithText(label, useUnmergedTree = true).getUnclippedBoundsInRoot().top.value

    @Before
    fun setUp() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            ProvideVisualEffects {
                Box(Modifier.padding(80.dp)) {
                    CycloTimeUnitPicker(period, 2, "period", { period = it }, label = { if (it == 1) "PM" else "AM" }, cyclic = false)
                }
            }
        }
        rule.mainClock.advanceTimeBy(500)
    }

    @Test
    fun aFlickPassesTheEndSoftlyAndComesBack() {
        val rest = top("AM")
        wheel.performTouchInput {
            down(center)
            repeat(4) { moveBy(Offset(0f, -height / 6f), 8) }
            up()
        }
        val path = List(90) {
            rule.mainClock.advanceTimeByFrame()
            top("PM")
        }
        assertEquals(1, period)
        val passed = rest - path.min()
        assertTrue("passa $passed dp da ponta", passed > 2f && passed < 24f)
        assertEquals("volta ao lugar", rest, path.last(), 0.5f)
        // Sem paragens secas: a parar na ponta, a velocidade caía para menos de um quinto num só fotograma.
        val steps = path.zipWithNext { a, b -> abs(b - a) }
        steps.zipWithNext().forEach { (a, b) -> assertTrue("de $a para $b dp por fotograma", a < 4f || b > a * 0.25f) }
    }

    /** Lança a roda com força (o dedo anda [boxes] caixas) e diz quanto passa da ponta e quando assenta (ms). */
    private fun hardFlick(boxes: Int): Pair<Float, Int> {
        val rest = top("AM")
        wheel.performTouchInput {
            down(center)
            repeat(boxes) { moveBy(Offset(0f, -height.toFloat()), 8) }
            up()
        }
        val path = List(90) {
            rule.mainClock.advanceTimeByFrame()
            top("PM")
        }
        assertEquals(1, period)
        return rest - path.min() to path.indexOfLast { abs(it - rest) > 0.5f } * 16
    }

    /** O vídeo do S24 (27/12): com muita força o texto saía cortado e demorava 0,7 s a voltar. */
    @Test
    fun aHardFlickComesBackAsFastAsANormalOne() {
        for (boxes in listOf(2, 4, 8)) {
            val (passed, settled) = hardFlick(boxes)
            assertTrue("$boxes caixas: sai cortado, passa $passed dp", passed < 15.5f)
            assertTrue("$boxes caixas: demora $settled ms", settled < 500)
            wheel.performTouchInput { swipe(center, Offset(centerX, centerY + height * 0.7f), 200) }
            rule.mainClock.advanceTimeBy(1_500)
            assertEquals(0, period)
        }
    }

    @Test
    fun pullingPastTheEndResistsAndKeepsTheValue() {
        val rest = top("AM")
        wheel.performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, height / 4f)) }
        }
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        val pulled = top("AM") - rest
        assertTrue("estica $pulled dp", pulled > 4f && pulled < 24f)
        wheel.performTouchInput { up() }
        rule.mainClock.advanceTimeBy(1_500)
        assertEquals(0, period)
        assertEquals(rest, top("AM"), 0.5f)
    }
}
