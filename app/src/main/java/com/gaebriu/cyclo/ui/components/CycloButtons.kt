package com.gaebriu.cyclo.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloType

/**
 * Botão principal roxo: o done-b do Figma (Cyclo 3.2.5; Introduction 6 6092:50, menus e prompts):
 * #4A3C99 liso, 48 dp de altura, raio 15 com o corner smoothing de 60 %, texto Google Sans Bold 15
 * ao centro. Sem contorno nem sombra interior (saíram do Figma na 3.2.5). A largura é a de quem o
 * usa: 315 dp nos menus e prompts (margens de 15 num cartão de 345) e no Introduction 6 / editor
 * (margens de 39 num ecrã de 393).
 */
@Composable
fun CycloPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            // Os 48 dp do Figma; com letra grande o texto pode passar a duas linhas e o botão cresce.
            .heightIn(min = CycloDimens.InputHeight)
            // O toque (zoom out + háptico) vem ANTES de desenhar, para o desenho também encolher.
            .cycloPressable(onClick = onClick, enabled = enabled)
            .drawWithCache {
                val shape = smoothRoundRectPath(size.width, size.height, CycloDimens.InputRadius.toPx())
                onDrawBehind { drawPath(shape, CycloColors.Accent) }
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text = text, style = CycloType.Button)
    }
}

/**
 * Botão secundário (Cyclo 3.2.9): export-data-b do action-menu-big (94:136) e o "Add widget" da
 * Introduction 5 (8008:138). #A3A2A7 a 15 % ([luminosity]: Luminosity no restauro, normal na
 * Introduction 5) e contorno de 2 dp por dentro, em gradiente de cima para baixo #313233 a 24 %,
 * 9 % e 24 %. 48 dp de altura, raio 15; texto Google Sans Bold 15 ao centro ou à esquerda (15 dp).
 */
@Composable
fun CycloSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    centered: Boolean = true,
    luminosity: Boolean = true,
) {
    val blend = if (luminosity) com.gaebriu.cyclo.ui.effects.LocalVisualEffects.current.luminosity else androidx.compose.ui.graphics.BlendMode.SrcOver
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = CycloDimens.InputHeight)
            .cycloPressable(onClick = onClick)
            .drawWithCache {
                val radius = CycloDimens.InputRadius.toPx()
                val shape = smoothRoundRectPath(size.width, size.height, radius)
                val stroke = 2.dp.toPx()
                // Contorno por dentro: o mesmo caminho encolhido meio traço.
                val edge = smoothRoundRectPath(size.width - stroke, size.height - stroke, radius - stroke / 2)
                val edgeBrush = Brush.verticalGradient(
                    0f to CycloColors.GlassBorder.copy(alpha = 0.24f),
                    0.5f to CycloColors.GlassBorder.copy(alpha = 0.09f),
                    1f to CycloColors.GlassBorder.copy(alpha = 0.24f),
                )
                onDrawBehind {
                    drawPath(shape, CycloColors.TextSecondary.copy(alpha = 0.15f), blendMode = blend)
                    translate(stroke / 2, stroke / 2) { drawPath(edge, edgeBrush, style = Stroke(stroke)) }
                }
            }
            .padding(horizontal = if (centered) 0.dp else 15.dp),
        contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart,
    ) {
        BasicText(text = text, style = CycloType.Button)
    }
}
