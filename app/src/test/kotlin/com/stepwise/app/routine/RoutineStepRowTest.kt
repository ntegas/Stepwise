package com.stepwise.app.routine

import com.stepwise.core.model.ExecutionStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RoutineStepRowTest {
    @Test
    fun `tap cycles through explicit marks and leaves a running timer alone`() {
        val untouched: ExecutionStatus? = null
        val done = untouched.nextRoutineMark()
        val partial = done.nextRoutineMark()
        val missed = partial.nextRoutineMark()
        assertEquals(ExecutionStatus.DONE, done)
        assertEquals(ExecutionStatus.PARTIAL, partial)
        assertEquals(ExecutionStatus.MISSED, missed)
        assertEquals(ExecutionStatus.DONE, missed.nextRoutineMark())
        assertNull(ExecutionStatus.IN_PROGRESS.nextRoutineMark())
    }
}
