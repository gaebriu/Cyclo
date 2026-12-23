package com.gaebriu.cyclo.ui.components

import com.gaebriu.cyclo.ui.theme.smoothStep
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.gaebriu.cyclo.ui.dictation.rememberVoiceLevel
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.ui.effects.LocalBackdrop
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.effects.backdropSampler
import com.gaebriu.cyclo.ui.effects.drawBackdrop
import com.gaebriu.cyclo.ui.effects.rememberBackdropSampler
import com.gaebriu.cyclo.ui.theme.FigmaBlur
import com.gaebriu.cyclo.ui.icons.CycloIconPaths
import com.gaebriu.cyclo.ui.effects.ShadowCache
import com.gaebriu.cyclo.ui.icons.CycloAppIconPaths
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloMotion
import com.gaebriu.cyclo.ui.theme.CycloSprings
import com.gaebriu.cyclo.ui.theme.CycloType
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** Máximo de caracteres do nome de uma rotina. */
const val MaxRoutineNameLength = 39

// Medidas da caixa de 345 x 54 dp (Figma): o texto começa a 15 dp e o ícone de 24 dp fica a 15 dp da direita.
private val TextStart = 15.dp
private val ActionTarget = 48.dp
private val ActionTargetEnd = 3.dp

/**
 * Caixa do nome da rotina (tap-to-write-box), que se transforma na caixa a ouvir
 * (tap-to-write-while-listening-box) com uma mola:
 * - o microfone transforma-se no X, no MESMO sítio;
 * - "Tap to write" (ou o texto escrito) passa a "Listening..." letra a letra, a partir do microfone, e volta ao contrário;
 * - aparece o fio de luz do vidro em cima e em baixo, que reage à voz ([volume]): a cor de 9 a 15 % e o
 *   desfoque de 2 a 4;
 * - e o gradiente do texto corre da esquerda para a direita.
 *
 * Quando o ditado COMPLETA ([completionKey] muda), a troca para a caixa de escrever faz um zoom
 * com mola: a de escrever entra com zoom in e a de ouvir sai com zoom out, em sincronia.
 * O háptico dessa conclusão é dado por quem usa a caixa; os botões desta caixa não têm háptico.
 *
 * @param micVisible falso quando o ditado não está disponível (ex.: microfone recusado): o botão some.
 * @param volume o volume da voz, de 0 a 1 (lido fora da composição).
 * @param completionKey sobe uma unidade de cada vez que o ditado completa com um nome.
 * @param onSwitchToKeyboard o X (só ao ouvir): deixa de ouvir e passa a escrever.
 * @param placeholder o texto da caixa vazia ("Tap to write"; "What are you looking for?" na
 *                    pesquisa, search-box).
 * @param search o fundo de vidro da caixa de pesquisa (search-box), em vez do da caixa do nome.
 */
@Composable
fun CycloNameField(
    value: String,
    onValueChange: (String) -> Unit,
    isListening: Boolean,
    micVisible: Boolean,
    completionKey: Int,
    onMicClick: () -> Unit,
    onSwitchToKeyboard: () -> Unit,
    onDone: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    volume: () -> Float = { 0f },
    placeholder: String = stringResource(R.string.introduction_3_placeholder),
    search: Boolean = false,
) {
    val listening = animateFloatAsState(
        targetValue = if (isListening) 1f else 0f,
        animationSpec = CycloMotion.ListeningSpring,
        label = "listening",
    )
    val shimmer = rememberListeningShimmer(listening)
    val zoom = rememberCompletionZoom(isListening, completionKey)
    val voice = rememberVoiceLevel(active = isListening, target = volume)
    val sweep = remember { TextSweep() }
    sweep.fades = !LocalVisualEffects.current.animationsEnabled
    // Ao ganhar o foco, a caixa dá um passo em frente e assenta; ao perdê-lo, recua um nadinha.
    var focused by remember { mutableStateOf(false) }
    val step = remember { Animatable(1f) }
    val animations by rememberUpdatedState(LocalVisualEffects.current.animationsEnabled)
    LaunchedEffect(Unit) {
        snapshotFlow { focused }.drop(1).collectLatest { on ->
            if (animations) step.animateTo(1f, CycloSprings.GelReleaseX.float, initialVelocity = if (on) FocusImpulse else -FocusImpulse / 2f)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(CycloDimens.InputHeight)
            .graphicsLayer {
                scaleX = step.value
                scaleY = step.value
            }
            .onFocusChanged { focused = it.hasFocus },
    ) {
        NameFieldFill(search)
        ListeningLayer(listening = listening, shimmer = shimmer, voice = voice, sweep = sweep, zoom = zoom)
        NameFieldInput(
            value = value,
            onValueChange = onValueChange,
            enabled = !isListening,
            micVisible = micVisible,
            listening = listening,
            sweep = sweep,
            zoom = zoom,
            focusRequester = focusRequester,
            onDone = onDone,
            placeholder = placeholder,
        )
        NameFieldAction(
            isListening = isListening,
            micVisible = micVisible,
            listening = listening,
            zoom = zoom,
            morphs = !sweep.fades,
            onMicClick = onMicClick,
            onSwitchToKeyboard = onSwitchToKeyboard,
        )
    }
}

/** A força do passo da caixa ao ganhar o foco (escala por segundo; uns 2 dp na largura). */
private const val FocusImpulse = 0.22f

/** Os dois zooms da conclusão do ditado (1 = em repouso). */
@Stable
private class CompletionZoom {
    /** Caixa de escrever: sai de um pouco menor e cresce até 1 (zoom in). */
    val typing = Animatable(1f)

    /** Caixa de ouvir: de 1 encolhe um pouco (zoom out) enquanto desaparece. */
    val overlay = Animatable(1f)
}

@Composable
private fun rememberCompletionZoom(isListening: Boolean, completionKey: Int): CompletionZoom {
    val effects = LocalVisualEffects.current
    val zoom = remember { CompletionZoom() }

    // Ao voltar a ouvir, a caixa de ouvir recomeça com o tamanho normal.
    LaunchedEffect(isListening) {
        if (isListening) zoom.overlay.snapTo(1f)
    }
    // Só quando o ditado COMPLETA (e só com animações ligadas). Os dois zooms arrancam juntos.
    LaunchedEffect(completionKey) {
        if (completionKey > 0 && effects.animationsEnabled) {
            coroutineScope {
                launch {
                    zoom.typing.snapTo(CycloMotion.CompletionZoom)
                    zoom.typing.animateTo(1f, CycloMotion.CompletionSpring)
                }
                launch {
                    zoom.overlay.snapTo(1f)
                    zoom.overlay.animateTo(CycloMotion.CompletionZoom, CycloMotion.CompletionSpring)
                }
            }
        }
    }
    return zoom
}

/**
 * Fase (0 a 1) dos gradientes animados. Só corre, e só gasta, enquanto a caixa está a ouvir;
 * sem animações completas fica parada (só a luz da borda segue a voz).
 */
@Composable
private fun rememberListeningShimmer(listening: State<Float>): State<Float> {
    val effects = LocalVisualEffects.current
    val active by remember { derivedStateOf { listening.value > 0.001f } }
    return if (active && effects.animationsEnabled) {
        rememberInfiniteTransition(label = "shimmer").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(CycloMotion.ListeningShimmerMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "shimmerPhase",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
}

/**
 * Fundo da caixa (raio 15): #101011 em Luminosity sobre o que está por trás. A do nome tem a sombra
 * 0, 4, desfoque 24 (#101011 a 24 %); a da pesquisa ([search], search-box) o desfoque de fundo 39.
 */
@Composable
private fun BoxScope.NameFieldFill(search: Boolean) {
    val effects = LocalVisualEffects.current
    val backdrop = LocalBackdrop.current
    val sampler = rememberBackdropSampler()
    val shadow = remember { ShadowCache() }
    Canvas(modifier = Modifier.matchParentSize().backdropSampler(sampler, backdrop)) {
        val shape = roundedShape(CycloDimens.InputRadius.toPx())
        if (!search) shadow.drawDropShadow(this, shape, 24.dp.toPx(), FieldShadowColor, Offset(0f, 4.dp.toPx()))
        if (effects.textures) drawBackdrop(sampler, backdrop, shape, if (search) FigmaBlur.Overlay else 0f)
        drawGlassFill(shape, effects.luminosity)
    }
}

private val FieldShadowColor = CycloColors.GlassFill.copy(alpha = 0.24f)

private fun DrawScope.roundedShape(radius: Float): Path = smoothRoundRectPath(size.width, size.height, radius)

/** Tudo o que só existe ao ouvir: o fio de luz do vidro e o texto "Listening...". */
@Composable
private fun BoxScope.ListeningLayer(
    listening: State<Float>,
    shimmer: State<Float>,
    voice: State<Float>,
    sweep: TextSweep,
    zoom: CompletionZoom,
) {
    val textMeasurer = rememberTextMeasurer()
    val label = stringResource(R.string.introduction_3_listening)
    val blend = LocalVisualEffects.current.luminosity
    val rims = remember { List(4) { ShadowCache() } }
    val layout = remember(label) { textMeasurer.measure(label, CycloType.InputHint) }
    SideEffect { sweep.label = layout.size.width.toFloat() }

    Box(
        modifier = Modifier
            .matchParentSize()
            .graphicsLayer {
                scaleX = zoom.overlay.value
                scaleY = zoom.overlay.value
            },
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val amount = listening.value.coerceIn(0f, 1f)
            if (amount > 0f) {
                // Os dois desfoques já feitos, misturados pela voz: nada se desfoca por fotograma.
                val shape = roundedShape(CycloDimens.InputRadius.toPx())
                val loud = voice.value
                val color = lerp(RimSilentAlpha, RimLoudAlpha, loud) * amount
                drawGlassRim(this, shape, rims[0], rims[1], blend, color = CycloColors.TextSecondary.copy(alpha = color * (1f - loud)))
                drawGlassRim(this, shape, rims[2], rims[3], blend, blur = 4.dp, color = CycloColors.TextSecondary.copy(alpha = color * loud))
            }
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                // Numa camada só dele: o brilho a correr não redesenha os fios de luz.
                .graphicsLayer {
                    compositingStrategy = sweep.strategy(listening.value)
                    if (sweep.fades) alpha = smoothStep(listening.value, 0.4f, 1f)
                }
                .drawBehind {
                    val amount = listening.value.coerceIn(0f, 1f)
                    if (amount > 0f) {
                        drawListeningLabel(layout, shimmer.value)
                        sweep.cut(this, amount, start = TextStart.toPx(), entering = true)
                    }
                },
        )
    }
}

/** "Listening...": gradiente (#FCFCFE, 63 % no meio, #FCFCFE) a correr da esquerda para a direita. */
private fun DrawScope.drawListeningLabel(layout: TextLayoutResult, phase: Float) {
    val color = CycloColors.TextPrimary
    val left = TextStart.toPx()
    val top = (size.height - layout.size.height) / 2f
    val period = layout.size.width.toFloat()
    val start = left + phase * period
    drawText(
        textLayoutResult = layout,
        brush = Brush.linearGradient(
            0f to color,
            0.476f to color.copy(alpha = 0.63f),
            1f to color,
            start = Offset(start, 0f),
            end = Offset(start + period, 0f),
            tileMode = TileMode.Repeated,
        ),
        topLeft = Offset(left, top),
    )
}

/** A cor dos fios de luz da caixa a ouvir (Figma): em silêncio e com a voz no máximo. */
private const val RimSilentAlpha = 0.09f
private const val RimLoudAlpha = 0.15f

/**
 * A passagem entre o que está escrito e "Listening...": uma só linha, macia, que corre pelos dois textos
 * no mesmo sítio, a partir do lado do microfone. De um lado dela vê-se um e do outro o outro, por isso
 * nunca estão os dois sobrepostos nem a caixa fica vazia.
 */
private class TextSweep {
    /** A largura dos dois textos (px), para a linha só passar por onde há letras. */
    var label = 0f
    var typed = 0f

    /** Sem animações completas não há linha: um texto apaga-se e o outro acende-se. */
    var fades by mutableStateOf(false)

    /** Só é preciso uma camada à parte enquanto a linha passa. */
    fun strategy(amount: Float) = if (!fades && amount > 0f && amount < 1f) CompositingStrategy.Offscreen else CompositingStrategy.Auto

    /** Apaga do que já está desenhado o lado da linha que é do outro texto. [start]: onde o texto começa. */
    fun cut(scope: DrawScope, amount: Float, start: Float, entering: Boolean) = with(scope) {
        if (fades || amount <= 0f || amount >= 1f) return
        val soft = SweepSoftness.toPx()
        val edge = start + lerp(maxOf(label, typed) + soft, 0f, amount)
        val colors = if (entering) arrayOf(0f to Color.Transparent, 1f to Color.Black) else arrayOf(0f to Color.Black, 1f to Color.Transparent)
        drawRect(Brush.horizontalGradient(*colors, startX = edge - soft, endX = edge), blendMode = BlendMode.DstIn)
    }
}

private val SweepSoftness = 24.dp

/** Texto escrito (ou "Tap to write"): dá lugar a "Listening..." ([TextSweep]) e faz zoom in ao completar o ditado. */
@Composable
private fun BoxScope.NameFieldInput(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    micVisible: Boolean,
    listening: State<Float>,
    sweep: TextSweep,
    zoom: CompletionZoom,
    focusRequester: FocusRequester,
    onDone: () -> Unit,
    placeholder: String,
) {
    // Com a primeira letra, o texto da caixa vazia afasta-se e apaga-se; volta quando ela se esvazia.
    val filled = animateFloatAsState(if (value.isEmpty()) 0f else 1f, CycloMotion.PlaceholderSpring, label = "filled")
    val showPlaceholder by remember { derivedStateOf { filled.value < 1f } }

    CompositionLocalProvider(
        LocalTextSelectionColors provides TextSelectionColors(
            handleColor = CycloColors.TextPrimary,
            backgroundColor = CycloColors.Accent.copy(alpha = 0.5f),
        ),
    ) {
        BasicTextField(
            value = value,
            onValueChange = { onValueChange(it.replace("\n", "").take(MaxRoutineNameLength)) },
            enabled = enabled,
            singleLine = true,
            textStyle = CycloType.Input,
            cursorBrush = SolidColor(CycloColors.TextPrimary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier
                .align(Alignment.CenterStart)
                // Deixa o espaço do ícone (24 dp + 15 dp de cada lado) livre quando ele existe.
                .padding(start = TextStart, end = if (micVisible) 54.dp else TextStart)
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .graphicsLayer {
                    compositingStrategy = sweep.strategy(listening.value)
                    if (sweep.fades) alpha = 1f - smoothStep(listening.value, 0f, 0.6f)
                    scaleX = zoom.typing.value
                    scaleY = zoom.typing.value
                }
                .drawWithContent {
                    val amount = listening.value.coerceIn(0f, 1f)
                    if (amount < 1f) {
                        drawContent()
                        sweep.cut(this, amount, start = 0f, entering = false)
                    }
                },
            onTextLayout = { if (value.isNotEmpty()) sweep.typed = it.getLineRight(0) },
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    // Uma linha, como o que se escreve: com letra muito grande acaba em "…" (antes partia
                    // em duas e a segunda ficava cortada pela caixa de 54 dp).
                    if (showPlaceholder || value.isEmpty()) {
                        BasicText(
                            text = placeholder, style = CycloType.InputHint, maxLines = 1, overflow = TextOverflow.Ellipsis, 
                            onTextLayout = { if (value.isEmpty()) sweep.typed = it.getLineRight(0) },
                            modifier = Modifier
                                .then(if (value.isEmpty()) Modifier else Modifier.clearAndSetSemantics { })
                                .graphicsLayer {
                                    alpha = 1f - filled.value.coerceIn(0f, 1f)
                                    if (!sweep.fades) translationX = 12.dp.toPx() * filled.value
                                },
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

/**
 * O botão do canto direito: microfone ao escrever; ao ouvir, o microfone transforma-se no X no mesmo
 * sítio, que pára de ouvir e volta ao teclado.
 *
 * Tem o zoom out dos botões mas NÃO tem háptico: entrar e sair do ditado por este botão é
 * silencioso; o háptico só acontece quando o ditado completa.
 */
@Composable
private fun BoxScope.NameFieldAction(
    isListening: Boolean,
    micVisible: Boolean,
    listening: State<Float>,
    zoom: CompletionZoom,
    morphs: Boolean,
    onMicClick: () -> Unit,
    onSwitchToKeyboard: () -> Unit,
) {
    val mic = remember { PathParser().parsePathString(CycloIconPaths.Mic).toPath() }
    val close = remember { PathParser().parsePathString(CycloAppIconPaths.CloseLarge).toPath() }
    val cradle = remember { Path() }
    val dictateDescription = stringResource(R.string.introduction_3_dictate)
    val keyboardDescription = stringResource(R.string.introduction_3_switch_to_keyboard)

    Box(
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .padding(end = ActionTargetEnd)
            .size(ActionTarget)
            .cycloPressable(
                onClick = { if (isListening) onSwitchToKeyboard() else onMicClick() },
                enabled = isListening || micVisible,
                haptic = false,
                pressedScale = CycloMotion.IconButtonPressScale,
            )
            .semantics { contentDescription = if (isListening) keyboardDescription else dictateDescription },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    val amount = listening.value.coerceIn(0f, 1f)
                    alpha = if (micVisible) 1f else amount
                    val size = lerp(zoom.typing.value, zoom.overlay.value, amount)
                    scaleX = size
                    scaleY = size
                },
        ) {
            val amount = listening.value.coerceIn(0f, 1f)
            scale(density, density, Offset.Zero) {
                when {
                    amount == 0f -> drawPath(mic, CycloColors.TextSecondary)
                    amount == 1f -> drawPath(close, CycloColors.TextSecondary)
                    !morphs -> crossfadePaths(mic, close, amount, CycloColors.TextSecondary)
                    else -> drawMicToClose(amount, CycloColors.TextSecondary, cradle)
                }
            }
        }
    }
}
