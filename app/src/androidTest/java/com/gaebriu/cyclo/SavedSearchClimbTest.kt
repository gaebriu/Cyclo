package com.gaebriu.cyclo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gaebriu.cyclo.data.Routine
import com.gaebriu.cyclo.ui.effects.ProvideVisualEffects
import com.gaebriu.cyclo.ui.effects.StaggeredReveal
import com.gaebriu.cyclo.ui.main.SavedRoutinesScreen
import com.gaebriu.cyclo.ui.routine.RepeatOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Saved routines: a caixa de pesquisa fica presa ao topo enquanto a lista anda por baixo dela, e
 * escrever com a lista lá em baixo leva-a de volta ao topo (os resultados começam em cima).
 */
@RunWith(AndroidJUnit4::class)
class SavedSearchClimbTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun theSearchBoxStaysAndTypingClimbsToTheTop() {
        var query by mutableStateOf("")
        val routines = (1L..12L).map { Routine(it, "Routine $it", 7, 0, RepeatOption.Everyday, 0, true, 0L) }
        rule.setContent {
            ProvideVisualEffects {
                Box(Modifier.fillMaxSize().background(Color(0xFF010101)).testTag("root")) {
                    SavedRoutinesScreen(
                        routines = routines,
                        query = query,
                        onQueryChange = { query = it },
                        onSearchEnter = {},
                        bottomReserve = 120.dp,
                        emptyReveal = StaggeredReveal(2, startRevealed = true),
                        onEmptyShown = {},
                        onDelete = {},
                        onEdit = {},
                        onToggleActive = {},
                        onAddWidget = {},
                        onAddToClock = {},
                        onArchive = {},
                        onReorder = {},
                    )
                }
            }
        }
        val hint = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.saved_search_placeholder)
        val fixed = rule.onNodeWithText(hint).getUnclippedBoundsInRoot().top
        // Até ao fundo.
        repeat(4) {
            rule.onNodeWithTag("root").performTouchInput { swipeUp(durationMillis = 300) }
            rule.waitForIdle()
        }
        assertTrue(rule.onNodeWithText("Routine 1").getUnclippedBoundsInRoot().top < 0.dp)
        assertEquals("a caixa não anda com a lista", fixed, rule.onNodeWithText(hint).getUnclippedBoundsInRoot().top)
        query = "Routine"
        rule.mainClock.advanceTimeBy(2_500)
        rule.waitForIdle()
        val first = rule.onNodeWithText("Routine 1").getUnclippedBoundsInRoot()
        assertTrue("a primeira rotina logo por baixo da caixa: ${first.top}", first.top > fixed && first.top < fixed + 120.dp)
    }
}
