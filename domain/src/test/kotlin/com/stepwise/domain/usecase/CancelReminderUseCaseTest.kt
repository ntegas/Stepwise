package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.model.Reminder
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.ReminderOwnerKind
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeReminderRepository
import com.stepwise.domain.fake.FakeReminderScheduler
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_700_000_000_000)
private val OWNER = UserId("owner-1")
private val OTHER_USER = UserId("user-2")
private val REMINDER_ID = ReminderId("reminder-1")

private fun reminder(): Reminder =
    Reminder(
        id = REMINDER_ID,
        userId = OWNER,
        ownerType = ReminderOwnerKind.TASK,
        ownerId = "task-1",
        minutesBefore = 30,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

class CancelReminderUseCaseTest {
    private val reminderRepository = FakeReminderRepository()
    private val reminderScheduler = FakeReminderScheduler()
    private val useCase = CancelReminderUseCase(reminderRepository, reminderScheduler, FakeClock(NOW))

    @Test
    fun `cancelling a Reminder tombstones it and tells the scheduler to drop the alarm`() =
        runTest {
            reminderRepository.seed(reminder())

            val result = useCase.execute(OWNER, REMINDER_ID)

            assertTrue(result is AppResult.Success)
            val stored = (reminderRepository.getById(REMINDER_ID) as AppResult.Success).value
            assertTrue(stored?.sync?.isDeleted == true)
            assertEquals(REMINDER_ID, reminderScheduler.cancelled.single())
        }

    @Test
    fun `cancelling another user's Reminder fails and never touches the scheduler`() =
        runTest {
            reminderRepository.seed(reminder())

            val result = useCase.execute(OTHER_USER, REMINDER_ID)

            assertTrue(result is AppResult.Failure)
            assertTrue(reminderScheduler.cancelled.isEmpty())
        }

    @Test
    fun `cancelling an unknown Reminder fails`() =
        runTest {
            val result = useCase.execute(OWNER, ReminderId("missing"))

            assertTrue(result is AppResult.Failure)
            assertNull((reminderRepository.getById(ReminderId("missing")) as AppResult.Success).value)
        }
}
