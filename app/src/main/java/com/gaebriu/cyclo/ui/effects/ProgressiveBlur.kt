package com.gaebriu.cyclo.ui.effects

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.blur.BlurRadiusSpec
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.composeBlurRadius
import kotlin.math.ceil

/**
 * Faixa do topo ou do fundo do ecrã ("fx progressive-blur-top" / "-bottom"): o que passa por baixo
 * desfoca-se cada vez mais até à borda do ecrã ([figmaBlur] do Figma na borda, 0 na borda de dentro),
 * com o gradiente escuro do Figma por cima.
 *
 * O desfoque é o progressivo nativo do Compose (Modifier.blur com BlurRadiusSpec.verticalGradient,
 * Compose 1.13, Android 13 ou mais recente: o minSdk da app). Esse modificador desfoca o que o próprio
 * elemento desenha, por isso a faixa desenha o que tem por trás ([LocalBackdrop]) e desfoca-o; assim só
 * se processa a faixa, e não o ecrã inteiro. O raio lê-se no bloco do blur: mudar não recompõe nada.
 *
 * Na borda do ecrã o desfoque estende os píxeis da borda (BlurredEdgeTreatment.Rectangle), em vez de
 * ir buscar transparência. Sem as texturas avançadas nas definições fica só o gradiente.
 *
 * @param figmaBlur desfoque na borda do ecrã, em valores do Figma (startRadius).
 * @param shade a cor do gradiente na borda do ecrã (transparente na borda de dentro).
 * @param amount de 0 a 1: quanto do efeito se vê (ex.: some no fim do scroll, para não tapar o
 *               último texto). A 0 não desenha nada.
 */
@Composable
fun ProgressiveBlurEdge(
    top: Boolean,
    height: Dp,
    figmaBlur: Float,
    shade: Color,
    modifier: Modifier = Modifier,
    amount: () -> Float = { 1f },
) {
    val effects = LocalVisualEffects.current
    val backdrop = LocalBackdrop.current
    Box(modifier = modifier.fillMaxWidth().height(height)) {
        if (effects.textures && backdrop.layers.isNotEmpty()) {
            val sampler = rememberBackdropSampler()
            Spacer(
                Modifier
                    .matchParentSize()
                    // O elemento mede metade e desenha-se ao dobro: o mesmo desfoque com um oitavo do trabalho.
                    .layout { measurable, constraints ->
                        val half = measurable.measure(
                            Constraints.fixed(
                                ceil(constraints.maxWidth * BlurScale).toInt(),
                                ceil(constraints.maxHeight * BlurScale).toInt(),
                            ),
                        )
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            half.placeWithLayer(0, 0) {
                                scaleX = 1f / BlurScale
                                scaleY = 1f / BlurScale
                                transformOrigin = TransformOrigin(0f, 0f)
                            }
                        }
                    }
                    .blur {
                        val a = amount().coerceIn(0f, 1f)
                        val edge = composeBlurRadius(figmaBlur) * (BlurScale * a)
                        blurRadiusSpec = BlurRadiusSpec.verticalGradient(
                            startRadius = if (top) edge else 0.dp,
                            endRadius = if (top) 0.dp else edge,
                        )
                        alpha = if (a > 0f) 1f else 0f
                    }
                    .backdropSampler(sampler, backdrop)
                    .drawBehind {
                        sampler.moves
                        val self = sampler.coordinates?.takeIf { it.isAttached } ?: return@drawBehind
                        // Fundo opaco: numa camada transparente, o texto nítido via-se por baixo do desfocado (bloom).
                        drawRect(CycloColors.Background)
                        scale(BlurScale, BlurScale, pivot = Offset.Zero) { drawLayers(backdrop, self) }
                    },
            )
        }
        Spacer(
            Modifier
                .matchParentSize()
                .drawBehind {
                    val a = amount().coerceIn(0f, 1f)
                    if (a <= 0f) return@drawBehind
                    val edge = shade.copy(alpha = shade.alpha * a)
                    val inner = shade.copy(alpha = 0f)
                    drawRect(Brush.verticalGradient(if (top) listOf(edge, inner) else listOf(inner, edge)))
                    // Sem as texturas avançadas, o desfoque dá lugar a um gradiente #010101 que faz o
                    // mesmo papel: o conteúdo some-se suavemente a caminho da borda do ecrã.
                    if (!effects.textures) drawRect(fallbackBrush(top, a))
                },
        )
    }
}

/**
 * O gradiente #010101 que substitui o desfoque progressivo (Advanced textures desligadas): começa
 * transparente na borda de dentro e fecha com uma curva suave até [FallbackEdgeAlpha] perto da borda
 * do ecrã, onde o desfoque do Figma é mais forte (24).
 */
private fun fallbackBrush(top: Boolean, amount: Float): Brush {
    val stops = Array(FallbackSteps + 1) { i ->
        val u = i / FallbackSteps.toFloat() // 0 = borda de dentro, 1 = borda do ecrã
        val v = (u / FallbackFullAt).coerceAtMost(1f)
        val alpha = FallbackEdgeAlpha * amount * v * v * (3f - 2f * v)
        (if (top) 1f - u else u) to CycloColors.Background.copy(alpha = alpha)
    }
    if (top) stops.reverse()
    return Brush.verticalGradient(*stops)
}

/** A resolução a que a faixa se desfoca: o shader do Compose custa píxeis × raio. */
private const val BlurScale = 0.5f

/** Opacidade do gradiente de substituição na borda do ecrã. */
private const val FallbackEdgeAlpha = 1f

/** Onde o gradiente já está inteiro (fração da faixa, a partir da borda de dentro). */
private const val FallbackFullAt = 0.85f
private const val FallbackSteps = 8
