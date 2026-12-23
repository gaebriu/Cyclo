package com.gaebriu.cyclo.ui.main

import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import com.gaebriu.cyclo.ui.components.CycloRoundButton
import androidx.compose.foundation.layout.Arrangement
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Shader
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.gaebriu.cyclo.ui.components.CycloIcon
import com.gaebriu.cyclo.ui.components.cycloGlassPill
import com.gaebriu.cyclo.ui.components.cycloPressable
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.effects.ProgressiveBlurEdge
import com.gaebriu.cyclo.ui.effects.gaussianGlowShader
import com.gaebriu.cyclo.ui.icons.CycloAppIconPaths
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloMotion
import com.gaebriu.cyclo.ui.theme.FigmaBlur
import com.gaebriu.cyclo.ui.theme.figmaBlurPx
import kotlin.math.roundToInt
import kotlin.math.sqrt
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.unit.Constraints
import com.gaebriu.cyclo.ui.components.GearPressTurn
import com.gaebriu.cyclo.ui.components.PlusToCloseIcon
import com.gaebriu.cyclo.ui.components.rememberPressState
import com.gaebriu.cyclo.ui.theme.smoothStep
import androidx.compose.ui.graphics.nativePaint

// Medidas do Figma (frame de 393 x 852).
/**
 * Altura da barra de navegação (navigation-bar do Feed, 2066:395: 177 x 72 dp, raio 39, dois botões;
 * a de três botões, com a Tracking, saiu na Cyclo 3.1).
 */
val NavigationBarHeight = 72.dp
internal val NavigationBarWidth = 177.dp
private val NavigationBarRadius = 39.dp

/** Pílula do botão escolhido (feed-icon-background): 72 x 54 dp, a 9 dp das pontas. */
private val IndicatorWidth = 72.dp
private val IndicatorHeight = 54.dp
private val IndicatorInset = 9.dp

/** Os dois botões da barra (Feed, rotinas guardadas): as pílulas estão a 9 e 96 dp da esquerda. */
private val IndicatorPitch = 87.dp

/** A fila de baixo: a roda dentada, a barra e o "+", com 12 dp entre eles. */
internal val BottomBarWidth = 345.dp

/** Quanto a fila encolhe num ecrã mais estreito do que o do Figma. */
@Composable
internal fun bottomBarFit(): Float {
    val available = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } - CycloDimens.ScreenMargin * 2
    return (available / BottomBarWidth).coerceIn(0.5f, 1f)
}

/** As faixas das bordas do ecrã (redesign 3.4), iguais em todos os ecrãs, de 0 a 100 % de #010101. */
private val TopFadeHeight = 63.dp
internal val BottomFadeHeight = 120.dp

// Brilho do topo ("fx background blur"): elipse de 432 x 267 dp com o topo no topo do ecrã e
// 63 % de grupo. O gradiente vertical vai da cor de cima (até meio da elipse) à da base.
// 39 % em cima, 63 % a meio e 100 % na base. Só no Feed: as rotinas guardadas não têm brilho
// (8116:204), por isso apaga-se com o deslize para lá.
private val GlowRadiusX = 216.dp
private val GlowRadiusY = 133.5.dp
private const val GlowGroupAlpha = 0.63f
private const val FeedFillTop = 0.39f
private const val FeedFill = 0.63f
private const val FeedFillBase = 1f

// Por cima da luz, uma sombra de 267 x 165 dp com o topo no topo do ecrã, preto de 39 % (em cima) a
// 100 % (em baixo), desfoque 165 (a mesma do Introduction 0).
private val ShadeRadiusX = 133.5.dp
private val ShadeRadiusY = 82.5.dp
private const val ShadeFigmaBlur = 165f
private val ShadeTop = Color.Black.copy(alpha = 0.39f).toArgb()
private val ShadeBottom = Color.Black.toArgb()

/** O perfil gaussiano do brilho acaba a 3,2 desvios-padrão do centro (GlowReach de GaussianGlow.kt). */
private const val GlowReachSigmas = 3.2f

/** O brilho ao mudar de página ("Fade" do Introduction 0, em pequeno): de onde volta a crescer e a acender. */
private const val GlowPulseShape = 0.86f
private const val GlowPulseIntensity = 0.55f

/** Os separadores principais, pela ordem das páginas (e da barra de navegação). */
enum class MainTab { Feed, Saved }

/**
 * Brilho do topo do Feed, desenhado só com gradientes (ver
 * [drawGaussianGlow]), como o do Introduction 0. A mancha desfocada serve de máscara e o gradiente
 * de cor do Figma pinta-a (camada própria, para a máscara só afetar o brilho).
 *
 * @param growth de 0 a 1: nasce do topo e cresce até à forma do design (entrada do Feed).
 * @param pulse de 0 a 1: ao mudar de página, o brilho volta a crescer e a acender um pouco.
 * @param sky as cores da hora atual (ver [skyColorsAt]).
 * @param saved de 0 (Feed) a 1 (rotinas guardadas): o brilho apaga-se com a passagem.
 */
@Composable
fun FeedTopGlow(
    growth: () -> Float,
    pulse: () -> Float,
    sky: () -> SkyColors,
    saved: () -> Float,
    modifier: Modifier = Modifier,
) {
    val effects = LocalVisualEffects.current
    val paint = remember { Paint().apply { filterQuality = FilterQuality.Low } }
    Spacer(
        modifier = modifier
            .fillMaxSize()
            // O grupo a 63 % (o Figma junta a luz e a sombra antes da opacidade).
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                alpha = GlowGroupAlpha
            }
            .drawBehind {
                val g = growth().coerceIn(0f, 1f)
                val s = 1f - saved().coerceIn(0f, 1f)
                if (g <= 0f || s <= 0f) return@drawBehind
                val p = pulse().coerceIn(0f, 1f)
                val shape = if (effects.animationsEnabled) g * lerp(GlowPulseShape, 1f, p) else 1f
                val intensity = (if (effects.animationsEnabled) 1f else g) * lerp(GlowPulseIntensity, 1f, p) * s
                val framework = paint.nativePaint
                // Até onde o brilho chega (px): a área desenhada acaba aí, não no fundo do ecrã.
                var reach = 0f
                // Uma elipse: máscara (a mancha desfocada) × cor (o gradiente vertical dela). No
                // ComposeShader do Android, o primeiro é o destino e o segundo a fonte.
                fun ellipse(halfW: Float, halfH: Float, figmaBlur: Float, fill: (Float) -> Shader): Shader? {
                    val sigma = figmaBlurPx(figmaBlur)
                    val a = halfW * shape
                    val b = halfH * shape
                    val sigmaX = sqrt(sigma * sigma + a * a / 4f)
                    val sigmaY = sqrt(sigma * sigma + b * b / 4f)
                    val mask = gaussianGlowShader(
                        center = Offset(size.width / 2f, b),
                        sigmaX = sigmaX,
                        sigmaY = sigmaY,
                        peakAlpha = a * b / (2f * sigmaX * sigmaY) * intensity,
                    ) ?: return null
                    reach = maxOf(reach, b + GlowReachSigmas * sigmaY)
                    return ComposeShader(mask, fill(b), android.graphics.BlendMode.SRC_IN)
                }
                // A luz: o gradiente vertical da elipse (topo da elipse ao fundo dela), da hora atual.
                val c = sky()
                val light = ellipse(GlowRadiusX.toPx(), GlowRadiusY.toPx(), FigmaBlur.FeedGlow) { b ->
                    LinearGradient(
                        0f, 0f, 0f, b * 2f,
                        intArrayOf(c.top.copy(alpha = FeedFillTop).toArgb(), c.top.copy(alpha = FeedFill).toArgb(), c.base.copy(alpha = FeedFillBase).toArgb()),
                        floatArrayOf(0f, 0.5f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                }
                // A sombra (só no Feed): preto de 39 % a 100 %, por cima da luz.
                val shade = ellipse(ShadeRadiusX.toPx(), ShadeRadiusY.toPx(), ShadeFigmaBlur) { b ->
                    LinearGradient(0f, 0f, 0f, b * 2f, ShadeTop, ShadeBottom, Shader.TileMode.CLAMP)
                }
                val color: Shader = when {
                    light != null && shade != null -> ComposeShader(light, shade, android.graphics.BlendMode.SRC_OVER)
                    else -> light ?: shade ?: return@drawBehind
                }
                // Cyclo 3.2.10: sem o grão (Noise) do Figma, que saiu dos brilhos (2066:266, 6095:50, 72:289).
                framework.shader = color
                drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, size.width, minOf(reach, size.height), framework) }
                framework.shader = null
            },
    )
}

/**
 * "fx progressive-blur-top" e "-bottom": o conteúdo desfoca-se (39 na borda do ecrã até 0) e escurece
 * até #010101 ao passar por baixo do topo e do fundo. Usa o que está por baixo ([com.gaebriu.cyclo.ui.effects.LocalBackdrop]).
 *
 * @param topExtra quanto a barra de estado do aparelho é mais alta do que os 24 dp do Figma: a
 *                 faixa de cima cresce o mesmo, para acabar no mesmo sítio em relação ao conteúdo.
 * @param bottomAmount de 0 a 1: quanto se vê da faixa de baixo (ex.: some no fim do scroll).
 * @param topAmount de 0 a 1: quanto se vê da faixa de cima (o Introduction 0 não a tem).
 * @param bottomHeight a altura da faixa de baixo, lida só ao medir (na introdução cresce de 94 para
 *                     120 dp com os botões).
 */
@Composable
fun MainEdgeFades(
    modifier: Modifier = Modifier,
    topExtra: Dp = 0.dp,
    bottomAmount: () -> Float = { 1f },
    topAmount: () -> Float = { 1f },
    bottomHeight: () -> Dp = { BottomFadeHeight },
) {
    Box(modifier = modifier.fillMaxSize()) {
        ProgressiveBlurEdge(
            top = true,
            height = TopFadeHeight + topExtra,
            figmaBlur = FigmaBlur.EdgeProgressive,
            shade = CycloColors.Background,
            amount = topAmount,
        )
        ProgressiveBlurEdge(
            top = false,
            height = BottomFadeHeight,
            figmaBlur = FigmaBlur.EdgeProgressive,
            shade = CycloColors.Background,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .layout { measurable, constraints ->
                    val height = bottomHeight().roundToPx()
                    val band = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                    layout(band.width, band.height) { band.place(0, 0) }
                },
            amount = bottomAmount,
        )
    }
}

/**
 * A fila de baixo do ecrã principal (navigation-bar, redesign 3.4, 345 x 72 dp): a roda dentada
 * (hamburger-menu-b, abre as definições), a [MainNavigationBar] e o "+" roxo (new-routine-b). Num
 * ecrã mais estreito encolhe tudo na mesma proporção (pela densidade: uma escala desalinhava o vidro).
 */
@Composable
fun MainBottomBar(
    settingsLabel: String,
    onSettings: () -> Unit,
    addLabel: String,
    onAdd: () -> Unit,
    adding: () -> Float,
    modifier: Modifier = Modifier,
    addModifier: Modifier = Modifier,
    navigation: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val fit = bottomBarFit()
    val chrome = LocalCoverChrome.current
    // O [modifier] fica na densidade normal: a margem de baixo não encolhe.
    Box(modifier = modifier) {
        CompositionLocalProvider(LocalDensity provides Density(density.density * fit, density.fontScale)) {
            Row(
                modifier = Modifier.width(BottomBarWidth),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val settingsPress = chrome?.leading ?: rememberPressState()
                CycloRoundButton(contentDescription = settingsLabel, onClick = onSettings, press = settingsPress) {
                    CycloIcon(
                        path = CycloAppIconPaths.SettingsLarge,
                        size = 24.dp,
                        tint = CycloColors.TextPrimary,
                        luminosity = false,
                        modifier = Modifier.graphicsLayer { rotationZ = GearPressTurn * settingsPress.amount },
                    )
                }
                navigation()
                val addPress = chrome?.trailing ?: rememberPressState()
                CycloRoundButton(contentDescription = addLabel, onClick = onAdd, accent = true, modifier = addModifier, press = addPress) {
                    PlusToCloseIcon(adding, addPress)
                }
            }
        }
    }
}

/**
 * Barra de navegação (navigation-bar do Feed, 2066:395): Feed e rotinas guardadas. A pílula do botão
 * escolhido acompanha a página: segue o dedo durante o swipe e a mola da página ao tocar; o ícone
 * escolhido é branco e o outro cinzento.
 *
 * @param pagePosition de 0 (Feed) a 1 (rotinas guardadas), a posição contínua das páginas.
 * @param descriptions o nome de cada separador (TalkBack), pela ordem de [MainTab].
 * @param fold de 0 (a barra) a 1 (um círculo, com os ícones recolhidos ao centro).
 */
@Composable
fun MainNavigationBar(
    selected: MainTab,
    pagePosition: () -> Float,
    onSelect: (MainTab) -> Unit,
    descriptions: List<String>,
    modifier: Modifier = Modifier,
    fold: () -> Float = { 0f },
) {
    val effects = LocalVisualEffects.current
    val stretch: () -> Float = { pageStretch(pagePosition()) }
    val iconAmount: (Int) -> Float = { index -> (1f - kotlin.math.abs(pagePosition() - index)).coerceIn(0f, 1f) }
    Box(
        modifier = modifier
            .layout { measurable, _ ->
                val width = lerp(NavigationBarWidth.toPx(), NavigationBarHeight.toPx(), fold()).roundToInt()
                val bar = measurable.measure(Constraints.fixed(width, NavigationBarHeight.roundToPx()))
                layout(bar.width, bar.height) { bar.place(0, 0) }
            }
            .cycloGlassPill(NavigationBarRadius)
            .drawBehind {
                // icon-background: #A3A2A7 a 39 % em Luminosity, com a opacidade 39 % do nó.
                val blend = effects.luminosity
                val p = pagePosition().coerceIn(0f, (MainTab.entries.size - 1).toFloat())
                val f = fold()
                // Recolhida, a pílula vai para o centro com os ícones.
                val x = lerp((size.width - NavigationBarWidth.toPx()) / 2f + IndicatorInset.toPx() + IndicatorPitch.toPx() * p, (size.width - IndicatorWidth.toPx()) / 2f, f)
                // A meio caminho entre dois separadores, a pílula estica-se na largura e afina na
                // altura (uma gota a passar de um lado para o outro); nos separadores tem a forma do
                // Figma. Segue a mesma posição contínua (dedo, toque, voltar), separador a separador.
                if (!effects.animationsEnabled) {
                    // Sem deslizar: apaga-se num separador e acende-se no outro.
                    MainTab.entries.indices.forEach { tab ->
                        drawRoundRect(
                            color = CycloColors.TextSecondary,
                            alpha = 0.39f * 0.39f * iconAmount(tab),
                            topLeft = Offset(IndicatorInset.toPx() + IndicatorPitch.toPx() * tab, IndicatorInset.toPx()),
                            size = Size(IndicatorWidth.toPx(), IndicatorHeight.toPx()),
                            cornerRadius = CornerRadius(NavigationBarRadius.toPx()),
                            blendMode = blend,
                        )
                    }
                    return@drawBehind
                }
                val drop = stretch()
                val width = IndicatorWidth.toPx() * (1f + IndicatorStretchX * drop)
                val height = IndicatorHeight.toPx() * (1f - IndicatorSquashY * drop)
                val left = x + (IndicatorWidth.toPx() - width) / 2f
                val top = IndicatorInset.toPx() + (IndicatorHeight.toPx() - height) / 2f
                drawRoundRect(
                    color = CycloColors.TextSecondary,
                    alpha = 0.39f * 0.39f * foldedAlpha(f),
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                    cornerRadius = CornerRadius(NavigationBarRadius.toPx()),
                    blendMode = blend,
                )
            },
    ) {
        // Sempre com a largura toda e centrada: a barra encolhe à volta dela.
        Row(modifier = Modifier.requiredWidth(NavigationBarWidth).padding(start = IndicatorInset, top = IndicatorInset)) {
            MainTab.entries.forEach { tab ->
                if (tab.ordinal > 0) Spacer(Modifier.width(IndicatorPitch - IndicatorWidth))
                NavigationItem(
                    iconPath = when (tab) {
                        MainTab.Feed -> CycloAppIconPaths.Home
                        MainTab.Saved -> CycloAppIconPaths.Bookmark
                    },
                    description = descriptions[tab.ordinal],
                    // O ícone acende à medida que a pílula chega a ele.
                    amount = { iconAmount(tab.ordinal) },
                    isSelected = selected == tab,
                    onClick = { onSelect(tab) },
                    modifier = Modifier.graphicsLayer {
                        val f = fold()
                        translationX = IndicatorPitch.toPx() * (0.5f - tab.ordinal) * f
                        scaleX = 1f - 0.4f * f
                        scaleY = scaleX
                        alpha = foldedAlpha(f)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
                )
            }
        }
    }
}

@Composable
private fun NavigationItem(
    iconPath: String,
    description: String,
    amount: () -> Float,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(IndicatorWidth, IndicatorHeight)
            .cycloPressable(onClick = onClick, pressedScale = CycloMotion.IconButtonPressScale, role = Role.Tab)
            .semantics {
                contentDescription = description
                selected = isSelected
            },
        contentAlignment = Alignment.Center,
    ) {
        // Cinzento por baixo e branco por cima, com a opacidade a seguir a pílula.
        CycloIcon(path = iconPath, size = 24.dp, tint = CycloColors.TextSecondary)
        CycloIcon(path = iconPath, size = 24.dp, tint = CycloColors.TextPrimary, alpha = amount)
    }
}

/** A opacidade do que está dentro da barra enquanto ela se recolhe. */
private fun foldedAlpha(fold: Float) = 1f - smoothStep(fold, 0.1f, 0.7f)

/** Espaço a reservar por baixo do conteúdo para a barra de navegação não o tapar no fim do scroll. */
fun navigationBarReserve(bottomInset: Dp): Dp = bottomInset + NavigationBarHeight + CycloDimens.ScreenMargin

/** Quanto a pílula da barra de navegação estica na largura a meio da passagem entre separadores. */
private const val IndicatorStretchX = 0.22f

/** Quanto a mesma pílula afina na altura a meio da passagem (o volume parece manter-se). */
private const val IndicatorSquashY = 0.08f
