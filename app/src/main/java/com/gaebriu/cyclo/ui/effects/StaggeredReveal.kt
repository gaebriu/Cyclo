package com.gaebriu.cyclo.ui.effects

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import com.gaebriu.cyclo.ui.theme.CycloMotion
import com.gaebriu.cyclo.ui.theme.CycloSprings
import com.gaebriu.cyclo.ui.theme.FigmaBlur
import com.gaebriu.cyclo.ui.theme.figmaBlurPx
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Entrada em cascata de vários blocos (a primeira vez que o Feed aparece): cada bloco aparece com
 * fade, desfoque 6 a 0 e uma subida curta, um pouco depois do anterior.
 *
 * @param count quantos blocos há; [play] corre-os pela ordem dos índices.
 * @param startRevealed já começa no fim (sem animação), ex.: quando o Feed volta a aparecer.
 */
@Stable
class StaggeredReveal(count: Int, startRevealed: Boolean) {
    private val items: List<Animatable<Float, AnimationVector1D>> =
        List(count) { Animatable(if (startRevealed) 1f else 0f) }

    fun progress(index: Int): Float = items.getOrNull(index)?.value ?: 1f

    /** Todos os blocos já chegaram ao fim. */
    val finished: Boolean get() = items.all { it.value >= 1f }

    // Depois de [hurry], os blocos que ainda esperavam a vez já não arrancam com a mola lenta.
    private var hurried = false

    /** @param stagger falso: todos os blocos juntos, num só fade (sem as animações completas). */
    suspend fun play(stagger: Boolean = true) = coroutineScope {
        items.forEachIndexed { index, item ->
            launch {
                if (stagger) delay((index * CycloMotion.FeedRevealStaggerMs).toLong())
                // Beta 2.2: uma mola crítica (sem passar do fim: a opacidade e o desfoque não podem
                // passar de 1), em vez de uma curva de 900 ms; arranca e assenta sem esquinas.
                if (!hurried) item.animateTo(1f, CycloSprings.Reveal.float)
            }
        }
    }

    /**
     * Cyclo 3.2.6: acaba já a entrada (um toque a meio dela): todos os blocos que faltam vão ao fim
     * juntos com [CycloSprings.RevealHurry], a partir de onde estão. Os que estão a meio continuam
     * daí (a mola nova toma o lugar da da cascata), sem saltos.
     */
    suspend fun hurry() = coroutineScope {
        hurried = true
        items.forEach { item ->
            if (item.value < 1f) launch { item.animateTo(1f, CycloSprings.RevealHurry.float) }
        }
    }

    suspend fun snapToEnd() = items.forEach { it.snapTo(1f) }
}

/** O raio de desfoque (px) abaixo do qual a entrada já não desfoca nada que se veja. */
private const val MinVisibleBlurPx = 0.5f

/**
 * Aplica o bloco [index] de [reveal]. Sem animações, só fade; sem desfoques, sem desfoque.
 *
 * @param rise de onde o bloco sobe (positivo: vem de baixo).
 */
@Composable
fun Modifier.staggeredReveal(reveal: StaggeredReveal, index: Int, rise: Dp = CycloMotion.FeedRevealRise): Modifier {
    val effects = LocalVisualEffects.current
    // Cyclo 3.2.6: o bloco está todo fora do ecrã (abaixo do que se vê)? Lido só no desenho.
    val offscreen = remember { BooleanArray(1) }
    return onGloballyPositioned { coordinates ->
        // Antes da camada abaixo: a posição final, sem a subida (que só o leva mais para baixo).
        val top = coordinates.positionInWindow().y
        val rootHeight = coordinates.findRootCoordinates().size.height
        offscreen[0] = top >= rootHeight || top + coordinates.size.height <= 0f
    }.graphicsLayer {
        val p = reveal.progress(index).coerceIn(0f, 1f)
        alpha = p
        if (effects.animationsEnabled) {
            translationY = (1f - p) * rise.toPx()
            val sigma = if (effects.blurEnabled) figmaBlurPx(FigmaBlur.TextReveal) * (1f - p) else 0f
            // Cyclo 3.2.1: na cauda da mola (~40 % do tempo de cada bloco) o desfoque já não se vê
            // (raio < [MinVisibleBlurPx]), mas mantinha o bloco numa camada fora do ecrã, desfocada
            // de novo a cada fotograma. Sem ele, o bloco deixa a camada: a opacidade que falta
            // aplica-se a cada desenho (como nas páginas, ver sideBySidePage).
            // Cyclo 3.2.6: também sem desfoque antes de começar (invisível, p = 0) e com o bloco
            // fora do ecrã: nenhuma camada desfocada que ninguém vê.
            val blurred = sigma >= MinVisibleBlurPx && p > 0f && !offscreen[0]
            // O raio em passos de [BlurStepPx]: entre passos o efeito é o mesmo (igual), e a camada
            // não recria o desfoque a cada fotograma.
            val step = (sigma / BlurStepPx).roundToInt() * BlurStepPx
            renderEffect = if (blurred) BlurEffect(step, step, TileMode.Decal) else null
            compositingStrategy = if (blurred) CompositingStrategy.Auto else CompositingStrategy.ModulateAlpha
        } else {
            // Sem camada fora do ecrã: cortava a sombra dos cartões até ao fim do fade.
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
    }
}

/** O passo (px) do raio do desfoque da entrada: menos do que se distingue a olho. */
private const val BlurStepPx = 0.25f
