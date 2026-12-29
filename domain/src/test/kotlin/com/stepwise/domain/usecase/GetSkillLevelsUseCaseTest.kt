package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalActivityLink
import com.stepwise.core.model.GoalActivityLinkId
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.GoalType
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.Metric
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.ProgressSourceKind
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionMetricValue
import com.stepwise.core.model.SessionMetricValueId
import com.stepwise.core.model.Skill
import com.stepwise.core.model.SkillId
import com.stepwise.core.model.SkillSource
import com.stepwise.core.model.SkillSourceId
import com.stepwise.core.model.SkillSourceKind
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeGoalActivityLinkRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeMetricRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeSkillRepository
import com.stepwise.domain.fake.FakeSkillSourceRepository
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val OWNER = UserId("owner-1")
private val LIVE = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)
private val DELETED = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = NOW)
private val DURATION_METRIC = Metric(id = MetricId("metric-duration"), key = "duration_minutes", canonicalUnit = "min")

private fun skill(
    id: String = "skill-1",
    sync: SyncMetadata = LIVE,
): Skill = Skill(id = SkillId(id), userId = OWNER, title = "Skill", sync = sync)

private fun skillSource(
    id: String,
    skillId: String,
    kind: SkillSourceKind,
    sourceId: String,
    sync: SyncMetadata = LIVE,
): SkillSource = SkillSource(SkillSourceId(id), SkillId(skillId), kind, sourceId, sync)

private fun activity(
    id: String,
    sync: SyncMetadata = LIVE,
): Activity = Activity(ActivityId(id), OWNER, null, "Activity $id", null, false, sync)

private fun goal(
    id: String,
    sync: SyncMetadata = LIVE,
): Goal =
    Goal(
        GoalId(id),
        OWNER,
        null,
        null,
        "Goal $id",
        GoalType.DISTANCE,
        GoalProgressMode.METRIC,
        null,
        null,
        null,
        null,
        null,
        null,
        LifecycleStatus.ACTIVE,
        NOW,
        sync,
    )

private fun goalActivityLink(
    id: String,
    goalId: String,
    activityId: String,
    sync: SyncMetadata = LIVE,
): GoalActivityLink =
    GoalActivityLink(
        GoalActivityLinkId(id),
        ProgressSourceKind.ACTIVITY,
        activityId,
        GoalId(goalId),
        MetricId("m"),
        sync,
    )

/** Seeds one Session with a `duration_minutes` reading, attributing [minutes] to [activityId]. */
private suspend fun FakeSessionRepository.seedPractice(
    activityId: String,
    minutes: Double,
    sessionId: String = "session-$activityId-$minutes",
) {
    val session =
        Session(
            id = SessionId(sessionId),
            userId = OWNER,
            sourceType = ExecutableKind.ACTIVITY,
            sourceId = activityId,
            date = LocalDate(2026, 1, 1),
            status = ExecutionStatus.DONE,
            clientEventId = "evt-$sessionId",
            notes = null,
            sync = LIVE,
        )
    val value =
        SessionMetricValue(
            id = SessionMetricValueId("value-$sessionId"),
            sessionId = SessionId(sessionId),
            metricId = DURATION_METRIC.id,
            plannedValue = null,
            actualValue = minutes,
            sync = LIVE,
        )
    upsertSessionWithMetricValues(session, listOf(value))
}

class GetSkillLevelsUseCaseTest {
    private val skillRepository = FakeSkillRepository()
    private val skillSourceRepository = FakeSkillSourceRepository()
    private val activityRepository = FakeActivityRepository()
    private val goalRepository = FakeGoalRepository()
    private val goalActivityLinkRepository = FakeGoalActivityLinkRepository()
    private val sessionRepository = FakeSessionRepository()
    private val metricRepository = FakeMetricRepository().apply { seed(DURATION_METRIC) }
    private val getLifetimePracticeHoursUseCase =
        GetLifetimePracticeHoursUseCase(sessionRepository, GetMetricsUseCase(metricRepository))
    private val useCase =
        GetSkillLevelsUseCase(
            skillRepository,
            skillSourceRepository,
            activityRepository,
            goalRepository,
            goalActivityLinkRepository,
            getLifetimePracticeHoursUseCase,
        )

    @Test
    fun `a Skill with zero sources has a level of 0`() =
        runTest {
            skillRepository.seed(skill())

            val result = useCase.execute(OWNER)

            check(result is AppResult.Success)
            assertEquals(0.0, result.value.single().totalMinutes)
        }

    @Test
    fun `an ACTIVITY source sums that Activity's lifetime practice minutes`() =
        runTest {
            skillRepository.seed(skill())
            skillSourceRepository.seed(skillSource("src-1", "skill-1", SkillSourceKind.ACTIVITY, "activity-1"))
            activityRepository.seed(activity("activity-1"))
            sessionRepository.seedPractice("activity-1", 90.0)

            val result = useCase.execute(OWNER)

            check(result is AppResult.Success)
            assertEquals(90.0, result.value.single().totalMinutes)
        }

    @Test
    fun `a GOAL source with zero linked Activities contributes nothing`() =
        runTest {
            skillRepository.seed(skill())
            skillSourceRepository.seed(skillSource("src-1", "skill-1", SkillSourceKind.GOAL, "goal-1"))
            goalRepository.seed(goal("goal-1"))

            val result = useCase.execute(OWNER)

            check(result is AppResult.Success)
            assertEquals(0.0, result.value.single().totalMinutes)
        }

    @Test
    fun `a GOAL source sums its linked Activities' practice minutes`() =
        runTest {
            skillRepository.seed(skill())
            skillSourceRepository.seed(skillSource("src-1", "skill-1", SkillSourceKind.GOAL, "goal-1"))
            goalRepository.seed(goal("goal-1"))
            activityRepository.seed(activity("activity-1"))
            activityRepository.seed(activity("activity-2"))
            goalActivityLinkRepository.seed(goalActivityLink("link-1", "goal-1", "activity-1"))
            goalActivityLinkRepository.seed(goalActivityLink("link-2", "goal-1", "activity-2"))
            sessionRepository.seedPractice("activity-1", 30.0)
            sessionRepository.seedPractice("activity-2", 45.0)

            val result = useCase.execute(OWNER)

            check(result is AppResult.Success)
            assertEquals(75.0, result.value.single().totalMinutes)
        }

    @Test
    fun `the same Activity reached via an ACTIVITY source and a GOAL source is counted once`() =
        runTest {
            skillRepository.seed(skill())
            skillSourceRepository.seed(skillSource("src-1", "skill-1", SkillSourceKind.ACTIVITY, "activity-1"))
            skillSourceRepository.seed(skillSource("src-2", "skill-1", SkillSourceKind.GOAL, "goal-1"))
            activityRepository.seed(activity("activity-1"))
            goalRepository.seed(goal("goal-1"))
            goalActivityLinkRepository.seed(goalActivityLink("link-1", "goal-1", "activity-1"))
            sessionRepository.seedPractice("activity-1", 60.0)

            val result = useCase.execute(OWNER)

            check(result is AppResult.Success)
            assertEquals(60.0, result.value.single().totalMinutes)
        }

    @Test
    fun `a soft-deleted SkillSource contributes nothing`() =
        runTest {
            skillRepository.seed(skill())
            skillSourceRepository.seed(
                skillSource("src-1", "skill-1", SkillSourceKind.ACTIVITY, "activity-1", sync = DELETED),
            )
            activityRepository.seed(activity("activity-1"))
            sessionRepository.seedPractice("activity-1", 90.0)

            val result = useCase.execute(OWNER)

            check(result is AppResult.Success)
            assertEquals(0.0, result.value.single().totalMinutes)
        }

    @Test
    fun `a soft-deleted Skill is excluded entirely`() =
        runTest {
            skillRepository.seed(skill(sync = DELETED))
            skillSourceRepository.seed(skillSource("src-1", "skill-1", SkillSourceKind.ACTIVITY, "activity-1"))
            activityRepository.seed(activity("activity-1"))
            sessionRepository.seedPractice("activity-1", 90.0)

            val result = useCase.execute(OWNER)

            check(result is AppResult.Success)
            assertEquals(0, result.value.size)
        }

    @Test
    fun `an ACTIVITY source whose Activity was since soft-deleted contributes nothing`() =
        runTest {
            skillRepository.seed(skill())
            skillSourceRepository.seed(skillSource("src-1", "skill-1", SkillSourceKind.ACTIVITY, "activity-1"))
            activityRepository.seed(activity("activity-1", sync = DELETED))
            sessionRepository.seedPractice("activity-1", 90.0)

            val result = useCase.execute(OWNER)

            check(result is AppResult.Success)
            assertEquals(0.0, result.value.single().totalMinutes)
        }

    @Test
    fun `a GOAL source whose Goal was since soft-deleted contributes nothing`() =
        runTest {
            skillRepository.seed(skill())
            skillSourceRepository.seed(skillSource("src-1", "skill-1", SkillSourceKind.GOAL, "goal-1"))
            goalRepository.seed(goal("goal-1", sync = DELETED))
            activityRepository.seed(activity("activity-1"))
            goalActivityLinkRepository.seed(goalActivityLink("link-1", "goal-1", "activity-1"))
            sessionRepository.seedPractice("activity-1", 90.0)

            val result = useCase.execute(OWNER)

            check(result is AppResult.Success)
            assertEquals(0.0, result.value.single().totalMinutes)
        }

    @Test
    fun `goal expansion excludes deleted and foreign activities and foreign goals`() =
        runTest {
            val other = UserId("other")
            skillRepository.seed(skill())
            goalRepository.seed(goal("own"))
            goalRepository.seed(goal("foreign").copy(userId = other))
            for (id in listOf("own", "foreign")) {
                skillSourceRepository.seed(skillSource(id, "skill-1", SkillSourceKind.GOAL, id))
            }
            activityRepository.seed(activity("removed", sync = DELETED))
            activityRepository.seed(activity("private").copy(userId = other))
            activityRepository.seed(activity("valid"))
            for (id in listOf("removed", "private", "valid")) {
                val goalId = if (id == "valid") "foreign" else "own"
                goalActivityLinkRepository.seed(goalActivityLink("link-$id", goalId, id))
                sessionRepository.seedPractice(id, 20.0)
            }
            val result = useCase.execute(OWNER)
            check(result is AppResult.Success)
            assertEquals(0.0, result.value.single().totalMinutes)
        }

    @Test
    fun `multiple Skills are computed independently, each from its own sources`() =
        runTest {
            skillRepository.seed(skill("skill-1"))
            skillRepository.seed(skill("skill-2"))
            skillSourceRepository.seed(skillSource("src-1", "skill-1", SkillSourceKind.ACTIVITY, "activity-1"))
            skillSourceRepository.seed(skillSource("src-2", "skill-2", SkillSourceKind.ACTIVITY, "activity-2"))
            activityRepository.seed(activity("activity-1"))
            activityRepository.seed(activity("activity-2"))
            sessionRepository.seedPractice("activity-1", 10.0)
            sessionRepository.seedPractice("activity-2", 20.0)

            val result = useCase.execute(OWNER)

            check(result is AppResult.Success)
            val byId = result.value.associateBy { it.skillId.value }
            assertEquals(10.0, byId.getValue("skill-1").totalMinutes)
            assertEquals(20.0, byId.getValue("skill-2").totalMinutes)
        }
}
