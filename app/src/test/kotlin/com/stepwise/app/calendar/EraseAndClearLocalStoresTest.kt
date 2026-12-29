package com.stepwise.app.calendar

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * [CalendarAwareLocalDataEraser]'s own `eraseAll()` has no unit-test coverage of its own (it
 * needs a real Android `Context` for every wrapped local store), so this exercises the
 * extracted [eraseAndClearLocalStores] helper instead - the exact success/failure gating that
 * decides whether `calendarLinks`/`lists`/`todayOrder`/`widgetRoutineExpansion` get cleared
 * (ERR-007, `ERROR_REGISTER.md`; this class, including its clearers, had zero coverage before
 * this).
 */
class EraseAndClearLocalStoresTest {
    @Test
    fun `clears every local store when the delegate erase succeeds`() =
        runTest {
            var cleared = 0
            val clearers = listOf({ cleared += 1 }, { cleared += 1 }, { cleared += 1 })
            val result = eraseAndClearLocalStores({ AppResult.Success(Unit) }, clearers)

            assertEquals(true, result is AppResult.Success)
            assertEquals(3, cleared)
        }

    @Test
    fun `clears no local store when the delegate erase fails`() =
        runTest {
            var cleared = 0
            val failure = AppResult.Failure(AppError.Unexpected("boom"))
            val clearers = listOf({ cleared += 1 }, { cleared += 1 }, { cleared += 1 })
            val result = eraseAndClearLocalStores({ failure }, clearers)

            assertEquals(failure, result)
            assertEquals(0, cleared)
        }
}
