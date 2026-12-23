package com.gaebriu.cyclo.ui.components

import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathSegment
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.gaebriu.cyclo.ui.theme.GoogleSans

/**
 * Texto que passa de Medium a Bold (e volta) a engrossar o próprio traço. Os dois ficheiros da Google
 * Sans têm os mesmos pontos em cada letra: a meio da animação desenham-se os contornos interpolados, e
 * parado é um texto normal. Sem animações completas, um peso funde-se no outro.
 *
 * @param bold o estado para onde o texto vai (decide a medida e as linhas).
 * @param weight 0 = Medium, 1 = Bold; lido só no desenho.
 */
@Composable
fun WeightMorphText(
    text: String,
    bold: Boolean,
    weight: () -> Float,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: () -> Color = { style.color },
) {
    val fonts = LocalFontFamilyResolver.current
    val morphs = LocalVisualEffects.current.animationsEnabled
    var lines by remember { mutableStateOf<TextLayoutResult?>(null) }
    BasicText(
        text = text,
        style = style.copy(fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium),
        color = ColorProducer { color() },
        onTextLayout = { lines = it },
        modifier = modifier.drawWithCache {
            val outlines by lazy(LazyThreadSafetyMode.NONE) {
                lines?.let { result ->
                    fun of(fontWeight: FontWeight) = outlinesOf(
                        result,
                        fonts.resolve(GoogleSans, fontWeight).value as Typeface,
                        style.fontSize.toPx(),
                        centered = style.textAlign == TextAlign.Center,
                    )
                    WeightOutlines(of(FontWeight.Medium), of(FontWeight.Bold))
                }
            }
            onDrawWithContent {
                val t = weight().coerceIn(0f, 1f)
                val still = t == (if (bold) 1f else 0f)
                if (!morphs && !still && outlines?.at(0f) != null) {
                    outlines?.at(0f)?.let { drawPath(it, color(), alpha = 1f - t) }
                    outlines?.at(1f)?.let { drawPath(it, color(), alpha = t) }
                    return@onDrawWithContent
                }
                val path = if (still) null else outlines?.at(t)
                if (path == null) drawContent() else drawPath(path, color())
            }
        },
    )
}

/** Os contornos do texto num peso, com as linhas e as linhas de base de [result]. */
private fun outlinesOf(result: TextLayoutResult, typeface: Typeface, size: Float, centered: Boolean): List<PathSegment> {
    // As mesmas opções com que o Compose desenha o texto, para as letras caírem no mesmo sítio.
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textSize = size }
    val text = result.layoutInput.text.text
    val all = android.graphics.Path()
    val line = android.graphics.Path()
    for (i in 0 until result.lineCount) {
        val start = result.getLineStart(i)
        val end = result.getLineEnd(i, visibleEnd = true)
        val x = if (centered) (result.size.width - paint.measureText(text, start, end)) / 2f else result.getLineLeft(i)
        paint.getTextPath(text, start, end, x, result.getLineBaseline(i), line)
        all.addPath(line)
    }
    return buildList { for (segment in all.asComposePath()) add(segment) }
}

private class WeightOutlines(private val medium: List<PathSegment>, private val bold: List<PathSegment>) {
    private val path = Path()

    // Uma letra que venha de outra fonte pode não ter os mesmos pontos: aí o peso muda sem morph.
    private val matches = medium.size == bold.size && medium.indices.all { medium[it].type == bold[it].type }

    fun at(t: Float): Path? {
        if (!matches) return null
        path.rewind()
        for (i in medium.indices) {
            val a = medium[i].points
            val b = bold[i].points
            fun p(n: Int) = a[n] + (b[n] - a[n]) * t
            when (medium[i].type) {
                PathSegment.Type.Move -> path.moveTo(p(0), p(1))
                PathSegment.Type.Line -> path.lineTo(p(2), p(3))
                PathSegment.Type.Quadratic -> path.quadraticTo(p(2), p(3), p(4), p(5))
                PathSegment.Type.Cubic -> path.cubicTo(p(2), p(3), p(4), p(5), p(6), p(7))
                PathSegment.Type.Close -> path.close()
                else -> Unit
            }
        }
        return path
    }
}
