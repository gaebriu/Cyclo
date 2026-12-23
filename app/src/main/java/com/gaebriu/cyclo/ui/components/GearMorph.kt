package com.gaebriu.cyclo.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.util.lerp
import com.gaebriu.cyclo.ui.icons.CycloAppIconPaths
import com.gaebriu.cyclo.ui.theme.smoothStep
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** Os braços do X (close, grelha de 24): do centro à ponta do traço, e meia espessura. */
private const val CrossArm = 7.92f
private const val CrossHalf = GlyphStroke / 2f

/** O furo da roda dentada (grelha de 24). */
private const val GearHole = 3.5f

/** Quantos pontos tem o contorno: os dentes ficam redondos ao tamanho do ícone. */
private const val OutlinePoints = 180

/** Quanto a roda roda até ser um X. */
private const val GearTurn = 90f

/** Quanto a roda roda com o botão carregado (meio dente), no sentido em que depois vai para o X. */
internal const val GearPressTurn = 22f

/** A distância do centro ao contorno do X na direção [angle] (radianos). */
internal fun crossRadius(angle: Float): Float {
    // Os dois braços são iguais, a 45 graus: conta o que chega mais longe.
    fun arm(phi: Float): Float {
        val c = abs(cos(phi))
        val s = abs(sin(phi))
        val side = if (s < 1e-4f) Float.MAX_VALUE else CrossHalf / s
        if (side * c <= CrossArm) return side
        return CrossArm * c + sqrt((CrossHalf * CrossHalf - CrossArm * CrossArm * s * s).coerceAtLeast(0f))
    }
    return maxOf(arm(angle - PI.toFloat() / 4f), arm(angle + PI.toFloat() / 4f))
}

/**
 * A roda dentada a transformar-se num X: as duas formas são o contorno à volta do mesmo centro, por
 * isso cada ponto só muda de distância. Os dentes recolhem, o furo fecha e saem os quatro braços.
 */
class GearMorph {
    private val gear = gearOutline()
    private val path = Path()

    /** [t] de 0 (a roda) a 1 (o X), na grelha de 24 (escalar por fora). */
    fun draw(scope: DrawScope, t: Float, color: Color) {
        path.rewind()
        path.fillType = PathFillType.EvenOdd
        val turn = GearTurn * t / 360f * OutlinePoints
        for (i in 0 until OutlinePoints) {
            val angle = i * 2f * PI.toFloat() / OutlinePoints
            // A roda chega rodada; o X não roda.
            val from = (i - turn + OutlinePoints * 2) % OutlinePoints
            val a = from.toInt()
            val r = lerp(lerp(gear[a], gear[(a + 1) % OutlinePoints], from - a), crossRadius(angle), t)
            val x = 12f + r * cos(angle)
            val y = 12f + r * sin(angle)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        val hole = GearHole * (1f - smoothStep(t, 0f, 0.45f))
        if (hole > 0.05f) path.addOval(androidx.compose.ui.geometry.Rect(Offset(12f, 12f), hole))
        scope.drawPath(path, color)
    }

    private fun gearOutline(): FloatArray {
        // O contorno de fora é o primeiro do desenho do Figma; o segundo é o furo.
        val outer = PathParser().parsePathString(CycloAppIconPaths.SettingsLarge.substringBefore('Z') + "Z").toPath()
        val measure = PathMeasure().apply { setPath(outer, true) }
        val radii = FloatArray(OutlinePoints)
        val samples = OutlinePoints * 8
        for (i in 0 until samples) {
            val p = measure.getPosition(measure.length * i / samples)
            val angle = atan2(p.y - 12f, p.x - 12f)
            val slot = ((angle / (2f * PI.toFloat()) * OutlinePoints).let { if (it < 0f) it + OutlinePoints else it }).toInt() % OutlinePoints
            radii[slot] = maxOf(radii[slot], hypot(p.x - 12f, p.y - 12f))
        }
        // Uma direção sem amostras fica com a da vizinha.
        for (i in 0 until OutlinePoints) if (radii[i] == 0f) radii[i] = radii[(i + OutlinePoints - 1) % OutlinePoints]
        return radii
    }
}
