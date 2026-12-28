package com.gaebriu.cyclo.ui.main

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.drawBehind
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.data.Routine
import com.gaebriu.cyclo.ui.components.CycloIcon
import com.gaebriu.cyclo.ui.components.PlayPauseIcon
import com.gaebriu.cyclo.ui.components.cycloCard
import com.gaebriu.cyclo.ui.components.cycloPressable
import com.gaebriu.cyclo.ui.components.smoothRoundRectPath
import com.gaebriu.cyclo.ui.effects.CardExitOverlay
import com.gaebriu.cyclo.ui.effects.CardExitState
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.haptics.CycloHaptics
import com.gaebriu.cyclo.ui.icons.CycloAppIconPaths
import com.gaebriu.cyclo.ui.routine.RepeatOption
import com.gaebriu.cyclo.ui.routine.Weekday
import com.gaebriu.cyclo.ui.routine.hasDay
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloMotion
import com.gaebriu.cyclo.ui.theme.CycloSprings
import com.gaebriu.cyclo.ui.theme.CycloType
import com.gaebriu.cyclo.ui.time.LocalTimeFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalTime

// Medidas do Figma (redesign 3.4): 186 dp nas rotinas guardadas, 184 nas arquivadas e 176 na
// pré-visualização do widget (Introduction 5).
private val CardHeight = 186.dp
private val ArchivedCardHeight = 184.dp
private val PreviewHeight = 176.dp
internal val RoutineCardPadding = 15.dp
internal val ActionButtonSize = 39.dp

/** Espaço entre os botões de baixo (15 dp) e entre o separador e o que está por cima e por baixo (14 dp). */
internal val ActionButtonGap = 15.dp
private val SeparatorGap = 14.dp

/** Das linhas da informação aos botões (2 dp menos nas arquivadas; nada na pré-visualização). */
private val InfoToButtons = 15.dp

/** Dias da semana desligados: #FCFCFE a 24 % (Cyclo 3.2.10, 8010:86; antes #A3A2A7 a 39 %). */
private val DayOff = CycloColors.TextPrimary.copy(alpha = 0.24f)

/** "fx upper-shadow" das rotinas desligadas: #101011 a 63 %, por cima do texto. */
private val DeactivatedVeil = CycloColors.GlassFill.copy(alpha = 0.63f)

/** O que o véu de 63 % deixa ver do conteúdo, para o esbater sem tapar o fundo do cartão. */
internal const val DeactivatedContentAlpha = 1f - 0.63f

/**
 * Cartão de uma rotina (345 dp de largura, raio 15): o nome em cima (com o more-b à direita, quando
 * há [onMore]), um separador a 49 dp, o sol e a hora, as setas e a repetição, e os
 * botões ([buttons]) encostados em baixo à direita.
 *
 * Desligada, o véu (63 %) tapa a informação e o separador; o nome, o more-b e os botões ficam por
 * cima dele (Figma: só o "content" fica por baixo do fx upper-shadow).
 *
 * @param archived o cartão das rotinas arquivadas (184 dp, com a sombra 0, 4, desfoque 24).
 */
@Composable
internal fun RoutineCard(
    routine: Routine,
    modifier: Modifier = Modifier,
    onMore: (() -> Unit)? = null,
    onMoreBounds: (Rect) -> Unit = {},
    preview: Boolean = false,
    archived: Boolean = false,
    buttons: @Composable RowScope.(active: () -> Float) -> Unit,
) {
    val effects = LocalVisualEffects.current
    val active by animateFloatAsState(
        targetValue = if (routine.active) 1f else 0f,
        animationSpec = CycloMotion.CardSpring,
        label = "routineActive",
    )
    val time = LocalTime.of(routine.wakeHour, routine.wakeMinute).format(LocalTimeFormat.current.formatter)
    val repeatText = repeatSummary(routine)
    val stateText = stringResource(if (routine.active) R.string.saved_state_on else R.string.saved_state_off)
    val outset = (CycloDimens.TouchTarget - 15.dp) / 2

    Layout(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (preview) Modifier.dashedPreview(radius = 24.dp)
                else Modifier.cycloCard(shadowColor = if (archived) CycloColors.GlassFill.copy(alpha = 0.24f) else null, shadowBlur = 24.dp),
            ),
        content = {
            // 0: o nome e o more-b (por cima do véu).
            Row(modifier = Modifier.heightIn(min = 19.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = routine.name,
                    style = CycloType.CardTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            heading()
                            stateDescription = stateText
                        },
                )
                if (onMore != null) {
                    Spacer(Modifier.width(9.dp))
                    // O ícone fica no sítio do Figma (315, 17); a zona de toque sai para fora dele.
                    Box(modifier = Modifier.size(15.dp)) {
                        MoreButton(
                            description = stringResource(R.string.routine_more, routine.name),
                            onClick = onMore,
                            onBounds = onMoreBounds,
                            modifier = Modifier.layoutOutset(outset),
                        )
                    }
                }
            }
            // 1: o separador e a informação (por baixo do véu).
            Column(modifier = Modifier.semantics(mergeDescendants = true) { }) {
                Spacer(Modifier.height(SeparatorGap))
                Separator()
                Spacer(Modifier.height(SeparatorGap))
                InfoRow(CycloAppIconPaths.Sunny) { BasicText(text = time, style = CycloType.CardValue) }
                Spacer(Modifier.height(15.dp))
                InfoRow(CycloAppIconPaths.repeat(routine.repeat)) {
                    BasicText(
                        text = repeatText.first,
                        style = CycloType.CardValue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { contentDescription = repeatText.second },
                    )
                }
            }
            // 2: fx upper-shadow.
            Canvas(modifier = Modifier) {
                val off = 1f - active
                if (off <= 0f) return@Canvas
                drawPath(
                    smoothRoundRectPath(size.width, size.height, 15.dp.toPx()),
                    color = DeactivatedVeil,
                    alpha = off,
                )
            }
            // 3: os botões.
            Row(horizontalArrangement = Arrangement.spacedBy(ActionButtonGap)) { buttons { active } }
        },
    ) { measurables, constraints ->
        val pad = RoutineCardPadding.roundToPx()
        val width = constraints.maxWidth
        val inner = Constraints(maxWidth = (width - pad * 2).coerceAtLeast(0))
        val header = measurables[0].measure(inner)
        val info = measurables[1].measure(inner)
        val row = measurables[3].measure(inner)
        // Com letra grande, o cartão cresce em vez de cortar o texto.
        val height = maxOf(
            (if (preview) PreviewHeight else if (archived) ArchivedCardHeight else CardHeight).roundToPx(),
            pad + header.height + info.height + (if (preview) 0.dp else if (archived) InfoToButtons - 2.dp else InfoToButtons).roundToPx() + row.height + pad,
        ).coerceIn(constraints.minHeight, constraints.maxHeight)
        val veil = measurables[2].measure(Constraints.fixed(width, height))
        // A ordem de colocação é a ordem do desenho: informação, véu, nome, botões.
        layout(width, height) {
            info.place(pad, pad + header.height)
            veil.place(0, 0)
            header.place(pad, pad)
            row.place(width - pad - row.width, height - pad - row.height)
        }
    }
}

/** Pré-visualização de um cartão (Figma 8131:206 e 8165:118): #101011 e um contorno tracejado (6 de traço, 6 de espaço) de 2 dp por dentro, #A3A2A7 a 15 %. O [radius] é o do que se mostra: 15 nos cartões, 24 nos widgets. */
internal fun Modifier.dashedPreview(radius: Dp = 15.dp): Modifier = drawWithCache {
    val stroke = 2.dp.toPx()
    val fill = smoothRoundRectPath(size.width, size.height, radius.toPx())
    val inset = stroke / 2f
    val edge = smoothRoundRectPath(size.width - stroke, size.height - stroke, radius.toPx() - inset)
    edge.translate(Offset(inset, inset))
    val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))
    onDrawBehind {
        drawPath(fill, CycloColors.GlassFill)
        drawPath(edge, CycloColors.TextSecondary.copy(alpha = 0.15f), style = Stroke(stroke, pathEffect = dash))
    }
}

@Composable
private fun InfoRow(iconPath: String, content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 19.dp)) {
        CycloIcon(path = iconPath, size = 15.dp, tint = CycloColors.TextSecondary)
        Spacer(Modifier.width(6.dp))
        content()
    }
}

/**
 * Linha da repetição: "Only once", ou os dias "S M T W T F S" com os da rotina a branco e os outros
 * a #FCFCFE a 24 %.
 */
@Composable
private fun repeatSummary(routine: Routine): Pair<AnnotatedString, String> {
    if (routine.repeat == RepeatOption.JustOnce) {
        val text = stringResource(R.string.repeat_just_once)
        return AnnotatedString(text) to text
    }
    val mask = routine.repeatMask
    val letters = Weekday.entries.map { stringResource(it.shortLabel) }
    val names = Weekday.entries.map { stringResource(it.pluralName) }
    val annotated = buildAnnotatedString {
        Weekday.entries.forEachIndexed { index, day ->
            if (index > 0) append(" ")
            withStyle(SpanStyle(color = if (mask.hasDay(day)) CycloColors.TextPrimary else DayOff)) {
                append(letters[index])
            }
        }
    }
    val spoken = Weekday.entries.filter { mask.hasDay(it) }.joinToString(", ") { names[it.ordinal] }
    return annotated to spoken
}

/**
 * Botão redondo de 39 dp (delete-, edit-routine-b): #A3A2A7 a 24 % em Luminosity, com o ícone de 15.
 * Com [accent] (restore-archived-routine-b), #4A3C99. A zona de toque tem 48 dp (sobra para fora do
 * círculo).
 */
@Composable
internal fun RoundActionButton(iconPath: String, description: String, onClick: () -> Unit, accent: Boolean = false) {
    ActionButtonFrame(description = description, onClick = onClick, role = Role.Button) { RoundActionCircle(iconPath, accent) }
}

/** O desenho do [RoundActionButton], sem o toque. */
@Composable
internal fun RoundActionCircle(iconPath: String, accent: Boolean = false) {
    val effects = LocalVisualEffects.current
    Box(
        modifier = Modifier.size(ActionButtonSize).drawBehind {
            if (accent) drawCircle(CycloColors.Accent)
            else drawCircle(CycloColors.TextSecondary.copy(alpha = 0.24f), blendMode = effects.luminosity)
        },
        contentAlignment = Alignment.Center,
    ) {
        CycloIcon(path = iconPath, size = 15.dp, tint = CycloColors.TextPrimary)
    }
}


/**
 * return/pause-routine-b: ligada, círculo #4A3C99 com a pausa; desligada, #A3A2A7 a 24 % com o
 * contorno de 2 dp #A3A2A7 a 9 % e o "play". Muda com uma mola, e as barras juntam-se no triângulo.
 */
@Composable
internal fun ActiveToggleButton(active: () -> Float, isActive: Boolean, description: String, onClick: () -> Unit) {
    val effects = LocalVisualEffects.current
    val view = LocalView.current
    ActionButtonFrame(
        description = description,
        onClick = {
            CycloHaptics.toggle(view, !isActive)
            onClick()
        },
        role = Role.Switch,
        haptic = false,
        toggleable = ToggleableState(isActive),
    ) {
        Canvas(modifier = Modifier.size(ActionButtonSize)) {
            val a = active().coerceIn(0f, 1f)
            val blend = effects.luminosity
            val radius = size.width / 2f
            val circle = Path().apply { addOval(Rect(Offset(radius, radius), radius)) }
            val offFill = CycloColors.TextSecondary.copy(alpha = 0.24f)
            drawPath(circle, lerpColor(offFill, CycloColors.Accent, a))
            // A borda só existe desligado: apaga-se a caminho do roxo.
            if (a < 1f) {
                drawCircle(
                    color = CycloColors.TextSecondary.copy(alpha = 0.09f * (1f - a)),
                    radius = radius - 1.dp.toPx(),
                    style = Stroke(2.dp.toPx()),
                    blendMode = blend,
                )
            }
        }
        Box(modifier = Modifier.size(ActionButtonSize), contentAlignment = Alignment.Center) {
            PlayPauseIcon(active)
        }
    }
}

@Composable
private fun ActionButtonFrame(
    description: String,
    onClick: () -> Unit,
    role: Role,
    haptic: Boolean = true,
    toggleable: ToggleableState? = null,
    content: @Composable () -> Unit,
) {
    val outset = (CycloDimens.TouchTarget - ActionButtonSize) / 2
    Box(modifier = Modifier.size(ActionButtonSize)) {
        Box(
            modifier = Modifier
                .layout { measurable, _ ->
                    val extra = outset.roundToPx()
                    val target = CycloDimens.TouchTarget.roundToPx()
                    val placeable = measurable.measure(Constraints.fixed(target, target))
                    layout(ActionButtonSize.roundToPx(), ActionButtonSize.roundToPx()) { placeable.place(-extra, -extra) }
                }
                .cycloPressable(onClick = onClick, haptic = haptic, pressedScale = CycloMotion.IconButtonPressScale, role = role)
                .semantics {
                    contentDescription = description
                    if (toggleable != null) toggleableState = toggleable
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(modifier = Modifier.size(ActionButtonSize)) { content() }
        }
    }
}

/** O centro do botão [index] (0 = o mais à esquerda) de uma fila de [count] botões, num cartão de [size]. */
internal fun Density.buttonCenter(size: IntSize, index: Int, count: Int): Offset {
    val fromRight = RoutineCardPadding + ActionButtonSize * (count - index) + ActionButtonGap * (count - 1 - index) - ActionButtonSize / 2
    return Offset(size.width - fromRight.toPx(), size.height - (RoutineCardPadding + ActionButtonSize / 2).toPx())
}

/** O centro do more-b (315, 16 do Figma, a partir da direita do cartão). */
internal fun Density.moreButtonCenter(size: IntSize): Offset =
    Offset(size.width - (RoutineCardPadding + 7.5.dp).toPx(), (RoutineCardPadding + 9.5.dp).toPx())

/** Apagar/arquivar: a fração da saída em que a lista começa a fechar o espaço do cartão (a meio). */
private const val LeaveCollapseAt = 0.5f

/** Quanto tempo o cartão fica escondido à espera de sair da lista (escrita falhada: volta). */
private const val LeaveHideTimeoutMs = 2_000L

/**
 * Os cartões que saem (apagar, e arquivar desde a 3.2.9: a mesma animação) e os que voltam (o "Undo",
 * ou uma rotina reposta do arquivo).
 *
 * - Sair ([leave], Cyclo 3.2.5): o cartão recolhe para [origin] (o botão tocado) e apaga-se (com as
 *   texturas avançadas, também se desfoca, como o recuo da Cyclo); a meio da saída ([LeaveCollapseAt])
 *   os de baixo começam a subir para o lugar dele.
 * - Voltar ([PoppingIn]): zoom de 90 % com opacidade e um ligeiro overshoot; os de baixo descem.
 *
 * A camada de cada cartão é desta lista (não do cartão): ao sair, continua a desenhar-se na saída
 * mesmo depois de o cartão sair da lista. Libertam-se quando a rotina sai e quando a lista sai.
 */
@Stable
internal class RoutineCardMotion(
    private val graphicsContext: GraphicsContext,
    private val scope: CoroutineScope,
) {
    val exits = CardExitState(graphicsContext)

    /** As da pesquisa: desenham-se por trás da lista, para o cartão que sobe para o lugar as tapar. */
    val filtered = CardExitState(graphicsContext)
    private val layers = HashMap<Long, GraphicsLayer>()
    private val cards = HashMap<Long, LayoutCoordinates>()

    /** Um modificador por cartão, sempre o mesmo: recompor a lista (uma letra na pesquisa) não o redesenha. */
    private val modifiers = HashMap<Long, Modifier>()
    var overlay: LayoutCoordinates? = null

    /** Os cartões a sair, à espera de saírem da lista: não se desenham (a saída desenha-os). */
    val exiting = mutableStateListOf<Long>()

    /** Os que já começaram a sair (um segundo toque não faz nada). */
    private val leaving = HashSet<Long>()
    val returning = ReturningCards()
    var ids: () -> Set<Long> = { emptySet() }

    fun release() {
        layers.values.forEach(graphicsContext::releaseGraphicsLayer)
        layers.clear()
    }

    fun forget(current: Set<Long>) {
        layers.entries.removeAll { (id, layer) -> (id !in current).also { gone -> if (gone) graphicsContext.releaseGraphicsLayer(layer) } }
        cards.keys.retainAll(current)
        modifiers.keys.retainAll(current)
    }

    /** O cartão [id] desenha-se na sua camada (que a saída usa) e fica escondido enquanto sai. */
    fun card(id: Long): Modifier = modifiers.getOrPut(id) {
        Modifier
            .graphicsLayer { alpha = if (id in exiting) 0f else 1f }
            .onGloballyPositioned { cards[id] = it }
            .drawWithContent {
                val layer = layers.getOrPut(id) { graphicsContext.createGraphicsLayer() }
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            }
    }

    /** Os cartões que a pesquisa deixa de fora: recolhem no lugar enquanto os outros sobem. */
    fun filterOut(ids: Collection<Long>, animate: Boolean, density: Density) {
        ids.forEach { id ->
            val card = cards[id]?.takeIf { it.isAttached } ?: return@forEach
            val host = overlay?.takeIf { it.isAttached } ?: return@forEach
            // O cartão continua composto e a camada é dele: a saída só a desenha.
            val layer = layers[id] ?: return@forEach
            val center = Offset(card.size.width / 2f, card.size.height / 2f)
            val exit = filtered.start(layer, card.size, host.localPositionOf(card, Offset.Zero), center, blur = false, density = density, shrink = animate)
            scope.launch {
                try {
                    exit.progress.animateTo(1f, CycloSprings.CardCollapse.float)
                } finally {
                    filtered.finish(exit)
                }
            }
        }
    }

    /**
     * O cartão [id] sai a recolher para [origin] (relativo ao cartão) e [commit] tira-o da lista a
     * meio da saída. Sem animações completas ([animate]), só se apaga, no sítio; sem o cartão à vista, sai logo.
     */
    fun leave(
        id: Long,
        animate: Boolean,
        blur: Boolean,
        density: Density,
        view: View,
        origin: Density.(IntSize) -> Offset,
        commit: () -> Unit,
    ) {
        if (!leaving.add(id)) return
        val card = cards[id]?.takeIf { it.isAttached }
        val host = overlay?.takeIf { it.isAttached }
        val layer = layers[id]
        if (card == null || host == null || layer == null) {
            commit()
            leaving -= id
            return
        }
        val topLeft = host.localPositionOf(card, Offset.Zero)
        // No mesmo fotograma: a saída começa a desenhar-se e o cartão deixa de se ver.
        val exit = exits.start(layer, card.size, topLeft, density.origin(card.size), blur = blur && animate, density = density, shrink = animate)
        exiting += id
        // A camada passa a ser da saída (um cartão que volte tem outra).
        layers.remove(id)
        returning.removed += id
        if (animate) CycloHaptics.shatter(view)
        scope.launch {
            var committed = false
            try {
                coroutineScope {
                    launch {
                        snapshotFlow { exit.progress.value >= LeaveCollapseAt }.first { it }
                        committed = true
                        commit()
                    }
                    exit.progress.animateTo(1f, CycloSprings.Exit.float)
                }
            } finally {
                if (!committed) commit()
                exits.finish(exit)
            }
            val gone = withTimeoutOrNull(LeaveHideTimeoutMs) {
                snapshotFlow { id !in ids() }.first { it }
            } != null
            if (gone) graphicsContext.releaseGraphicsLayer(layer) else layers[id] = layer
            exiting -= id
            leaving -= id
        }
    }
}

@Composable
internal fun rememberRoutineCardMotion(routines: List<Routine>): RoutineCardMotion {
    val graphicsContext = LocalGraphicsContext.current
    val scope = rememberCoroutineScope()
    val motion = remember(graphicsContext) { RoutineCardMotion(graphicsContext, scope) }
    val latest by rememberUpdatedState(routines)
    motion.ids = { latest.mapTo(HashSet()) { it.id } }
    DisposableEffect(motion) { onDispose { motion.release() } }
    LaunchedEffect(routines) { motion.forget(routines.mapTo(HashSet()) { it.id }) }
    return motion
}

/** Onde as saídas se desenham: por cima da lista, do tamanho dela. */
@Composable
internal fun RoutineCardExits(motion: RoutineCardMotion, modifier: Modifier = Modifier) {
    CardExitOverlay(motion.exits, modifier)
}

/** Em vez de um id: a próxima rotina que aparecer é a que se acabou de descrever (o id só se sabe depois). */
internal const val AnyNewRoutine = -2L

/**
 * Memória das rotinas que saíram desta lista, para que uma que volte (o "Undo") entre com zoom. Não
 * é estado do Compose: só muda quando a lista de rotinas muda, dentro do `remember` que a lê.
 */
internal class ReturningCards {
    private var previous: Set<Long>? = null

    /** Ids que saíram desta lista. */
    val removed = HashSet<Long>()

    /**
     * As rotinas que acabaram de voltar (entram com zoom uma vez): as que saíram daqui, ou
     * [restored] (reposta do arquivo, 3.2.9: pode ter sido arquivada noutra sessão).
     */
    fun update(routines: List<Routine>, restored: Long = -1L): MutableSet<Long> {
        val ids = routines.mapTo(HashSet()) { it.id }
        val before = previous
        previous = ids
        if (before == null) return HashSet()
        val back = ids.filterTo(HashSet()) { it !in before && (it in removed || it == restored || restored == AnyNewRoutine) }
        removed -= back
        return back
    }
}

/**
 * Um cartão que volta: zoom de 90 % com opacidade, e a mola [CycloSprings.PopIn] passa um pouco do
 * tamanho final e volta (overshoot controlado), com o háptico a acompanhar. Espera por [ready] (3.2.9:
 * a reposta do arquivo só entra quando a página do arquivo já desceu). Os que a pesquisa esconde
 * ([shown] falso) entram da mesma maneira ao voltar, sem háptico. Sem animações completas, só a opacidade.
 */
@Composable
internal fun PoppingIn(
    entering: Boolean,
    onStarted: () -> Unit,
    ready: () -> Boolean = { true },
    shown: Boolean = true,
    content: @Composable () -> Unit,
) {
    val effects = LocalVisualEffects.current
    val view = LocalView.current
    val pop = remember { Animatable(if (entering) 0f else 1f) }
    val latestOnStarted by rememberUpdatedState(onStarted)
    val latestReady by rememberUpdatedState(ready)
    LaunchedEffect(shown) {
        if (!shown) {
            pop.snapTo(0f)
        } else if (pop.value < 1f) {
            snapshotFlow { latestReady() }.first { it }
            if (entering) {
                latestOnStarted()
                if (effects.animationsEnabled) CycloHaptics.popIn(view)
            }
            pop.animateTo(1f, (if (effects.animationsEnabled) CycloSprings.PopIn else CycloSprings.Gentle).float)
        }
    }
    Box(
        modifier = Modifier.graphicsLayer {
            val p = pop.value
            val scale = if (effects.animationsEnabled) lerp(CycloMotion.MenuStartScale, 1f, p) else 1f
            scaleX = scale
            scaleY = scale
            alpha = p.coerceIn(0f, 1f)
        },
    ) {
        content()
    }
}

