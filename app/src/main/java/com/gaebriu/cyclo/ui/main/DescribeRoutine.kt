package com.gaebriu.cyclo.ui.main

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.data.SpokenRoutine
import com.gaebriu.cyclo.data.parseSpokenRoutine
import com.gaebriu.cyclo.ui.components.VoiceLight
import com.gaebriu.cyclo.ui.components.WordRevealText
import com.gaebriu.cyclo.ui.components.drawVoiceIcon
import com.gaebriu.cyclo.ui.components.voiceGlass
import com.gaebriu.cyclo.ui.dictation.DictationFailure
import com.gaebriu.cyclo.ui.dictation.OfflineSpeech
import com.gaebriu.cyclo.ui.dictation.SpeechDictationState
import com.gaebriu.cyclo.ui.dictation.VoiceMotion
import com.gaebriu.cyclo.ui.dictation.rememberSpeechDictation
import com.gaebriu.cyclo.ui.dictation.rememberVoiceMotion
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.haptics.CycloHaptics
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloMotion
import com.gaebriu.cyclo.ui.theme.CycloSpring
import com.gaebriu.cyclo.ui.theme.CycloSprings
import com.gaebriu.cyclo.ui.theme.CycloType
import com.gaebriu.cyclo.ui.theme.smoothStep
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime
import kotlin.math.roundToInt

/**
 * Descrever uma rotina em voz alta (Cyclo 3.4.4): junta o ditado, o caminho da caixa ([DescribeFlow]) e o
 * que se vê, para a caixa ([DescribeBox], no lugar da pesquisa) e para a fila de baixo ([MainBottomBar]).
 */
@Stable
internal class DescribeRoutineState(
    val flow: DescribeFlow,
    private val dictation: SpeechDictationState,
    private val context: Context,
    val motion: VoiceMotion,
    private val openState: State<Float>,
    private val splitState: State<Float>,
) {
    val isOpen: Boolean get() = flow.isOpen

    /** De 0 (a pesquisa e a barra de baixo) a 1 (a caixa e o X ao centro). */
    val open: () -> Float = { openState.value }

    /** De 0 (só o X) a 1 (o X e o "Try again" lado a lado). */
    val split: () -> Float = { splitState.value }

    /** A respiração do estado 3, de 0 a 1. */
    var breath by mutableFloatStateOf(0f)

    /** Um clarão curto da luz, ao abrir e ao falhar. */
    val flare = Animatable(0f)

    /** Apaga a rotina com a animação dos cartões; quem mostra a lista põe-no aqui. */
    var undo: ((Long) -> Unit)? = null

    /** Só abre a caixa depois de o microfone ser aceite: até lá, é o Android que pergunta. */
    fun start() {
        dictation.start()
        if (dictation.isListening) flow.listen()
    }

    fun cancel() {
        dictation.cancel()
        flow.cancel()
    }

    /** Depois de a rotina ficar guardada: prepara a língua para quando não houver rede. */
    fun prepareOffline() = OfflineSpeech.prepare(context)
}

@Composable
internal fun rememberDescribeRoutine(
    onCreate: DescribeRoutineState.(SpokenRoutine) -> Unit,
    onRefused: (DictationFailure) -> Unit,
): DescribeRoutineState {
    val context = LocalContext.current
    val view = LocalView.current
    val effects = LocalVisualEffects.current
    val flow = remember { DescribeFlow() }
    val latestCreate by rememberUpdatedState(onCreate)
    val latestRefused by rememberUpdatedState(onRefused)
    val dictation = rememberSpeechDictation(
        pauseMs = DescribePauseMs,
        onFailure = { reason ->
            when (reason) {
                DictationFailure.MicDenied, DictationFailure.Unavailable -> {
                    flow.cancel()
                    latestRefused(reason)
                }
                else -> flow.fail(offline = reason == DictationFailure.OfflineNotReady)
            }
        },
    ) { text -> flow.understood(text, parseSpokenRoutine(text, LocalDateTime.now())) }
    val motion = rememberVoiceMotion(active = dictation.isListening && !dictation.isFinishing && flow.isOpen) { dictation.volume }
    val open = animateFloatAsState(
        targetValue = if (flow.isOpen) 1f else 0f,
        animationSpec = if (effects.animationsEnabled) CycloMotion.SearchSpring else CycloMotion.FadeSpring,
        label = "describe",
    )
    val split = animateFloatAsState(
        targetValue = if (flow.phase == DescribePhase.Failed) 1f else 0f,
        animationSpec = (if (effects.animationsEnabled) CycloSprings.Enter else CycloSprings.Gentle).float,
        label = "retry",
    )
    val state = remember(dictation) { DescribeRoutineState(flow, dictation, context, motion, open, split) }

    // O microfone aceite no diálogo do Android também abre a caixa.
    LaunchedEffect(dictation) { snapshotFlow { dictation.isListening }.collect { if (it) flow.listen() } }
    LaunchedEffect(dictation) { snapshotFlow { dictation.transcript }.collect(flow::hear) }

    LaunchedEffect(flow.phase == DescribePhase.Hearing) {
        if (flow.phase != DescribePhase.Hearing) return@LaunchedEffect
        // Um reconhecedor sem resultados parciais dá o texto todo no fim: dá-se tempo de o ler.
        val text = withFrameMillis { it }
        snapshotFlow { flow.answered || (dictation.isFinishing && dictation.isListening) }.first { it }
        delay((MinReadMs - (withFrameMillis { it } - text)).coerceAtLeast(0L))
        flow.finishSpeaking()
    }

    // A espera do estado 3: a respiração corre no relógio dos fotogramas e a caixa só sai no fim de uma.
    LaunchedEffect(flow.phase == DescribePhase.Understanding) {
        if (flow.phase != DescribePhase.Understanding) return@LaunchedEffect
        val length = flow.breathMs
        val start = withFrameMillis { it }
        var cycle = 0L
        var ticked = -1L
        while (true) {
            val ms = withFrameMillis { it } - start
            if (ms / length > cycle) {
                cycle = ms / length
                if (flow.answered) break
            }
            state.breath = if (effects.animationsEnabled) breathAt(ms, length) else 0f
            if (ticked < cycle && ms % length > length / 2) {
                ticked = cycle
                CycloHaptics.cascade(view, listOf(0), listOf(BreathTick))
            }
        }
        state.breath = 0f
        flow.settle()?.let { state.latestCreate(it) }
    }

    // Um impulso por momento, no fotograma em que a coisa acontece.
    LaunchedEffect(flow) {
        var before = DescribePhase.Closed
        snapshotFlow { flow.phase }.collect { phase ->
            when (phase) {
                DescribePhase.Waiting -> if (before == DescribePhase.Closed) CycloHaptics.iconSettle(view)
                DescribePhase.Hearing -> if (before == DescribePhase.Waiting) CycloHaptics.pickerTick(view, manyChoices = true)
                DescribePhase.Understanding -> CycloHaptics.thresholdCrossed(view, activated = true)
                DescribePhase.Failed -> CycloHaptics.reject(view)
                DescribePhase.Closed -> Unit
            }
            before = phase
        }
    }
    LaunchedEffect(flow.phase) {
        if (!effects.animationsEnabled) return@LaunchedEffect
        val push = when (flow.phase) {
            DescribePhase.Waiting -> OpenFlare
            DescribePhase.Failed -> FailFlare
            else -> 0f
        }
        state.flare.animateTo(0f, FlareSpring.float, initialVelocity = state.flare.velocity + push)
    }

    // Sair da app cancela em qualquer estado (o ditado já se cancela sozinho; a espera e a falha, não).
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) state.cancel() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return state
}

/** O silêncio que fecha uma descrição: mais longo do que uma pausa a meio da frase. */
private const val DescribePauseMs = 2_000L

/** Quanto tempo a transcrição fica à vista, pelo menos. */
private const val MinReadMs = 1_000L

private const val BreathTick = 0.3f

/** O clarão da luz: a velocidade com que acende e a mola que a apaga. */
private val FlareSpring = CycloSpring(response = 0.9f, dampingFraction = 1f)
private const val OpenFlare = 5f
private const val FailFlare = 11f

/** Quanto a respiração do sol acende a luz (de 0 a 1, como a voz). */
private const val BreathEnergy = 0.4f

// Medidas do Figma: o ícone de 15 dp em 15, 19; o texto ao lado dele em 36, ou em 15 sem ele; 17 dp por
// cima do texto e 15 por baixo.
private val TextInset = 15.dp
private val TextBesideIcon = 36.dp
private val TextTop = 17.dp
private val TextBottom = 15.dp
private val IconSize = 15.dp

/**
 * A caixa de descrever: uma só, que muda de estado e de altura. Ocupa o lugar da pesquisa.
 *
 * @param maxHeight a altura a partir da qual o texto sobe por dentro, com a última linha à vista.
 */
@Composable
internal fun DescribeBox(state: DescribeRoutineState, maxHeight: Dp, modifier: Modifier = Modifier) {
    val effects = LocalVisualEffects.current
    val density = LocalDensity.current
    val flow = state.flow
    val phase = flow.shown
    val measurer = rememberTextMeasurer()
    val width = LocalWindowInfo.current.containerSize.width - with(density) { (CycloDimens.ScreenMargin * 2).roundToPx() }

    fun measure(text: String, style: TextStyle, start: Dp): TextLayoutResult =
        measurer.measure(text, style, constraints = Constraints(maxWidth = with(density) { (width - (start + TextInset).roundToPx()).coerceAtLeast(1) }))
    val listening = stringResource(R.string.introduction_3_listening)
    val settingUp = stringResource(R.string.describe_setting_up)
    val failed = stringResource(if (flow.offline) R.string.describe_offline else R.string.describe_failed)
    val listeningText = remember(listening, width, density) { measure(listening, CycloType.Listening, TextBesideIcon) }
    val settingUpText = remember(settingUp, width, density) { measure(settingUp, CycloType.InputHint, TextBesideIcon) }
    val failedText = remember(failed, width, density) { measure(failed, CycloType.InputHint, TextBesideIcon) }
    val transcript = remember(flow.transcript, width, density) { measure(flow.transcript, CycloType.Transcript, TextInset) }

    val current = when (phase) {
        DescribePhase.Hearing -> transcript
        DescribePhase.Understanding -> settingUpText
        DescribePhase.Failed -> failedText
        else -> listeningText
    }
    val spec = (if (effects.animationsEnabled) CycloSprings.Reflow else CycloSprings.Gentle).float
    val margins = with(density) { (TextTop + TextBottom).toPx() }
    val wanted = maxOf(with(density) { CycloDimens.InputHeight.toPx() }, current.size.height + margins)
    val limit = with(density) { maxHeight.toPx() }
    val height = animateFloatAsState(wanted.coerceAtMost(limit), spec, label = "height")
    val overflow = animateFloatAsState((transcript.size.height + margins - limit).coerceAtLeast(0f), spec, label = "overflow")

    val wide = animateFloatAsState(if (phase == DescribePhase.Understanding || phase == DescribePhase.Failed) 1f else 0f, CycloSprings.IconSettle.float, label = "wide")
    val red = animateFloatAsState(if (phase == DescribePhase.Failed) 1f else 0f, CycloSprings.VeilOut.float, label = "red")
    val icon = animateFloatAsState(if (phase == DescribePhase.Hearing) 0f else 1f, CycloSprings.Gentle.float, label = "icon")
    val sun = remember { Animatable(0f) }
    LaunchedEffect(phase == DescribePhase.Understanding) {
        val target = if (phase == DescribePhase.Understanding) 1f else 0f
        // Sem ícone à vista, o sol nasce no lugar das barras; com ele, as barras e o sol passam um ao outro.
        if (icon.value < 0.05f || !effects.animationsEnabled) sun.snapTo(target) else sun.animateTo(target, CycloSprings.IconTurnIn.float)
    }
    val light = remember(state) {
        VoiceLight(
            motion = state.motion,
            energy = { maxOf(state.motion.level, state.breath * BreathEnergy, state.flare.value) },
            wide = { wide.value },
            red = { red.value },
        )
    }

    // Cada estado diz-se uma vez; a transcrição só depois de o microfone fechar.
    val spoken = when (phase) {
        DescribePhase.Understanding -> flow.transcript + ". " + settingUp
        DescribePhase.Failed -> failed
        else -> listening
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val box = measurable.measure(Constraints.fixed(constraints.maxWidth, height.value.roundToInt().coerceAtLeast(0)))
                layout(box.width, box.height) { box.place(0, 0) }
            }
            .clearAndSetSemantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = spoken
            }
            .voiceGlass(light),
    ) {
        // A dar lugar à pesquisa, o texto sai primeiro: os dois nunca se leem um por cima do outro.
        Box(Modifier.matchParentSize().clipToBounds().graphicsLayer { alpha = smoothStep(state.open(), 0.45f, 1f) }) {
            StateText(phase == DescribePhase.Waiting, listeningText, CycloType.Listening, TextBesideIcon)
            StateText(phase == DescribePhase.Understanding, settingUpText, CycloType.InputHint, TextBesideIcon)
            StateText(phase == DescribePhase.Failed, failedText, CycloType.InputHint, TextBesideIcon)
            StateText(
                visible = phase == DescribePhase.Hearing,
                layout = transcript,
                style = CycloType.Transcript,
                start = TextInset,
                scrolled = { overflow.value },
                // A palavra de uma linha nova espera que a caixa abra por baixo dela.
                floor = { with(density) { height.value - TextTop.toPx() - TextBottom.toPx() / 2f + overflow.value } },
            )
            val line = with(density) { listeningText.getLineBottom(0).toDp() }
            Canvas(
                modifier = Modifier
                    .offset(x = TextInset, y = TextTop + (line - IconSize) / 2)
                    .size(IconSize)
                    .graphicsLayer {
                        alpha = icon.value.coerceIn(0f, 1f)
                        val s = if (effects.animationsEnabled) lerp(0.5f, 1f, icon.value) else 1f
                        scaleX = s
                        scaleY = s
                    },
            ) {
                drawVoiceIcon(state.motion, sun.value * lerp(0.5f, 1f, icon.value.coerceIn(0f, 1f)), state.breath, CycloColors.TextSecondary)
            }
        }
    }
}

/** O texto de um estado: as palavras entram uma a uma e sai todo junto, a subir um pouco. */
@Composable
private fun BoxScope.StateText(
    visible: Boolean,
    layout: TextLayoutResult,
    style: TextStyle,
    start: Dp,
    scrolled: () -> Float = { 0f },
    floor: () -> Float = { Float.MAX_VALUE },
) {
    val effects = LocalVisualEffects.current
    val presence = remember { Animatable(0f) }
    var round by remember { mutableIntStateOf(0) }
    LaunchedEffect(visible) {
        when {
            !visible -> presence.animateTo(0f, CycloSprings.Exit.float)
            presence.value > 0f -> presence.animateTo(1f, CycloSprings.Enter.float)
            else -> {
                round++
                presence.snapTo(1f)
            }
        }
    }
    val present by remember { derivedStateOf { presence.value > 0f } }
    if (!present) return
    Box(
        Modifier
            .matchParentSize()
            .graphicsLayer {
                alpha = presence.value.coerceIn(0f, 1f)
                if (effects.animationsEnabled) translationY = -6.dp.toPx() * (1f - presence.value)
                compositingStrategy = if (scrolled() > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
            }
            .drawWithContent {
                drawContent()
                // Um texto que já não cabe desaparece por cima, sem uma linha cortada ao meio.
                if (scrolled() > 0f) drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = 4.dp.toPx(), endY = 26.dp.toPx()), blendMode = BlendMode.DstIn)
            },
    ) {
        key(round) {
            WordRevealText(
                layout = layout,
                style = style,
                floor = floor,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .layout { measurable, _ ->
                        val text = measurable.measure(Constraints())
                        layout(text.width, text.height) { text.placeWithLayer(start.roundToPx(), TextTop.roundToPx()) { translationY = -scrolled() } }
                    },
            )
        }
    }
}
