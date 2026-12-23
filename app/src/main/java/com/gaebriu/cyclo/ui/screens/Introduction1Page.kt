package com.gaebriu.cyclo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.ui.components.IntroIconHeader
import com.gaebriu.cyclo.ui.icons.CycloHeaderIcons
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloType

/**
 * Introduction 1: "Sleep cycles, what are they?" (só o conteúdo; o botão de cima, a barra de
 * progresso e o indicador do gesto são fixos e vivem em [IntroductionFlow]).
 */
@Composable
fun Introduction1Page(
    modifier: Modifier = Modifier,
    iconMotion: com.gaebriu.cyclo.ui.components.IconMotion? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = CycloDimens.ScreenMargin),
    ) {
        IntroIconHeader(icon = CycloHeaderIcons.Bed, motion = iconMotion, modifier = Modifier.align(Alignment.CenterHorizontally))

        Spacer(Modifier.height(IconToTitle))
        Column {
            BasicText(
                text = stringResource(R.string.introduction_1_title),
                style = CycloType.HeaderMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { heading() },
            )

            Spacer(Modifier.height(24.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                // Cyclo 3.2.9: três parágrafos, 24 dp entre eles (Figma 5:94, 8008:66, 8008:68).
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                listOf(
                    R.string.introduction_1_body_1,
                    R.string.introduction_1_body_2,
                    R.string.introduction_1_body_3,
                ).forEach { paragraph ->
                    BasicText(
                        text = stringResource(paragraph),
                        style = CycloType.Body,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
