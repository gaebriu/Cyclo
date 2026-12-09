package com.gaebriu.cyclo.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gaebriu.cyclo.ui.effects.LocalBackdrop
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.effects.ShadowCache
import com.gaebriu.cyclo.ui.effects.backdropSampler
import com.gaebriu.cyclo.ui.effects.cycloLightSheen
import com.gaebriu.cyclo.ui.effects.drawBackdrop
import com.gaebriu.cyclo.ui.effects.drawBlurredPath
import com.gaebriu.cyclo.ui.effects.drawInnerShadow
import com.gaebriu.cyclo.ui.effects.rememberBackdropSampler
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.FigmaBlur

/**
 * Fundo dos menus, das folhas e da barra de baixo (undo-action, action-menu, action-menu-big):
 * #101011 em Luminosity e #101011 a 39 % por cima, sobre o desfoque de fundo 39, sombra 0, 4,
 * desfoque 39, preto a 24 % (Cyclo 3.2.9, em todos os menus, folhas e undo-action), brilho exterior
 * #A3A2A7 a 15 % (0, 0, desfoque 9) e duas sombras interiores #A3A2A7 a 9 % (0, ±2, desfoque 2;
 * Cyclo 3.2.5, antes 15 %). Sem contorno (a borda de 1 dp foi
 * retirada a pedido). Com o dedo em cima, a luz segue-o ([cycloLightSheen]).
 *
 * O desfoque usa o que está por trás ([LocalBackdrop]). Sem as texturas avançadas não há desfoque
 * e o #101011 fica em mistura normal: uma superfície sólida, sem nada transparente.
 *
 * Os menus da repetição (action-menu-when-to-show e action-menu-big-choose-days) têm a sua própria
 * superfície ([repeatMenuSurface]).
 */
@Composable
fun Modifier.cycloOverlaySurface(cornerRadius: Dp = CycloDimens.CornerRadius): Modifier {
    val effects = LocalVisualEffects.current
    val backdrop = LocalBackdrop.current
    val sampler = rememberBackdropSampler()
    // A sombra desfoca-se uma vez por tamanho (ShadowCache), não a cada fotograma.
    val shadow = remember { ShadowCache() }
    return backdropSampler(sampler, backdrop).drawWithCache {
        // A forma só se refaz quando o tamanho muda (os menus a abrir mudam de tamanho; parados, não).
        val shape = roundRectPath(size.width, size.height, cornerRadius.toPx())
        onDrawBehind {
            val edge = CycloColors.TextSecondary
            shadow.drawDropShadow(this, shape, 39.dp.toPx(), OverlayShadowColor, Offset(0f, 4.dp.toPx()))

            // Brilho exterior, só fora da forma.
            clipPath(shape, clipOp = ClipOp.Difference) {
                drawBlurredPath(shape, edge.copy(alpha = 0.15f), 9.dp.toPx())
            }

            // Fundo desfocado e preenchimento. Sem as texturas avançadas, a mistura Luminosity passa a normal.
            if (effects.textures) drawBackdrop(sampler, backdrop, shape, FigmaBlur.Overlay)
            drawGlassFill(shape, effects.luminosity)

            // Sombras interiores, em cima e em baixo.
            drawInnerShadow(shape, GlassRimColor, Offset(0f, -2.dp.toPx()), 2.dp.toPx())
            drawInnerShadow(shape, GlassRimColor, Offset(0f, 2.dp.toPx()), 2.dp.toPx())
        }
    }.cycloLightSheen(cornerRadius)
}

/** A sombra dos menus, folhas e undo-action (Cyclo 3.2.9): preto a 24 % (0, 4, desfoque 39). */
internal val OverlayShadowColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.24f)
