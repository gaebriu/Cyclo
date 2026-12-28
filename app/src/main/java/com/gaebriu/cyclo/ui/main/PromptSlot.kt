package com.gaebriu.cyclo.ui.main

import com.gaebriu.cyclo.ui.icons.CycloAppIconPaths
import com.gaebriu.cyclo.ui.components.CycloIcon
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.gaebriu.cyclo.data.CycloPrompt
import com.gaebriu.cyclo.ui.components.CycloCircleButton
import com.gaebriu.cyclo.ui.components.CycloPrimaryButton
import com.gaebriu.cyclo.ui.components.cycloCard
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.haptics.CycloHaptics
import com.gaebriu.cyclo.ui.screens.introSwipeDecision
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloSprings
import com.gaebriu.cyclo.ui.theme.CycloType
import com.gaebriu.cyclo.ui.theme.rubberBand
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

// Medidas do Figma (Componentes (Prompts) 2006:449 e (Prompts 2) 6063:84).
private val PromptPadding = 15.dp
private val TitleToText = 15.dp

/** O título e o texto param antes do close-b (39 dp e 15 dp de folga). */
private val TextEnd = 39.dp + 15.dp

/**
 * card-indicator (sleep-evaluation-prompt (w/side swipe), 6062:69): dois pontos de 6 dp, 4 dp entre
 * eles, 15 dp acima da base do cartão; o do cartão à vista #FCFCFE, o outro a 24 %. O cartão cresce
 * [IndicatorSpace] (os 6 dp mais os 15 dp até ao botão): 166 + 21 = os 187 do Figma.
 */
private val IndicatorDot = 6.dp
private val IndicatorGap = 4.dp
private val IndicatorBottom = 15.dp
private val IndicatorSpace = IndicatorDot + 15.dp
private const val IndicatorOffAlpha = 0.24f

/** Entre dois cartões do mesmo lugar, lado a lado (o vizinho fica fora do ecrã, para lá da margem). */
private val CardGap = 24.dp

/** O vizinho a meio caminho fica um nadinha mais pequeno (profundidade), e o que sai recua até aqui. */
private const val SideScale = 0.94f

/** Na entrada e na saída do lugar, o cartão cresce de / encolhe até esta escala (como o de 3.2). */
private const val PresenceScale = 0.96f

/** Um movimento claramente horizontal: x tem de passar y por isto. */
private const val HorizontalDominance = 1.2f

/**
 * O que o lugar dá a cada cartão (Cyclo 3.2.3): o close-b ([closeAlpha], [closeEnabled]) some
 * enquanto os cartões trocam e só volta quando a troca acaba; [extraBottom] (px) é o espaço do
 * card-indicator quando há dois. Os dois lambdas leem-se só no desenho/na medida.
 */
@Stable
internal class PromptChrome(
    val closeAlpha: () -> Float,
    val closeEnabled: Boolean,
    val extraBottom: () -> Float,
)

/** Um cartão sozinho, sem troca (fora de um [PromptSlot]). */
private val StillChrome = PromptChrome(closeAlpha = { 1f }, closeEnabled = true, extraBottom = { 0f })

/**
 * Um prompt (sleep-evaluation-prompt 2006:416, never-miss-bedtime 6062:70, keep-the-water-flowing
 * 6063:111, keep-your-progress-safe 6063:141, new-update-group 6031:80): 345 dp de largura, o vidro
 * dos cartões com a sombra (0, 4, desfoque 39, preto a 24 %; Cyclo 3.2.5: sem o "fx blur type 01");
 * o título (Google Sans Bold 15), [TitleToText], o texto, [textToButton], o botão roxo compacto e o
 * close-b no canto (39 dp a 15 dp do topo e da direita; a zona de toque de 48 dp sai 4,5 dp).
 *
 * @param minHeight a altura do Figma (156; o new-update-group, com uma linha de texto, 147).
 */
@Composable
internal fun PromptCard(
    icon: String,
    title: String,
    text: String,
    buttonText: String,
    onButton: () -> Unit,
    closeDescription: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    chrome: PromptChrome = StillChrome,
    textIsLive: Boolean = false,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .cycloCard(shadowColor = CycloColors.GlassFill.copy(alpha = 0.24f), shadowBlur = 24.dp)
            .padding(PromptPadding),
    ) {
        Column {
            Row(modifier = Modifier.padding(end = TextEnd), verticalAlignment = Alignment.CenterVertically) {
                CycloIcon(path = icon, size = 15.dp, tint = CycloColors.TextSecondary, luminosity = false)
                Spacer(Modifier.width(6.dp))
                BasicText(text = title, style = CycloType.CardTitle, modifier = Modifier.semantics { heading() })
            }
            Spacer(Modifier.height(TitleToText))
            BasicText(
                text = text,
                style = CycloType.SectionLabel,
                modifier = Modifier
                    .padding(end = TextEnd)
                    .then(if (textIsLive) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier),
            )
            Spacer(Modifier.height(15.dp))
            CycloPrimaryButton(text = buttonText, onClick = onButton)
            // O lugar do card-indicator (só com dois prompts no mesmo sítio); abre e fecha na medida.
            Box(Modifier.layout { _, constraints -> layout(constraints.minWidth, chrome.extraBottom().roundToInt()) {} })
        }
        CycloCircleButton(
            iconPath = CycloAppIconPaths.CloseSmall,
            contentDescription = closeDescription,
            onClick = onClose,
            enabled = chrome.closeEnabled,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = (CycloDimens.TouchTarget - CycloDimens.CircleButtonSize) / 2, y = -(CycloDimens.TouchTarget - CycloDimens.CircleButtonSize) / 2)
                .graphicsLayer { alpha = chrome.closeAlpha() },
        )
    }
}

/**
 * O lugar de um ou mais prompts (Cyclo 3.2.3). Sem nenhum, não ocupa nada; o primeiro entra a abrir
 * (a altura, a opacidade e um pouco a escala) e o último sai a encolher, e o que está por baixo
 * acompanha, sem saltos (o comportamento do sleep-evaluation-prompt desde a beta-3.0).
 *
 * Dois no mesmo lugar não se empilham: partilham-no, lado a lado, e trocam-se com o dedo
 * ([PromptCarousel]).
 *
 * @param topGap, bottomGap os espaços antes e depois: abrem e fecham com o lugar.
 */
@Composable
internal fun PromptSlot(
    prompts: List<CycloPrompt>,
    modifier: Modifier = Modifier,
    topGap: Dp = 0.dp,
    bottomGap: Dp = 0.dp,
    card: @Composable (prompt: CycloPrompt, chrome: PromptChrome) -> Unit,
) {
    val effects = LocalVisualEffects.current
    val visible = prompts.isNotEmpty()
    // A sair, continuam à vista os últimos que havia.
    val last = remember { arrayOf(prompts) }
    if (visible) last[0] = prompts
    val shown = if (visible) prompts else last[0]
    val presence = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(visible) {
        val target = if (visible) 1f else 0f
        when {
            !effects.animationsEnabled -> presence.animateTo(target, CycloSprings.CardCollapse.precise)
            visible -> presence.animateTo(1f, CycloSprings.Enter.precise)
            else -> presence.animateTo(0f, CycloSprings.CardCollapse.precise)
        }
    }
    // Lê-se a presença só quando passa por zero (não recompõe a cada fotograma da entrada).
    val present by remember { derivedStateOf { presence.value > 0f } }
    if ((!visible && !present) || shown.isEmpty()) return
    Box(
        modifier = modifier
            // Ocupa só a fração da altura que já abriu (o que está por baixo sobe com ele).
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val p = presence.value.coerceIn(0f, 1f)
                val height = (placeable.height * p).roundToInt()
                layout(placeable.width, height) { placeable.place(0, 0) }
            }
            // A camada (opacidade a meio) desenha fora do ecrã: alarga-se para a sombra caber.
            .bleed(CardShadowBleed)
            .graphicsLayer {
                val p = presence.value.coerceIn(0f, 1f)
                alpha = p
                if (effects.animationsEnabled) {
                    val s = lerp(PresenceScale, 1f, p)
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0.5f, 0f)
                }
            }
            .padding(CardShadowBleed),
    ) {
        Column {
            Spacer(Modifier.height(topGap))
            PromptCarousel(prompts = shown, card = card)
            Spacer(Modifier.height(bottomGap))
        }
    }
}

/**
 * Os prompts de um lugar, lado a lado, um de cada vez à vista (o side swipe da Cyclo 3.2.3):
 * - Uma só posição contínua ([position], em cartões, a partir do que está à frente): o dedo move-a
 *   1:1, sem atraso; para lá do primeiro e do último, resiste (rubber band). Ao largar, a decisão é
 *   a das páginas ([introSwipeDecision]: passar de metade ou lançar) e a mola [CycloSprings.Page]
 *   parte da velocidade do dedo. O vizinho a meio caminho fica um pouco mais pequeno (profundidade).
 * - A altura do lugar vai de uma à outra com a posição (o new-update-group tem 147, os outros 156).
 * - O close-b some logo que os cartões começam a mexer e só volta quando a troca acaba de todo.
 * - O card-indicator (dois pontos) segue a posição; entra e sai com o segundo prompt.
 * - Um prompt que sai (fechado, ou a condição deixou de valer) enquanto o outro fica recua no lugar
 *   (encolhe e apaga-se, como o ecrã por baixo de uma sobreposição) e o vizinho entra por cima
 *   dele, do lado de onde estava.
 * - Com dois, o swipe das páginas (Feed ⇄ Saved) não começa em cima deles ([excludeFromPageSwipe]).
 *
 * Desempenho: a posição, a altura, o close-b e os pontos leem-se só na medida e no desenho; o
 * cartão fora de vista não se desenha.
 */
@Composable
private fun PromptCarousel(
    prompts: List<CycloPrompt>,
    card: @Composable (prompt: CycloPrompt, chrome: PromptChrome) -> Unit,
) {
    val effects = LocalVisualEffects.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val latestPrompts by rememberUpdatedState(prompts)

    // O cartão à frente e onde o lugar está em relação a ele (em cartões; + = a caminho do seguinte).
    var current by remember { mutableStateOf(prompts.first()) }
    val position = remember { mutableFloatStateOf(0f) }
    var settle by remember { mutableStateOf<Job?>(null) }

    // O close-b: 1 = à vista. Some enquanto os cartões mexem; o toque só vale com ele todo à vista.
    val closeAlpha = remember { mutableFloatStateOf(1f) }
    var closeJob by remember { mutableStateOf<Job?>(null) }
    val closeEnabled by remember { derivedStateOf { closeAlpha.floatValue >= 0.99f } }
    fun showClose(show: Boolean) {
        closeJob?.cancel()
        closeJob = scope.launch {
            val spec = if (show) CycloSprings.Gentle.float else CycloSprings.Exit.float
            animate(closeAlpha.floatValue, if (show) 1f else 0f, animationSpec = spec) { v, _ -> closeAlpha.floatValue = v }
        }
    }

    /** Leva a posição a 0 (o cartão [current] à frente), com a velocidade [velocity] (cartões/s). */
    fun settleHome(velocity: Float) {
        settle?.cancel()
        val spring = if (effects.animationsEnabled) CycloSprings.Page else CycloSprings.SheetClose
        settle = scope.launch {
            animate(position.floatValue, 0f, velocity, spring.precise) { v, _ -> position.floatValue = v }
            showClose(true)
        }
    }

    // Um prompt que sai com o outro à vista: recua no lugar e o vizinho entra por cima dele.
    var leaving by remember { mutableStateOf<CycloPrompt?>(null) }
    val leave = remember { mutableFloatStateOf(0f) }
    val before = remember { arrayOf(prompts) }
    if (prompts != before[0]) {
        val old = before[0]
        before[0] = prompts
        if (current !in prompts) {
            val from = old.indexOf(current)
            val next = old.drop(from + 1).firstOrNull { it in prompts }
                ?: old.take(from.coerceAtLeast(0)).lastOrNull { it in prompts }
                ?: prompts.first()
            leaving = current
            leave.floatValue = 1f
            current = next
            // Começa onde estava: à direita (o seguinte) ou à esquerda (o anterior). Sem animações
            // completas já está no lugar, e um funde-se no outro.
            position.floatValue = if (effects.animationsEnabled) (if (old.indexOf(next) > from) -1f else 1f) else 0f
        }
    }
    LaunchedEffect(leaving) {
        if (leaving == null) return@LaunchedEffect
        showClose(false)
        settle?.cancel()
        coroutineScope {
            launch { animate(1f, 0f, animationSpec = CycloSprings.CardCollapse.float) { v, _ -> leave.floatValue = v } }
            animate(position.floatValue, 0f, 0f, CycloSprings.Page.precise) { v, _ -> position.floatValue = v }
        }
        leaving = null
        showClose(true)
    }

    // O card-indicator e o espaço dele: só com dois ou mais.
    val many = prompts.size >= 2
    val dots = remember { mutableFloatStateOf(if (many) 1f else 0f) }
    LaunchedEffect(many) {
        val target = if (many) 1f else 0f
        val spec = if (many && effects.animationsEnabled) CycloSprings.Enter.float else CycloSprings.CardCollapse.float
        animate(dots.floatValue, target, animationSpec = spec) { v, _ -> dots.floatValue = v }
    }

    val indicatorSpacePx = with(LocalDensity.current) { IndicatorSpace.toPx() }
    val chrome = remember(closeEnabled, indicatorSpacePx) {
        PromptChrome(
            closeAlpha = { closeAlpha.floatValue },
            closeEnabled = closeEnabled,
            extraBottom = { indicatorSpacePx * dots.floatValue.coerceAtLeast(0f) },
        )
    }

    /** Onde [prompt] está em relação à frente (em cartões): 0 = à vista. */
    fun relative(prompt: CycloPrompt): Float {
        val list = latestPrompts
        val index = list.indexOf(prompt)
        if (index < 0) return 0f
        return index - list.indexOf(current).coerceAtLeast(0) - position.floatValue
    }

    val rendered = if (leaving != null && leaving !in prompts) listOf(leaving!!) + prompts else prompts
    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (many) Modifier.excludeFromPageSwipe() else Modifier)
            .pointerInput(effects.animationsEnabled) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Com um prompt a sair, a posição é da saída dele (não do dedo).
                    if (latestPrompts.size < 2 || size.width <= 0 || leaving != null) return@awaitEachGesture
                    val slop = viewConfiguration.touchSlop
                    // 1. Esperar por um movimento claramente horizontal (o vertical é do scroll).
                    var claimed: PointerInputChange? = null
                    while (claimed == null) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                        if (!change.pressed || change.isConsumed) return@awaitEachGesture
                        val total = change.position - down.position
                        if (abs(total.x) > slop && abs(total.x) > abs(total.y) * HorizontalDominance) {
                            change.consume()
                            claimed = change
                        } else if (abs(total.y) > slop) {
                            return@awaitEachGesture
                        }
                    }
                    // 2. O lugar segue o dedo (a partir de onde estava, a meio de uma mola se for o caso).
                    settle?.cancel()
                    showClose(false)
                    val pitch = size.width + CardGap.toPx()
                    val list = latestPrompts
                    val index = list.indexOf(current).coerceAtLeast(0)
                    val start = position.floatValue
                    val origin = claimed.position.x
                    val tracker = VelocityTracker()
                    tracker.addPointerInputChange(claimed)
                    var beyond = false
                    var completed = true
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            completed = false
                            break
                        }
                        change.consume()
                        if (!change.pressed) break
                        tracker.addPointerInputChange(change)
                        val raw = start - (change.position.x - origin) / pitch
                        // Para lá do primeiro e do último cartão, resistência do iOS.
                        val low = -index.toFloat()
                        val high = (list.size - 1 - index).toFloat()
                        position.floatValue = when {
                            raw < low -> low - rubberBand((low - raw) * pitch, pitch) / pitch
                            raw > high -> high + rubberBand((raw - high) * pitch, pitch) / pitch
                            else -> raw
                        }
                        val past = abs(position.floatValue) > 0.5f && position.floatValue in low..high
                        if (past != beyond) {
                            beyond = past
                            CycloHaptics.thresholdCrossed(view, past)
                        }
                    }
                    // 3. Ao largar: o vizinho, se passou de metade ou foi lançado; senão volta.
                    val velocity = if (completed) -tracker.calculateVelocity().x / pitch else 0f
                    val decision = if (completed) introSwipeDecision(position.floatValue, velocity) else 0
                    val target = (index + decision).coerceIn(0, list.size - 1)
                    if (target != index) {
                        current = list[target]
                        position.floatValue -= (target - index)
                    }
                    settleHome(velocity)
                }
            }
            .drawWithContent {
                drawContent()
                // card-indicator: por cima dos cartões, ao centro, 15 dp acima da base do lugar.
                val presence = dots.floatValue.coerceIn(0f, 1f)
                val list = latestPrompts
                if (presence <= 0f || list.size < 2) return@drawWithContent
                val dot = IndicatorDot.toPx()
                val gap = IndicatorGap.toPx()
                val width = dot * list.size + gap * (list.size - 1)
                val y = size.height - IndicatorBottom.toPx() - dot / 2f
                val at = list.indexOf(current).coerceAtLeast(0) + position.floatValue
                list.indices.forEach { i ->
                    val on = (1f - abs(i - at)).coerceIn(0f, 1f)
                    val x = (size.width - width) / 2f + i * (dot + gap) + dot / 2f
                    drawCircle(
                        color = CycloColors.TextPrimary,
                        radius = dot / 2f,
                        center = Offset(x, y),
                        alpha = lerp(IndicatorOffAlpha, 1f, on) * presence,
                    )
                }
            },
        content = {
            rendered.forEach { prompt ->
                key(prompt) {
                    val isLeaving = prompt == leaving
                    Box(
                        modifier = Modifier
                            .bleed(CardShadowBleed)
                            .graphicsLayer {
                                if (isLeaving) {
                                    // Recua no lugar (como o ecrã por baixo de uma sobreposição).
                                    val l = leave.floatValue.coerceIn(0f, 1f)
                                    alpha = l
                                    val s = if (effects.animationsEnabled) lerp(SideScale, 1f, l) else 1f
                                    scaleX = s
                                    scaleY = s
                                } else {
                                    val rel = relative(prompt)
                                    val away = abs(rel)
                                    // Fora de vista: não se desenha (nem lê o fundo).
                                    alpha = when {
                                        away >= 1f -> 0f
                                        effects.animationsEnabled || leaving == null -> 1f
                                        else -> 1f - leave.floatValue.coerceIn(0f, 1f)
                                    }
                                    translationX = rel * (size.width - CardShadowBleed.toPx() * 2 + CardGap.toPx())
                                    val s = if (effects.animationsEnabled) lerp(1f, SideScale, away.coerceAtMost(1f)) else 1f
                                    scaleX = s
                                    scaleY = s
                                }
                            }
                            .padding(CardShadowBleed),
                    ) { card(prompt, chrome) }
                }
            }
        },
    ) { measurables, constraints ->
        val loose = Constraints(minWidth = constraints.maxWidth, maxWidth = constraints.maxWidth)
        val placeables = measurables.map { it.measure(loose) }
        fun heightOf(prompt: CycloPrompt?): Int? =
            prompt?.let { p -> rendered.indexOf(p).takeIf { it >= 0 }?.let { placeables[it].height } }
        // A altura vai da do cartão à frente à do vizinho para onde o dedo o leva.
        val list = latestPrompts
        val index = list.indexOf(current).coerceAtLeast(0)
        val pos = position.floatValue
        val toward = list.getOrNull(index + sign(pos).toInt())
        val front = heightOf(current) ?: 0
        var height = lerp(front.toFloat(), (heightOf(toward) ?: front).toFloat(), abs(pos).coerceAtMost(1f))
        // Um prompt a sair: a altura dele dá lugar à do que fica.
        leaving?.let { gone -> heightOf(gone)?.let { height = lerp(height, it.toFloat(), leave.floatValue.coerceIn(0f, 1f)) } }
        layout(constraints.maxWidth, height.roundToInt()) {
            placeables.forEachIndexed { i, placeable ->
                // O que sai fica por baixo; os outros por cima dele.
                placeable.place(0, 0, zIndex = if (rendered[i] == leaving) 0f else 1f)
            }
        }
    }
}
