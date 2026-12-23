package com.gaebriu.cyclo.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.data.Routine
import com.gaebriu.cyclo.ui.components.ReorderableColumn
import com.gaebriu.cyclo.ui.effects.LocalCoverDrag
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.effects.rememberChromeHide
import com.gaebriu.cyclo.ui.effects.trackChromeHide
import com.gaebriu.cyclo.ui.icons.CycloAppIconPaths
import com.gaebriu.cyclo.ui.components.MorphGlyphs
import com.gaebriu.cyclo.ui.screens.IntroSwipe
import com.gaebriu.cyclo.ui.settings.SettingsPageFrame
import com.gaebriu.cyclo.ui.theme.CycloDimens

/**
 * Archived routines (Cyclo 3.2.9, Figma 8012:175): abre do "Add from archive" do "+" e sobe por cima
 * do ecrã principal como as definições (o mesmo esqueleto). Cada cartão é o das rotinas guardadas sem o more-b, com dois
 * botões: delete-routine-b (apaga de vez, com "Undo") e restore-archived-routine-b (#4A3C99 com o
 * "add": a página fecha e a rotina volta para o fim das rotinas guardadas, com zoom).
 *
 * Apagar sai com a mesma animação das rotinas guardadas. A última apagada fecha a página: o Figma
 * não tem um estado vazio para o arquivo (e sem rotinas arquivadas o "+" já não o oferece).
 */
@Composable
fun ArchivedRoutinesScreen(
    archived: List<Routine>,
    onClose: () -> Unit,
    onDelete: (Routine) -> Unit,
    onRestore: (Routine) -> Unit,
) {
    val effects = LocalVisualEffects.current
    val view = LocalView.current
    val density = LocalDensity.current
    val chrome = rememberChromeHide()
    val motion = rememberRoutineCardMotion(archived)
    val entering = remember(archived) { motion.returning.update(archived) }
    val textShadow = remember(density) { Shadow(Color.Black.copy(alpha = 0.24f), Offset.Zero, with(density) { 15.dp.toPx() }) }
    val latestOnClose by rememberUpdatedState(onClose)
    LaunchedEffect(archived.isEmpty()) {
        if (archived.isEmpty()) latestOnClose()
    }

    // Arrastar para baixo fecha a página, como nas definições (Cyclo 3.2.10): o scroll anda primeiro e
    // o ecrã só segue o que sobra no topo ([LocalCoverDrag], [IntroSwipe]).
    val coverDrag = LocalCoverDrag.current
    val dismissSwipe = remember(coverDrag) {
        IntroSwipe(object : IntroSwipe.Target {
            // Quando o dedo leva a página, o botão fica à vista e transforma-se com ela.
            override fun begin(): Boolean = (coverDrag != null && coverDrag.start()).also { if (it) chrome.show() }

            override fun drag(pages: Float) = coverDrag?.drag((-pages).coerceAtLeast(0f)) ?: Unit

            override fun release(pagesPerSecond: Float) = coverDrag?.release(-pagesPerSecond) ?: Unit
        }, downOnly = true)
    }

    PublishTopChrome(
        remember { TopChromeState(MorphGlyphs.CloseToBack, MorphGlyphs.Back, toBack = { 0f }, onLeading = { latestOnClose() }) },
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { motion.overlay = it }
            .trackChromeHide(chrome)
            .then(with(dismissSwipe) { Modifier.introSwipe() }),
    ) {
        SettingsPageFrame(
            title = stringResource(R.string.archive_title),
            buttonIcon = CycloAppIconPaths.CloseLarge,
            buttonDescription = stringResource(R.string.close),
            onButton = onClose,
            chrome = chrome,
            active = true,
            textShadow = textShadow,
        ) {
            // Sem reordenar (enabled = false): só para os de baixo subirem e descerem com a mola.
            ReorderableColumn(
                items = archived,
                key = { it.id },
                onReorder = {},
                moveUpLabel = "",
                moveDownLabel = "",
                enabled = false,
            ) { routine, _, _ ->
                Column {
                    PoppingIn(entering = routine.id in entering, onStarted = { entering -= routine.id }) {
                        RoutineCard(routine = routine, modifier = motion.card(routine.id), archived = true) {
                            RoundActionButton(
                                iconPath = CycloAppIconPaths.Delete,
                                description = stringResource(R.string.saved_delete, routine.name),
                                onClick = {
                                    motion.leave(routine.id, effects.animationsEnabled, effects.textures, density, view, { size ->
                                        buttonCenter(size, 0, 2)
                                    }) { onDelete(routine) }
                                },
                            )
                            RoundActionButton(
                                iconPath = CycloAppIconPaths.AddSmall,
                                description = stringResource(R.string.archive_restore, routine.name),
                                onClick = { onRestore(routine) },
                                accent = true,
                            )
                        }
                    }
                    Spacer(Modifier.height(CycloDimens.Spacing))
                }
            }
        }
        RoutineCardExits(motion, Modifier.fillMaxSize())
    }
}
