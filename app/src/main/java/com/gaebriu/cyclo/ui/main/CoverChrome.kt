package com.gaebriu.cyclo.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.gaebriu.cyclo.ui.components.CycloProgressBar
import com.gaebriu.cyclo.ui.components.CycloRoundButton
import com.gaebriu.cyclo.ui.components.GearMorph
import com.gaebriu.cyclo.ui.components.GearPressTurn
import com.gaebriu.cyclo.ui.components.MorphGlyph
import com.gaebriu.cyclo.ui.components.MorphGlyphs
import com.gaebriu.cyclo.ui.components.PressState
import com.gaebriu.cyclo.ui.components.drawGlyph
import com.gaebriu.cyclo.ui.components.lerpStrokes
import com.gaebriu.cyclo.ui.components.plusToClose
import com.gaebriu.cyclo.ui.components.withPressGesture
import com.gaebriu.cyclo.ui.components.rememberPressState
import com.gaebriu.cyclo.ui.icons.CycloAppIconPaths
import com.gaebriu.cyclo.ui.screens.ButtonGap
import com.gaebriu.cyclo.ui.screens.introHeaderTop
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.smoothStep

/** O que a fila de baixo do ecrã principal mostra e faz (publicado pelo MainScreen). */
class MainChromeState(
    val tab: () -> MainTab,
    val position: () -> Float,
    val onSelect: (MainTab) -> Unit,
    val onSettings: () -> Unit,
    val onAdd: () -> Unit,
    /** De 0 (o "+") a 1 (o X, com o menu dele aberto). */
    val adding: () -> Float,
)

/**
 * Os botões do ecrã de cima (publicados por ele).
 *
 * @param toBack de 0 (o X, [close]) a 1 (a seta, [back]).
 * @param editor o que só o editor tem; null nas definições e no arquivo (um só botão, ao centro).
 */
class TopChromeState(
    val close: MorphGlyph,
    val back: MorphGlyph,
    val toBack: () -> Float,
    val onLeading: () -> Unit,
    val editor: Editor? = null,
) {
    class Editor(val toDone: () -> Float, val extraDone: () -> Float, val progress: () -> Float, val onTrailing: () -> Unit)
}

/**
 * O que fica fixo ao abrir e fechar uma página (Fase 3): as páginas são uma fita que anda, e as faixas
 * das bordas e os botões ficam no sítio e transformam-se. A fila de baixo e os botões da página de
 * cima vivem cada um no seu ecrã; só durante a passagem ([sharing]) é que se escondem os dois
 * ([coverChromeHidden]) e se desenha, no mesmo sítio, a [CoverChromeLayer], que leva uns aos outros.
 *
 * @param cover 0 = o ecrã principal, 1 = a página de cima.
 * @param open a página de cima está aberta (ou a abrir).
 */
@Stable
class CoverChrome(
    val cover: () -> Float,
    val open: () -> Boolean,
    private val transition: () -> Boolean,
    /** O gel da roda dentada e do X, e o do "+" e do next-b: são os mesmos botões. */
    val leading: PressState,
    val trailing: PressState,
) {
    var main by mutableStateOf<MainChromeState?>(null)
    var top by mutableStateOf<TopChromeState?>(null)
    val sharing: Boolean get() = transition()
}

val LocalCoverChrome = staticCompositionLocalOf<CoverChrome?> { null }

/** A página de cima diz que botões tem enquanto existe. */
@Composable
fun PublishTopChrome(state: TopChromeState) {
    val chrome = LocalCoverChrome.current ?: return
    DisposableEffect(chrome, state) {
        chrome.top = state
        onDispose { if (chrome.top === state) chrome.top = null }
    }
}

/** Esconde-se durante a passagem, em que quem se vê é a [CoverChromeLayer]. */
@Composable
fun Modifier.coverChromeHidden(): Modifier {
    val chrome = LocalCoverChrome.current ?: return this
    return graphicsLayer { alpha = if (chrome.sharing) 0f else 1f }
}

/** Da roda dentada (ou do "+") ao centro da fila. */
internal val SideFromCenter = (BottomBarWidth - CycloDimens.RoundButtonSize) / 2

@Composable
fun CoverChromeLayer(chrome: CoverChrome, topExtra: Dp, bottomInset: Dp) {
    val fit = bottomBarFit()
    Box(
        modifier = Modifier
            .fillMaxSize()
            // Fora da passagem não se coloca: nem se desenha, nem fica com toques.
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) { if (chrome.sharing) placeable.place(0, 0) }
            }
            .clearAndSetSemantics { },
    ) {
        MainEdgeFades(topExtra = topExtra)
        CycloProgressBar(
            progress = { chrome.top?.editor?.progress?.invoke() ?: 0f },
            // Só depois de a saudação do Feed ter subido.
            open = { if (chrome.top?.editor == null) 0f else smoothStep(chrome.cover(), 0.6f, 1f) },
            description = "",
            modifier = Modifier.padding(top = introHeaderTop()).padding(horizontal = CycloDimens.ScreenMargin),
        )
        CoverButtons(chrome, fit, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset))
    }
}

/**
 * A fila de baixo a transformar-se nos botões da página de cima:
 * - a roda dentada vai para o sítio do X, e os dentes viram os braços dele;
 * - o "+" vai para o sítio do next-b e passa a seta; sem editor, entra atrás do X;
 * - a barra de navegação é apertada entre os dois, sempre com o mesmo espaço, até desaparecer.
 *
 * As posições são todas centros, em px, a contar do meio do ecrã.
 */
@Composable
private fun CoverButtons(chrome: CoverChrome, fit: Float, modifier: Modifier) {
    val density = LocalDensity.current
    val side = with(density) { SideFromCenter.toPx() } * fit
    val step = with(density) { (CycloDimens.RoundButtonSize + ButtonGap).toPx() }
    val extra: () -> Float = { chrome.top?.editor?.extraDone?.invoke()?.coerceIn(0f, 1f) ?: 0f }
    val leadX: () -> Float = { lerp(-side, if (chrome.top?.editor != null) -step * (1f + extra()) / 2f else 0f, chrome.cover().coerceIn(0f, 1f)) }
    val trailX: () -> Float = { lerp(side, if (chrome.top?.editor != null) step * (1f - extra()) / 2f else 0f, chrome.cover().coerceIn(0f, 1f)) }
    // A largura da barra: o espaço entre os dois botões menos os intervalos de sempre.
    val button = with(density) { CycloDimens.RoundButtonSize.toPx() } * fit
    val bar = with(density) { NavigationBarWidth.toPx() } * fit
    val barWidth: () -> Float = { (trailX() - leadX() - (2f * side - bar)).coerceIn(0f, bar) }
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            CycloRoundButton(
                contentDescription = "",
                onClick = { if (chrome.open()) chrome.top?.onLeading?.invoke() else chrome.main?.onSettings?.invoke() },
                press = chrome.leading,
            ) { LeadingIcon(chrome) }
            CompositionLocalProvider(LocalDensity provides Density(density.density * fit, density.fontScale)) {
                MainNavigationBar(
                    selected = chrome.main?.tab?.invoke() ?: MainTab.Feed,
                    pagePosition = { chrome.main?.position?.invoke() ?: 0f },
                    onSelect = { if (!chrome.open()) chrome.main?.onSelect?.invoke(it) },
                    descriptions = NoDescriptions,
                    fold = { ((bar - barWidth()) / (bar - button)).coerceIn(0f, 1f) },
                )
            }
            CycloRoundButton(iconPath = CycloAppIconPaths.CheckLarge, contentDescription = "", onClick = {}, accent = true, enabled = false)
            CycloRoundButton(
                contentDescription = "",
                onClick = { if (chrome.open()) chrome.top?.editor?.onTrailing?.invoke() else chrome.main?.onAdd?.invoke() },
                accent = true,
                press = chrome.trailing,
            ) { TrailingIcon(chrome) }
        },
    ) { measurables, constraints ->
        val (lead, pill, check, trail) = measurables.map { it.measure(Constraints()) }
        layout(constraints.maxWidth, lead.height) {
            val c = chrome.cover().coerceIn(0f, 1f)
            val editor = chrome.top?.editor
            val size = lerp(fit, 1f, c)

            fun Placeable.put(x: Float, scale: Float, amount: Float, centered: Boolean = false) {
                if (amount <= 0.01f) return
                placeWithLayer(0, lead.height - height) {
                    translationX = (constraints.maxWidth - width) / 2f + x
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0.5f, if (centered) 0.5f else 1f)
                    alpha = amount
                    // ModulateAlpha: a sombra sai do botão; uma camada fora do ecrã cortava-a.
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
            }
            // Por ordem de trás para a frente: o que entra noutro botão fica por baixo dele.
            val spread = smoothStep(c, 0.36f, 0.95f) * extra()
            if (spread > 0.01f) check.put(trailX() + step * spread, 1f, (spread * 8f).coerceAtMost(1f))
            if (editor == null) trail.put(trailX(), size * lerp(1f, 0.7f, smoothStep(c, 0.6f, 1f)), 1f - smoothStep(c, 0.88f, 0.98f))
            // Mais estreita do que um círculo, encolhe inteira.
            val squeezed = (barWidth() / button).coerceIn(0f, 1f)
            pill.put((leadX() + trailX()) / 2f, squeezed, (squeezed * 4f).coerceAtMost(1f), centered = true)
            if (editor != null) trail.put(trailX(), size, 1f)
            lead.put(leadX(), size, 1f)
        }
    }
}

private val NoDescriptions = List(MainTab.entries.size) { "" }

@Composable
private fun LeadingIcon(chrome: CoverChrome) {
    val gear = remember { GearMorph() }
    val strokes = remember { FloatArray(12) }
    Canvas(Modifier.size(24.dp)) {
        val c = chrome.cover().coerceIn(0f, 1f)
        val top = chrome.top
        val cross = smoothStep(c, 0f, 0.7f)
        val toBack = if (top == null) 0f else top.toBack() * smoothStep(c, 0.7f, 1f)
        val points = if (top == null) Offset.Zero else lerp(top.close.points, top.back.points, toBack)
        val press = chrome.leading.amount
        // Carregada, a roda dentada roda um pouco; já X, recolhe-se.
        rotate(GearPressTurn * press * (1f - cross)) {
            withPressGesture(press * cross, points) {
                scale(density, density, Offset.Zero) {
                    if (cross < 1f || top == null) {
                        gear.draw(this, cross, CycloColors.TextPrimary)
                    } else {
                        // Aberta numa subpágina, o botão é a seta: passa primeiro a X.
                        lerpStrokes(top.close.strokes, top.back.strokes, toBack, strokes)
                        drawGlyph(strokes, strokes, 0f, CycloColors.TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun TrailingIcon(chrome: CoverChrome) {
    val strokes = remember { FloatArray(12) }
    val plus = remember { FloatArray(12) }
    Canvas(Modifier.size(24.dp)) {
        val c = chrome.cover().coerceIn(0f, 1f)
        val editor = chrome.top?.editor
        // Aberta a partir do menu do "+", a passagem começa no X em que ele estava.
        val adding = chrome.main?.adding?.invoke() ?: 0f
        plusToClose(if (editor == null) maxOf(adding, c) else adding, plus)
        val toDone = editor?.toDone?.invoke() ?: 0f
        val points = if (editor == null) Offset.Zero else MorphGlyphs.Up.points * (c * (1f - toDone))
        withPressGesture(chrome.trailing.amount, points) {
            scale(density, density, Offset.Zero) {
                if (editor == null) {
                    drawGlyph(plus, plus, 0f, CycloColors.TextPrimary)
                } else {
                    lerpStrokes(MorphGlyphs.Up.strokes, MorphGlyphs.Check.strokes, toDone, strokes)
                    drawGlyph(plus, strokes, c, CycloColors.TextPrimary)
                }
            }
        }
    }
}
