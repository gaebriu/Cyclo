package com.gaebriu.cyclo.ui.components

import com.gaebriu.cyclo.ui.theme.smoothStep
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.theme.CycloMotion
import com.gaebriu.cyclo.ui.theme.CycloSprings
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.gaebriu.cyclo.ui.icons.CycloIconPaths
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloType

/**
 * Campo que mostra a opção escolhida e abre o menu (when-to-show-b): 345 x 49 dp, raio 15,
 * texto a 15 dp da esquerda e seta de 24 dp a 15 dp da direita.
 *
 * Quando o texto muda (Cyclo 3.4.4), a altura vai de uma à outra com uma mola e os dois textos trocam-se
 * durante o movimento, ao centro com a seta: nenhum se vê enquanto a caixa não tiver altura para ele.
 * Mudar outra vez a meio continua de onde está. Ao abrir a página, a caixa já nasce com o tamanho certo.
 *
 * @param description o que o campo faz, para o TalkBack (a opção escolhida vai como estado).
 * @param covered há uma folha por cima: o texto novo espera que ela saia (o TalkBack não espera).
 * @param onBoundsInRoot avisa onde o campo está, para o menu aparecer ancorado a ele. É chamado
 *        no momento do toque, logo antes de [onClick], com a posição atual no ecrã. Assim só o
 *        campo tocado define a âncora, mesmo havendo outro campo igual numa página por baixo
 *        (o do Introduction 4 continua composto, deslocado, enquanto se vê o Introduction 5).
 */
@Composable
fun CycloDropdownField(
    text: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    covered: Boolean = false,
    onBoundsInRoot: (Rect) -> Unit = {},
) {
    val arrow = remember { PathParser().parsePathString(CycloIconPaths.DropDown).toPath() }
    val effects = LocalVisualEffects.current
    val scope = rememberCoroutineScope()
    // Os textos à vista: o último escolhido e os que ainda estão a sair.
    val texts = remember { mutableStateListOf(FieldText(text, shown = 1f)) }
    var current by remember { mutableStateOf(texts.first()) }
    LaunchedEffect(text, covered) {
        if (covered || current.text == text) return@LaunchedEffect
        val next = texts.firstOrNull { it.text == text } ?: FieldText(text, shown = 0f).also(texts::add)
        current = next
        texts.toList().forEach { item ->
            scope.launch {
                val spring = if (item === next) CycloSprings.Enter else CycloSprings.Exit
                item.shown.animateTo(if (item === next) 1f else 0f, if (effects.animationsEnabled) spring.float else CycloMotion.FadeSpring)
                if (item !== current) texts.remove(item)
            }
        }
    }
    val height = remember { mutableIntStateOf(0) }
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            // A posição mede-se ANTES do zoom do toque, para o menu não "tremer" ao carregar.
            .onGloballyPositioned { coordinates[0] = it }
            .cycloPressable(
                onClick = {
                    coordinates[0]?.takeIf { it.isAttached }?.let { onBoundsInRoot(it.boundsInRoot()) }
                    onClick()
                },
                enabled = enabled,
            )
            .semantics {
                contentDescription = description
                stateDescription = text
            }
            .drawBehind {
                drawPath(smoothRoundRectPath(size.width, size.height, CycloDimens.InputRadius.toPx()), CycloColors.GlassFill)
            }
            .onSizeChanged { height.intValue = it.height }
            .animateContentSize(if (effects.animationsEnabled) CycloSprings.Reflow.intSize else snap(), Alignment.CenterStart)
            .heightIn(min = CycloDimens.RowHeight),
    ) {
        texts.forEach { item -> key(item) {
            BasicText(
                text = item.text,
                style = CycloType.Input,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    // Só o texto escolhido dá a altura da caixa; os que saem ficam ao centro dela.
                    .then(if (item === current) Modifier else Modifier.clearAndSetSemantics { }.layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, 0) { placeable.place(0, -placeable.height / 2) }
                    })
                    .graphicsLayer {
                        val room = (height.intValue - (size.height - 2 * TextRoom.toPx())) / (2 * TextRoom.toPx())
                        // Só se vê a segunda metade do caminho: o antigo já saiu quando o novo aparece.
                        alpha = smoothStep(item.shown.value, 0.45f, 1f) * room.coerceIn(0f, 1f)
                    }
                    // Numa linha fica com os 49 dp do Figma; com o texto em duas linhas (ecrã estreito ou letra
                    // grande) o campo cresce, em vez de o texto sair dele.
                    // À direita: a seta (24 dp a 15 dp da borda) e pelo menos 8 dp entre o texto e ela. No
                    // Figma o texto abraça o conteúdo e a seta fica encostada à direita (campo de 215 dp num
                    // ecrã de 393 dp); com 15 dp de folga, "Show just this once" já quebrava a 384 dp.
                    .padding(start = 15.dp, end = 15.dp + 24.dp + 8.dp, top = TextRoom, bottom = TextRoom),
            )
        } }
        Canvas(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 15.dp)
                .size(24.dp),
        ) {
            val pxPerDp = density
            withTransform({ scale(pxPerDp, pxPerDp, Offset.Zero) }) {
                // Cyclo 3.2.9 (13:130): a seta passou a #A3A2A7.
                drawPath(path = arrow, color = CycloColors.TextSecondary)
            }
        }
    }
}

private val TextRoom = CycloDimens.RowTextVertical

/** Um texto da caixa e quanto dele se vê (0 a 1). */
@Stable
private class FieldText(val text: String, shown: Float) {
    val shown = Animatable(shown)
}
