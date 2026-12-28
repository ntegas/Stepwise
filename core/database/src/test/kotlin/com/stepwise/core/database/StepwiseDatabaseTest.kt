package com.stepwise.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.AppTheme
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.GoalType
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionMetricValue
import com.stepwise.core.model.SessionMetricValueId
import com.stepwise.core.model.Settings
import com.stepwise.core.model.StepWeekdays
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskStep
import com.stepwise.core.model.UnitSystem
import com.stepwise.core.model.UserId
import com.stepwise.core.model.Vision
import com.stepwise.core.model.VisionId
import com.stepwise.core.model.WidgetConfiguration
import com.stepwise.core.model.WidgetDetailLevel
import com.stepwise.core.model.WidgetQuickAction
import com.stepwise.core.model.WidgetScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Instant

/**
 * Room DAO tests need a real Android SQLite implementation — Robolectric provides that
 * on the JVM without an emulator. An in-memory database, fresh per test, so tests never
 * share state (`@Before`/`@After` open and close a new one each time).
 */
@RunWith(RobolectricTestRunner::class)
class StepwiseDatabaseTest {
    private lateinit var database: StepwiseDatabase

    private val now = Instant.fromEpochMilliseconds(1_000_000)
    private val syncMetadata = SyncMetadata(updatedAt = now, version = 1, deletedAt = null)

    @Before
    fun createDatabase() {
        database =
            Room
                .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StepwiseDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun `vision round-trips through the mapper and DAO`() =
        runTest {
            val vision =
                Vision(
                    id = VisionId("vision-1"),
                    userId = UserId("user-1"),
                    lifeAreaId = null,
                    content = "Run a marathon this year",
                    sync = syncMetadata,
                )

            database.visionDao().upsert(vision.toEntity())
            val loaded = database.visionDao().getById("vision-1")?.toDomain()

            assertEquals(vision, loaded)
        }

    @Test
    fun `goal type-converters round-trip enums and dates correctly`() =
        runTest {
            val goal =
                Goal(
                    id = GoalId("goal-1"),
                    userId = UserId("user-1"),
                    lifeAreaId = null,
                    projectId = null,
                    title = "Run 500km",
                    type = GoalType.DISTANCE,
                    progressMode = GoalProgressMode.METRIC,
                    targetValue = 500.0,
                    unit = "km",
                    deadline = LocalDate(2026, 12, 31),
                    priority = 1,
                    category = "Fitness",
                    description = null,
                    status = LifecycleStatus.ACTIVE,
                    createdAt = now,
                    sync = syncMetadata,
                )

            database.goalDao().upsert(goal.toEntity())
            val loaded = database.goalDao().getById("goal-1")?.toDomain()

            assertEquals(goal, loaded)
        }

    @Test
    fun `upsertSessionWithMetricValues commits the session and every metric value together`() =
        runTest {
            val session =
                Session(
                    id = SessionId("session-1"),
                    userId = UserId("user-1"),
                    sourceType = ExecutableKind.ACTIVITY,
                    sourceId = "activity-1",
                    date = LocalDate(2026, 9, 15),
                    status = ExecutionStatus.DONE,
                    clientEventId = "client-event-1",
                    notes = null,
                    sync = syncMetadata,
                ).toEntity()
            val durationValue =
                SessionMetricValue(
                    id = SessionMetricValueId("smv-duration"),
                    sessionId = SessionId("session-1"),
                    metricId = MetricId("duration_minutes"),
                    plannedValue = 60.0,
                    actualValue = 65.0,
                    sync = syncMetadata,
                ).toEntity()
            val distanceValue =
                SessionMetricValue(
                    id = SessionMetricValueId("smv-distance"),
                    sessionId = SessionId("session-1"),
                    metricId = MetricId("distance_km"),
                    plannedValue = null,
                    actualValue = 8.5,
                    sync = syncMetadata,
                ).toEntity()

            database.sessionDao().upsertSessionWithMetricValues(session, listOf(durationValue, distanceValue))

            val loadedSession = database.sessionDao().getByClientEventId("client-event-1")
            val loadedValues = database.sessionDao().getMetricValuesForSession("session-1")

            assertEquals(session, loadedSession)
            assertEquals(setOf(durationValue, distanceValue), loadedValues.toSet())
        }

    @Test
    fun `task inbox query excludes scheduled, archived, and deleted tasks`() =
        runTest {
            val inboxTask = taskWithDefaults(id = "task-inbox", date = null, archived = false)
            val scheduledTask = taskWithDefaults(id = "task-scheduled", date = LocalDate(2026, 9, 20), archived = false)
            val archivedTask = taskWithDefaults(id = "task-archived", date = null, archived = true)

            database.taskDao().upsert(inboxTask.toEntity())
            database.taskDao().upsert(scheduledTask.toEntity())
            database.taskDao().upsert(archivedTask.toEntity())

            val result = database.taskDao().observeInbox("user-1").first()

            assertEquals(listOf("task-inbox"), result.map { it.id })
            assertNull(result.find { it.id == "task-scheduled" })
        }

    @Test
    fun `widget configuration round-trips the Today scope and both quick actions`() =
        runTest {
            val configuration =
                WidgetConfiguration(
                    appWidgetId = 42,
                    scope = WidgetScope.Today,
                    itemCount = 5,
                    enabledQuickActions = setOf(WidgetQuickAction.MARK_DONE, WidgetQuickAction.START_TIMER),
                )

            database.widgetConfigurationDao().upsert(configuration.toEntity())
            val loaded = database.widgetConfigurationDao().getById(42)?.toDomain()

            assertEquals(configuration, loaded)
        }

    @Test
    fun `widget configuration round-trips the ForActivity scope's discriminator and entity id`() =
        runTest {
            val configuration =
                WidgetConfiguration(
                    appWidgetId = 7,
                    scope = WidgetScope.ForActivity(ActivityId("activity-1")),
                    itemCount = 3,
                    enabledQuickActions = setOf(WidgetQuickAction.START_TIMER),
                )

            database.widgetConfigurationDao().upsert(configuration.toEntity())
            val loaded = database.widgetConfigurationDao().getById(7)?.toDomain()

            assertEquals(configuration, loaded)
        }

    @Test
    fun `deleting a widget configuration removes it`() =
        runTest {
            val configuration =
                WidgetConfiguration(
                    appWidgetId = 99,
                    scope = WidgetScope.Today,
                    itemCount = 5,
                    enabledQuickActions = emptySet(),
                )
            database.widgetConfigurationDao().upsert(configuration.toEntity())

            database.widgetConfigurationDao().delete(99)

            assertNull(database.widgetConfigurationDao().getById(99))
        }

    @Test
    fun `settings round-trips every field through the mapper and DAO`() =
        runTest {
            val settings =
                Settings(
                    userId = UserId("user-1"),
                    language = "ru",
                    units = UnitSystem.METRIC,
                    currency = "RUB",
                    theme = AppTheme.DARK,
                    notificationsEnabled = false,
                    widgetDetailLevel = WidgetDetailLevel.HIDE_SENSITIVE_VALUES,
                    sync = syncMetadata,
                )

            database.settingsDao().upsert(settings.toEntity())
            val loaded = database.settingsDao().getByUserId("user-1")?.toDomain()

            assertEquals(settings, loaded)
        }

    @Test
    fun `task checklists retain dated marks and decode legacy rows`() =
        runTest {
            val day = LocalDate(2026, 12, 12)
            val nextDay = LocalDate(2026, 12, 13)
            val base = taskWithDefaults("checklist", null, archived = false)
            val changes = listOf(StepWeekdays(nextDay, setOf(DayOfWeek.SUNDAY)))
            val steps = listOf(TaskStep("water", "Water", weekdayRevisions = changes), TaskStep("prune", "Prune"))
            val recurring =
                base.copy(
                    steps = steps,
                    stepChecksByDate = mapOf(day to setOf("water"), nextDay to setOf("water", "prune")),
                )
            val dao = database.taskDao()
            dao.upsert(recurring.toEntity())
            assertEquals(recurring, dao.getById(base.id.value)?.toDomain())

            val withoutCurrentSteps = recurring.copy(steps = emptyList())
            dao.upsert(withoutCurrentSteps.toEntity())
            assertEquals(withoutCurrentSteps, dao.getById(base.id.value)?.toDomain())

            val legacyStepsJson = """[{"id":"water","title":"Water","checked":true}]"""
            val legacy = base.copy(steps = listOf(TaskStep("water", "Water", checked = true)))
            dao.upsert(base.toEntity().copy(stepsJson = legacyStepsJson))
            assertEquals(legacy, dao.getById(base.id.value)?.toDomain())

            val completedJson = """{"steps":$legacyStepsJson,"completedOn":"$day"}"""
            dao.upsert(base.toEntity().copy(stepsJson = completedJson))
            assertEquals(legacy.copy(checklistCompletedOn = day), dao.getById(base.id.value)?.toDomain())
        }

    private fun taskWithDefaults(
        id: String,
        date: LocalDate?,
        archived: Boolean,
    ) = Task(
        id = TaskId(id),
        userId = UserId("user-1"),
        goalId = null,
        projectId = null,
        lifeAreaId = null,
        title = "Task $id",
        date = date,
        time = null,
        deadline = null,
        durationMinutes = null,
        priority = null,
        reminderId = null,
        metricId = null,
        plannedResult = null,
        goalImpactScore = null,
        archived = archived,
        createdAt = now,
        sync = syncMetadata,
    )
}
