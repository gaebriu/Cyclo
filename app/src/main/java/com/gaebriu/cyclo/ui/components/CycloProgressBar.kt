package com.gaebriu.cyclo.ui.components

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
 * no mesmo sítio (3 dp da ponta). A 100 % a parte feita ocupa tudo e absorve a bola.
 *
 * @param progress de 0 a 1. É lido só ao desenhar, por isso animar o valor não recompõe nada.
 */
@Composable
fun CycloProgressBar(progress: () -> Float, description: String, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(ProgressBarHeight)
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(progress().coerceIn(0f, 1f), 0f..1f)
            }
            .drawBehind {
                val h = size.height
                val radius = CornerRadius(h / 2f)
                val done = (size.width * progress().coerceIn(0f, 1f)).coerceAtLeast(h)
                val trackStart = done + BarGap.toPx()
                if (trackStart < size.width) {
                    // Perto do fim, a pista não fica mais estreita do que um círculo: a parte feita tapa-a.
                    val left = trackStart.coerceAtMost(size.width - h)
                    clipRect(left = trackStart) {
                        drawRoundRect(CycloColors.GlassFill, Offset(left, 0f), Size(size.width - left, h), radius)
                    }
                }
                drawCircle(CycloColors.Accent, BallSize.toPx() / 2f, Offset(size.width - BallInset.toPx() - BallSize.toPx() / 2f, h / 2f))
                drawRoundRect(CycloColors.Accent, Offset.Zero, Size(done, h), radius)
            },
    )
}

val ProgressBarHeight = 15.dp
private val BarGap = 6.dp
private val BallSize = 9.dp
private val BallInset = 3.dp

