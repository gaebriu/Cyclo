package com.gaebriu.cyclo.ui.components

import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloColors
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.Size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.haptics.CycloHaptics
import com.gaebriu.cyclo.ui.theme.CycloMotion
import com.gaebriu.cyclo.ui.theme.CycloSprings
import kotlinx.coroutines.launch

/**
 * O toque de todos os botões da Cyclo, num só sítio:
 * - gel: enquanto está carregado, o botão comprime-se (mais na altura do que na largura, como
 *   gelatina carregada por cima) e, ao largar, recupera com um ressalto controlado. Cada eixo tem a
 *   sua mola ([CycloSprings.GelPressX] / [CycloSprings.GelPressY] e [CycloSprings.GelReleaseX] /
 *   [CycloSprings.GelReleaseY]), ligeiramente desfasadas: é isso que dá a sensação de material.
 *   A compressão tem um máximo em dp ([MaxShrinkX], [MaxShrinkY]): um botão da largura do ecrã não
 *   abana 14 dp. O centro da deformação puxa um pouco para o sítio do dedo (resposta espacial).
 *   Um toque rápido (carregar e largar no mesmo frame) parte com um impulso, para se ver na mesma;
 * - háptico suave ao clicar ([CycloHaptics.buttonTap]), a menos que [haptic] seja falso
 *   (ex.: botões que mudam o modo de ditado, que por decisão não têm háptico).
 *
 * Sem animações completas não há deformação: o botão clareia enquanto está carregado ([pressLight]).
 *
 * A área de toque não encolhe (só o que está dentro): por isso o dedo não "cai" do botão.
 * Tudo o que o botão desenha tem de vir DEPOIS deste modificador.
 *
 * @param pressedScale a escala carregada (o quanto comprime), antes do máximo em dp.
 */
@Composable
fun Modifier.cycloPressable(
    onClick: () -> Unit,
    enabled: Boolean = true,
    haptic: Boolean = true,
    pressedScale: Float = CycloMotion.ButtonPressScale,
    role: Role? = Role.Button,
    press: PressState = rememberPressState(),
): Modifier {
    val view = LocalView.current

    return this
        .clickable(
            interactionSource = press.interactions,
            indication = null,
            enabled = enabled,
            role = role,
            onClick = {
                if (haptic) CycloHaptics.buttonTap(view)
                onClick()
            },
        )
        .graphicsLayer {
            press.size = size
            val px = press.x.value
            val py = press.y.value
            if (px == 0f && py == 0f) return@graphicsLayer
            if (size.width <= 0f || size.height <= 0f) return@graphicsLayer
            // Quanto encolhe cada eixo (em píxeis), com o máximo em dp.
            val amount = 1f - pressedScale
            val shrinkX = (amount * size.width).coerceAtMost(MaxShrinkX.toPx())
            val shrinkY = (amount * size.height * HeightBias).coerceAtMost(MaxShrinkY.toPx())
            scaleX = 1f - px * shrinkX / size.width
            scaleY = 1f - py * shrinkY / size.height
            transformOrigin = TransformOrigin(press.origin.x, press.origin.y)
        }
        .then(if (LocalVisualEffects.current.animationsEnabled) Modifier else Modifier.pressLight(press))
}

/**
 * A resposta ao toque sem movimento: uma luz do vidro (a do LightSheen) sobre o botão. Os pequenos não
 * têm todos a mesma forma, por isso a deles esbate-se antes da borda; as linhas e os botões largos têm
 * todos o raio 15.
 */
private fun Modifier.pressLight(press: PressState): Modifier = drawWithContent {
    drawContent()
    val light = press.light.value * PressLightAlpha
    if (light <= 0.001f) return@drawWithContent
    if (size.width < PressLightWide.toPx()) {
        val radius = size.maxDimension / 2f
        drawCircle(
            Brush.radialGradient(
                0f to CycloColors.TextPrimary.copy(alpha = light * 1.6f),
                1f to CycloColors.TextPrimary.copy(alpha = 0f),
                center = center,
                radius = radius,
            ),
            radius,
        )
    } else {
        drawPath(smoothRoundRectPath(size.width, size.height, CycloDimens.InputRadius.toPx()), CycloColors.TextPrimary, alpha = light)
    }
}

/** A opacidade da luz do toque (#FCFCFE). */
private const val PressLightAlpha = 0.12f

/** A partir desta largura, o botão é uma linha ou um botão largo (raio 15). */
private val PressLightWide = 100.dp

/** Máximo que um botão encolhe na largura (o Next tem 345 dp: sem isto, 14 dp). */
private val MaxShrinkX = 8.dp

/** Máximo que um botão encolhe na altura. */
private val MaxShrinkY = 5.dp

/** A altura comprime um pouco mais do que a largura: carregado por cima, o gel achata. */
private const val HeightBias = 1.25f

/** Quanto o centro da deformação se aproxima do dedo (0 = centro, 1 = o próprio dedo). */
private const val OriginPull = 0.35f

/** Velocidade (fração por segundo) que um toque rápido dá ao gel, para comprimir antes de voltar. */
private const val QuickTapImpulse = 9f

/**
 * O gel de um botão. Normalmente cada um tem o seu; um botão que passa de um ecrã para outro (a roda
 * dentada que se transforma no X) partilha-o, para o ressalto não recomeçar a meio.
 */
@Stable
class PressState internal constructor() {
    internal val interactions = MutableInteractionSource()

    // 0 = em repouso, 1 = carregado; abaixo de 0 = o ressalto ao largar (passa da forma original).
    internal val x = Animatable(0f)
    internal val y = Animatable(0f)

    /** Sem animações completas: quanto o botão está claro (0 a 1), em vez de [x] e [y]. */
    internal val light = Animatable(0f)

    /** Onde o dedo tocou (fração do tamanho), guardado até ao fim do ressalto. */
    internal var origin by mutableStateOf(Offset(0.5f, 0.5f))

    /** O tamanho do botão no último desenho, sem ser estado: escrevê-lo não volta a desenhar nada. */
    internal var size = Size.Zero

    /** Quanto está carregado, para o ícone responder com o botão. */
    val amount: Float get() = x.value
}

@Composable
fun rememberPressState(): PressState {
    val effects = LocalVisualEffects.current
    val state = remember { PressState() }
    LaunchedEffect(state, effects.animationsEnabled) {
        if (!effects.animationsEnabled) {
            launch { state.x.animateTo(0f, CycloSprings.Exit.float) }
            launch { state.y.animateTo(0f, CycloSprings.Exit.float) }
            state.interactions.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> launch { state.light.animateTo(1f, CycloSprings.LightIn.float) }
                    is PressInteraction.Release -> launch {
                        // Um toque rápido ainda acende antes de apagar.
                        if (state.light.value < 0.7f) state.light.animateTo(1f, CycloSprings.LightIn.float)
                        state.light.animateTo(0f, CycloSprings.LightOut.float)
                    }
                    is PressInteraction.Cancel -> launch { state.light.animateTo(0f, CycloSprings.LightOut.float) }
                }
            }
        }
        if (state.light.value > 0f) launch { state.light.animateTo(0f, CycloSprings.LightOut.float) }
        state.interactions.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    val size = state.size
                    if (size.width > 0f && size.height > 0f) {
                        val fx = (interaction.pressPosition.x / size.width).coerceIn(0f, 1f)
                        val fy = (interaction.pressPosition.y / size.height).coerceIn(0f, 1f)
                        state.origin = Offset(0.5f + (fx - 0.5f) * OriginPull, 0.5f + (fy - 0.5f) * OriginPull)
                    }
                    launch { state.x.animateTo(1f, CycloSprings.GelPressX.float) }
                    launch { state.y.animateTo(1f, CycloSprings.GelPressY.float) }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    // Se ainda não comprimiu (toque rápido), um impulso leva-o a comprimir antes de voltar.
                    val impulseX = (1f - state.x.value).coerceAtLeast(0f) * QuickTapImpulse
                    val impulseY = (1f - state.y.value).coerceAtLeast(0f) * QuickTapImpulse
                    launch { state.x.animateTo(0f, CycloSprings.GelReleaseX.float, initialVelocity = impulseX) }
                    launch { state.y.animateTo(0f, CycloSprings.GelReleaseY.float, initialVelocity = impulseY) }
                }
            }
        }
    }
    return state
}
