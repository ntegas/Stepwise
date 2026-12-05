package com.stepwise.feature.settings

import com.stepwise.core.model.AppTheme
import com.stepwise.core.model.Composition
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.CompositionRevision
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.GoalType
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.Milestone
import com.stepwise.core.model.MilestoneId
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.Settings
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UnitSystem
import com.stepwise.core.model.UserId
import com.stepwise.core.model.Vision
import com.stepwise.core.model.VisionId
import com.stepwise.core.model.WidgetDetailLevel
import com.stepwise.domain.usecase.UserDataExport
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val USER = UserId("user-1")
private val SYNC = SyncMetadata(updatedAt = NOW, version = 2, deletedAt = null)

private fun emptyExport(settings: Settings? = null) =
    UserDataExport(
        exportedAt = NOW,
        visions = emptyList(),
        lifeAreas = emptyList(),
        goals = emptyList(),
        milestones = emptyList(),
        projects = emptyList(),
        activities = emptyList(),
        habits = emptyList(),
        tasks = emptyList(),
        recurrenceRules = emptyList(),
        recurrenceOccurrences = emptyList(),
        sessions = emptyList(),
        sessionMetricValues = emptyList(),
        goalActivityLinks = emptyList(),
        reminders = emptyList(),
        settings = settings,
    )

class ExportJsonMapperTest {
    @Test
    fun `composition export preserves effective dates and ordered placements`() {
        val first = CompositionPlacement("first", ExecutableKind.ACTIVITY, "walking", null, null, null, null, null)
        val second = first.copy(id = "second", sourceId = "running")
        val revision = CompositionRevision(LocalDate(2026, 12, 6), "Morning", listOf(first, second))
        val composition = Composition("routine", CompositionKind.ROUTINE, listOf(revision))

        val json = emptyExport().copy(compositions = listOf(composition)).toJson()
        val group = checkNotNull(json["compositions"]).jsonArray.single().jsonObject
        val history = checkNotNull(group["revisions"]).jsonArray.single().jsonObject
        val placements = checkNotNull(history["placements"]).jsonArray

        assertEquals("2026-12-06", history["effectiveOn"]?.jsonPrimitive?.content)
        assertEquals(listOf("first", "second"), placements.map { it.jsonObject["id"]?.jsonPrimitive?.content })
    }

    @Test
    fun `an empty export renders every array empty and a null settings as JSON null`() {
        val json = emptyExport().toJson()

        assertEquals(NOW.toString(), json["exportedAt"]?.jsonPrimitive?.content)
        assertEquals(0, json["visions"]?.jsonArray?.size)
        assertEquals(0, json["goals"]?.jsonArray?.size)
        assertTrue(json["settings"] is JsonNull)
    }

    @Test
    fun `a Vision and its Milestone's weighted-completion fields round-trip into the JSON tree`() {
        val vision =
            Vision(id = VisionId("vision-1"), userId = USER, lifeAreaId = null, content = "Be present", sync = SYNC)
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
                sync = SYNC,
            )
        val milestone =
            Milestone(
                id = MilestoneId("milestone-1"),
                goalId = goal.id,
                title = "First 100km",
                sortOrder = 0,
                weight = 0.5,
                isBinary = false,
                completed = false,
                progressPercent = 42.0,
                sync = SYNC,
            )
        val export = emptyExport().copy(visions = listOf(vision), goals = listOf(goal), milestones = listOf(milestone))

        val json = export.toJson()

        val visionJson = json["visions"]!!.jsonArray.single().jsonObject
        assertEquals("vision-1", visionJson["id"]?.jsonPrimitive?.content)
        assertTrue(visionJson["lifeAreaId"] is JsonNull)
        assertEquals("Be present", visionJson["content"]?.jsonPrimitive?.content)
        assertEquals(2, visionJson["version"]?.jsonPrimitive?.int)

        val goalJson = json["goals"]!!.jsonArray.single().jsonObject
        assertEquals("ACTIVE", goalJson["status"]?.jsonPrimitive?.content)
        assertTrue(goalJson["targetValue"] is JsonNull)

        val milestoneJson = json["milestones"]!!.jsonArray.single().jsonObject
        assertEquals("goal-1", milestoneJson["goalId"]?.jsonPrimitive?.content)
        assertEquals(false, milestoneJson["isBinary"]?.jsonPrimitive?.boolean)
        assertEquals(42.0, milestoneJson["progressPercent"]?.jsonPrimitive?.content?.toDouble())
    }

    @Test
    fun `a stored Settings row maps every field, including enums by name`() {
        val settings =
            Settings(
                userId = USER,
                language = "ru",
                units = UnitSystem.IMPERIAL,
                currency = "EUR",
                theme = AppTheme.DARK,
                notificationsEnabled = false,
                widgetDetailLevel = WidgetDetailLevel.HIDE_SENSITIVE_VALUES,
                sync = SYNC,
            )
        val json = emptyExport(settings).toJson()

        val settingsJson = json["settings"]!!.jsonObject
        assertEquals("ru", settingsJson["language"]?.jsonPrimitive?.content)
        assertEquals("IMPERIAL", settingsJson["units"]?.jsonPrimitive?.content)
        assertEquals("DARK", settingsJson["theme"]?.jsonPrimitive?.content)
        assertEquals(false, settingsJson["notificationsEnabled"]?.jsonPrimitive?.boolean)
        assertEquals("HIDE_SENSITIVE_VALUES", settingsJson["widgetDetailLevel"]?.jsonPrimitive?.content)
    }

    @Test
    fun `a Session's polymorphic sourceType and nullable Timer fields map correctly`() {
        val session =
            Session(
                id = SessionId("session-1"),
                userId = USER,
                sourceType = ExecutableKind.ACTIVITY,
                sourceId = "activity-1",
                date = LocalDate(2026, 1, 15),
                status = ExecutionStatus.DONE,
                clientEventId = "client-event-1",
                notes = null,
                startedAt = null,
                pausedAt = null,
                sync = SYNC,
            )
        val json = emptyExport().copy(sessions = listOf(session)).toJson()

        val sessionJson = json["sessions"]!!.jsonArray.single().jsonObject
        assertEquals("ACTIVITY", sessionJson["sourceType"]?.jsonPrimitive?.content)
        assertEquals("activity-1", sessionJson["sourceId"]?.jsonPrimitive?.content)
        assertEquals("DONE", sessionJson["status"]?.jsonPrimitive?.content)
        assertEquals("client-event-1", sessionJson["clientEventId"]?.jsonPrimitive?.content)
        assertTrue(sessionJson["startedAt"] is JsonNull)
        assertTrue(sessionJson["notes"] is JsonNull)
    }
}
