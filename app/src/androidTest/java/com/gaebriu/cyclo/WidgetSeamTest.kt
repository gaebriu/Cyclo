package com.gaebriu.cyclo

import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gaebriu.cyclo.widget.WidgetCanvas
import com.gaebriu.cyclo.widget.WidgetMorph
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A One UI mostra o widget a uma escala fracionada: as bordas das peças do fundo caem a meio de um píxel e, se só
 * encostassem, via-se o fundo de ecrã por entre elas. Só se nota desenhado pela GPU, por isso é um ecrã a sério.
 */
@RunWith(AndroidJUnit4::class)
class WidgetSeamTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun theSurfaceHasNoSeamsWhenScaled() {
        var scale by mutableFloatStateOf(1f)
        var height by mutableStateOf(176)
        var width by mutableStateOf(255)
        rule.setContent {
            Box(Modifier.background(Color.White).testTag("frame")) {
                AndroidView(
                    factory = { context ->
                        val density = context.resources.displayMetrics.density
                        val views = RemoteViews(context.packageName, R.layout.widget_routine)
                        // Os cantos são os mesmos nos seis tamanhos: só a moldura muda.
                        WidgetMorph(views, WidgetCanvas(context, density), density).surface(165f, 83f, R.color.widget_solid_surface)
                        FrameLayout(context).apply { addView(views.apply(context, this)) }
                    },
                    update = {
                        it.pivotX = 0f
                        it.pivotY = 0f
                        it.scaleX = scale
                        it.scaleY = scale
                    },
                    modifier = Modifier.size(width.dp, height.dp),
                )
            }
        }
        val wrong = ArrayList<String>()
        for (w in listOf(345, 255, 165)) for (h in listOf(176, 83)) for (s in listOf(1f, 0.97f, 0.93f, 0.887f)) {
            rule.runOnIdle {
                scale = s
                height = h
                width = w
            }
            rule.waitForIdle()
            val pixels = rule.onNodeWithTag("frame").captureToImage().toPixelMap()
            val unit = pixels.width / w.toFloat() * s
            // Dentro do cartão, longe das curvas e do separador (ainda por colocar, em cima).
            val seams = (((26 * unit).toInt()) until ((h - 26) * unit).toInt()).sumOf { y ->
                (((26 * unit).toInt()) until ((w - 26) * unit).toInt()).count { x -> pixels[x, y].red > 0x11 / 255f }
            }
            if (seams > 0) wrong += "$w x $h, escala $s: $seams píxeis"
        }
        assertTrue(wrong.joinToString("; "), wrong.isEmpty())
    }
}
