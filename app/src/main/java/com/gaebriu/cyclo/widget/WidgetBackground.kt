package com.gaebriu.cyclo.widget

import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.asAndroidPath
import com.gaebriu.cyclo.ui.components.smoothRoundRectPath

/**
 * O fundo dos widgets (Componentes 4, background 244:49 e 244:108): #101011 a 100 %, em Normal (sem
 * Luminosity), cantos de 24 com o corner smoothing do Figma. Cyclo 3.2.9: sem o noise de antes (saiu
 * do Figma). Um só aspeto para todos os widgets: o Widget Studio saiu (decisão do utilizador), com
 * ele o vidro simulado e as cores da wallpaper.
 */
internal object WidgetBackground {
    /** #101011. */
    private const val Fill = 0xFF101011.toInt()

    /** O raio dos cantos (era 15 até à beta-3.0). */
    const val CornerRadius = 24f

    /** Até onde a curva de um canto vai em cada lado, com o smoothing de 60 %. */
    const val CornerExtent = CornerRadius * 1.6f

    /**
     * O raio do @android:id/background, que fica por baixo do cartão e que o lançador recorta com um arco simples: o
     * menor que não sai para fora da curva com smoothing (com 24, via-se 0,3 de cada lado dos cantos).
     */
    const val HiddenRadius = 32f

    /** Desenha o fundo do cartão ([width] x [height] unidades do Figma) em [canvas], já em unidades do Figma. */
    fun draw(canvas: Canvas, width: Float, height: Float) {

        val path = smoothRoundRectPath(width, height, CornerRadius).asAndroidPath()
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Fill })
    }
}
