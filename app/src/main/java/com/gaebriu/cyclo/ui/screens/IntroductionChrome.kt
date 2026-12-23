package com.gaebriu.cyclo.ui.screens

import kotlin.math.roundToInt
import com.gaebriu.cyclo.ui.components.CycloRoundButton
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.Layout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.text.BasicText
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import com.gaebriu.cyclo.ui.theme.CycloSprings
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.ui.components.CycloIcon
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.icons.CycloAppIconPaths
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloType
import androidx.compose.foundation.layout.size
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.cos

/** O topo da barra de progresso: 39 dp abaixo da barra de estado (63 no Figma, que tem 24 dp de barra). */
@Composable
fun introHeaderTop(): Dp =
    maxOf(CycloDimens.HeaderTop, WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 39.dp)

/** Onde começa o conteúdo das páginas (o topo do icon-header): 117 no Figma. */
@Composable
fun introContentTop(): Dp = introHeaderTop() + 54.dp

/** Do ícone com holofote ao título das páginas. */
internal val IconToTitle = 24.dp

/** Do fundo do indicador à barra de navegação: 27 dp até ao texto (19 dp) num alvo de 48, centrado. */
internal val HintBottomGap = 27.dp - (CycloDimens.TouchTarget - 19.dp) / 2

/** Entre dois botões redondos. */
private val ButtonGap = 24.dp

/**
 * Os botões redondos das Introduction e do editor (back-b, next-b e done-b), sempre ao centro.
 *
 * [next] e [done] (0 a 1) dizem quanto existe de cada um e leem-se só ao colocar: com os dois, o
 * done-b fica à direita do next-b; na última página, no lugar dele.
 *
 * @param closes o primeiro botão é um close-b (o primeiro passo do editor).
 */
@Composable
fun IntroButtons(
    next: () -> Float,
    done: () -> Float,
    alpha: () -> Float,
    closes: Boolean,
    backEnabled: Boolean,
    nextEnabled: Boolean,
    doneEnabled: Boolean,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    fun reachable(enabled: Boolean) = if (enabled) Modifier else Modifier.clearAndSetSemantics { }
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            CycloRoundButton(
                iconPath = if (closes) CycloAppIconPaths.CloseLarge else CycloAppIconPaths.ArrowDownward,
                contentDescription = stringResource(if (closes) R.string.close else R.string.back),
                onClick = onBack,
                enabled = backEnabled,
                modifier = reachable(backEnabled),
            )
            CycloRoundButton(
                iconPath = CycloAppIconPaths.ArrowUpward,
                contentDescription = stringResource(R.string.next),
                onClick = onNext,
                accent = true,
                enabled = nextEnabled,
                modifier = reachable(nextEnabled),
            )
            CycloRoundButton(
                iconPath = CycloAppIconPaths.CheckLarge,
                contentDescription = stringResource(R.string.editor_done),
                onClick = onDone,
                accent = true,
                enabled = doneEnabled,
                modifier = reachable(doneEnabled),
            )
        },
    ) { measurables, constraints ->
        val (back, forward, check) = measurables.map { it.measure(Constraints()) }
        layout(constraints.maxWidth, back.height) {
            val n = next().coerceIn(0f, 1f)
            val d = done().coerceIn(0f, 1f)
            val step = back.width + ButtonGap.toPx()
            val start = (constraints.maxWidth - back.width - step * (n + d)) / 2f
            fun Placeable.put(x: Float, amount: Float) = placeWithLayer(x.roundToInt(), 0) {
                this.alpha = amount * alpha().coerceIn(0f, 1f)
                // ModulateAlpha: a sombra sai do botão; uma camada fora do ecrã cortava-a.
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            back.put(start, 1f)
            // Um botão que não se vê não se coloca: tapava o toque do outro (ficam no mesmo sítio).
            if (n > 0.01f) forward.put(start + step, n)
            if (d > 0.01f) check.put(start + step * (n + d), d)
        }
    }
}

/** O ciclo do indicador (s): sobe, volta e descansa (como o "swipe up" do iOS, sem ser um metrónomo). */
private const val HintCycleS = 2.4f

/** Quanto o texto sobe no ponto mais alto; as setas sobem mais e vão um nadinha à frente (puxam-no). */
private val HintTextRise = 3.dp
private val HintArrowRise = 5.dp
private const val HintArrowLead = 0.035f

/**
 * A curva do indicador num ciclo ([phase] de 0 a 1): sobe depressa e a abrandar (35 %), volta mais
 * devagar (até 80 %) e fica parado no resto. De 0 (em baixo) a 1 (no ponto mais alto).
 */
internal fun hintLift(phase: Float): Float {
    val p = phase - kotlin.math.floor(phase)
    return when {
        p < 0.35f -> {
            val t = p / 0.35f
            1f - (1f - t) * (1f - t) * (1f - t)
        }
        p < 0.8f -> {
            val t = (p - 0.35f) / 0.45f
            (1f + cos(PI.toFloat() * t)) / 2f
        }
        else -> 0f
    }
}

/**
 * O indicador do gesto (swipe-to-get-started / swipe-to-continue, Cyclo 3): o texto com uma seta
 * para cima de cada lado, a 6 dp. Só indica (beta-3.2.1): tocar não faz nada, avança-se deslizando.
 * Para o TalkBack, [onNext] fica como ação de acessibilidade ("Next"), não como clique.
 *
 * O movimento (beta-3.2): sobe e volta, devagar, e descansa; as setas vão um pouco à frente e mais
 * alto, e acendem no topo. Corre num relógio próprio só enquanto se vê e a app está à frente, lido
 * só na camada (nada se recompõe). Sem animações, fica parado.
 *
 * @param alpha a opacidade (quem o mostra liga-a ao assentar das páginas).
 * @param idle o utilizador está parado. Ao interagir, o movimento acalma logo (desce ao repouso numa
 *        mola rápida) e só volta quando [idle] voltar a ser verdade; o texto fica sempre à vista.
 */
@Composable
fun SwipeHint(
    text: String,
    modifier: Modifier = Modifier,
    onNext: (() -> Unit)? = null,
    alpha: () -> Float = { 1f },
    idle: () -> Boolean = { true },
) {
    val nextLabel = stringResource(R.string.next)
    val effects = LocalVisualEffects.current
    val phase = remember { mutableFloatStateOf(0f) }
    // Quanto do movimento se vê: 1 parado, 0 enquanto se interage.
    val amplitude = remember { Animatable(1f) }
    val isIdle by remember { derivedStateOf { idle() } }
    LaunchedEffect(isIdle) {
        if (isIdle) amplitude.animateTo(1f, CycloSprings.Gentle.float) else amplitude.animateTo(0f, CycloSprings.Exit.float)
    }
    val latestAlpha by rememberUpdatedState(alpha)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(effects.animationsEnabled, lifecycle) {
        if (!effects.animationsEnabled) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var start = -1L
            while (true) {
                // Escondido: o relógio pára (e recomeça do início do ciclo quando volta).
                if (latestAlpha() <= 0.01f) {
                    snapshotFlow { latestAlpha() > 0.01f }.first { it }
                    start = -1L
                }
                withFrameNanos { now ->
                    if (start < 0L) start = now
                    phase.floatValue = ((now - start) / 1e9f) / HintCycleS
                }
            }
        }
    }

    Row(
        modifier = modifier
            .graphicsLayer { this.alpha = alpha().coerceIn(0f, 1f) }
            .heightIn(min = CycloDimens.TouchTarget)
            .padding(horizontal = CycloDimens.ScreenMargin)
            .semantics {
                contentDescription = text
                if (onNext != null) customActions = listOf(CustomAccessibilityAction(nextLabel) { onNext(); true })
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // As setas ficam 2 dp abaixo do centro do texto (y 4 numa linha de 19).
        val arrow = Modifier.offset(y = 2.dp).graphicsLayer {
            val lift = hintLift(phase.floatValue + HintArrowLead) * amplitude.value
            translationY = -lift * HintArrowRise.toPx()
            this.alpha = 0.63f + 0.37f * lift
        }
        CycloIcon(path = CycloAppIconPaths.ArrowUpwardAlt, size = 15.dp, tint = CycloColors.Accent, modifier = arrow)
        // Com letra grande o texto parte em linhas, centradas, e as setas ficam sempre dos dois lados.
        BasicText(
            text = text,
            style = CycloType.Button,
            modifier = Modifier
                .weight(1f, fill = false)
                .graphicsLayer { translationY = -hintLift(phase.floatValue) * amplitude.value * HintTextRise.toPx() },
        )
        CycloIcon(path = CycloAppIconPaths.ArrowUpwardAlt, size = 15.dp, tint = CycloColors.Accent, modifier = arrow)
    }
}
