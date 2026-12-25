package com.gaebriu.cyclo.data

import com.gaebriu.cyclo.data.CardAction.AddToClock
import com.gaebriu.cyclo.data.CardAction.AddWidget
import com.gaebriu.cyclo.data.CardAction.Archive
import com.gaebriu.cyclo.data.CardAction.Edit
import com.gaebriu.cyclo.data.CardAction.Remove
import org.junit.Assert.assertEquals
import org.junit.Test

class CardActionsTest {
    @Test
    fun onlyTwoDifferentKnownButtonsCount() {
        assertEquals(listOf(Archive, AddToClock), parseCardButtons(listOf("Archive", "AddToClock")))
        val invalid = listOf(
            emptyList(),
            listOf("Edit"),
            listOf("Edit", "Edit"),
            listOf("Edit", "Share"),
            listOf("Edit", ""),
            listOf("Edit", "Archive", "Remove"),
            listOf("Edit", "Archive", "Share"),
        )
        invalid.forEach { assertEquals("$it", DefaultCardButtons, parseCardButtons(it)) }
    }

    @Test
    fun menuKeepsItsOrder() {
        assertEquals(listOf(AddWidget, AddToClock, Archive), menuActions(DefaultCardButtons))
        assertEquals(listOf(Edit, AddWidget, Remove), menuActions(listOf(Archive, AddToClock)))
        assertEquals(listOf(Edit, AddWidget, AddToClock, Archive, Remove), menuActions(listOf(null, null)))
        // Com um lugar vazio, quatro linhas.
        assertEquals(listOf(AddWidget, AddToClock, Archive, Remove), menuActions(listOf(null, Edit)))
    }

    @Test
    fun widgetShowsOnlyEditAndClockInCardOrder() {
        assertEquals(listOf(Edit), widgetActions(DefaultCardButtons))
        assertEquals(listOf(AddToClock, Edit), widgetActions(listOf(AddToClock, Edit)))
        assertEquals(listOf(AddToClock), widgetActions(listOf(AddToClock, Archive)))
        assertEquals(emptyList<CardAction>(), widgetActions(listOf(Remove, AddWidget)))
    }
}
