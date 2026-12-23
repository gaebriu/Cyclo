package com.gaebriu.cyclo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloType

/**
 * Folha de baixo (action-menu-big, action-menu-log-sleep): pega, título, os textos centrados, [extra]
 * e o botão roxo de 49 dp, com 15 dp entre tudo.
 *
 * @param texts os textos centrados por baixo do título; [textContent], se houver, desenha-os em vez
 *        disso (ex.: o nível do sono, que muda com a bola).
 * @param extra o que vai entre os textos e o botão, também a 15 dp (ex.: o sleep-quality-meter do
 *        action-menu-log-sleep, Componentes 5 2013:40).
 */
@Composable
fun CycloBigSheet(
    title: String,
    texts: List<String>,
    buttonText: String,
    onButtonClick: () -> Unit,
    modifier: Modifier = Modifier,
    handleColor: Color = SheetHandleColor,
    textGap: Dp = 15.dp,
    textContent: (@Composable () -> Unit)? = null,
    extra: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .cycloOverlaySurface()
            .padding(horizontal = 15.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SheetHandle(handleColor)
        // Cyclo 3.2.9 (228:95, 2013:65): o título ocupa a largura toda e centra-se (também em duas linhas).
        BasicText(
            text = title,
            style = CycloType.SheetTitle.copy(textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth().semantics { heading() },
        )

        if (textContent != null) {
            Spacer(Modifier.height(textGap))
            textContent()
        } else {
            texts.forEach { text ->
                Spacer(Modifier.height(15.dp))
                BasicText(
                    text = text,
                    style = CycloType.Body.copy(textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (extra != null) {
            Spacer(Modifier.height(textGap))
            extra()
        }
        Spacer(Modifier.height(15.dp))
        CycloPrimaryButton(text = buttonText, onClick = onButtonClick)
        Spacer(Modifier.height(15.dp))
    }
}

/** A pega das folhas (swipe-to-close-b): 39 x 2 dp a 24 dp do topo; o título começa a 39. */
@Composable
internal fun SheetHandle(color: Color = SheetHandleColor) {
    Box(
        modifier = Modifier
            .padding(top = 23.dp, bottom = 14.dp)
            .size(width = 39.dp, height = 2.dp)
            .background(color, SmoothRoundedCornerShape(1.dp)),
    )
}

private val SheetHandleColor = CycloColors.TextPrimary.copy(alpha = 0.39f)
