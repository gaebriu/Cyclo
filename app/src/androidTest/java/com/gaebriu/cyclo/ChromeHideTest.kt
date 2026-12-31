package com.gaebriu.cyclo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gaebriu.cyclo.ui.effects.ChromeHide
import com.gaebriu.cyclo.ui.effects.chromeHidden
import com.gaebriu.cyclo.ui.effects.rememberChromeHide
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A meio de sair de cena, um botão maior do que a fila (o X e o "Try again" num ecrã estreito) não é cortado. */
@RunWith(AndroidJUnit4::class)
class ChromeHideTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aFadingButtonTallerThanTheRowIsNotCut() {
        lateinit var chrome: ChromeHide
        rule.setContent {
            chrome = rememberChromeHide()
            Box(Modifier.background(Color.Black).testTag("root").padding(20.dp)) {
                Box(Modifier.size(60.dp).chromeHidden(chrome), contentAlignment = Alignment.Center) {
                    Box(Modifier.requiredSize(80.dp).background(Color.White))
                }
            }
        }
        rule.runOnIdle { runBlocking { chrome.hidden.snapTo(0.5f) } }
        val pixels = rule.onNodeWithTag("root").captureToImage().toPixelMap()
        val outside = with(rule.density) { 15.dp.roundToPx() }
        for (y in listOf(outside, pixels.height / 2, pixels.height - outside)) {
            assertEquals("linha $y", 0.5f, pixels[pixels.width / 2, y].red, 0.02f)
        }
    }
}
