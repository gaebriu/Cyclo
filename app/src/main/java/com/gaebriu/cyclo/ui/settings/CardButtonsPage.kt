package com.gaebriu.cyclo.ui.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.data.CardAction
import com.gaebriu.cyclo.data.CardButtonSlots
import com.gaebriu.cyclo.data.menuActions
import com.gaebriu.cyclo.ui.components.CycloIcon
import com.gaebriu.cyclo.ui.components.FilledButton
import com.gaebriu.cyclo.ui.components.cycloCard
import com.gaebriu.cyclo.ui.components.cycloPressable
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.icons.CycloAppIconPaths
import com.gaebriu.cyclo.ui.main.ActionButtonSize
import com.gaebriu.cyclo.ui.main.RoundActionCircle
import com.gaebriu.cyclo.ui.main.dashedPreview
import com.gaebriu.cyclo.ui.main.excludeFromPageSwipe
import com.gaebriu.cyclo.ui.main.icon
import com.gaebriu.cyclo.ui.main.label
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloMotion
import com.gaebriu.cyclo.ui.theme.CycloSprings
import com.gaebriu.cyclo.ui.theme.CycloType
import androidx.compose.ui.unit.Density
import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.roundToInt

// Medidas do Figma (Settings - Card buttons, 8165:118 e 8151:272).
private val Gap = 15.dp
private val PreviewCardHeight = 69.dp
private val MenuTextStart = 54.dp
private val IconSize = 15.dp

/** A zona de toque passa isto para fora de cada botão de 39 (48 dp). */
private val TouchOutset = (CycloDimens.TouchTarget - ActionButtonSize) / 2

/** Em píxeis, por cima: arredondado para baixo a zona ficava aquém dos 48 dp. */
private fun Density.touchOutsetPx() = ceil(TouchOutset.toPx()).toInt()

/** A pausa do cartão de exemplo: só desenho, apagada (8165:118: #252043 e #676769). */
private val DecorPause = Color(0xFF252043)
private val DecorPauseIcon = Color(0xFF676769)

/** Os dois textos por baixo do título, a 15 dp um do outro. O "⋯" é o ícone do more-b (não existe na letra da app). */
@Composable
internal fun CardButtonsHelp(style: TextStyle) {
    val more = stringResource(R.string.card_buttons_more_icon)
    val parts = stringResource(R.string.card_buttons_help, IconMark).split(IconMark)
    BasicText(
        text = buildAnnotatedString {
            append(parts.first())
            appendInlineContent(IconMark, more)
            append(parts.last())
        },
        style = style,
        modifier = Modifier.padding(top = Gap),
        inlineContent = mapOf(
            IconMark to InlineTextContent(Placeholder(15.sp, 15.sp, PlaceholderVerticalAlign.TextCenter)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CycloIcon(
                        path = CycloAppIconPaths.MoreHorizontal,
                        size = IconSize,
                        tint = CycloColors.TextSecondary,
                        // Cresce com a letra.
                        modifier = Modifier.graphicsLayer {
                            scaleX = 15.sp.toPx() / IconSize.toPx()
                            scaleY = scaleX
                        },
                    )
                }
            },
        ),
    )
    BasicText(text = stringResource(R.string.card_buttons_help_widget), style = style, modifier = Modifier.padding(top = Gap))
    BasicText(text = stringResource(R.string.card_buttons_help_small), style = style, modifier = Modifier.padding(top = Gap))
}

private const val IconMark = "\uE000"

/**
 * O cartão de exemplo, o menu e o "Restore defaults". Os cinco botões são sempre os mesmos elementos, por
 * cima dos dois fundos: passar do cartão ao menu é só mudar de lugar (ver [CardButtonsState]).
 */
@Composable
internal fun CardButtonsEditor(state: CardButtonsState, labelStyle: TextStyle) {
    val restore = animateFloatAsState(if (state.isDefault) DimmedRestore else 1f, CycloSprings.Gentle.float, label = "restore")
    val blend = LocalVisualEffects.current.luminosity
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val emptySlot = stringResource(R.string.card_buttons_empty_slot)
    LaunchedEffect(state) { state.run() }

    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coordinates[0] = it }
            // Só camadas a mexer votam 60 Hz: com um botão a andar pede-se a taxa alta.
            .preferredFrameRate(if (state.moving || state.dragging != null) FrameRateCategory.High else FrameRateCategory.Default),
        content = {
            BasicText(stringResource(R.string.card_buttons_on_card), Modifier.layoutId(Part.CardLabel), labelStyle)
            Box(Modifier.layoutId(Part.Card).dashedPreview().clearAndSetSemantics { }) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = Gap)
                        .size(ActionButtonSize)
                        .drawBehind { drawCircle(DecorPause) },
                    contentAlignment = Alignment.Center,
                ) {
                    CycloIcon(path = CycloAppIconPaths.Pause, size = IconSize, tint = DecorPauseIcon, luminosity = false)
                }
            }
            BasicText(stringResource(R.string.card_buttons_in_menu), Modifier.layoutId(Part.MenuLabel), labelStyle)
            Box(Modifier.layoutId(Part.Menu).cycloCard(shadowColor = null, veil = true))
            // Um gesto que comece aqui é dos botões: não volta atrás, não fecha as definições.
            Box(Modifier.layoutId(Part.Zone).excludeFromPageSwipe())
            repeat(CardButtonSlots) { i ->
                key(i) {
                    val visible = state.slots[i] == null
                    Box(
                        modifier = Modifier
                            .layoutId(i)
                            .then(if (visible) Modifier.semantics { contentDescription = emptySlot } else Modifier)
                            .graphicsLayer {
                                val shown = state.empty[i].value * state.uncovered(i)
                                alpha = shown.coerceIn(0f, 1f)
                                val scale = CycloMotion.MenuStartScale + (1f - CycloMotion.MenuStartScale) * shown
                                scaleX = scale
                                scaleY = scale
                            }
                            .drawBehind {
                                // Os mesmos traços do cartão (8161:51): 2 dp por dentro, 6/6, #A3A2A7 a 15 %.
                                val stroke = 2.dp.toPx()
                                drawCircle(
                                    color = CycloColors.TextSecondary.copy(alpha = 0.15f),
                                    radius = (size.minDimension - stroke) / 2f,
                                    style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))),
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        CycloIcon(path = CycloAppIconPaths.AddSmall, size = IconSize, tint = CycloColors.TextSecondary, luminosity = false)
                    }
                }
            }
            CardAction.entries.forEach { action -> key(action) { ActionItem(action, state, { coordinates[0] }, Modifier.layoutId(action)) } }
            FilledButton(
                text = stringResource(R.string.card_buttons_restore),
                onClick = state::restore,
                modifier = Modifier.layoutId(Part.Restore),
                enabled = !state.isDefault,
                height = CycloDimens.RowHeight,
                style = CycloType.CardValue.copy(color = CycloColors.TextPrimary, textAlign = TextAlign.Center),
                color = CycloColors.TextSecondary.copy(alpha = 0.24f),
                blend = blend,
                // Quem se sente é a cascata dos botões a chegar.
                haptic = false,
                fade = { restore.value },
            )
        },
    ) { measurables, constraints ->
        val byId = measurables.associateBy { it.layoutId }
        val width = constraints.maxWidth
        val gap = Gap.roundToPx()
        val button = ActionButtonSize.roundToPx()
        val outset = touchOutsetPx()
        val wide = Constraints(maxWidth = width)
        val slots = state.slots
        val structural = state.laidSlots != null && state.laidSlots != slots

        val cardLabel = byId.getValue(Part.CardLabel).measure(wide)
        val menuLabel = byId.getValue(Part.MenuLabel).measure(wide)
        val restoreButton = byId.getValue(Part.Restore).measure(Constraints(minWidth = width, maxWidth = width))
        val cardTop = cardLabel.height + gap
        val cardHeight = PreviewCardHeight.roundToPx()
        val menuLabelTop = cardTop + cardHeight + gap
        val menuTop = menuLabelTop + menuLabel.height + gap

        // Os botões: no menu a linha toda, no cartão só o círculo (cada um com a zona de toque à volta).
        val actions = CardAction.entries.associateWith { byId.getValue(it).measure(Constraints(maxWidth = width - gap * 2 + outset * 2)) }
        val menu = menuActions(slots)
        val rowTop = HashMap<CardAction, Int>()
        var bottom = gap
        menu.forEachIndexed { i, action ->
            if (i > 0) bottom += gap
            val row = actions.getValue(action).height - outset * 2
            rowTop[action] = bottom + (row - button) / 2
            bottom += row
        }
        val menuTarget = (bottom + gap).toFloat()
        Snapshot.withoutReadObservation {
            val h = state.menuHeight
            if (h.value.isNaN() || state.laidSlots == null || !state.animations) h.snap(menuTarget)
            else if (structural) h.target = menuTarget
            else if (h.target != menuTarget) h.snap(menuTarget)
        }
        // Lida aqui: o cartão do menu e o que está por baixo acompanham a mola a cada fotograma.
        val menuHeight = state.menuHeight.value.roundToInt().coerceAtLeast(0)

        val card = byId.getValue(Part.Card).measure(Constraints.fixed(width, cardHeight))
        val menuCard = byId.getValue(Part.Menu).measure(Constraints.fixed(width, menuHeight))
        val slotX = IntArray(CardButtonSlots) { i -> width - gap - button - (button + gap) * (CardButtonSlots - i) }
        val slotY = cardTop + (cardHeight - button + 1) / 2
        val zone = byId.getValue(Part.Zone).measure(Constraints.fixed(slotX.last() - slotX.first() + button + outset * 2, button + outset * 2))
        val empties = List(CardButtonSlots) { byId.getValue(it).measure(Constraints.fixed(button, button)) }
        val restoreTop = menuTop + menuHeight + gap

        layout(width, restoreTop + restoreButton.height) {
            cardLabel.place(0, 0)
            card.place(0, cardTop)
            menuLabel.place(0, menuLabelTop)
            menuCard.place(0, menuTop)
            restoreButton.place(0, restoreTop)
            zone.place(slotX.first() - outset, slotY - outset)
            empties.forEachIndexed { i, it -> it.place(slotX[i], slotY) }

            val dragged = state.dragging
            val dropped = state.dropping
            // O lugar novo e a posição visual mudam na mesma passagem: nunca há um fotograma no sítio errado.
            Snapshot.withoutReadObservation {
                state.px = 1.dp.toPx()
                state.cardY = slotY.toFloat()
                slotX.forEachIndexed { i, x -> state.slotX[i] = x.toFloat() }
                actions.keys.forEach { action ->
                    val slot = slots.indexOf(action)
                    val x = if (slot >= 0) slotX[slot] else gap
                    val y = if (slot >= 0) slotY else menuTop + rowTop.getValue(action)
                    state.place(action, x.toFloat(), y.toFloat(), slot < 0, structural)
                }
                state.layoutDone(structural)
            }
            actions.forEach { (action, placeable) ->
                val m = state.motions.getValue(action)
                val x = m.slotX.roundToInt() - outset
                val y = m.slotY.roundToInt() - (placeable.height - button) / 2
                placeable.placeWithLayer(x, y, zIndex = if (action == dragged || action == dropped) 2f else if (m.crossing) 1f else 0f) {
                    translationX = m.x.value - m.slotX
                    translationY = m.y.value - m.slotY
                    val scale = if (state.animations) 1f + (ButtonLiftScale - 1f) * m.lift.value else 1f
                    scaleX = scale
                    scaleY = scale
                }
            }
        }
    }
}

/**
 * Um botão: o círculo e, no menu, o nome a 54 dp. Tocar passa-o entre o cartão e o menu; no cartão,
 * arrastá-lo muda a ordem (começa logo que o dedo anda, sem long press).
 */
@Composable
private fun ActionItem(action: CardAction, state: CardButtonsState, page: () -> LayoutCoordinates?, modifier: Modifier) {
    val slot = state.slots.indexOf(action)
    val onCard = slot >= 0
    val name = stringResource(action.label)
    val item = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val left = stringResource(R.string.card_buttons_move_left)
    val right = stringResource(R.string.card_buttons_move_right)
    val across = stringResource(if (onCard) R.string.card_buttons_to_menu else R.string.card_buttons_to_card)

    Layout(
        modifier = modifier
            .onGloballyPositioned { item[0] = it }
            .pointerInput(action, state) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (action !in state.slots || state.dragging != null) return@awaitEachGesture
                    // Em qualquer direção: um gesto num botão do cartão nunca é do scroll nem das definições.
                    var over = Offset.Zero
                    val start = awaitTouchSlopOrCancellation(down.id) { change, past ->
                        change.consume()
                        over = past
                    } ?: return@awaitEachGesture

                    /** O dedo nas coordenadas da página, que não se mexe com o botão. */
                    fun finger(local: Offset): Offset? {
                        val parent = page()?.takeIf { it.isAttached } ?: return null
                        val self = item[0]?.takeIf { it.isAttached } ?: return null
                        return parent.localPositionOf(self, local)
                    }

                    val from = finger(start.position) ?: return@awaitEachGesture
                    if (!state.startDrag(action)) return@awaitEachGesture
                    // O botão sai de onde está, mesmo a meio de um movimento.
                    val m = state.motions.getValue(action)
                    // O que o dedo já andou além do limiar conta: num gesto rápido pode ser o caminho todo.
                    val grab = from - over - Offset(m.x.value, m.y.value)
                    val tracker = VelocityTracker()
                    tracker.addPosition(start.uptimeMillis, from)
                    state.dragTo(from.x - grab.x, from.y - grab.y)
                    var completed = false
                    try {
                        completed = drag(start.id) { change ->
                            change.consume()
                            val at = finger(change.position) ?: return@drag
                            tracker.addPosition(change.uptimeMillis, at)
                            state.dragTo(at.x - grab.x, at.y - grab.y)
                        }
                    } finally {
                        val velocity = if (completed) tracker.calculateVelocity() else null
                        state.endDrag(velocity?.x ?: 0f, velocity?.y ?: 0f, completed)
                    }
                }
            }
            .semantics(mergeDescendants = true) {
                contentDescription = name
                customActions = listOfNotNull(
                    CustomAccessibilityAction(left) { state.move(action, -1); true }.takeIf { onCard && slot > 0 },
                    CustomAccessibilityAction(right) { state.move(action, 1); true }.takeIf { onCard && slot < CardButtonSlots - 1 },
                    CustomAccessibilityAction(across) { state.tap(action); true },
                )
            }
            // Sem o háptico do botão: com o cartão cheio, o toque é uma recusa (ver CardButtonsState.tap).
            .cycloPressable(
                onClick = { state.tap(action) },
                haptic = false,
                pressedScale = if (onCard) CycloMotion.IconButtonPressScale else CycloMotion.ButtonPressScale,
            ),
        content = {
            Box(
                Modifier.drawBehind {
                    // O círculo é translúcido: em viagem ou no dedo leva o fundo do cartão com ele, e não
                    // se vê através dele o que está por baixo. Parado, em cima do cartão, é a mesma cor.
                    val m = state.motions.getValue(action)
                    val away = maxOf(m.lift.value * 4f, m.distance / 6.dp.toPx()).coerceIn(0f, 1f)
                    if (away > 0f) drawCircle(CycloColors.GlassFill, alpha = away)
                },
            ) { RoundActionCircle(action.icon) }
            BasicText(
                text = name,
                style = CycloType.CardValue,
                modifier = Modifier
                    .clearAndSetSemantics { }
                    // Ao cubo: a sair apaga-se logo, antes de passar pelos nomes das outras linhas.
                    .graphicsLayer { alpha = state.motions.getValue(action).label.value.coerceIn(0f, 1f).pow(3) },
            )
        },
    ) { (circle, text), constraints ->
        val outset = touchOutsetPx()
        val button = circle.measure(Constraints())
        val textX = outset + MenuTextStart.roundToPx()
        val label = text.measure(Constraints(maxWidth = (constraints.maxWidth - outset - textX).coerceAtLeast(0)))
        val width = if (onCard) button.width + outset * 2 else constraints.maxWidth
        val height = (if (onCard) button.height else maxOf(button.height, label.height)) + outset * 2
        layout(width, height) {
            button.place(outset, (height - button.height) / 2)
            label.place(textX, (height - label.height) / 2)
        }
    }
}

private enum class Part { CardLabel, Card, MenuLabel, Menu, Zone, Restore }

/** "Restore defaults" sem nada para repor. */
private const val DimmedRestore = 0.39f
