package com.gaebriu.cyclo.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.data.CardAction
import com.gaebriu.cyclo.data.Routine
import com.gaebriu.cyclo.data.widgetActions
import com.gaebriu.cyclo.ui.components.CycloPrimaryButton
import com.gaebriu.cyclo.ui.components.IntroIconHeader
import com.gaebriu.cyclo.ui.components.cycloPressable
import com.gaebriu.cyclo.ui.icons.CycloHeaderIcons
import com.gaebriu.cyclo.ui.main.ActiveToggleButton
import com.gaebriu.cyclo.ui.main.RoundActionButton
import com.gaebriu.cyclo.ui.main.RoutineCard
import com.gaebriu.cyclo.ui.main.icon
import com.gaebriu.cyclo.ui.routine.RepeatSelection
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloType

/**
 * Introduction 5 (Cyclo 3.2.9, Figma 13:132): "Add it to your home screen?". Mostra a rotina como
 * vai ficar no widget (routine widget - preview), com os mesmos botões ([widgetActions]), e o botão
 * "Add widget" por baixo; tocar em qualquer um dos dois pede ao ecrã principal para fixar o widget
 * ([onAddWidget]).
 *
 * Só aparece no tutorial e ao criar uma rotina; a editar uma rotina guardada o editor acaba no 4.
 */
@Composable
fun Introduction5Page(
    name: String,
    wakeHour: Int,
    wakeMinute: Int,
    repeat: RepeatSelection,
    cardButtons: List<CardAction>,
    modifier: Modifier = Modifier,
    iconMotion: com.gaebriu.cyclo.ui.components.IconMotion? = null,
    onAddWidget: () -> Unit = {},
) {
    val routine = remember(name, wakeHour, wakeMinute, repeat.option, repeat.daysMask) {
        Routine(
            id = -1L,
            name = name,
            wakeHour = wakeHour,
            wakeMinute = wakeMinute,
            repeat = repeat.option,
            daysMask = repeat.daysMask,
            active = true,
            anchorMillis = 0L,
        )
    }
    val addLabel = stringResource(R.string.introduction_5_add_widget)

    Column(modifier = modifier.fillMaxWidth()) {
        IntroIconHeader(icon = CycloHeaderIcons.Widgets, motion = iconMotion, modifier = Modifier.align(Alignment.CenterHorizontally))

        Spacer(Modifier.height(IconToTitle))
        // Cyclo 3.2.9: o scroll é o da página inteira (IntroPage), até ao "Done".
        Column(modifier = Modifier.padding(horizontal = CycloDimens.ScreenMargin)) {

            BasicText(
                text = stringResource(R.string.introduction_5_title),
                style = CycloType.HeaderMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { heading() },
            )
            Spacer(Modifier.height(24.dp))
            BasicText(
                text = stringResource(R.string.introduction_5_subtitle),
                style = CycloType.Body,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(63.dp))

            // routine widget - preview: um só botão para o leitor de ecrã; os botões de dentro são
            // só a imagem do widget e também o adicionam.
            Box(
                modifier = Modifier
                    .cycloPressable(onClick = onAddWidget)
                    .clearAndSetSemantics {
                        contentDescription = addLabel
                        role = Role.Button
                    },
            ) {
                RoutineCard(routine = routine, preview = true) {
                    widgetActions(cardButtons).forEach { action ->
                        RoundActionButton(iconPath = action.icon, description = addLabel, onClick = onAddWidget)
                    }
                    ActiveToggleButton(active = { 1f }, isActive = true, description = addLabel, onClick = onAddWidget)
                }
            }
            Spacer(Modifier.height(CycloDimens.Spacing))
            CycloPrimaryButton(text = addLabel, onClick = onAddWidget)
            Spacer(Modifier.height(CycloDimens.Spacing))
        }
    }
}
