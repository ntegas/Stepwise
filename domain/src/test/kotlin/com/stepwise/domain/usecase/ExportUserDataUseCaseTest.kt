package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.model.AppTheme
import com.stepwise.core.model.Composition
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.GoalType
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.Milestone
import com.stepwise.core.model.MilestoneId
import com.stepwise.core.model.Reminder
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.ReminderOwnerKind
import com.stepwise.core.model.Settings
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UnitSystem
import com.stepwise.core.model.UserId
import com.stepwise.core.model.Vision
import com.stepwise.core.model.VisionId
import com.stepwise.core.model.WidgetDetailLevel
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeCompositionRepository
import com.stepwise.domain.fake.FakeGoalActivityLinkRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeMilestoneRepository
import com.stepwise.domain.fake.FakeProjectRepository
import com.stepwise.domain.fake.FakeRecurrenceOccurrenceRepository
import com.stepwise.domain.fake.FakeRecurrenceRuleRepository
import com.stepwise.domain.fake.FakeReminderRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeSettingsRepository
import com.stepwise.domain.fake.FakeTaskRepository
import com.stepwise.domain.fake.FakeVisionRepository
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val USER = UserId("user-1")

class ExportUserDataUseCaseTest {
    private val visionRepository = FakeVisionRepository()
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val goalRepository = FakeGoalRepository()
    private val milestoneRepository = FakeMilestoneRepository()
    private val projectRepository = FakeProjectRepository()
    private val activityRepository = FakeActivityRepository()
    private val habitRepository = FakeHabitRepository()
    private val taskRepository = FakeTaskRepository()
    private val recurrenceRuleRepository = FakeRecurrenceRuleRepository()
    private val recurrenceOccurrenceRepository = FakeRecurrenceOccurrenceRepository()
    private val sessionRepository = FakeSessionRepository()
    private val goalActivityLinkRepository = FakeGoalActivityLinkRepository()
    private val reminderRepository = FakeReminderRepository()
    private val settingsRepository = FakeSettingsRepository()
    private val clock = FakeClock(NOW)
    private val compositions = listOf(Composition("routine", CompositionKind.ROUTINE, emptyList()))
    private val compositionRepository = FakeCompositionRepository(mapOf(USER to compositions))
    private val useCase =
        ExportUserDataUseCase(
            visionRepository,
            lifeAreaRepository,
            goalRepository,
            milestoneRepository,
            projectRepository,
            activityRepository,
            habitRepository,
            taskRepository,
            recurrenceRuleRepository,
            recurrenceOccurrenceRepository,
            sessionRepository,
            goalActivityLinkRepository,
            reminderRepository,
            settingsRepository,
            clock,
            compositionRepository,
        )

    @Test
    fun `export includes compositions for the requested owner`() =
        runTest {
            val result = useCase.execute(USER)
            check(result is AppResult.Success)
            assertEquals(compositions, result.value.compositions)
            val other = useCase.execute(UserId("another-owner"))
            check(other is AppResult.Success)
            assertEquals(emptyList<Composition>(), other.value.compositions)
        }

    @Test
    fun `a brand-new user with nothing stored anywhere exports every list empty and null settings`() =
        runTest {
            val result = useCase.execute(UserId("new-owner"))

            check(result is AppResult.Success)
            assertEquals(emptyList<Any>(), result.value.visions)
            assertEquals(emptyList<Any>(), result.value.goals)
            assertEquals(emptyList<Any>(), result.value.milestones)
            assertNull(result.value.settings)
            assertEquals(NOW, result.value.exportedAt)
        }

    @Test
    fun `a Goal's Milestones are gathered via the per-goal traversal, not dropped`() =
        runTest {
            val goal =
                Goal(
                    id = GoalId("goal-1"),
                    userId = USER,
                    lifeAreaId = null,
                    projectId = null,
                    title = "Run 500km",
                    type = GoalType.DISTANCE,
                    progressMode = GoalProgressMode.MILESTONES,
                    targetValue = null,
                    unit = null,
                    deadline = null,
                    priority = null,
                    category = null,
                    description = null,
                    status = LifecycleStatus.ACTIVE,
                    createdAt = NOW,
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                )
            goalRepository.seed(goal)
            milestoneRepository.seed(
                Milestone(
                    id = MilestoneId("milestone-1"),
                    goalId = goal.id,
                    title = "First 100km",
                    sortOrder = 0,
                    weight = 1.0,
                    isBinary = true,
                    completed = false,
                    progressPercent = null,
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                ),
            )

            val result = useCase.execute(USER)

            check(result is AppResult.Success)
            assertEquals(listOf(goal), result.value.goals)
            assertEquals(1, result.value.milestones.size)
            val milestone = result.value.milestones.single()
            assertEquals("First 100km", milestone.title)
        }

    @Test
    fun `Visions, Reminders, and an existing Settings row all come through unchanged`() =
        runTest {
            val vision =
                Vision(
                    id = VisionId("vision-1"),
                    userId = USER,
                    lifeAreaId = null,
                    content = "Be present",
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                )
            visionRepository.seed(vision)
            reminderRepository.seed(
                Reminder(
                    id = ReminderId("reminder-1"),
                    userId = USER,
                    ownerType = ReminderOwnerKind.TASK,
                    ownerId = "task-1",
                    minutesBefore = 30,
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                ),
            )
            val settings =
                Settings(
                    userId = USER,
                    language = "ru",
                    units = UnitSystem.METRIC,
                    currency = "RUB",
                    theme = AppTheme.DARK,
                    notificationsEnabled = true,
                    widgetDetailLevel = WidgetDetailLevel.FULL,
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                )
            settingsRepository.seed(settings)

            val result = useCase.execute(USER)

            check(result is AppResult.Success)
            assertEquals(listOf(vision), result.value.visions)
            assertEquals(1, result.value.reminders.size)
            assertEquals(settings, result.value.settings)
        }
}
