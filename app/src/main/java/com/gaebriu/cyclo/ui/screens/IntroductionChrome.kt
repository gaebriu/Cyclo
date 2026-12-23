package com.gaebriu.cyclo.ui.screens

import kotlin.math.abs
import com.gaebriu.cyclo.ui.theme.smoothStep
import com.gaebriu.cyclo.ui.components.drawGlyph
import com.gaebriu.cyclo.ui.components.MorphIcon
import com.gaebriu.cyclo.ui.components.PressState
import com.gaebriu.cyclo.ui.components.rememberPressState
import com.gaebriu.cyclo.ui.components.MorphGlyphs
import androidx.compose.ui.util.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.FloatState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.Canvas
import kotlin.math.roundToInt
import com.gaebriu.cyclo.ui.components.CycloRoundButton
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.Layout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.gaebriu.cyclo.R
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
internal val ButtonGap = 24.dp

/** A passagem do indicador a botões: aqui as duas setas já são uma só, a do next-b. */
private const val ArrowsMeetAt = 0.38f

/** O tamanho dos botões na passagem ([open] de 0 a 1): em [ArrowsMeetAt] a seta tem os 15 dp do indicador. */
private fun buttonScale(open: Float) = smoothStep(open, 0.05f, 0.615f)

/**
 * Os botões redondos das Introduction e do editor (back-b, next-b e done-b), sempre ao centro. São
 * sempre os mesmos, transformam-se com a posição das páginas (tudo lido só ao colocar e desenhar):
 *
 * - o next-b nasce das setas do indicador ([open]) e o back-b sai de trás dele;
 * - na última página, a seta do next-b passa a visto: é o done-b ([toDone]);
 * - com mudanças por guardar no editor, sai do next-b um done-b à direita, que na última página volta
 *   a entrar nele ([extraDone]);
 * - o X do primeiro passo do editor passa a seta ([toBack]).
 *
 * Sem animações completas nada nasce nem desliza: os botões acendem já no sítio, e quando o done-b a mais
 * muda o lugar dos outros, apagam-se e voltam no lugar novo.
 *
 * @param open 0 = só o indicador (ou nada), 1 = os botões no sítio.
 * @param arrow a seta do next-b vê-se (antes de as do indicador se juntarem, são elas que se veem).
 * @param closes o primeiro botão fecha (o primeiro passo do editor); [finishes]: o segundo é o "Done".
 */
@Composable
internal fun IntroButtons(
    open: () -> Float,
    toDone: () -> Float,
    extraDone: () -> Float,
    toBack: () -> Float,
    arrow: () -> Boolean,
    alpha: () -> Float,
    closes: Boolean,
    finishes: Boolean,
    enabled: Boolean,
    extraEnabled: Boolean,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    leadingPress: PressState = rememberPressState(),
    trailingPress: PressState = rememberPressState(),
) {
    val morphs = LocalVisualEffects.current.animationsEnabled
    fun reachable(enabled: Boolean) = if (enabled) Modifier else Modifier.clearAndSetSemantics { }
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            CycloRoundButton(
                contentDescription = stringResource(if (closes) R.string.close else R.string.back),
                onClick = onBack,
                enabled = enabled,
                modifier = reachable(enabled),
                press = leadingPress,
            ) {
                MorphIcon(from = MorphGlyphs.CloseToDown, to = MorphGlyphs.Down, progress = toBack, press = leadingPress)
            }
            CycloRoundButton(
                iconPath = CycloAppIconPaths.CheckLarge,
                contentDescription = stringResource(R.string.editor_done),
                onClick = onDone,
                accent = true,
                enabled = extraEnabled,
                modifier = reachable(extraEnabled),
            )
            CycloRoundButton(
                contentDescription = stringResource(if (finishes) R.string.editor_done else R.string.next),
                onClick = if (finishes) onDone else onNext,
                accent = true,
                enabled = enabled,
                modifier = reachable(enabled),
                press = trailingPress,
            ) {
                MorphIcon(
                    from = MorphGlyphs.Up,
                    to = MorphGlyphs.Check,
                    progress = toDone,
                    press = trailingPress,
                    modifier = Modifier.graphicsLayer { this.alpha = if (arrow()) 1f else 0f },
                )
            }
        },
    ) { measurables, constraints ->
        val (back, check, forward) = measurables.map { it.measure(Constraints()) }
        layout(constraints.maxWidth, back.height) {
            val o = open().coerceIn(0f, 1f)
            val size = if (morphs) buttonScale(o) else if (o > ArrowsMeetAt) 1f else 0f
            // Um botão que não se vê não se coloca: tapava os toques.
            if (size <= 0.01f) return@layout
            val spread = if (morphs) smoothStep(o, 0.36f, 0.95f) else 1f
            val more = extraDone().coerceIn(0f, 1f)
            val extra = if (morphs) more else if (more > 0.5f) 1f else 0f
            val fade = if (morphs) 1f else smoothStep(o, ArrowsMeetAt, 1f) * abs(2f * more - 1f)
            val step = (back.width + ButtonGap.toPx()) * spread
            val center = (constraints.maxWidth - back.width) / 2f
            fun Placeable.put(x: Float, amount: Float) = placeWithLayer(0, 0) {
                translationX = x
                scaleX = size
                scaleY = size
                this.alpha = amount * fade * alpha().coerceIn(0f, 1f)
                // ModulateAlpha: a sombra sai do botão; uma camada fora do ecrã cortava-a.
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            // Os que saem de trás do next-b vêm primeiro (ficam por baixo) e só ganham sombra ao sair.
            if (spread > 0.01f) back.put(center - step * (1f + extra) / 2f, (spread * 8f).coerceAtMost(1f))
            if (spread * extra > 0.01f) check.put(center + step * (1f + extra) / 2f, (spread * extra * 8f).coerceAtMost(1f))
            forward.put(center + step * (1f - extra) / 2f, 1f)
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
 * É um só, fixo, e transforma-se com as páginas: o começo da frase fica e só o fim troca ([change]),
 * a subir como elas; depois as setas fecham sobre o texto e juntam-se na do next-b ([close]).
 *
 * O movimento (beta-3.2): sobe e volta, devagar, e descansa; as setas vão um pouco à frente e mais
 * alto, e acendem no topo. Corre num relógio próprio só enquanto se vê e a app está à frente, lido
 * só na camada (nada se recompõe). Sem animações completas nada sai do sítio: só a luz das setas varia, e
 * as frases trocam com um fade.
 *
 * @param change de 0 ([first]) a 1 ([second]).
 * @param close de 0 (aberto) a 1 (já é o next-b, que o substitui).
 * @param alpha a opacidade do conjunto (a entrada no Introduction 0).
 * @param idle o utilizador está parado. Ao interagir, o movimento acalma logo (desce ao repouso numa
 *        mola rápida) e só volta quando [idle] voltar a ser verdade; o texto fica sempre à vista.
 */
@Composable
internal fun SwipeHint(
    first: String,
    second: String,
    change: () -> Float,
    close: () -> Float,
    description: String?,
    modifier: Modifier = Modifier,
    onNext: (() -> Unit)? = null,
    alpha: () -> Float = { 1f },
    idle: () -> Boolean = { true },
) {
    val nextLabel = stringResource(R.string.next)
    val effects = LocalVisualEffects.current
    val morphs = effects.animationsEnabled
    val phase = remember { mutableFloatStateOf(0f) }
    // Quanto do movimento se vê: 1 parado, 0 enquanto se interage.
    val amplitude = remember { Animatable(1f) }
    val isIdle by remember { derivedStateOf { idle() } }
    LaunchedEffect(isIdle) {
        if (isIdle) amplitude.animateTo(1f, CycloSprings.Gentle.float) else amplitude.animateTo(0f, CycloSprings.Exit.float)
    }
    val visible by rememberUpdatedState { alpha() > 0.01f && close() < 1f }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(effects.animationsEnabled, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var start = -1L
            while (true) {
                // Escondido: o relógio pára (e recomeça do início do ciclo quando volta).
                if (!visible()) {
                    snapshotFlow { visible() }.first { it }
                    start = -1L
                }
                withFrameNanos { now ->
                    if (start < 0L) start = now
                    phase.floatValue = ((now - start) / 1e9f) / HintCycleS
                }
            }
        }
    }
    // O balanço acalma à medida que as setas se fecham (juntam-se paradas).
    val sway: () -> Float = { amplitude.value * (1f - close()).coerceIn(0f, 1f) }

    // Onde acaba o que as duas frases têm em comum ("swipe up to "). Partidas em linhas (letra
    // grande) trocam inteiras.
    val common = remember(first, second) { first.commonPrefixWith(second).length }
    val split = remember { mutableFloatStateOf(0f) }
    val onLayout: (TextLayoutResult) -> Unit = { result ->
        split.floatValue = if (result.lineCount == 1 && common in 1 until first.length) result.getHorizontalPosition(common, true) else 0f
    }

    Layout(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                this.alpha = alpha().coerceIn(0f, 1f)
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .then(
                if (description == null) {
                    Modifier.clearAndSetSemantics { }
                } else {
                    Modifier.clearAndSetSemantics {
                        contentDescription = description
                        if (onNext != null) customActions = listOf(CustomAccessibilityAction(nextLabel) { onNext(); true })
                    }
                },
            ),
        content = {
            // Sem animações completas desenham-se inteiras: a opacidade é a de quem as coloca.
            HintText(first, split, onLayout) { SwapSide.Out to if (morphs) change().coerceIn(0f, 1f) else 0f }
            HintText(second, split, null) { if (morphs) SwapSide.In to change().coerceIn(0f, 1f) else SwapSide.Out to 0f }
            repeat(2) {
                HintArrow(
                    close = if (morphs) close else ({ 0f }),
                    modifier = Modifier.graphicsLayer {
                        val lift = hintLift(phase.floatValue + HintArrowLead) * sway()
                        if (morphs) translationY = -lift * HintArrowRise.toPx()
                        this.alpha = lerp(0.63f + 0.37f * lift, 1f, close().coerceIn(0f, 1f))
                    },
                )
            }
        },
    ) { measurables, constraints ->
        val gap = HintArrowGap.roundToPx()
        val arrows = measurables.drop(2).map { it.measure(Constraints()) }
        val room = constraints.maxWidth - 2 * (CycloDimens.ScreenMargin.roundToPx() + gap + arrows[0].width)
        val texts = measurables.take(2).map { it.measure(Constraints(maxWidth = room)) }
        val height = maxOf(CycloDimens.TouchTarget.roundToPx(), texts.maxOf { it.height })
        layout(constraints.maxWidth, height) {
            val c = close().coerceIn(0f, 1f)
            if (c >= 1f) return@layout
            val center = constraints.maxWidth / 2f
            if (!morphs) {
                val t = change().coerceIn(0f, 1f)
                texts.forEachIndexed { i, text ->
                    text.placeWithLayer((center - text.width / 2f).roundToInt(), (height - text.height) / 2) {
                        this.alpha = (if (i == 0) 1f - smoothStep(t, 0f, 0.5f) else smoothStep(t, 0.5f, 1f)) * (1f - c)
                    }
                }
                // As setas mudam de lugar a meio, apagadas.
                val side = texts[if (t < 0.5f) 0 else 1].width / 2f + gap + arrows[0].width / 2f
                arrows.forEachIndexed { i, arrow ->
                    val x = center + (if (i == 0) -side else side) - arrow.width / 2f
                    arrow.placeWithLayer(x.roundToInt(), (height / 2f + 2.dp.toPx() - arrow.height / 2f).roundToInt()) {
                        this.alpha = abs(2f * t - 1f) * (1f - c)
                    }
                }
                return@layout
            }
            val full = lerp(texts[0].width.toFloat(), texts[1].width.toFloat(), change().coerceIn(0f, 1f))
            val open = full * (1f - c)
            texts.forEach { text ->
                text.placeWithLayer((center - full / 2f).roundToInt(), (height - text.height) / 2) {
                    translationY = -hintLift(phase.floatValue) * sway() * HintTextRise.toPx()
                    // As setas fecham-se sobre o texto como duas cortinas.
                    this.alpha = 1f - smoothStep(c, 0.25f, 0.85f)
                    clip = c > 0f
                    val hidden = (full - open) / 2f
                    shape = GenericShape { size, _ -> addRect(Rect(hidden, -size.height, full - hidden, size.height * 2f)) }
                }
            }
            // Em repouso, 2 dp abaixo do centro do texto (y 4 numa linha de 19); no fim, no centro do next-b.
            val rest = height / 2f + 2.dp.toPx()
            val button = height + HintBottomGap.toPx() - CycloDimens.RoundButtonSize.toPx() / 2f
            val y = lerp(rest, button, c) - arrows[0].height / 2f
            val reach = (full / 2f + gap + arrows[0].width / 2f) * (1f - c)
            arrows.forEachIndexed { i, arrow ->
                val x = center + (if (i == 0) -reach else reach) - arrow.width / 2f
                arrow.placeWithLayer(0, 0) {
                    translationX = x
                    translationY = y
                }
            }
        }
    }
}

private enum class SwapSide { Out, In }

/**
 * Uma das duas frases do indicador. Até [split] (o começo comum) só a primeira se vê, parada; o resto
 * sai por cima e entra por baixo, no sentido das páginas.
 */
@Composable
private fun HintText(
    text: String,
    split: FloatState,
    onLayout: ((TextLayoutResult) -> Unit)?,
    swap: () -> Pair<SwapSide, Float>,
) {
    BasicText(
        text = text,
        style = CycloType.Button.copy(textAlign = TextAlign.Center),
        onTextLayout = onLayout,
        modifier = Modifier.drawWithContent {
            val (side, t) = swap()
            val fixed = split.floatValue
            if (side == SwapSide.Out && t <= 0f) {
                drawContent()
                return@drawWithContent
            }
            if (side == SwapSide.Out && fixed > 0f) clipRect(right = fixed) { this@drawWithContent.drawContent() }
            // Cruzam-se a meio: nunca fica a frase sem fim.
            val shown = if (side == SwapSide.Out) 1f - smoothStep(t, 0.1f, 0.65f) else smoothStep(t, 0.35f, 0.9f)
            if (shown <= 0f) return@drawWithContent
            val shift = (1f - shown) * size.height * (if (side == SwapSide.Out) -0.8f else 0.8f)
            val canvas = drawContext.canvas
            canvas.saveLayer(Rect(fixed, -size.height, size.width, size.height * 2f), Paint().apply { alpha = shown })
            translate(top = shift) { this@drawWithContent.drawContent() }
            canvas.restore()
        },
    )
}

/** Uma seta do indicador (15 dp): ao fechar passa do roxo ao branco da seta do next-b, com o desenho dela. */
@Composable
private fun HintArrow(close: () -> Float, modifier: Modifier) {
    val path = remember { PathParser().parsePathString(CycloAppIconPaths.ArrowUpwardAlt).toPath() }
    Canvas(modifier.size(15.dp)) {
        val c = close().coerceIn(0f, 1f)
        val tint = lerp(CycloColors.Accent, CycloColors.TextPrimary, smoothStep(c, 0.45f, 0.95f))
        if (c <= 0f) {
            scale(density, density, Offset.Zero) { drawPath(path, tint) }
        } else {
            val unit = size.width / 24f
            scale(unit, unit, Offset.Zero) { drawGlyph(HintArrowStrokes, MorphGlyphs.Up.strokes, c, tint) }
        }
    }
}

/** A seta do indicador em três traços, na grelha de 24 da do next-b. */
private val HintArrowStrokes = floatArrayOf(12f, 17.13f, 12f, 6.55f, 12f, 6.55f, 7.4f, 11.13f, 12f, 6.55f, 16.6f, 11.13f)

/** Entre o texto e cada seta. */
private val HintArrowGap = 6.dp

/** A parte da passagem do Introduction 1 ao 2 em que o indicador se fecha (ver [ArrowsMeetAt]). */
internal fun hintClose(open: Float): Float = smoothStep(open, 0.02f, ArrowsMeetAt)

/** As setas do indicador já são a do next-b. */
internal fun hintClosed(open: Float): Boolean = open >= ArrowsMeetAt
