package com.stepwise.app

import com.stepwise.app.ui.parts.RowsState
import com.stepwise.domain.engine.Line
import com.stepwise.domain.engine.LineKind
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.MarkState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the person opened or closed by hand does not turn over when a mark changes. */
class RowsTest {
    private val open = Line(Item("gym", "Зал", Sample.today), Keys.ONCE, LineKind.DEED, null)
    private val done = open.copy(state = MarkState.DONE)

    @Test
    fun marksFoldOnlyWhatNobodyTouched() {
        val rows = RowsState()
        assertTrue(rows.isOpen(open))
        assertFalse(rows.isOpen(done))
        rows.turn(done)
        assertTrue(rows.isOpen(done))
        assertTrue(rows.isOpen(open))
        rows.turn(open)
        assertFalse(rows.isOpen(open))
        assertFalse(rows.isOpen(done))
    }
}
