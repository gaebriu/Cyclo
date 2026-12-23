package com.gaebriu.cyclo.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.haptics.CycloHaptics
import com.gaebriu.cyclo.ui.routine.Weekday
import com.gaebriu.cyclo.ui.routine.hasDay
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloMotion
import com.gaebriu.cyclo.ui.theme.CycloSprings
import com.gaebriu.cyclo.ui.theme.CycloType
import kotlin.math.roundToInt

/**
 * action-menu-big-choose-days (6092:79, 345 x 189 dp): a folha para escolher os dias da semana. A
 * pega, o título, os sete dias (domingo primeiro, círculos de 39 dp com 7 entre eles, ver [DaysRow])
 * e o "Done" de 48 dp.
 *
 * @param selectedMask os dias ligados (ver [hasDay]).
 */
@Composable
fun CycloDaysSheet(
    selectedMask: Int,
    onToggleDay: (Weekday) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .cycloOverlaySurface()
            .padding(horizontal = SheetPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SheetHandle()
        BasicText(text = stringResource(R.string.days_sheet_title), style = CycloType.SheetTitle)
        Spacer(Modifier.height(14.dp))
        DaysRow(modifier = Modifier.fillMaxWidth()) {
            Weekday.values().forEach { day ->
                DayChip(day = day, selected = selectedMask.hasDay(day), onToggle = { onToggleDay(day) })
            }
        }

        Spacer(Modifier.height(Gap))
        CycloPrimaryButton(
            text = stringResource(R.string.days_sheet_done),
            onClick = onDone,
            height = 48.dp,
        )
        Spacer(Modifier.height(Gap))
    }
}

/**
 * A fila "days" (178:157): sete círculos iguais com espaços iguais.
 *
 * No Figma (ecrã de 393 dp) a fila tem 315 dp, exatamente a largura do conteúdo da folha:
 * 7 x 39 + 6 x 7. Em ecrãs mais estreitos sobra menos do que isso, e um `spacedBy(7.dp)` dava os
 * 39 dp aos primeiros dias e o resto ao sábado, que ficava espremido com o "S" fora do círculo.
 * Aqui a fila mede a largura que tem: com 315 dp ou mais é a do Figma (39 / 7, ao centro); com
 * menos, círculos e espaços encolhem juntos na proporção 39 : 7 e a fila ocupa a largura toda.
 */
@Composable
private fun DaysRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val count = measurables.size
        val figmaDay = DaySize.toPx()
        val figmaGap = DayGap.toPx()
        val figmaRow = figmaDay * count + figmaGap * (count - 1)
        val available = if (constraints.hasBoundedWidth) constraints.maxWidth.toFloat() else figmaRow
        val scale = (available / figmaRow).coerceAtMost(1f)

        val day = (figmaDay * scale).toInt().coerceAtLeast(1)
        // O que sobra dos círculos (já arredondados) é repartido por igual entre eles.
        val rowWidth = (figmaRow * scale).coerceAtMost(available)
        val gap = if (count > 1) (rowWidth - day * count) / (count - 1) else 0f
        val placeables = measurables.map { it.measure(Constraints.fixed(day, day)) }
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else rowWidth.roundToInt()
        val start = (width - rowWidth) / 2f

        layout(width, day) {
            placeables.forEachIndexed { index, placeable ->
                placeable.place((start + index * (day + gap)).roundToInt(), 0)
            }
        }
    }
}

/** Um dia da semana (sunday … saturday): círculo de 39 dp que passa de background-off a background-on com uma mola. */
@Composable
private fun DayChip(day: Weekday, selected: Boolean, onToggle: () -> Unit) {
    val view = LocalView.current
    val blend = LocalVisualEffects.current.luminosity
    val letter = stringResource(day.shortLabel)
    val name = stringResource(day.fullName)
    val progress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (LocalVisualEffects.current.animationsEnabled) {
            CycloSprings.fromStiffness(Spring.StiffnessMediumLow, 0.8f).float
        } else {
            CycloSprings.Gentle.float
        },
        label = "day",
    )

    Box(
        // O tamanho vem da [DaysRow] (39 dp, ou menos em ecrãs estreitos).
        modifier = Modifier
            .cycloPressable(
                onClick = {
                    // Ligar / desligar tem o seu próprio háptico.
                    CycloHaptics.toggle(view, !selected)
                    onToggle()
                },
                haptic = false,
                pressedScale = CycloMotion.IconButtonPressScale,
                role = Role.Checkbox,
            )
            .semantics {
                this.selected = selected
                contentDescription = name
            }
            .drawBehind { drawDay(progress, blend) },
        contentAlignment = Alignment.Center,
    ) {
        WeightMorphText(
            text = letter,
            bold = selected,
            weight = { progress },
            style = CycloType.Button,
            color = { lerp(DayLetterOff, CycloColors.TextPrimary, progress) },
        )
    }
}

/**
 * O círculo de um dia, como no Figma (Cyclo 3.2.5, 6092:83 background-off / 6092:86 background-on):
 * - preenchimento: #A3A2A7 a 24 % (desligado) ou #4A3C99 liso (ligado);
 * - desligado, contorno de 2 dp por dentro, #A3A2A7 a 9 % em Luminosity; ligado, sem contorno.
 *   Pelo meio, um passa para o outro.
 * Antes (3.2.3): sombra interior 0, 6, desfoque 15 e contornos de 1 dp a 24 %.
 */
private fun DrawScope.drawDay(progress: Float, blend: BlendMode) {
    val radius = size.minDimension / 2f
    val center = Offset(size.width / 2f, size.height / 2f)
    drawCircle(color = lerp(DayFillOff, DayFillOn, progress), radius = radius, center = center)
    if (progress < 1f) {
        val strokeWidth = 2.dp.toPx()
        drawCircle(
            color = DayStrokeOff,
            radius = radius - strokeWidth / 2f,
            center = center,
            alpha = 1f - progress,
            style = Stroke(width = strokeWidth),
            blendMode = blend,
        )
    }
}

// Medidas do Figma (178:97; na 3.2.5, 6092:79, as mesmas).
private val SheetPadding = 15.dp
private val Gap = 15.dp
private val DaySize = 39.dp
private val DayGap = 7.dp


// Cores do Figma (6092:83 background-off, 6092:86 background-on, letras 6092:84 / 6092:87).
private val DayFillOff = CycloColors.TextSecondary.copy(alpha = 0.24f)
private val DayFillOn = CycloColors.Accent
private val DayStrokeOff = CycloColors.TextSecondary.copy(alpha = 0.09f)
private val DayLetterOff = CycloColors.TextPrimary.copy(alpha = 0.24f)
