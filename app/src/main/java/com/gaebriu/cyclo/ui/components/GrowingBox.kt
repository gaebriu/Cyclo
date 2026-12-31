package com.gaebriu.cyclo.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.theme.CycloMotion
import com.gaebriu.cyclo.ui.theme.CycloSprings
import com.gaebriu.cyclo.ui.theme.smoothStep
import kotlinx.coroutines.launch

/**
 * Todas as caixas da Cyclo cuja altura depende do texto (3.4.5): quando ele passa a ocupar mais ou menos
 * linhas, a altura vai de uma à outra com uma mola, em vez de saltar. Ao aparecer, já nasce com o tamanho
 * certo. Vai DEPOIS do fundo da caixa (para o fundo crescer com ela) e ANTES da altura mínima e das margens.
 *
 * @param alignment onde o conteúdo fica enquanto a caixa ainda não tem o tamanho dele.
 */
@Composable
internal fun Modifier.growsWithContent(alignment: Alignment = Alignment.CenterStart): Modifier =
    animateContentSize(if (LocalVisualEffects.current.animationsEnabled) CycloSprings.Reflow.intSize else snap(), alignment)

/** Um texto da caixa e quanto dele se vê. */
@Stable
internal class Swap<T>(val value: T, shown: Float) {
    val shown = Animatable(shown)

    /** Só se vê a segunda metade do caminho: o antigo já saiu quando o novo aparece. */
    val opacity: Float get() = smoothStep(shown.value, 0.45f, 1f)
}

/** Os textos à vista numa caixa: o escolhido ([current]) e os que ainda estão a sair. */
@Stable
internal class Swaps<T>(value: T) {
    val items = mutableStateListOf(Swap(value, shown = 1f))
    var current by mutableStateOf(items.first())

    /** O que estava antes do escolhido (null: ainda não mudou). */
    var previous: Swap<T>? = null
}

/**
 * Troca o texto de uma caixa: o antigo sai antes de o novo aparecer. Mudar outra vez a meio continua de onde está.
 *
 * @param covered há uma folha por cima: o texto novo espera que ela saia.
 */
@Composable
internal fun <T> rememberSwaps(value: T, covered: Boolean = false): Swaps<T> {
    val effects = LocalVisualEffects.current
    val scope = rememberCoroutineScope()
    val swaps = remember { Swaps(value) }
    LaunchedEffect(value, covered) {
        if (covered || swaps.current.value == value) return@LaunchedEffect
        val next = swaps.items.firstOrNull { it.value == value } ?: Swap(value, shown = 0f).also(swaps.items::add)
        swaps.previous = swaps.current
        swaps.current = next
        swaps.items.toList().forEach { item ->
            scope.launch {
                val spring = if (item === next) CycloSprings.Enter else CycloSprings.Exit
                item.shown.animateTo(if (item === next) 1f else 0f, if (effects.animationsEnabled) spring.float else CycloMotion.FadeSpring)
                if (item !== swaps.current) swaps.items.remove(item)
            }
        }
    }
    return swaps
}

/** Um texto que está a sair: não dá altura à caixa (fica ao centro dela) nem se lê no TalkBack. */
internal fun Modifier.leavingBox(leaving: Boolean): Modifier = if (!leaving) this else clearAndSetSemantics { }.layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = 0))
    layout(placeable.width, 0) { placeable.place(0, -placeable.height / 2) }
}
