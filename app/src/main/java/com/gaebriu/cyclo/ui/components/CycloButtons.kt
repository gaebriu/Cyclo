package com.gaebriu.cyclo.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.effects.ShadowCache
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloMotion
import com.gaebriu.cyclo.ui.theme.CycloType

/**
 * Botão principal roxo (done-b, open-github-b, "Add widget"): #4A3C99 liso, 49 dp de altura, raio 15
 * com o corner smoothing de 60 %, texto ao centro. A largura é a de quem o usa.
 */
@Composable
fun CycloPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = CycloDimens.RowHeight,
    style: TextStyle = CycloType.Button,
) = FilledButton(text, onClick, modifier, enabled, height, style, CycloColors.Accent, BlendMode.SrcOver)

/** Botão secundário (export-data-b): o mesmo, em #A3A2A7 a 15 % (Luminosity). */
@Composable
fun CycloSecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) = FilledButton(
    text, onClick, modifier, true, CycloDimens.RowHeight, CycloType.Button,
    CycloColors.TextSecondary.copy(alpha = 0.15f), LocalVisualEffects.current.luminosity,
)

@Composable
internal fun FilledButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    height: Dp,
    style: TextStyle,
    color: Color,
    blend: BlendMode,
    haptic: Boolean = true,
    // Lida só ao desenhar: apagar o botão não recompõe quem o usa.
    fade: () -> Float = { 1f },
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            // Com letra grande o texto pode passar a duas linhas e o botão cresce.
            .heightIn(min = height)
            // O toque (zoom out + háptico) vem ANTES de desenhar, para o desenho também encolher.
            .cycloPressable(onClick = onClick, enabled = enabled, haptic = haptic)
            .drawWithCache {
                val shape = smoothRoundRectPath(size.width, size.height, CycloDimens.InputRadius.toPx())
                onDrawBehind { drawPath(shape, color, alpha = fade(), blendMode = blend) }
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text = text, style = style, color = { style.color.copy(alpha = style.color.alpha * fade()) })
    }
}

/**
 * Botão redondo de 72 dp com um ícone de 24 (redesign 3.4): de vidro (close-b, back-b, a roda dentada
 * da barra) ou, com [accent], roxo (next-b, done-b, o "+" da barra).
 */
@Composable
fun CycloRoundButton(
    iconPath: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    enabled: Boolean = true,
    press: PressState = rememberPressState(),
) = CycloRoundButton(contentDescription, onClick, modifier, accent, enabled, press) {
    CycloIcon(path = iconPath, size = 24.dp, tint = CycloColors.TextPrimary, luminosity = false)
}

/** O mesmo botão com o ícone de quem o usa (os que se transformam: [MorphIcon]). */
@Composable
fun CycloRoundButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    enabled: Boolean = true,
    press: PressState = rememberPressState(),
    haptic: Boolean = true,
    /** De 0 (roxo) a 1 (vidro), para o "+" que passa a X da caixa de descrever; null = não muda. */
    glass: (() -> Float)? = null,
    icon: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .size(CycloDimens.RoundButtonSize)
            .cycloPressable(onClick = onClick, enabled = enabled, haptic = haptic, pressedScale = CycloMotion.IconButtonPressScale, press = press)
            .semantics { this.contentDescription = contentDescription }
            .then(if (!accent || glass != null) Modifier.cycloGlassPill(CycloDimens.RoundButtonSize / 2) else Modifier)
            .then(if (accent) Modifier.accentCircle(glass) else Modifier),
        contentAlignment = Alignment.Center,
    ) { icon() }
}

/** O círculo roxo: #4A3C99 liso e a sombra 0, 4, desfoque 39 (preto a 24 %). */
@Composable
private fun Modifier.accentCircle(glass: (() -> Float)?): Modifier {
    val shadow = remember { ShadowCache() }
    return drawWithCache {
        val circle = roundRectPath(size.width, size.height, size.minDimension / 2f)
        onDrawBehind {
            // Por cima do vidro, a sombra (a mesma) já é a dele.
            if (glass == null) shadow.drawDropShadow(this, circle, 39.dp.toPx(), Color.Black.copy(alpha = 0.24f), Offset(0f, 4.dp.toPx()))
            drawPath(circle, CycloColors.Accent, alpha = if (glass == null) 1f else 1f - glass().coerceIn(0f, 1f))
        }
    }
}
