package com.gaebriu.cyclo.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.theme.CycloSprings
import com.gaebriu.cyclo.ui.theme.FigmaBlur
import com.gaebriu.cyclo.ui.theme.figmaBlurPx
import com.gaebriu.cyclo.ui.theme.smoothStep
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Uma palavra da transcrição. O [id] fica enquanto ela for a mesma, mesmo que mude de sítio. */
internal data class SpokenWord(val id: Int, val text: String)

/**
 * O texto novo comparado com o que está à vista, palavra a palavra: as que continuam lá ficam com o id
 * que tinham (não se mexem) e só as novas ou corrigidas levam um id novo, de [nextId]. Uma vírgula ou uma
 * maiúscula a mais não faz uma palavra nova.
 */
internal fun reviseWords(old: List<SpokenWord>, text: String, nextId: () -> Int): List<SpokenWord> {
    val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
    fun same(a: String, b: String) = a.sameWordAs() == b.sameWordAs()
    // A maior sequência em comum: common[i][j] é o tamanho dela a partir da palavra i e j.
    val common = Array(old.size + 1) { IntArray(words.size + 1) }
    for (i in old.indices.reversed()) for (j in words.indices.reversed()) {
        common[i][j] = if (same(old[i].text, words[j])) common[i + 1][j + 1] + 1 else maxOf(common[i + 1][j], common[i][j + 1])
    }
    var i = 0
    return words.mapIndexed { j, word ->
        while (i < old.size && !same(old[i].text, word) && common[i + 1][j] >= common[i][j + 1] && common[i + 1][j] > 0) i++
        if (i < old.size && same(old[i].text, word) && common[i][j] == common[i + 1][j + 1] + 1) SpokenWord(old[i++].id, word) else SpokenWord(nextId(), word)
    }
}

private fun String.sameWordAs() = lowercase().trim { !it.isLetterOrDigit() }.ifEmpty { this }

/** Uma palavra à vista: onde está e quanto já apareceu. */
@Stable
private class PlacedWord(val id: Int, var text: String, var x: Float, var line: Int, var y: Float, var baseline: Float) {
    var shown = Animatable(0f)

    /** Quanto lhe falta para chegar ao sítio novo, quando uma palavra antes dela muda de tamanho. */
    var shift = Animatable(0f)
    var order = 0
}

/**
 * Um texto que aparece palavra a palavra, com o aspeto do "You're all set!" ([LetterRevealText]: opacidade,
 * desfoque e uma pequena subida) mas à velocidade da fala. Quando [layout] muda, só se animam as palavras
 * novas ou corrigidas; as que saem desvanecem no sítio e as que mudam de lugar na linha deslizam. Uma
 * palavra assente não tem desfoque nenhum.
 *
 * O leitor de ecrã não lê este texto: quem o usa diz o que há a dizer.
 *
 * @param layout o texto já medido, para quem o usa saber a altura antes de o desenhar.
 * @param floor até onde (px, a contar do topo do texto) a caixa já abriu: a palavra de uma linha nova só
 *        aparece quando houver caixa por baixo dela.
 */
@Composable
internal fun WordRevealText(layout: TextLayoutResult, style: TextStyle, modifier: Modifier = Modifier, floor: () -> Float = { Float.MAX_VALUE }) {
    val effects = LocalVisualEffects.current
    val ids = remember { intArrayOf(0) }
    val leaving = remember { mutableStateListOf<PlacedWord>() }
    val memory = remember { arrayOf(emptyList<PlacedWord>()) }
    val gone = remember { ArrayList<PlacedWord>() }
    val words = remember(layout) {
        val text = layout.layoutInput.text.text
        val before = memory[0].associateBy { it.id }
        var from = 0
        var fresh = 0
        val now = reviseWords(memory[0].map { SpokenWord(it.id, it.text) }, text) { ids[0]++ }.map { word ->
            val at = text.indexOf(word.text, from).also { from = it + word.text.length }
            val line = layout.getLineForOffset(at)
            val x = layout.getHorizontalPosition(at, usePrimaryDirection = true)
            val y = layout.getLineTop(line)
            val baseline = layout.getLineBaseline(line)
            val old = before[word.id]
            if (old == null || old.line != line) {
                // Noutra linha, desvanece onde estava e volta a aparecer na nova.
                PlacedWord(word.id, word.text, x, line, y, baseline).also { it.order = fresh++ }
            } else {
                if (old.x != x) old.shift = Animatable(old.x + old.shift.value - x)
                old.apply {
                    this.text = word.text
                    this.x = x
                    this.y = y
                    this.baseline = baseline
                }
            }
        }
        gone += memory[0].filter { it !in now }
        memory[0] = now
        now
    }
    LaunchedEffect(layout) {
        // Fora deste efeito: um texto novo cancela-o, e as que já vão a sair têm de acabar.
        leaving += gone
        gone.clear()
    }
    val visible = words + leaving.filter { it !in words }
    Layout(
        modifier = modifier.clearAndSetSemantics { },
        content = {
            visible.forEach { word ->
                key(word) {
                    val going = word in leaving
                    LaunchedEffect(going) {
                        if (going) {
                            word.shown.animateTo(0f, CycloSprings.Exit.float)
                            leaving -= word
                        } else {
                            if (effects.animationsEnabled) delay((word.order * WordStaggerMs).coerceAtMost(MaxStaggerMs))
                            word.shown.animateTo(1f, (if (effects.animationsEnabled) CycloSprings.WordIn else CycloSprings.Gentle).float)
                        }
                    }
                    val shift = word.shift
                    LaunchedEffect(shift) { launch { shift.animateTo(0f, CycloSprings.Reflow.float) } }
                    BasicText(
                        text = word.text,
                        style = style,
                        softWrap = false,
                        maxLines = 1,
                        modifier = Modifier.graphicsLayer {
                            val p = word.shown.value.coerceIn(0f, 1f)
                            val room = ((floor() - word.y) / size.height).coerceIn(0f, 1f)
                            alpha = smoothStep(p, 0f, AlphaShare) * smoothStep(room, 0.5f, 1f)
                            if (effects.animationsEnabled) {
                                translationX = shift.value
                                translationY = RiseEm * style.fontSize.toPx() * (1f - p)
                                val haze = figmaBlurPx(FigmaBlur.HelloReveal) * style.fontSize.value / LetterRevealState.HelloFontSizeSp * HazeBoost * (1f - p)
                                renderEffect = if (effects.blurEnabled && haze > 0.1f) BlurEffect(haze, haze, TileMode.Decal) else null
                            }
                        },
                    )
                }
            }
        },
    ) { measurables, _ ->
        val placeables = measurables.map { it.measure(Constraints()) }
        layout(layout.size.width, layout.size.height) {
            // Pela linha de base e não pelo topo: sozinho, um número tem outra altura de linha e ficava mais alto.
            placeables.forEachIndexed { i, placeable ->
                placeable.place(visible[i].x.toInt(), (visible[i].baseline - placeable[FirstBaseline]).roundToInt())
            }
        }
    }
}

/** De uma palavra para a seguinte, quando chegam várias juntas, e o máximo que a última espera. */
private const val WordStaggerMs = 45L
private const val MaxStaggerMs = 270L

/** A opacidade chega antes do foco, como nas letras do "Hello!". */
private const val AlphaShare = 0.7f

/** De onde a palavra sobe (fração do tamanho da letra) e quanto mais desfocada parte do que uma letra solta. */
private const val RiseEm = 0.22f
private const val HazeBoost = 1.5f
