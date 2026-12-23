package com.gaebriu.cyclo.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloMotion

/**
 * close-b dos cartões (prompts): círculo de 39 dp, #A3A2A7 a 24 % em Luminosity, ícone de 15 dp. A
 * zona de toque tem 48 dp; quem o usa compensa os 4,5 dp de diferença no posicionamento.
 */
@Composable
fun CycloCircleButton(
    iconPath: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val effects = LocalVisualEffects.current
    Box(
        modifier = modifier
            .size(CycloDimens.TouchTarget)
            .cycloPressable(onClick = onClick, enabled = enabled, pressedScale = CycloMotion.IconButtonPressScale)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(CycloDimens.CircleButtonSize)
                .drawBehind { drawCircle(CycloColors.TextSecondary.copy(alpha = 0.24f), blendMode = effects.luminosity) },
            contentAlignment = Alignment.Center,
        ) {
            CycloIcon(path = iconPath, size = 15.dp, tint = CycloColors.TextPrimary)
        }
    }
}
