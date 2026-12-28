package com.gaebriu.cyclo.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import com.gaebriu.cyclo.ui.haptics.CycloHaptics

/** A lista de cartões que se arrastam onde este conteúdo está, se houver. */
internal val LocalReorderState = staticCompositionLocalOf<ReorderState?> { null }

/** Se o segurar já deu passos neste toque: ao largar, o clique não dá mais um. */
private class HoldState {
    var repeating = false
}

/**
 * O toque do "+" e do "−" (água e cafeína): um toque dá um passo; seguro, repete ao ritmo de
 * [holdStepDelay], com um háptico em cada passo, para se poder largar no número certo. Pára ao largar, ao sair do
 * botão ou no limite ([enabled] falso). Dentro de um cartão que se arrasta, segurar aqui nunca o levanta; antes de
 * repetir, deslizar continua a rolar a página.
 */
@Composable
internal fun Modifier.cycloHoldable(onStep: () -> Unit, enabled: Boolean, pressedScale: Float): Modifier {
    val view = LocalView.current
    val reorder = LocalReorderState.current
    val latestStep by rememberUpdatedState(onStep)
    val latestEnabled by rememberUpdatedState(enabled)
    val hold = remember { HoldState() }
    return this
        // Por fora do clique: ao largar, o clique corre primeiro e ainda vê que o segurar já contou.
        .pointerInput(reorder) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                reorder?.heldByControl = true
                try {
                    var steps = 0
                    var wait = viewConfiguration.longPressTimeoutMillis
                    while (true) {
                        val ended = withTimeoutOrNull(wait) {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) break
                                // A repetir há folga: o "−" desloca-se quando o número perde um dígito.
                                val slack = if (steps > 0) size.width / 2f else 0f
                                if (change.position.x !in -slack..size.width + slack || change.position.y !in -slack..size.height + slack) break
                                if (steps > 0) {
                                    // A repetir, um dedo que treme não pode começar a rolar a página.
                                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop / 2f) change.consume()
                                } else if (awaitPointerEvent(PointerEventPass.Final).changes.any { it.id == down.id && it.isConsumed }) {
                                    break
                                }
                            }
                        }
                        if (ended != null || !latestEnabled) break
                        hold.repeating = true
                        CycloHaptics.pickerTick(view, manyChoices = false)
                        latestStep()
                        wait = holdStepDelay(steps++)
                    }
                    // Até largar, para o cartão não se levantar com o dedo ainda no botão.
                    while (currentEvent.changes.any { it.pressed }) awaitPointerEvent()
                } finally {
                    hold.repeating = false
                    reorder?.heldByControl = false
                }
            }
        }
        .cycloPressable(
            onClick = {
                if (!hold.repeating) {
                    CycloHaptics.buttonTap(view)
                    onStep()
                }
            },
            enabled = enabled,
            haptic = false,
            pressedScale = pressedScale,
        )
}

/**
 * O tempo até ao passo seguinte, depois de [step] repetições: os primeiros cinco vêm devagar, para se largar
 * exatamente nos 3 cafés; daí em diante acelera, para juntar muita água sem esperar.
 */
internal fun holdStepDelay(step: Int): Long = (300L - (step - 3).coerceAtLeast(0) * 30L).coerceAtLeast(120L)
