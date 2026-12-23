package com.gaebriu.cyclo.ui.main

import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.geometry.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.theme.CycloSprings
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Uma cara do Cyclo a mudar de expressão (3.4): o disco e os olhos são os mesmos em todas, e é a boca
 * que muda de forma, do riso aberto ao sorriso, à linha e ao arco triste, com a cor a acompanhar.
 *
 * Quem manda é a posição entre os níveis (0 o melhor ... 4 o pior, ver [moodFace]):
 * - [position] dada (a barra das emoções): segue a bola, com o dedo e a mola dela, fotograma a fotograma;
 * - sem ela (cafeína e água): uma mola leva-a ao [level], a passar pelas expressões do meio.
 *
 * Quando o [level] muda, a cara reage com o sentido da mudança: a melhorar ergue-se (sobe 2 dp, inclina
 * 9° para trás e estica um nadinha na altura); a piorar descai. Largura e altura em molas desfasadas,
 * como o gel dos botões. Sem animações completas, uma expressão funde-se na outra e a cara não reage.
 */
@Composable
fun AnimatedFace(level: Int, modifier: Modifier = Modifier, size: Dp = 15.dp, position: (() -> Float)? = null) {
    val effects = LocalVisualEffects.current
    var lastLevel by remember { mutableIntStateOf(level) }
    val tilt = remember { Animatable(0f) }
    val lift = remember { Animatable(0f) }
    val stretchX = remember { Animatable(1f) }
    val stretchY = remember { Animatable(1f) }
    val settled = animateFloatAsState(
        targetValue = level.toFloat(),
        animationSpec = (if (effects.animationsEnabled) CycloSprings.FaceChange else CycloSprings.Gentle).float,
        label = "face",
    )
    val shape = remember { Path() }

    LaunchedEffect(level) {
        val direction = (lastLevel - level).coerceIn(-1, 1) // 1 = melhorou
        lastLevel = level
        if (!effects.animationsEnabled || direction == 0) return@LaunchedEffect
        coroutineScope {
            // Impulsos: cada canal parte do repouso com uma velocidade e volta a ele (um só gesto).
            launch { tilt.animateTo(0f, CycloSprings.FaceTilt.float, initialVelocity = tilt.velocity - direction * FaceTiltVelocity) }
            launch { lift.animateTo(0f, CycloSprings.FaceTilt.float, initialVelocity = lift.velocity - direction * FaceLiftVelocity) }
            launch { stretchY.animateTo(1f, CycloSprings.IconDeformY.float, initialVelocity = stretchY.velocity + direction * FaceStretchVelocity) }
            launch { stretchX.animateTo(1f, CycloSprings.IconDeformX.float, initialVelocity = stretchX.velocity - direction * FaceStretchVelocity * 0.6f) }
        }
    }

    Canvas(modifier = modifier.size(size)) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val at = (position?.invoke() ?: settled.value).coerceIn(0f, 4f)
        val from = at.toInt().coerceAtMost(3)
        if (!effects.animationsEnabled && at != from.toFloat()) {
            crossfadeFaces(shape, from, at - from)
            return@Canvas
        }
        FaceShapes.build(shape, from, at - from)
        val rise = lift.value.dp.toPx()
        val pxPerDp = density
        withTransform({
            translate(top = rise)
            rotate(tilt.value, center)
            scale(stretchX.value, stretchY.value, center)
            scale(pxPerDp, pxPerDp, Offset.Zero)
        }) {
            drawPath(shape, lerp(moodColor(from), moodColor(from + 1), at - from))
        }
    }
}

/** As duas expressões no mesmo sítio, a [t] do fundido. Somam-se numa camada: o disco não clareia a meio. */
private fun DrawScope.crossfadeFaces(shape: Path, from: Int, t: Float) {
    drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), Paint()) }
    scale(density, density, Offset.Zero) {
        FaceShapes.build(shape, from, 0f)
        drawPath(shape, moodColor(from), alpha = 1f - t)
        FaceShapes.build(shape, from, 1f)
        drawPath(shape, moodColor(from + 1), alpha = t, blendMode = BlendMode.Plus)
    }
    drawIntoCanvas { it.restore() }
}

/**
 * As caras do Figma (15 x 15) separadas no que é igual (o disco e os olhos) e na boca de cada nível. As
 * bocas têm todas o mesmo número de pontos, do canto esquerdo ao direito por cima e de volta por baixo,
 * por isso passar de uma a outra é levar cada ponto ao seu par.
 */
private object FaceShapes {
    private val body = Path()
    private val mouths: List<FloatArray>

    init {
        val parts = (0..4).map { level ->
            moodFace(level).first.split("Z").filter { it.isNotBlank() }.map { PathParser().parsePathString(it + "Z").toPath() }
        }
        // A boca é o único contorno que começa abaixo dos olhos.
        parts[0].filter { it.getBounds().top < MouthTop }.forEach { body.addPath(it) }
        mouths = parts.map { outline(it.first { part -> part.getBounds().top > MouthTop }) }
    }

    /** O contorno de [mouth] em pontos x, y: [MouthPoints] por cima e outros tantos por baixo. */
    private fun outline(mouth: Path): FloatArray {
        val measure = PathMeasure().apply { setPath(mouth, true) }
        val length = measure.length
        val around = List(ScanPoints) { it * length / ScanPoints }
        val left = around.minBy { measure.getPosition(it).x }
        val right = around.maxBy { measure.getPosition(it).x }
        fun half(from: Float, travel: Float) = List(MouthPoints) { i ->
            measure.getPosition((from + travel * i / (MouthPoints - 1)).mod(length))
        }
        val ahead = (right - left).mod(length)
        val one = half(left, ahead)
        val other = half(left, ahead - length)
        val oneIsTop = one.sumOf { it.y.toDouble() } < other.sumOf { it.y.toDouble() }
        val points = if (oneIsTop) one + other.asReversed() else other + one.asReversed()
        return FloatArray(points.size * 2) { if (it % 2 == 0) points[it / 2].x else points[it / 2].y }
    }

    /** A cara a [t] do caminho entre o nível [from] e o seguinte, em [out]. */
    fun build(out: Path, from: Int, t: Float) {
        val a = mouths[from]
        val b = mouths[from + 1]
        out.rewind()
        out.fillType = PathFillType.EvenOdd // a boca e os olhos são buracos no disco
        out.addPath(body)
        out.moveTo(lerp(a[0], b[0], t), lerp(a[1], b[1], t))
        for (i in 2 until a.size step 2) out.lineTo(lerp(a[i], b[i], t), lerp(a[i + 1], b[i + 1], t))
        out.close()
    }

    private const val MouthTop = 8f
    private const val MouthPoints = 24
    private const val ScanPoints = 120
}

/** Os impulsos da reação: graus/s, dp/s e fração/s (a melhorar; a piorar, ao contrário). */
private const val FaceTiltVelocity = 120f
private const val FaceLiftVelocity = 22f
private const val FaceStretchVelocity = 0.9f
