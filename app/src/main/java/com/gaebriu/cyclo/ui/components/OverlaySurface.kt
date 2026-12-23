package com.gaebriu.cyclo.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gaebriu.cyclo.ui.effects.LocalBackdrop
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.effects.ShadowCache
import com.gaebriu.cyclo.ui.effects.backdropSampler
import com.gaebriu.cyclo.ui.effects.cycloLightSheen
import com.gaebriu.cyclo.ui.effects.drawOpaqueBackdrop
import com.gaebriu.cyclo.ui.effects.rememberBackdropSampler
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.FigmaBlur
import com.gaebriu.cyclo.ui.theme.figmaBlurRadiusExact

/**
 * Fundo dos menus, das folhas e da barra undo-action (redesign 3.4, iguais em todos): #101011 em
 * Luminosity sobre o desfoque de fundo 39, sombra 0, 4, desfoque 24 (preto a 24 %) e o fio de luz
 * (#A3A2A7 a 9 %, 0,±2, desfoque 2). Com o dedo em cima, a luz segue-o ([cycloLightSheen]).
 *
 * O que se desfoca é o fundo da app (#010101) com o ecrã por cima ([drawOpaqueBackdrop]): nada do
 * que está por trás aparece nítido através do vidro. Sem as texturas avançadas fica o #101011 sólido.
 *
 * @param veil a segunda camada #101011 a 39 % (ver [drawGlassFill]).
 */
@Composable
fun Modifier.cycloOverlaySurface(cornerRadius: Dp = CycloDimens.CornerRadius, veil: Boolean = false): Modifier {
    val effects = LocalVisualEffects.current
    val backdrop = LocalBackdrop.current
    val sampler = rememberBackdropSampler()
    // As sombras desfocam-se uma vez por tamanho (ShadowCache), não a cada fotograma.
    val shadow = remember { ShadowCache() }
    val rimTop = remember { ShadowCache() }
    val rimBottom = remember { ShadowCache() }
    return backdropSampler(sampler, backdrop).drawWithCache {
        val shape = roundRectPath(size.width, size.height, cornerRadius.toPx())
        val blurRadius = figmaBlurRadiusExact(FigmaBlur.Overlay)
        onDrawBehind {
            shadow.drawDropShadow(this, shape, 24.dp.toPx(), OverlayShadowColor, Offset(0f, 4.dp.toPx()))
            if (effects.textures) {
                drawOpaqueBackdrop(sampler, backdrop, shape, base = CycloColors.Background, blurRadius = blurRadius)
            }
            drawGlassFill(shape, effects.luminosity, veil)
            drawGlassRim(this, shape, rimTop, rimBottom, effects.luminosity)
        }
    }.cycloLightSheen(cornerRadius)
}

/** A sombra dos menus, folhas e undo-action: preto a 24 %. */
internal val OverlayShadowColor = Color.Black.copy(alpha = 0.24f)
