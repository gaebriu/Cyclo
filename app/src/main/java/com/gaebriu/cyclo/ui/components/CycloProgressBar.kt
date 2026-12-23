package com.gaebriu.cyclo.ui.components

import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.sqrt
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.collectLatest
import com.gaebriu.cyclo.ui.theme.smoothStep
import com.gaebriu.cyclo.ui.theme.CycloSprings
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import androidx.compose.ui.util.lerp
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.Path
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gaebriu.cyclo.ui.theme.CycloColors

/**
 * A barra de progresso das Introduction e do editor (progress-bar, redesign 3.4): 15 dp de altura, a
 * parte feita em #4A3C99, 6 dp de espaço e o que falta em #101011, com a bola de 9 dp do fim sempre
 * no mesmo sítio (3 dp da ponta).
 *
 * Perto do fim, a parte feita e a bola juntam-se como duas gotas ([drawNeck]) e, a 100 %, a barra
 * absorve-a: a ponta incha um nadinha e assenta. A voltar, a bola solta-se da mesma forma.
 *
 * @param progress de 0 a 1, lido só ao desenhar: animar o valor não recompõe nada.
 * @param open quanto a barra está aberta: 0 não existe, a meio é uma bola ao centro, 1 a barra toda.
 *        Sem animações completas, é a opacidade da barra toda.
 */
@Composable
fun CycloProgressBar(
    progress: () -> Float,
    description: String,
    modifier: Modifier = Modifier,
    open: () -> Float = { 1f },
) {
    val effects = LocalVisualEffects.current
    // O impulso de engolir ou soltar a bola (fração do raio; 0 em repouso).
    val gulp = remember { Animatable(0f) }
    val latestProgress by rememberUpdatedState(progress)
    LaunchedEffect(effects.animationsEnabled) {
        if (!effects.animationsEnabled) return@LaunchedEffect
        snapshotFlow { latestProgress() >= AbsorbedAt }.drop(1).collectLatest {
            gulp.animateTo(0f, CycloSprings.PopIn.float, initialVelocity = GulpVelocity)
        }
    }
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(ProgressBarHeight)
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(progress().coerceIn(0f, 1f), 0f..1f)
            }
            .then(if (effects.animationsEnabled) Modifier else Modifier.graphicsLayer { alpha = open().coerceIn(0f, 1f) })
            .drawBehind {
                if (!effects.animationsEnabled) {
                    drawBar(size.width, size.height, progress().coerceIn(0f, 1f), 0f)
                    return@drawBehind
                }
                val o = open().coerceIn(0f, 1f)
                if (o <= 0f) return@drawBehind
                val h = size.height
                // Nasce ao centro: primeiro uma bola, que depois se abre até às margens.
                val seed = smoothStep(o, 0f, BarSeed)
                val width = lerp(h, size.width, smoothStep(o, BarSeed * 0.6f, 1f))
                translate(left = (size.width - width) / 2f) {
                    scale(seed, seed, Offset(width / 2f, h / 2f)) { drawBar(width, h, progress().coerceIn(0f, 1f), gulp.value) }
                }
            },
    )
}

private fun DrawScope.drawBar(width: Float, h: Float, progress: Float, gulp: Float) {
    val radius = CornerRadius(h / 2f)
    val done = (width * progress).coerceAtLeast(h)
    val trackStart = done + BarGap.toPx()
    if (trackStart < width) {
        // Perto do fim, a pista não fica mais estreita do que um círculo: a parte feita tapa-a.
        val left = trackStart.coerceAtMost(width - h)
        clipRect(left = trackStart) {
            drawRoundRect(CycloColors.GlassFill, Offset(left, 0f), Size(width - left, h), radius)
        }
    }
    val absorbed = progress >= AbsorbedAt
    val y = h / 2f
    val tip = Offset(done - y, y)
    val ball = Offset(width - BallInset.toPx() - BallSize.toPx() / 2f, y)
    val ballRadius = BallSize.toPx() / 2f * (if (absorbed) 1f else 1f + gulp)
    drawNeck(tip, y, ball, ballRadius, NeckReach.toPx())
    drawCircle(CycloColors.Accent, ballRadius, ball)
    drawRoundRect(CycloColors.Accent, Offset.Zero, Size(done, h), radius)
    if (absorbed && gulp != 0f) drawCircle(CycloColors.Accent, y * (1f + gulp), tip)
}

/**
 * O pescoço entre a ponta da barra ([a]) e a bola ([b]), como duas gotas a juntarem-se: aparece fino
 * quando o espaço entre elas é menor do que [reach] e engrossa até serem uma só forma.
 */
private fun DrawScope.drawNeck(a: Offset, ra: Float, b: Offset, rb: Float, reach: Float) {
    val gap = (b.x - rb) - (a.x + ra)
    if (gap >= reach || b.x <= a.x) return
    val join = 1f - (gap / reach).coerceIn(0f, 1f)
    // Onde o pescoço nasce em cada círculo e a cintura a meio.
    val ya = ra * lerp(0.35f, 0.95f, join)
    val yb = rb * lerp(0.35f, 0.95f, join)
    val xa = a.x + sqrt(ra * ra - ya * ya)
    val xb = b.x - sqrt(rb * rb - yb * yb)
    if (xb <= xa) return
    val waist = minOf(ya, yb) * join
    val middle = (xa + xb) / 2f
    val neck = Path().apply {
        moveTo(xa, a.y - ya)
        quadraticTo(middle, a.y - waist, xb, b.y - yb)
        lineTo(xb, b.y + yb)
        quadraticTo(middle, a.y + waist, xa, a.y + ya)
        close()
    }
    drawPath(neck, CycloColors.Accent)
}

val ProgressBarHeight = 15.dp
private val BarGap = 6.dp
private val BallSize = 9.dp
private val BallInset = 3.dp

/** A que distância a ponta e a bola começam a juntar-se. */
private val NeckReach = 9.dp

/** A partir daqui a bola já está dentro da barra. */
private const val AbsorbedAt = 0.985f

/** A força do impulso ao engolir ou soltar a bola. */
private const val GulpVelocity = 5f

/** A parte da abertura em que a barra ainda é só uma bola. */
private const val BarSeed = 0.35f
