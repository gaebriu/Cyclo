package com.gaebriu.cyclo

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gaebriu.cyclo.data.CardAction
import com.gaebriu.cyclo.data.DefaultCardButtons
import com.gaebriu.cyclo.ui.effects.ProvideVisualEffects
import com.gaebriu.cyclo.ui.settings.CardButtonsEditor
import com.gaebriu.cyclo.ui.settings.CardButtonsState
import com.gaebriu.cyclo.ui.theme.CycloType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/** Settings - Card buttons (Cyclo 3.4.2): os gestos a sério, também a meio das animações. */
@RunWith(AndroidJUnit4::class)
class CardButtonsTest {
    @get:Rule
    val rule = createComposeRule()

    private val saved = ArrayList<List<CardAction>>()
    private var undo: (() -> Unit)? = null
    private var refused = 0
    private var changed = 0
    private val state = CardButtonsState(DefaultCardButtons)

    private fun show(animated: Boolean = true) {
        state.open(DefaultCardButtons)
        state.animations = animated
        state.onSave = { saved += it }
        state.onRestored = { undo = it }
        state.onFull = { refused++ }
        state.onChanged = { changed++ }
        rule.setContent {
            ProvideVisualEffects { Column(Modifier.width(345.dp)) { CardButtonsEditor(state, CycloType.Body) } }
        }
        rule.waitForIdle()
    }

    private fun x(action: CardAction) = state.motions.getValue(action).x.value
    private fun y(action: CardAction) = state.motions.getValue(action).y.value
    private fun assertAtRest() = CardAction.entries.forEach {
        val m = state.motions.getValue(it)
        assertTrue("$it no lugar", abs(m.x.value - m.slotX) < 1f && abs(m.y.value - m.slotY) < 1f)
    }

    private fun tap(name: String) {
        rule.onNodeWithContentDescription(name).performTouchInput { click() }
    }

    @Test
    fun tapsMoveBetweenCardAndMenu() {
        show()
        tap("Archive")
        rule.waitForIdle()
        assertEquals("cheio: nada muda", DefaultCardButtons, state.slots)
        assertEquals(1, refused)
        tap("Remove")
        rule.waitForIdle()
        assertEquals(listOf(null, CardAction.Edit), state.slots)
        assertTrue("incompleta não se guarda", saved.isEmpty())
        rule.onNodeWithContentDescription("Empty slot").assertExists()
        tap("Archive")
        rule.waitForIdle()
        assertEquals(listOf(listOf(CardAction.Archive, CardAction.Edit)), saved)
        assertAtRest()
    }

    @Test
    fun dragFollowsTheFingerAndReorders() {
        show()
        val step = state.slotX[1] - state.slotX[0]
        val node = rule.onNodeWithContentDescription("Remove")
        val from = x(CardAction.Remove)
        node.performTouchInput { down(center); moveBy(Offset(viewConfiguration.touchSlop + 1f, 0f)) }
        rule.waitForIdle()
        val start = x(CardAction.Remove)
        assertEquals("sai de onde está", from, start, 1f)
        node.performTouchInput { moveBy(Offset(step, 0f)) }
        rule.mainClock.autoAdvance = false
        assertEquals("colado ao dedo", start + step, x(CardAction.Remove), 1.5f)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(listOf(CardAction.Edit, CardAction.Remove), state.slots)
        assertTrue("só guarda ao largar", saved.isEmpty())
        node.performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(listOf(listOf(CardAction.Edit, CardAction.Remove)), saved)
        assertAtRest()
    }

    /** Num arrastar rápido o dedo pode chegar ao outro lugar num só evento, antes de o gesto se reconhecer. */
    @Test
    fun aFastDragInOneEventStillSwaps() {
        show()
        val step = state.slotX[1] - state.slotX[0]
        rule.onNodeWithContentDescription("Remove").performTouchInput { down(center); moveBy(Offset(step, 0f)); up() }
        rule.waitForIdle()
        assertEquals(listOf(CardAction.Edit, CardAction.Remove), state.slots)
        assertAtRest()
    }

    /** No menu a ordem é fixa: arrastar uma linha não a muda de lugar, nem a leva para o cartão. */
    @Test
    fun menuRowsCannotBeDragged() {
        show()
        tap("Remove")
        rule.waitForIdle()
        val rows = listOf(CardAction.AddWidget, CardAction.AddToClock, CardAction.Archive, CardAction.Remove)
        val before = rows.map(::y)
        assertEquals("de cima para baixo", before.sorted(), before)
        val row = before[1] - before[0]
        for ((name, by) in listOf("Remove" to -row * 2, "Add widget" to row * 2, "Archive" to -row * 5)) {
            rule.onNodeWithContentDescription(name).performTouchInput { down(center); repeat(5) { moveBy(Offset(0f, by / 5)) }; up() }
            rule.waitForIdle()
            assertEquals(listOf(null, CardAction.Edit), state.slots)
            assertEquals(before, rows.map(::y))
        }
    }

    @Test
    fun dragOutsideOrCancelledGoesBack() {
        show()
        val step = state.slotX[1] - state.slotX[0]
        val node = rule.onNodeWithContentDescription("Remove")
        node.performTouchInput { down(center); moveBy(Offset(step, 0f)); moveBy(Offset(step * 0.6f, 0f)); moveBy(Offset(0f, step * 4)); up() }
        rule.waitForIdle()
        assertEquals("largado fora", DefaultCardButtons, state.slots)
        assertAtRest()
        node.performTouchInput { down(center); moveBy(Offset(step, 0f)); moveBy(Offset(step * 0.6f, 0f)); cancel() }
        rule.waitForIdle()
        assertEquals("interrompido", DefaultCardButtons, state.slots)
        assertAtRest()
        assertTrue(saved.isEmpty())
    }

    @Test
    fun dragOverTheEmptySlot() {
        show()
        tap("Edit")
        rule.waitForIdle()
        val step = state.slotX[1] - state.slotX[0]
        rule.onNodeWithContentDescription("Remove").performTouchInput { down(center); moveBy(Offset(step * 0.5f, 0f)); moveBy(Offset(step, 0f)); up() }
        rule.waitForIdle()
        assertEquals(listOf(null, CardAction.Remove), state.slots)
        assertAtRest()
    }

    @Test
    fun restoreAndUndoMidway() {
        show()
        tap("Edit")
        rule.waitForIdle()
        tap("Remove")
        rule.waitForIdle()
        tap("Archive")
        rule.waitForIdle()
        val before = state.slots
        assertEquals(listOf(CardAction.Archive, null), before)
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Restore defaults").performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(130)
        assertEquals(DefaultCardButtons, state.slots)
        assertEquals("já por omissão no disco: nada a guardar", 0, saved.size)
        // A meio: ninguém salta quando se desfaz.
        val at = CardAction.entries.associateWith { x(it) to y(it) }
        assertTrue("está mesmo a meio", abs(y(CardAction.Archive) - state.motions.getValue(CardAction.Archive).slotY) > 20f)
        rule.runOnUiThread { undo!!() }
        rule.mainClock.advanceTimeByFrame()
        val jump = CardAction.entries.maxOf { maxOf(abs(x(it) - at.getValue(it).first), abs(y(it) - at.getValue(it).second)) }
        assertTrue("salto de $jump px", jump < 90f)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(before, state.slots)
        assertAtRest()
        assertEquals(1f, state.empty[1].value, 0.01f)
    }

    @Test
    fun undoAfterLeavingRestoresTheLastSaved() {
        show()
        tap("Remove")
        rule.waitForIdle()
        tap("Archive")
        rule.waitForIdle()
        val last = listOf(CardAction.Archive, CardAction.Edit)
        assertEquals(last, saved.last())
        tap("Edit")
        rule.waitForIdle()
        rule.onNodeWithText("Restore defaults").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals(DefaultCardButtons, saved.last())
        rule.runOnUiThread { state.close(); undo!!() }
        rule.waitForIdle()
        assertEquals(last, saved.last())
    }

    @Test
    fun undoAfterComingBackNeverBringsAnEmptySlot() {
        show()
        tap("Remove")
        rule.waitForIdle()
        rule.onNodeWithText("Restore defaults").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.runOnUiThread { state.close(); state.open(DefaultCardButtons); undo!!() }
        rule.waitForIdle()
        assertEquals(DefaultCardButtons, state.slots)
    }

    @Test
    fun reducedMotionJumpsToPlace() {
        show(animated = false)
        rule.mainClock.autoAdvance = false
        tap("Remove")
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        assertAtRest()
        assertEquals(listOf(null, CardAction.Edit), state.slots)
    }

    @Test
    fun accessibilityActionsMove() {
        show()
        rule.onNodeWithText("Restore defaults").assertIsNotEnabled()
        val config = rule.onNodeWithContentDescription("Remove").fetchSemanticsNode().config
        val actions = config[SemanticsActions.CustomActions]
        assertEquals(listOf("Move right", "Move to the menu"), actions.map { it.label })
        rule.runOnUiThread { actions.first().action() }
        rule.waitForIdle()
        assertEquals(listOf(CardAction.Edit, CardAction.Remove), state.slots)
        val bounds = rule.onNodeWithContentDescription("Remove").getUnclippedBoundsInRoot()
        assertTrue("zona de toque de 48 dp", bounds.right - bounds.left >= 47.9.dp && bounds.bottom - bounds.top >= 47.9.dp)
    }
}
