package com.gaebriu.cyclo.ui.effects

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.abs

/**
 * Uma página de uma fita vertical, guiada por uma posição contínua ([position]: 1 = a página 1 no
 * sítio). As páginas estão encostadas umas às outras, cada uma com a altura do ecrã: a que entra
 * empurra a que sai, sem se sobreporem, sem escala, desfoque nem véu. Fora da vista ficam fora do ecrã
 * (por cima da atual, mesmo invisíveis, ficavam com os toques).
 *
 * Sem animações no sistema, trocam no mesmo sítio com um fade.
 *
 * Só lê a posição na camada: arrastar ou animar não recompõe nada.
 */
fun Modifier.stripPage(index: Int, position: () -> Float, effects: VisualEffects): Modifier = graphicsLayer {
    val away = index - position()
    if (effects.animationsEnabled || abs(away) >= 1f) {
        translationY = away * size.height
    } else {
        alpha = 1f - abs(away)
    }
}
