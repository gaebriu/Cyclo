package com.gaebriu.cyclo.ui.components

import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.gaebriu.cyclo.ui.icons.CycloAppIconPaths
import com.gaebriu.cyclo.ui.theme.CycloColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Um ícone feito de três traços de pontas redondas (grelha de 24): é assim que uma seta passa a visto
 * ou um X a seta, com os mesmos traços a mudar de sítio. [path] é o desenho exato do Figma, que se
 * usa com o ícone parado.
 *
 * @param strokes x1, y1, x2, y2 de cada traço. O mesmo índice é o mesmo traço nos dois ícones, por
 *        isso o X existe em duas ordens ([CloseToDown], [CloseToBack]), iguais à vista.
 * @param points para onde aponta a seta (0 nos outros): é para onde ela se adianta ([withPressGesture]).
 */
class MorphGlyph(val path: String, val strokes: FloatArray, val points: Offset = Offset.Zero)

object MorphGlyphs {
    /** arrow_upward: haste, ponta esquerda e ponta direita. */
    val Up = MorphGlyph(CycloAppIconPaths.ArrowUpward, floatArrayOf(12f, 19.16f, 12f, 5.4f, 12f, 5.4f, 5.39f, 12.02f, 12f, 5.4f, 18.61f, 12.02f), points = Offset(0f, -1f))
    val Down = MorphGlyph(CycloAppIconPaths.ArrowDownward, floatArrayOf(12f, 4.84f, 12f, 18.6f, 12f, 18.6f, 5.39f, 11.98f, 12f, 18.6f, 18.61f, 11.98f), points = Offset(0f, 1f))
    val Back = MorphGlyph(CycloAppIconPaths.ArrowBack, floatArrayOf(19.16f, 12f, 5.4f, 12f, 5.4f, 12f, 12.02f, 5.39f, 5.4f, 12f, 12.02f, 18.61f), points = Offset(-1f, 0f))

    /** check: a haste da seta deita-se no braço comprido e a ponta esquerda desce para o curto. */
    val Check = MorphGlyph(CycloAppIconPaths.CheckLarge, floatArrayOf(9.55f, 16.58f, 18.71f, 7.39f, 9.55f, 16.58f, 5.27f, 12.28f, 18.71f, 7.39f, 18.71f, 7.39f))

    /** add: a barra de cima a baixo é a haste da seta; a outra abre-se ao meio e dá as duas pontas. */
    val Plus = MorphGlyph(CycloAppIconPaths.AddLarge, floatArrayOf(12f, 18.16f, 12f, 5.84f, 12f, 12f, 5.84f, 12f, 12f, 12f, 18.16f, 12f))

    /** close: um braço é a haste; o outro abre-se ao meio e dá as duas pontas da seta. */
    val CloseToDown = MorphGlyph(CycloAppIconPaths.CloseLarge, floatArrayOf(6.4f, 6.4f, 17.6f, 17.6f, 12f, 12f, 6.4f, 17.6f, 12f, 12f, 17.6f, 6.4f))
    val CloseToBack = MorphGlyph(CycloAppIconPaths.CloseLarge, floatArrayOf(17.6f, 17.6f, 6.4f, 6.4f, 12f, 12f, 17.6f, 6.4f, 12f, 12f, 6.4f, 17.6f))
}

/**
 * O gesto do ícone enquanto o botão está carregado ([press], de 0 a 1, com o ressalto do gel): a seta
 * adianta-se um pouco para onde aponta ([points]) e os outros (o X, o visto, o "+") recolhem-se.
 */
internal inline fun DrawScope.withPressGesture(press: Float, points: Offset, block: DrawScope.() -> Unit) {
    val gather = 1f - PressGather * press * (1f - points.getDistance().coerceAtMost(1f))
    val reach = PressReach.toPx() * press
    withTransform({
        translate(points.x * reach, points.y * reach)
        scale(gather, gather)
    }, block)
}

internal const val PressGather = 0.14f
internal val PressReach = 2.5.dp

/** A espessura dos traços na grelha de 24. */
internal const val GlyphStroke = 2.65f

/** Os traços a meio caminho ([t]) entre [from] e [to], em [out]. */
internal fun lerpStrokes(from: FloatArray, to: FloatArray, t: Float, out: FloatArray) {
    for (i in out.indices) out[i] = lerp(from[i], to[i], t)
}

/** O "+" a rodar até ser o X ([t] = 1), em [out]: os braços crescem até ao tamanho dos do X do Figma. */
internal fun plusToClose(t: Float, out: FloatArray) {
    val angle = t * PI.toFloat() / 4f
    val length = lerp(1f, CloseArm / PlusArm, t)
    val c = cos(angle) * length
    val s = sin(angle) * length
    for (i in out.indices step 2) {
        val x = MorphGlyphs.Plus.strokes[i] - 12f
        val y = MorphGlyphs.Plus.strokes[i + 1] - 12f
        out[i] = 12f + x * c - y * s
        out[i + 1] = 12f + x * s + y * c
    }
}

/** Do centro à ponta de cada braço do "+" e do X. */
private const val PlusArm = 6.16f
private const val CloseArm = 7.92f

/** O ícone do "+" da barra: X enquanto o menu dele está aberto. */
@Composable
fun PlusToCloseIcon(progress: () -> Float, press: PressState) {
    if (!LocalVisualEffects.current.animationsEnabled) {
        MorphIcon(MorphGlyphs.Plus, MorphGlyphs.CloseToDown, progress, press)
        return
    }
    val strokes = remember { FloatArray(12) }
    Canvas(Modifier.size(24.dp)) {
        plusToClose(progress(), strokes)
        withPressGesture(press.amount, Offset.Zero) {
            scale(density, density, Offset.Zero) { drawGlyph(strokes, strokes, 0f, CycloColors.TextPrimary) }
        }
    }
}

/**
 * O microfone (grelha de 24) a [t] do caminho até ao X: a cápsula afina e deita-se num braço, o arco que
 * a segura endireita-se no outro, e o pé recolhe-se no meio. [path] é só para reutilizar.
 */
internal fun DrawScope.drawMicToClose(t: Float, color: Color, path: Path) {
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float) =
        drawLine(color, Offset(x1, y1), Offset(x2, y2), width, StrokeCap.Round)
    line(lerp(12f, 6.4f, t), lerp(5.21f, 6.4f, t), lerp(12f, 17.6f, t), lerp(11.11f, 17.6f, t), lerp(7.07f, GlyphStroke, t))
    line(12f, lerp(17.6f, 12f, t), 12f, lerp(20.65f, 12f, t), lerp(2.42f, GlyphStroke, t))
    path.rewind()
    path.moveTo(lerp(5.48f, 6.4f, t), lerp(12.33f, 17.6f, t))
    path.cubicTo(
        lerp(6.7f, 10.13f, t), lerp(19.35f, 13.87f, t),
        lerp(17.3f, 13.87f, t), lerp(19.35f, 10.13f, t),
        lerp(18.52f, 17.6f, t), lerp(12.33f, 6.4f, t),
    )
    drawPath(path, color, style = Stroke(lerp(2.42f, GlyphStroke, t), cap = StrokeCap.Round))
}

/**
 * O triângulo do "play" aberto ao meio: cada metade estreita até ser uma das barras da pausa. Os quatro
 * cantos (x, y) de cada metade e das barras, na grelha de 15, por dentro do arredondado das pontas.
 */
private val PlayHalves = floatArrayOf(
    5.53f, 4.1f, 8.2f, 5.8f, 8.2f, 9.2f, 5.53f, 10.9f,
    8.2f, 5.8f, 10.88f, 7.5f, 10.88f, 7.5f, 8.2f, 9.2f,
)
private val PauseBars = floatArrayOf(
    4.735f, 4.2425f, 4.735f, 4.2425f, 4.735f, 10.7575f, 4.735f, 10.7575f,
    10.265f, 4.2425f, 10.265f, 4.2425f, 10.265f, 10.7575f, 10.265f, 10.7575f,
)

/** A espessura do arredondado: a do canto do "play" e a largura das barras. */
private const val PlayCorner = 1.656f
private const val PauseWidth = 3.3125f

/** O ícone de 15 dp de ligar (0, "play") e desligar (1, pausa) uma rotina. */
@Composable
fun PlayPauseIcon(progress: () -> Float, tint: Color = CycloColors.TextPrimary) {
    val play = remember { PathParser().parsePathString(CycloAppIconPaths.Play).toPath() }
    val pause = remember { PathParser().parsePathString(CycloAppIconPaths.Pause).toPath() }
    val between = remember { Path() }
    val morphs = LocalVisualEffects.current.animationsEnabled
    Canvas(Modifier.size(15.dp)) {
        val t = progress().coerceIn(0f, 1f)
        scale(density, density, Offset.Zero) {
            when {
                t == 0f -> drawPath(play, tint)
                t == 1f -> drawPath(pause, tint)
                !morphs -> crossfadePaths(play, pause, t, tint)
                else -> {
                    between.rewind()
                    for (i in PlayHalves.indices step 2) {
                        val x = lerp(PlayHalves[i], PauseBars[i], t)
                        val y = lerp(PlayHalves[i + 1], PauseBars[i + 1], t)
                        if (i % 8 == 0) between.moveTo(x, y) else between.lineTo(x, y)
                        if (i % 8 == 6) between.close()
                    }
                    drawPath(between, tint)
                    drawPath(between, tint, style = Stroke(lerp(PlayCorner, PauseWidth, t), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}

/** Sem animações completas, um desenho dá lugar ao outro no mesmo sítio, sem os traços se mexerem. */
internal fun DrawScope.crossfadePaths(from: Path, to: Path, t: Float, tint: Color) {
    drawPath(from, tint, alpha = 1f - t)
    drawPath(to, tint, alpha = t)
}

/** Os traços a meio caminho ([t]) entre dois ícones; as unidades são as da grelha (escalar por fora). */
internal fun DrawScope.drawGlyph(from: FloatArray, to: FloatArray, t: Float, color: Color, stroke: Float = GlyphStroke) {
    for (i in 0 until 12 step 4) {
        drawLine(
            color = color,
            start = Offset(lerp(from[i], to[i], t), lerp(from[i + 1], to[i + 1], t)),
            end = Offset(lerp(from[i + 2], to[i + 2], t), lerp(from[i + 3], to[i + 3], t)),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Um ícone de 24 dp que se transforma noutro com [progress] (0 = [from], 1 = [to]), lido só ao
 * desenhar: segue o dedo e a mola de quem o usa, sem recompor nada. [press] é o gel do botão dele.
 */
@Composable
fun MorphIcon(from: MorphGlyph, to: MorphGlyph, progress: () -> Float, press: PressState, modifier: Modifier = Modifier, tint: Color = CycloColors.TextPrimary) {
    val start = remember(from) { PathParser().parsePathString(from.path).toPath() }
    val end = remember(to) { PathParser().parsePathString(to.path).toPath() }
    val morphs = LocalVisualEffects.current.animationsEnabled
    Canvas(modifier.size(24.dp)) {
        val t = progress().coerceIn(0f, 1f)
        withPressGesture(press.amount, lerp(from.points, to.points, t)) {
            scale(density, density, Offset.Zero) {
                when {
                    t == 0f -> drawPath(start, tint)
                    t == 1f -> drawPath(end, tint)
                    !morphs -> crossfadePaths(start, end, t, tint)
                    else -> drawGlyph(from.strokes, to.strokes, t, tint)
                }
            }
        }
    }
}
