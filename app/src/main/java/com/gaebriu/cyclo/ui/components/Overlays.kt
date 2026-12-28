package com.gaebriu.cyclo.ui.components

import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.main.excludeFromPageSwipe
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloMotion
import com.gaebriu.cyclo.ui.theme.CycloSprings
import com.gaebriu.cyclo.ui.theme.FigmaBlur
import com.gaebriu.cyclo.ui.theme.figmaBlurPx
import com.gaebriu.cyclo.ui.theme.projectedEnd
import com.gaebriu.cyclo.ui.theme.rubberBand
import com.gaebriu.cyclo.ui.theme.smoothStep
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Menu que cresce do botão ou campo que o abriu ([anchor]), inteiro e a ganhar nitidez, e volta para ele. Abre para cima
 * ou para baixo, para o lado com mais espaço, a 15 dp do botão (a medida do Figma para o "+"), sem o
 * tapar. Se não couber nesse espaço, as opções fazem scroll. Tocar fora ou voltar fecha-o ([onDismiss]), também a
 * meio de abrir: as molas continuam de onde estão.
 *
 * Tem de estar num sítio que ocupe o ecrã todo. As coordenadas do [anchor] são as da janela; o
 * menu desconta onde o próprio host está (ex.: por baixo de uma barra de estado mais alta).
 *
 * @param bottomMargin o que fica livre no fundo do ecrã (a barra); com o teclado aberto conta ele.
 * @param alignEnd o menu alinha pela direita do [anchor], para os botões encostados à direita do ecrã.
 */
@Composable
fun AnchoredMenuHost(
    visible: Boolean,
    anchor: () -> Rect,
    onDismiss: () -> Unit,
    bottomMargin: Dp,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
    content: @Composable () -> Unit,
) {
    val effects = LocalVisualEffects.current
    BackHandler(enabled = visible) { onDismiss() }
    // Os lados e a borda de longe têm molas próprias: a abrir, o menu escorre do botão (a borda de
    // longe chega um pouco depois e assenta com um ressalto pequeno); a fechar, recolhe ela primeiro.
    val progress = remember { Animatable(0f) }
    val progressY = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        val target = if (visible) 1f else 0f
        launch { progressY.animateTo(target, if (visible) CycloSprings.MenuPour.precise else CycloSprings.MenuRetract.precise) }
        progress.animateTo(target, if (visible) CycloMotion.MenuOpenSpring else CycloMotion.MenuCloseSpring)
    }
    // Onde o host está na janela, para passar o [anchor] para as coordenadas dele.
    var hostOrigin by remember { mutableStateOf(Offset.Zero) }
    // Já saiu por completo: não existe.
    if (!visible && progress.value <= 0f && progressY.value <= 0f) return

    // O ponto de onde o menu cresce: a borda do botão virada para ele, nas frações da camada.
    var pivot by remember { mutableStateOf(TransformOrigin.Center) }
    // O lado escolhe-se ao abrir e não muda até o menu sair.
    val side = remember { arrayOfNulls<Boolean>(1) }
    val ime = WindowInsets.ime
    val statusBars = WindowInsets.statusBars

    // Aberto, o ecrã todo é do menu: arrastar na horizontal não muda de página por baixo dele
    // (antes, um dedo a deslizar no menu do Feed levava a página para as rotinas guardadas).
    Box(
        modifier = modifier
            .fillMaxSize()
            .excludeFromPageSwipe()
            .onGloballyPositioned { hostOrigin = it.positionInWindow() },
    ) {
        // Apanha os toques fora do menu. A fechar já não: o que está por baixo responde logo (o "+" volta a
        // abri-lo a meio).
        if (visible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures { onDismiss() } },
            )
        }
        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                Box(
                    Modifier
                        .graphicsLayer {
                            // A mola pode passar um pouco de 1: o tamanho acompanha, o fade e o desfoque não.
                            val shown = progress.value.coerceIn(0f, 1f)
                            // Opaco a meio: o que está por trás não fica nítido através do vidro.
                            alpha = if (effects.animationsEnabled) smoothStep(shown, 0f, 0.5f) else shown
                            if (!effects.animationsEnabled) return@graphicsLayer
                            transformOrigin = pivot
                            scaleX = lerp(CycloMotion.MenuStartScale, 1f, progress.value)
                            scaleY = lerp(CycloMotion.MenuStartScaleY, 1f, progressY.value)
                            val sigma = figmaBlurPx(FigmaBlur.MenuReveal) * (1f - shown)
                            renderEffect = if (effects.blurEnabled && sigma > 0.5f) BlurEffect(sigma, sigma, TileMode.Decal) else null
                        }
                        // Uma camada com fade ou desfoque corta nos limites: a sombra tem de caber.
                        .padding(MenuShadowRoom)
                        // A fechar, as opções já não se escolhem: o fim da mola ainda as tem no sítio, invisíveis.
                        .then(if (visible) Modifier else Modifier.blockTouches()),
                ) { content() }
            },
        ) { measurables, constraints ->
            val gap = CycloDimens.Spacing.toPx()
            val pad = MenuShadowRoom.roundToPx()
            val rect = anchor().translate(-hostOrigin)
            val highest = (statusBars.getTop(this) - hostOrigin.y).coerceAtLeast(0f)
            val lowest = constraints.maxHeight - maxOf(bottomMargin.toPx(), ime.getBottom(this) + gap)
            val roomAbove = rect.top - gap - highest
            val roomBelow = lowest - rect.bottom - gap
            val above = side[0] ?: (roomAbove > roomBelow).also { side[0] = it }
            val room = (if (above) roomAbove else roomBelow).toInt().coerceIn(0, constraints.maxHeight)
            val placeable = measurables.first()
                .measure(Constraints(maxWidth = constraints.maxWidth + 2 * pad, maxHeight = room + 2 * pad))
            val menuWidth = placeable.width - 2 * pad
            val menuHeight = placeable.height - 2 * pad
            layout(constraints.maxWidth, constraints.maxHeight) {
                val wanted = if (alignEnd) rect.right - menuWidth else rect.left
                val x = wanted.roundToInt().coerceIn(0, (constraints.maxWidth - menuWidth).coerceAtLeast(0))
                val y = (if (above) minOf(rect.top - gap, lowest) - menuHeight else rect.bottom + gap)
                    .roundToInt().coerceAtLeast(highest.toInt())
                // Um botão: o meio dele. Um campo ou uma linha: só a ponta por onde o menu alinha.
                val half = minOf(rect.width, rect.height) / 2f
                val fromX = if (alignEnd) rect.right - half else rect.left + half
                val fromY = if (above) rect.top else rect.bottom
                pivot = TransformOrigin((fromX - x + pad) / placeable.width, (fromY - y + pad) / placeable.height)
                placeable.place(x = x - pad, y = y - pad)
            }
        }
    }
}

/** Fica com todos os toques antes de chegarem ao conteúdo. */
private fun Modifier.blockTouches() = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

/** O espaço à volta do menu para a sombra (0, 4, desfoque 24). */
private val MenuShadowRoom = 32.dp

/**
 * Folha que sobe de baixo (todos os action-menu-big: abrir o GitHub, repor os dados, os dias da
 * repetição) e se fecha arrastando-a para baixo ou tocando fora. Fica [bottomMargin] acima do
 * fundo do ecrã, como o botão Next.
 *
 * A física é a mesma em todas: uma só posição contínua ([position]: 0 = aberta, 1 = escondida)
 * que o dedo move diretamente e as molas continuam.
 * - Abre com [CycloSprings.SheetOpen] (peso, ressalto quase invisível) e fecha com
 *   [CycloSprings.SheetClose] (mais rápida, sem ressalto).
 * - Ao largar, a mola parte com a velocidade do dedo, e o sítio para onde o lançamento iria
 *   ([projectedEnd]) decide se fecha ou volta: um gesto rápido e curto fecha, um arrastar lento a
 *   meio volta ao lugar; arrastada um terço do caminho, fecha (a não ser que o dedo a atire para cima).
 * - Para cima, resiste (rubber band) em vez de parar de repente.
 * - A opacidade só acompanha o início da subida (a folha não fica transparente a meio caminho).
 * - Sem animações completas, abre e fecha com um fade no sítio; arrastar continua a funcionar.
 *
 * Tem de estar num sítio que ocupe o ecrã todo.
 *
 * @param onUncovered a fechar, a folha já deixa ver o que está por baixo ([UncoveredAt] do caminho).
 */
@Composable
fun BottomSheetHost(
    visible: Boolean,
    onDismiss: () -> Unit,
    bottomMargin: Dp,
    modifier: Modifier = Modifier,
    onUncovered: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val effects = LocalVisualEffects.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    // 0 = aberta, 1 = escondida (abaixo do ecrã); < 0 = puxada para cima (com resistência).
    val position = remember { Animatable(1f) }
    // A distância de aberta a escondida, em píxeis (a altura da folha mais a margem de baixo).
    var travel by remember { mutableFloatStateOf(0f) }
    // A velocidade do dedo ao largar (fração por segundo), para a mola seguinte continuar dela.
    var releaseVelocity by remember { mutableFloatStateOf(0f) }
    val marginPx = with(density) { bottomMargin.toPx() }

    LaunchedEffect(visible) {
        val target = if (visible) 0f else 1f
        val velocity = releaseVelocity
        releaseVelocity = 0f
        if (!effects.animationsEnabled) {
            // Ao fechar, apaga-se onde está (o dedo pode tê-la descido); só depois se esconde.
            if (visible) position.snapTo(target)
        } else {
            val spring = if (visible) CycloSprings.SheetOpen.precise else CycloSprings.SheetClose.precise
            position.animateTo(target, spring, initialVelocity = velocity)
        }
    }
    // Sem animações completas, a folha entra e sai com um fade.
    val fade = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(visible, effects.animationsEnabled) {
        if (effects.animationsEnabled) {
            fade.snapTo(1f)
        } else {
            fade.animateTo(if (visible) 1f else 0f, CycloMotion.FadeSpring)
            if (!visible) position.snapTo(1f)
        }
    }
    val latestUncovered by rememberUpdatedState(onUncovered)
    LaunchedEffect(visible) {
        if (visible) return@LaunchedEffect
        snapshotFlow { position.value >= UncoveredAt || fade.value <= 1f - UncoveredAt }.first { it }
        latestUncovered()
    }
    if (!visible && position.value >= 1f && (effects.animationsEnabled || fade.value <= 0f)) return

    // Aberta, o ecrã todo é da folha (como nos menus): o swipe das páginas não começa por baixo dela.
    Box(modifier = modifier.fillMaxSize().excludeFromPageSwipe()) {
        // Apanha os toques fora da folha.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(visible) { detectTapGestures { if (visible) onDismiss() } },
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = CycloDimens.ScreenMargin)
                .padding(bottom = bottomMargin)
                .onSizeChanged { travel = it.height + marginPx }
                .graphicsLayer {
                    val distance = size.height + marginPx
                    val p = position.value
                    if (p >= 0f) {
                        translationY = p * distance
                    } else {
                        // Para cima (dedo ou o ressalto da abertura): parte sobe, parte estica a
                        // partir da base, e afina um pouco na largura (o volume mantém-se).
                        val pull = rubberBand(-p * distance, size.height)
                        val stretch = if (effects.animationsEnabled && size.height > 0f) {
                            (pull * SheetStretchShare / size.height).coerceAtMost(SheetMaxStretch)
                        } else {
                            0f
                        }
                        translationY = -(pull - stretch * size.height)
                        transformOrigin = TransformOrigin(0.5f, 1f)
                        scaleY = 1f + stretch
                        scaleX = 1f - stretch * 0.3f
                    }
                    // Opaca a partir de um terço da subida: o vidro não fica meio transparente.
                    alpha = ((1f - p.coerceAtLeast(0f)) / 0.33f).coerceIn(0f, 1f) * fade.value
                }
                .draggable(
                    orientation = Orientation.Vertical,
                    enabled = visible,
                    state = rememberDraggableState { delta ->
                        if (travel > 0f) scope.launch { position.snapTo(position.value + delta / travel) }
                    },
                    onDragStarted = { position.stop() },
                    onDragStopped = { velocityPx ->
                        val velocity = if (travel > 0f) velocityPx / travel else 0f
                        val end = projectedEnd(position.value, velocity)
                        // Fecha: arrastada um terço (~80 dp, a não ser que o dedo a lance para cima), um
                        // lançamento que a levaria a meio, ou um gesto rápido para baixo.
                        val dragged = position.value > DismissFraction && velocity > -0.5f
                        if (dragged || end > 0.5f || velocity > 2.4f) {
                            releaseVelocity = velocity
                            onDismiss()
                        } else {
                            launch {
                                val spring = if (effects.animationsEnabled) CycloSprings.SheetOpen else CycloSprings.SheetClose
                                position.animateTo(0f, spring.precise, initialVelocity = velocity)
                            }
                        }
                    },
                ),
        ) { content() }
    }
}

/**
 * Quanto da resistência de uma folha puxada para cima (ou do ressalto ao abrir) é esticar em vez
 * de subir: a folha estica-se a partir da base, como gel, em vez de só deslizar.
 */
private const val SheetStretchShare = 0.45f

/** Quanto do ecrã a folha pode esticar, no máximo (fração da altura dela). */
private const val SheetMaxStretch = 0.04f

/** A fechar, a partir daqui a folha já é quase transparente e o que está por baixo vê-se. */
private const val UncoveredAt = 0.7f

/** Quanto do caminho arrastar uma folha para baixo a fecha ao largar (~80 dp na folha do GitHub). */
private const val DismissFraction = 0.3f
