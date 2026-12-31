package com.gaebriu.cyclo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gaebriu.cyclo.ui.components.LetterRevealText
import com.gaebriu.cyclo.ui.components.WordRevealText
import com.gaebriu.cyclo.ui.components.rememberLetterReveal
import com.gaebriu.cyclo.ui.theme.CycloType
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Cada palavra ditada (e cada letra do "Hello!") é um texto à parte: os números têm de assentar na mesma linha que as letras. */
@RunWith(AndroidJUnit4::class)
class WordRevealTest {
    @get:Rule
    val rule = createComposeRule()

    /** A última fila com tinta entre as colunas [from] e [to]. */
    private fun PixelMap.bottom(from: Float, to: Float): Int =
        (0 until height).last { y -> (from.toInt() until to.toInt()).any { this[it, y].red > 0.5f } }

    @Test
    fun spokenNumbersSitOnTheSameLineAsLetters() = check("x 11:11 x") { layout, style -> WordRevealText(layout, style) }

    @Test
    fun revealedNumbersSitOnTheSameLineAsLetters() = check("x 11 x") { layout, style ->
        LetterRevealText(rememberLetterReveal(layout.layoutInput.text.text, clockMs = { 60_000f }), style)
    }

    private fun check(text: String, content: @Composable (TextLayoutResult, TextStyle) -> Unit) {
        lateinit var layout: TextLayoutResult
        rule.setContent {
            // Grande, para um desvio pequeno contar vários píxeis.
            val style = CycloType.Transcript.copy(fontSize = 60.sp)
            layout = rememberTextMeasurer().measure(text, style)
            Box(Modifier.background(Color.Black).testTag("text")) { content(layout, style) }
        }
        rule.waitForIdle()
        val pixels = rule.onNodeWithTag("text").captureToImage().toPixelMap()
        fun x(at: Int) = layout.getHorizontalPosition(at, true)
        val letter = pixels.bottom(x(0), x(1))
        val number = pixels.bottom(x(2), x(4))
        assertEquals("o número acaba na linha $number e a letra na $letter", letter.toFloat(), number.toFloat(), 1f)
    }
}
