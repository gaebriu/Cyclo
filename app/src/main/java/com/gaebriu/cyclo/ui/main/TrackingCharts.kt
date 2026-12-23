package com.gaebriu.cyclo.ui.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.data.Hydration
import com.gaebriu.cyclo.data.SleepQuality
import com.gaebriu.cyclo.data.TrackedDay
import com.gaebriu.cyclo.data.TrackingSummary
import com.gaebriu.cyclo.ui.components.smoothRoundRectPath
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.effects.StaggeredReveal
import com.gaebriu.cyclo.ui.haptics.CycloHaptics
import com.gaebriu.cyclo.ui.i18n.rememberAppLocale
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloSpring
import com.gaebriu.cyclo.ui.theme.CycloSprings
import com.gaebriu.cyclo.ui.theme.CycloType
import com.gaebriu.cyclo.ui.theme.springProgress
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.format.TextStyle as DateTextStyle
import kotlin.math.roundToInt

/*
 * Os gráficos dos cartões do Feed (sleep-quality-tracker, caffeine-tracker, water-tracker e
 * mood-tracker): a semana em colunas, o mês em blocos e a cara da média.
 */

/** A largura do conteúdo de um cartão no Figma (345 - 2 x 15): os gráficos são desenhados para ela. */
internal const val FigmaContent = 315f

// Gráficos (dp do Figma, a partir do topo e da esquerda da área do gráfico).
private const val Cell = 15f
private const val CellPitch = 24f
private const val GridWidth = 87f
private const val GridHeight = 183f
private const val LegendX = 168f
private const val CaffeineFaceX = 184f
private const val FaceSize = 15f
private const val MoodColumns = 13

/** O passo horizontal dos blocos do Mood (2006:237, release-2.1: 10 dp entre blocos; as linhas mantêm o [CellPitch] 24). */
private const val MoodColumnPitch = 25f
private const val MoodGridWidth = 315f

/** O fundo das colunas (a mais alta chega ao topo), o topo das bases e o das iniciais dos dias. */
private const val BarBottom = 183f
private const val BaseTop = 189f
private const val LabelTop = 197f

/** Do melhor nível ao pior: a altura da coluna e o topo da cara na legenda (tocam-se em cima). */
private val LevelHeights = floatArrayOf(183f, 153f, 123f, 93f, 63f)
private val LegendTops = floatArrayOf(0f, 30f, 60f, 90f, 120f)

/** O topo das grelhas do mês. */
private const val GridTop = 32f
private const val MoodGridTop = 30f

/** O cinzento de um dia por registar: #A3A2A7 a 24 % em Luminosity. */
private val NotLoggedColor = CycloColors.TextSecondary.copy(alpha = 0.24f)

/** A linha de cima dos gráficos (e a tracejada do Unified view): #A3A2A7 a 15 %. */
private val ChartLineColor = CycloColors.TextSecondary.copy(alpha = 0.15f)

/** As iniciais dos dias ocupam no máximo isto da distância entre colunas. */
private const val DayLabelMaxShare = 0.8f

/** O "3" do máximo da semana: #A3A2A7 a 63 % em Luminosity. */
private val MaxLabelColor = CycloColors.TextSecondary.copy(alpha = 0.63f)

// A entrada dos gráficos: cada coluna e cada bloco começa um pouco depois do anterior.
private const val BarStaggerMs = 45
private const val BlockStaggerMs = 14
private const val GrowDelayMs = 120
private const val GrowTimelineMs = 2_400

/**
 * O relógio da entrada dos gráficos de um bloco (ms desde que ele começa a aparecer). Na primeira
 * vez da sessão corre com a cascata do bloco ([reveal], [index]); depois já começa no fim.
 */
@Composable
internal fun rememberChartGrowth(reveal: StaggeredReveal, index: Int): State<Float> {
    val effects = LocalVisualEffects.current
    val clock = remember { Animatable(if (reveal.progress(index) >= 1f) GrowTimelineMs.toFloat() else 0f) }
    LaunchedEffect(Unit) {
        if (clock.value >= GrowTimelineMs) return@LaunchedEffect
        if (!effects.animationsEnabled) {
            clock.snapTo(GrowTimelineMs.toFloat())
            return@LaunchedEffect
        }
        snapshotFlow { reveal.progress(index) > 0f }.first { it }
        clock.animateTo(GrowTimelineMs.toFloat(), tween(GrowTimelineMs, easing = LinearEasing))
    }
    return clock.asState()
}

/**
 * Os hápticos de um gráfico semanal (Beta 2.4), suaves como o movimento:
 * - na entrada, um tique muito leve por coluna com valor, no momento em que ela chega ao topo (ao
 *   ritmo da cascata, mais forte nas colunas mais altas), numa só composição; as colunas sem valor
 *   (só a base) não tocam. Só com a página escolhida ([active]): se ela só estava a ser espreitada,
 *   tocam apenas as colunas que ainda não chegaram quando passa a ser a escolhida;
 * - um valor que muda depois (ex.: o sono de hoje registado): um tique quando a coluna chega.
 * Sem animações (os gráficos aparecem logo), nada.
 */
@Composable
private fun ChartHaptics(heights: List<Float?>, grow: State<Float>, active: () -> Boolean) {
    val view = LocalView.current
    val effects = LocalVisualEffects.current
    val latestActive by rememberUpdatedState(active)
    LaunchedEffect(Unit) {
        if (!effects.animationsEnabled || grow.value >= GrowTimelineMs) return@LaunchedEffect
        snapshotFlow { grow.value > 0f && latestActive() }.first { it }
        val elapsed = grow.value
        val tallest = heights.maxOfOrNull { it ?: 0f } ?: 0f
        if (tallest <= 0f) return@LaunchedEffect
        val ticks = heights.mapIndexedNotNull { i, h ->
            if (h == null || h <= 0f) return@mapIndexedNotNull null
            val at = (GrowDelayMs + i * BarStaggerMs + GrowArrivalMs - elapsed).roundToInt()
            if (at < 0) null else at to (0.5f + 0.5f * h / tallest)
        }
        CycloHaptics.cascade(view, ticks.map { it.first }, ticks.map { it.second })
    }
    var previous by remember { mutableStateOf(heights) }
    LaunchedEffect(heights) {
        val before = previous
        previous = heights
        if (before == heights || !effects.animationsEnabled || grow.value < GrowTimelineMs || !latestActive()) return@LaunchedEffect
        val grew = heights.indices.any { i -> (heights[i] ?: 0f) > (before.getOrNull(i) ?: 0f) }
        if (grew) CycloHaptics.cascade(view, listOf(ChangeArrivalMs), listOf(0.8f))
    }
}

/** Quanto tempo (ms) uma mola leva a chegar (98 % do caminho) ao destino, a partir do repouso. */
private fun arrivalMs(spring: CycloSpring): Int {
    var t = 0
    while (t < 2_000 && springProgress(t / 1000f, spring) < 0.98f) t++
    return t
}

private val GrowArrivalMs: Int by lazy { arrivalMs(CycloSprings.ChartGrow) }
private val ChangeArrivalMs: Int by lazy { arrivalMs(CycloSprings.ChartChange) }

/** Quanto do elemento [order] já cresceu (0 a 1, com o ressalto da mola) ao fim de [clockMs]. */
private fun grown(clockMs: Float, order: Int, staggerMs: Int): Float {
    val t = (clockMs - GrowDelayMs - order * staggerMs) / 1000f
    return if (t <= 0f) 0f else springProgress(t, CycloSprings.ChartGrow)
}

// --- Os quatro gráficos ------------------------------------------------------------------------

/** O Restfulness: como dormiu em cada um dos últimos 7 dias, e o mês. */
@Composable
internal fun RestfulnessChart(summary: TrackingSummary, grow: State<Float>, active: () -> Boolean) {
    WeekAndMonthChart(
        week = summary.sleepWeek.map { day -> day.date to day.value?.let { LevelHeights[it.ordinal] / BarBottom } },
        month = summary.sleepMonth.map { day -> day.value?.let { moodColor(it.ordinal) } },
        grow = grow,
        active = active,
        legend = SleepQuality.entries.map { it.face() },
        average = summary.sleepMonthAverage?.face(),
    )
}

/** A cafeína: os cafés de cada um dos últimos 7 dias (proporcionais ao máximo da semana), e o mês. */
@Composable
internal fun CaffeineChart(summary: TrackingSummary, grow: State<Float>, active: () -> Boolean) {
    val max = summary.caffeineWeekMax
    WeekAndMonthChart(
        // As colunas são proporcionais ao máximo da semana (a linha de cima); 0 cafés = só a base.
        week = summary.caffeineWeek.map { day -> day.date to day.value?.takeIf { it > 0 && max > 0 }?.let { it.toFloat() / max } },
        month = summary.caffeineMonth.map { day -> day.value?.let { caffeineFace(it).second } },
        grow = grow,
        active = active,
        // O máximo da semana e a cara da média da semana; sem cafés (ou sem dados), não aparecem.
        maxLabel = max.takeIf { it > 0 }?.toString(),
        maxFace = summary.caffeineWeekAverage?.takeIf { max > 0 }?.let { caffeineFace(it) },
        average = summary.caffeineMonthAverage?.let { caffeineFace(it) },
    )
}

/**
 * A água (beta-3.0), com o comportamento do Restfulness: cada coluna e cada bloco mostram o nível da
 * avaliação do dia ([Hydration.level], que piora com pouca E com demasiada água), não os mL; a
 * legenda tem as cinco caras, a melhor em cima.
 */
@Composable
internal fun WaterChart(summary: TrackingSummary, grow: State<Float>, active: () -> Boolean) {
    WeekAndMonthChart(
        week = summary.waterWeek.map { day -> day.date to day.value?.let { LevelHeights[it] / BarBottom } },
        month = summary.waterMonth.map { day -> day.value?.let(::moodColor) },
        grow = grow,
        active = active,
        legend = (0 until Hydration.Levels).map(::moodFace),
        average = summary.waterMonthAverage?.let(::moodFace),
    )
}

/** O Mood: a grelha do mês com a cor do humor de cada dia. */
@Composable
internal fun MoodChart(summary: TrackingSummary, grow: State<Float>) {
    MoodGrid(
        days = summary.moodMonth,
        grow = grow,
        average = summary.moodMonthAverage?.let(::moodFace),
    )
}

// --- O que o TalkBack lê ------------------------------------------------------------------------

@Composable
internal fun restfulnessDescription(summary: TrackingSummary): String {
    val locale = rememberAppLocale()
    val labels = SleepQuality.entries.map { stringResource(it.label) }
    val notLogged = stringResource(R.string.tracking_not_logged)
    val week = stringResource(R.string.tracking_week_chart)
    val month = stringResource(R.string.tracking_month_chart)
    val title = stringResource(R.string.tracking_restfulness)
    return buildString {
        append(title).append(". ").append(week).append(": ")
        append(summary.sleepWeek.joinToString(", ") { day ->
            day.date.dayOfWeek.getDisplayName(DateTextStyle.FULL, locale) + " " + (day.value?.let { labels[it.ordinal] } ?: notLogged)
        })
        summary.sleepMonthAverage?.let { append(". ").append(month).append(", ").append(labels[it.ordinal]) }
    }
}

@Composable
internal fun caffeineDescription(summary: TrackingSummary): String {
    val locale = rememberAppLocale()
    val notLogged = stringResource(R.string.tracking_not_logged)
    val title = stringResource(R.string.tracking_caffeine)
    val week = stringResource(R.string.tracking_week_chart)
    return buildString {
        append(title).append(". ").append(week).append(": ")
        append(summary.caffeineWeek.joinToString(", ") { day ->
            day.date.dayOfWeek.getDisplayName(DateTextStyle.FULL, locale) + " " + (day.value?.toString() ?: notLogged)
        })
    }
}

@Composable
internal fun waterDescription(summary: TrackingSummary): String {
    val locale = rememberAppLocale()
    val labels = moodLevelLabels()
    val notLogged = stringResource(R.string.tracking_not_logged)
    val title = stringResource(R.string.tracking_water)
    val week = stringResource(R.string.tracking_week_chart)
    val month = stringResource(R.string.tracking_month_chart)
    // Os mL de cada dia já escritos ("1500 mL"); map é inline, por isso stringResource pode estar lá dentro.
    val amounts = summary.waterWeekMl.map { ml -> ml?.let { stringResource(R.string.feed_water_amount, it) } }
    return buildString {
        append(title).append(". ").append(week).append(": ")
        append(summary.waterWeek.mapIndexed { i, day ->
            val amount = amounts.getOrNull(i)
            day.date.dayOfWeek.getDisplayName(DateTextStyle.FULL, locale) + " " +
                (if (day.value != null && amount != null) amount + ", " + labels[day.value] else notLogged)
        }.joinToString(", "))
        summary.waterMonthAverage?.let { append(". ").append(month).append(", ").append(labels[it]) }
    }
}

@Composable
internal fun moodDescription(summary: TrackingSummary): String {
    val labels = moodLevelLabels()
    val notLogged = stringResource(R.string.tracking_not_logged)
    val title = stringResource(R.string.tracking_mood)
    val month = stringResource(R.string.tracking_month_chart)
    val average = stringResource(R.string.tracking_average)
    return buildString {
        append(title).append(". ").append(month).append(": ")
        append(summary.moodMonth.filter { it.value != null }.joinToString(", ") { "${it.date.dayOfMonth} ${labels[it.value!!]}" }.ifEmpty { notLogged })
        summary.moodMonthAverage?.let { append(". ").append(average).append(", ").append(labels[it]) }
    }
}

/** Os nomes dos cinco níveis do medidor de emoções (Great ... Bad), também os da água. */
@Composable
internal fun moodLevelLabels(): List<String> = listOf(
    stringResource(R.string.feed_feeling_level_1),
    stringResource(R.string.feed_feeling_level_2),
    stringResource(R.string.feed_feeling_level_3),
    stringResource(R.string.feed_feeling_level_4),
    stringResource(R.string.feed_feeling_level_5),
)

// --- Desenho ------------------------------------------------------------------------------------

/** Uma cara de 15 dp e o seu caminho (lido do SVG uma vez). */
private class Face(val path: Path, val color: Color)

@Composable
private fun rememberFaces(faces: List<Pair<String, Color>>): List<Face> =
    remember(faces) { faces.map { (d, color) -> Face(PathParser().parsePathString(d).toPath(), color) } }

/** A cara da média: aparece e desaparece com uma mola e muda de cor suavemente. */
private class AnimatedAverage(val path: State<Path?>, val color: State<Color>, val alpha: State<Float>)

@Composable
private fun rememberAnimatedAverage(average: Pair<String, Color>?): AnimatedAverage {
    val effects = LocalVisualEffects.current
    val alpha = animateFloatAsState(
        targetValue = if (average != null) 1f else 0f,
        animationSpec = (if (effects.animationsEnabled) CycloSprings.ChartChange else CycloSprings.Gentle).float,
        label = "inlineAverage",
    )
    val color = animateColorAsState(
        targetValue = average?.second ?: CycloColors.MoodViolet,
        animationSpec = (if (effects.animationsEnabled) CycloSprings.ChartChange else CycloSprings.Gentle).spec(),
        label = "inlineAverageColor",
    )
    // Ao desaparecer, a cara que estava fica até acabar de se apagar.
    val shown = remember { mutableStateOf<Path?>(null) }
    val pathData = average?.first
    val parsed = remember(pathData) { pathData?.let { PathParser().parsePathString(it).toPath() } }
    if (shown.value == null) shown.value = parsed
    androidx.compose.runtime.SideEffect { if (parsed != null) shown.value = parsed }
    return remember(alpha, color) { AnimatedAverage(shown, color, alpha) }
}

/**
 * A cara da média (encostada a [right]) e a linha tracejada que a liga (de [lineStart] à cara).
 */
private fun DrawScope.drawInlineAverage(average: AnimatedAverage, lineStart: Float, right: Float, u: Float, lineAlpha: Float, blend: BlendMode) {
    val faceLeft = right - FaceSize * u
    val lineEnd = faceLeft - 9f * u
    if (lineEnd > lineStart && lineAlpha > 0f) {
        // 2066:622: 2 dp, pontas redondas, traços de 4 com 4 de intervalo, a meio da altura da cara.
        drawLine(
            color = ChartLineColor,
            start = Offset(lineStart, 8f * u),
            end = Offset(lineEnd, 8f * u),
            strokeWidth = 2f * u,
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * u, 4f * u)),
            alpha = lineAlpha,
            blendMode = blend,
        )
    }
    val path = average.path.value ?: return
    drawFace(path, average.color.value, faceLeft, 0f, u, alpha = average.alpha.value)
}

/**
 * O gráfico semanal (colunas sobre os últimos 7 dias, as bases e as iniciais dos dias) e a grelha
 * mensal (blocos de 15 dp, 4 por linha, do dia 1 ao último), lado a lado.
 *
 * Desenhado para os 315 dp do Figma: num ecrã mais estreito, tudo encolhe junto (colunas, blocos e
 * espaços, ver [FigmaContent]); num mais largo, o semanal fica à esquerda e a grelha à direita. O
 * texto segue o tamanho de letra do sistema (a área cresce com ele).
 *
 * @param week a altura de cada coluna, em fração da mais alta (null = só a base).
 * @param month a cor de cada dia do mês (null = por registar, cinzento).
 * @param legend as caras da legenda (Restfulness e água), uma por nível.
 * @param maxLabel o número do máximo da semana (cafeína) e [maxFace] a cara ao lado.
 * @param average a cara da média do mês.
 */
@Composable
private fun WeekAndMonthChart(
    week: List<Pair<LocalDate, Float?>>,
    month: List<Color?>,
    grow: State<Float>,
    active: () -> Boolean,
    legend: List<Pair<String, Color>> = emptyList(),
    maxLabel: String? = null,
    maxFace: Pair<String, Color>? = null,
    average: Pair<String, Color>? = null,
) {
    val effects = LocalVisualEffects.current
    val locale = rememberAppLocale()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // As iniciais dos dias a #A3A2A7 (Cyclo 3.2.10, 2066:427 e seguintes; antes #FCFCFE).
    val dayStyle = CycloType.CardValue.copy(color = CycloColors.TextSecondary, textAlign = TextAlign.Center)
    val maxText: TextLayoutResult? = remember(maxLabel, density, measurer) {
        maxLabel?.let { measurer.measure(it, CycloType.CardValue.copy(color = MaxLabelColor)) }
    }
    val legendFaces = rememberFaces(legend)
    val maxFacePath = remember(maxFace?.first) { maxFace?.first?.let { PathParser().parsePathString(it).toPath() } }
    val inlineAverage = rememberAnimatedAverage(average)

    // As colunas e os blocos vão para os valores novos com uma mola (sem animações completas, sem ressalto).
    fun <T> spec() = (if (effects.animationsEnabled) CycloSprings.ChartChange else CycloSprings.CardCollapse).spec<T>()
    val barHeights = week.mapIndexed { i, (_, h) ->
        animateFloatAsState(h ?: 0f, spec(), label = "bar$i")
    }
    val blockLogged = month.mapIndexed { i, fill ->
        animateFloatAsState(if (fill != null) 1f else 0f, spec(), label = "logged$i")
    }
    val blockColors = month.mapIndexed { i, fill ->
        animateColorAsState(fill ?: CycloColors.MoodOkay, spec(), label = "blockColor$i")
    }
    val maxAlpha by animateFloatAsState(if (maxText != null) 1f else 0f, spec(), label = "max")
    ChartHaptics(week.map { it.second }, grow, active)

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val available = maxWidth.value
        val scale = (available / FigmaContent).coerceAtMost(1f)
        // As iniciais dos dias seguem o tamanho de letra do sistema, mas nunca ficam mais largas do que
        // a distância entre colunas (com letra grande num ecrã estreito colavam-se: "DSTQQSS"). São
        // um eixo: o TalkBack lê os valores do cartão inteiro.
        val pitchPx = with(density) { (CellPitch * scale).dp.toPx() }
        val days = week.map { it.first.dayOfWeek }
        val dayLabels: List<TextLayoutResult> = remember(days, locale, density, measurer, pitchPx) {
            val names = days.map { it.getDisplayName(DateTextStyle.NARROW, locale) }
            val natural = names.map { measurer.measure(it, dayStyle) }
            val widest = natural.maxOf { it.size.width }.toFloat()
            val room = pitchPx * DayLabelMaxShare
            if (widest <= room) {
                natural
            } else {
                val fitted = dayStyle.copy(fontSize = dayStyle.fontSize * (room / widest))
                names.map { measurer.measure(it, fitted) }
            }
        }
        val labelHeight = with(density) { (dayLabels.maxOfOrNull { it.size.height } ?: 0).toDp() }
        val chartHeight = maxOf((LabelTop * scale).dp + labelHeight, ((GridTop + GridHeight) * scale).dp)
        // A forma dos blocos faz-se uma vez por escala, e não a cada recomposição.
        val blockPath = remember(scale, density) { with(density) { (Cell * scale).dp.toPx() }.let { smoothRoundRectPath(it, it, with(density) { (6f * scale).dp.toPx() }) } }
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight)
                // Camada própria: o cartão redesenha-se no scroll (o vidro lê o que tem por trás), o gráfico não.
                .graphicsLayer()
                .drawWithCache {
                    val cellPx = (Cell * scale).dp.toPx()
                    val radiusPx = (6f * scale).dp.toPx()
                    // As colunas mudam de altura a cada fotograma da mola: o caminho reaproveita-se.
                    val barPath = Path()
                    onDrawBehind {
                        val u = scale.dp.toPx() // px por dp do Figma
                        val blend = effects.luminosity
                        val clock = grow.value
                        // As colunas, as bases e as iniciais dos dias.
                        val maxBar = BarBottom * u
                        week.forEachIndexed { i, _ ->
                            val x = i * CellPitch * u
                            val g = grown(clock, i, BarStaggerMs)
                            drawRoundRect(
                                color = CycloColors.Accent,
                                topLeft = Offset(x, BaseTop * u),
                                size = Size(cellPx, 2f * u),
                                cornerRadius = CornerRadius(1f * u),
                                alpha = g.coerceIn(0f, 1f),
                            )
                            val h = barHeights[i].value * maxBar * g
                            if (h > 0.5f) {
                                val top = BarBottom * u - h
                                barPath.rewind()
                                barPath.addSmoothRoundRect(x, top, cellPx, h, minOf(radiusPx, h / 2f))
                                drawPath(barPath, CycloColors.Accent)
                            }
                            val label = dayLabels[i]
                            drawText(
                                textLayoutResult = label,
                                topLeft = Offset(x + (cellPx - label.size.width) / 2f, LabelTop * u),
                                blendMode = blend,
                            )
                        }
                        // A legenda: uma cara por nível, à altura do topo da coluna dele.
                        legendFaces.forEachIndexed { i, face ->
                            drawFace(face.path, face.color, LegendX * u, LegendTops[i] * u, u, alpha = grown(clock, i, BarStaggerMs).coerceIn(0f, 1f))
                        }
                        // O máximo da semana e a cara da média (cafeína), na linha das colunas mais altas.
                        var lineStart = (LegendX + FaceSize + 9f) * u
                        if (maxText != null && maxAlpha > 0f) {
                            drawText(maxText, topLeft = Offset(LegendX * u, 0f), alpha = maxAlpha, blendMode = blend)
                        }
                        if (maxFacePath != null && maxFace != null) {
                            // A cara fica a 6 dp do número (Figma: "3" em 207, cara em 223), mesmo com letra grande.
                            val faceX = maxOf(CaffeineFaceX * u, LegendX * u + (maxText?.size?.width ?: 0) + 6f * u)
                            drawFace(maxFacePath, maxFace.second, faceX, 2f * u, u, alpha = maxAlpha)
                            lineStart = faceX + (FaceSize + 9f) * u
                        }
                        // A cara da média à direita, ligada à legenda (ou ao máximo).
                        val lineAlpha = if (legendFaces.isEmpty()) maxAlpha else grown(clock, 0, BarStaggerMs).coerceIn(0f, 1f)
                        drawInlineAverage(inlineAverage, lineStart, size.width, u, lineAlpha, blend)
                        // A grelha do mês: encostada à direita.
                        val gridLeft = size.width - GridWidth * u
                        val gridTop = GridTop * u
                        month.forEachIndexed { day, _ ->
                            drawBlock(
                                path = blockPath,
                                cell = cellPx,
                                left = gridLeft + (day % 4) * CellPitch * u,
                                top = gridTop + (day / 4) * CellPitch * u,
                                grow = grown(clock, day, BlockStaggerMs).coerceIn(0f, 1.2f),
                                logged = blockLogged[day].value,
                                color = blockColors[day].value,
                                blend = blend,
                            )
                        }
                    }
                },
        )
    }
}

/** Um retângulo de cantos suaves em ([x], [y]), [w] x [h], acrescentado a este caminho. */
private fun Path.addSmoothRoundRect(x: Float, y: Float, w: Float, h: Float, radius: Float) {
    addPath(smoothRoundRectPath(w, h, radius), Offset(x, y))
}

/**
 * Um bloco de um dia: o cinzento "por registar" e, por cima, a cor do registo; [logged] passa de um
 * para o outro. A crescer ([grow] de 0 a 1), sai do centro e aparece.
 */
private fun DrawScope.drawBlock(
    path: Path,
    cell: Float,
    left: Float,
    top: Float,
    grow: Float,
    logged: Float,
    color: Color,
    blend: BlendMode,
) {
    if (grow <= 0f) return
    val s = lerp(0.6f, 1f, grow.coerceAtMost(1.2f))
    val fade = grow.coerceIn(0f, 1f)
    withTransform({
        translate(left, top)
        scale(s, s, Offset(cell / 2f, cell / 2f))
    }) {
        if (logged < 1f) drawPath(path, NotLoggedColor, alpha = fade * (1f - logged), blendMode = blend)
        if (logged > 0f) drawPath(path, color, alpha = fade * logged)
    }
}

/** Uma cara de 15 dp (ícone do Figma) em ([x], [y]) px, com [u] px por dp do Figma. */
private fun DrawScope.drawFace(path: Path, color: Color, x: Float, y: Float, u: Float, alpha: Float) {
    if (alpha <= 0f) return
    withTransform({
        translate(x, y)
        scale(u, u, Offset.Zero)
    }) {
        drawPath(path, color, alpha = alpha)
    }
}

/**
 * mood-graph-montly: 13 blocos por linha, do dia 1 ao último, cada um com a cor do humor desse dia
 * ([moodColor]); por cima, a cara da média e a linha tracejada.
 */
@Composable
private fun MoodGrid(days: List<TrackedDay<Int>>, grow: State<Float>, average: Pair<String, Color>?) {
    val effects = LocalVisualEffects.current
    fun <T> spec() = (if (effects.animationsEnabled) CycloSprings.ChartChange else CycloSprings.CardCollapse).spec<T>()
    val colors = days.mapIndexed { i, day ->
        animateColorAsState(day.value?.let(::moodColor) ?: CycloColors.MoodOkay, spec(), label = "mood$i")
    }
    val logged = days.mapIndexed { i, day ->
        animateFloatAsState(if (day.value != null) 1f else 0f, spec(), label = "moodLogged$i")
    }
    val inlineAverage = rememberAnimatedAverage(average)
    val density = LocalDensity.current
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val scale = (maxWidth.value / FigmaContent).coerceAtMost(1f)
        val rows = (days.size + MoodColumns - 1) / MoodColumns
        val height = (MoodGridTop + (rows - 1) * CellPitch + Cell) * scale
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(height.dp)
                .graphicsLayer()
                .drawWithCache {
                    val cellPx = (Cell * scale).dp.toPx()
                    val path = smoothRoundRectPath(cellPx, cellPx, (6f * scale).dp.toPx())
                    onDrawBehind {
                        val u = scale.dp.toPx()
                        val gridLeft = (size.width - MoodGridWidth * u) / 2f
                        val gridTop = MoodGridTop * u
                        val clock = grow.value
                        drawInlineAverage(inlineAverage, gridLeft, gridLeft + MoodGridWidth * u, u, grown(clock, 0, BlockStaggerMs).coerceIn(0f, 1f), effects.luminosity)
                        days.forEachIndexed { i, _ ->
                            drawBlock(
                                path = path,
                                cell = cellPx,
                                left = gridLeft + (i % MoodColumns) * MoodColumnPitch * u,
                                top = gridTop + (i / MoodColumns) * CellPitch * u,
                                grow = grown(clock, i, BlockStaggerMs).coerceIn(0f, 1.2f),
                                logged = logged[i].value,
                                color = colors[i].value,
                                blend = effects.luminosity,
                            )
                        }
                    }
                },
        )
    }
}
