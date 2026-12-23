package com.gaebriu.cyclo.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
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
import com.gaebriu.cyclo.ui.theme.smoothStep

/**
 * Um menu a sair do botão que o abriu e a voltar para ele: a superfície é uma só, com a forma do botão
 * em 0 e a do menu em 1, e sai de trás do botão, sem nunca o tapar. O menu mede-se logo no sítio final;
 * só o desenho muda, sem medir de novo.
 *
 * @param across a posição (0 a 1) dos lados e da borda junto ao botão.
 * @param along a da borda de longe, que chega um pouco depois.
 */
@Stable
class MenuMorph(private val across: () -> Float, private val along: () -> Float, internal val animated: Boolean) {
    /** De onde a superfície sai (um botão ou a ponta de um campo), nas coordenadas do menu. */
    internal var origin by mutableStateOf(Rect.Zero)

    /** O botão ou o campo inteiro: o que o menu não tapa. */
    internal var button by mutableStateOf(Rect.Zero)

    /** Se o menu está por cima do botão. */
    internal var above by mutableStateOf(false)

    /** Quanto o menu está aberto, de 0 a 1. */
    internal val open: Float get() = across().coerceIn(0f, 1f)

    /** O raio do botão: um círculo, ou o dos campos e das linhas. */
    internal fun buttonCorner(density: Density): Float = with(density) {
        if (button.width > button.height * 1.5f) CycloDimens.InputRadius.toPx() else button.minDimension / 2f
    }

    /** Onde está a superfície de um menu do tamanho [size]. */
    internal fun bounds(size: Size): Rect {
        if (!animated) return Rect(Offset.Zero, size)
        val x = across()
        val far = along()
        val least = minOf(origin.height, size.height)
        val left = lerp(origin.left, 0f, x)
        val right = lerp(origin.right, size.width, x)
        return if (above) {
            val bottom = lerp(origin.bottom, size.height, x)
            Rect(left, minOf(lerp(origin.top, 0f, far), bottom - least), right, bottom)
        } else {
            val top = lerp(origin.top, 0f, x)
            Rect(left, top, right, maxOf(lerp(origin.bottom, size.height, far), top + least))
        }
    }
}

internal val LocalMenuMorph = compositionLocalOf { MenuMorph({ 1f }, { 1f }, animated = false) }

/** A superfície dos action-menu: a [cycloOverlaySurface], a sair do botão ([MenuMorph]) com o conteúdo dentro. */
@Composable
internal fun Modifier.menuSurface(veil: Boolean): Modifier {
    val morph = LocalMenuMorph.current
    val effects = LocalVisualEffects.current
    val backdrop = LocalBackdrop.current
    val sampler = rememberBackdropSampler()
    val shadow = remember { ShadowCache() }
    val rimTop = remember { ShadowCache() }
    val rimBottom = remember { ShadowCache() }
    return this
        .graphicsLayer {
            // Sem animações, o menu só aparece com um fade.
            alpha = if (morph.animated) 1f else morph.open
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
        .backdropSampler(sampler, backdrop)
        .drawWithCache {
            val radius = CycloDimens.CornerRadius.toPx()
            val full = roundRectPath(size.width, size.height, radius)
            val final = Rect(Offset.Zero, size)
            val blurRadius = figmaBlurRadiusExact(FigmaBlur.Overlay)
            fun ContentDrawScope.drawMenu(at: Rect) {
                val shape = if (at == final) {
                    full
                } else {
                    val corner = lerp(morph.buttonCorner(this), radius, smoothStep(morph.open, 0f, 0.5f))
                    roundRectPath(at.width, at.height, minOf(corner, at.minDimension / 2f)).apply { translate(at.topLeft) }
                }
                shadow.drawDropShadow(this, full, 24.dp.toPx(), OverlayShadowColor.copy(alpha = OverlayShadowColor.alpha * smoothStep(morph.open, 0f, 0.3f)), Offset(0f, 4.dp.toPx()), at, shape)
                if (effects.textures) {
                    // A cópia do fundo não chega ao botão: aí fica a cor da app.
                    if (at != final) drawPath(shape, CycloColors.Background)
                    drawOpaqueBackdrop(sampler, backdrop, shape, base = CycloColors.Background, blurRadius = blurRadius)
                }
                drawGlassFill(shape, effects.luminosity, veil)
                val rim = 2.dp.toPx()
                rimTop.drawInnerShadow(this, full, rim, GlassRimColor, Offset(0f, rim), effects.luminosity, at = at, clip = shape)
                rimBottom.drawInnerShadow(this, full, rim, GlassRimColor, Offset(0f, -rim), effects.luminosity, at = at, clip = shape)
                // As opções vêm agarradas à borda que sai do botão.
                clipPath(shape) {
                    translate(at.center.x - final.center.x, if (morph.above) at.bottom - size.height else at.top) {
                        this@drawMenu.drawContent()
                    }
                }
            }
            onDrawWithContent {
                val at = morph.bounds(size)
                if (at == final || !morph.animated) return@onDrawWithContent drawMenu(at)
                val button = morph.button
                val outline = roundRectPath(button.width, button.height, morph.buttonCorner(this)).apply { translate(button.topLeft) }
                clipPath(outline, ClipOp.Difference) { this@onDrawWithContent.drawMenu(at) }
            }
        }
        .cycloLightSheen(CycloDimens.CornerRadius)
}

/** A opção [index] de um menu a aparecer, um pouco depois da anterior. */
@Composable
internal fun Modifier.menuItemReveal(index: Int): Modifier {
    val morph = LocalMenuMorph.current
    return graphicsLayer {
        val start = 0.3f + 0.1f * minOf(index, 3)
        alpha = smoothStep(morph.open, start, start + 0.35f)
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}
