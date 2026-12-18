package com.stepwise.feature.progress

import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeGoalActivityLinkRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeMetricRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeSkillRepository
import com.stepwise.domain.fake.FakeSkillSourceRepository
import com.stepwise.domain.usecase.AddSkillSourceUseCase
import com.stepwise.domain.usecase.CreateSkillUseCase
import com.stepwise.domain.usecase.DeleteSkillUseCase
import com.stepwise.domain.usecase.EditSkillUseCase
import com.stepwise.domain.usecase.GetActivitiesUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetLifetimePracticeHoursUseCase
import com.stepwise.domain.usecase.GetMetricsUseCase
import com.stepwise.domain.usecase.GetSkillLevelsUseCase
import com.stepwise.domain.usecase.RemoveSkillSourceUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class SkillViewModelTest {
    private val now = Instant.parse("2026-12-14T12:00:00Z")
    private val owner = UserId("owner")
    private val auth = FakeAuthRepository(owner)
    private val skills = FakeSkillRepository()
    private val sources = FakeSkillSourceRepository()
    private val activities = FakeActivityRepository()
    private val goals = FakeGoalRepository()
    private val clock = FakeClock(now)
    private val ids = FakeIdGenerator()
    private val activity = Activity(ActivityId("run"), owner, null, "Run", null, false, SyncMetadata(now, 1, null))
    private lateinit var model: SkillViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        val metrics = GetMetricsUseCase(FakeMetricRepository())
        val practice = GetLifetimePracticeHoursUseCase(FakeSessionRepository(), metrics)
        val links = FakeGoalActivityLinkRepository()
        val levels = GetSkillLevelsUseCase(skills, sources, activities, goals, links, practice)
        val reader = SkillReader(levels, GetActivitiesUseCase(activities), GetGoalsUseCase(goals), sources)
        val actions =
            SkillActions(
                CreateSkillUseCase(skills, ids, clock),
                EditSkillUseCase(skills, clock),
                DeleteSkillUseCase(skills, clock),
                AddSkillSourceUseCase(skills, sources, activities, goals, ids, clock),
                RemoveSkillSourceUseCase(skills, sources, clock),
            )
        model = SkillViewModel(auth, reader, actions)
        model.refresh()
    }

    @AfterEach
    fun tearDown() {
        model.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `creation and attachment resist double taps and archived links stay removable`() =
        runTest {
            activities.seed(activity)
            activities.seed(activity.copy(id = ActivityId("private"), userId = UserId("other")))
            activities.seed(activity.copy(id = ActivityId("old"), archived = true))
            runCurrent()
            model.create("  Fitness  ")
            model.create("Duplicate")
            runCurrent()
            val created = model.state.value
            val id = checkNotNull(created.createdId)
            assertEquals("Fitness", created.rows.single().title)
            val choice = created.choices.getValue(id).single()
            model.consumeCreated()
            model.toggle(id, choice)
            model.toggle(id, choice)
            runCurrent()
            model.toggle(id, choice)
            activities.seed(activity.copy(archived = true))
            model.refresh()
            runCurrent()
            val linked =
                model.state.value.choices
                    .getValue(id)
                    .single()
            assertTrue(linked.linked)
            assertEquals(2, model.state.value.revision)
            model.toggle(id, linked)
            runCurrent()
            assertTrue(
                model.state.value.choices
                    .getValue(id)
                    .isEmpty(),
            )
            assertTrue(checkNotNull(sources.get(checkNotNull(linked.link))).sync.isDeleted)
        }

    @Test
    fun `failed edits retain saved data and successful retries update the editor revision`() =
        runTest {
            runCurrent()
            model.create("Running")
            runCurrent()
            val id =
                model.state.value.rows
                    .single()
                    .skillId
            model.rename(id, " ")
            runCurrent()
            assertTrue(model.state.value.error)
            assertEquals(1, model.state.value.revision)
            assertEquals(
                "Running",
                model.state.value.rows
                    .single()
                    .title,
            )
            model.rename(id, " Sprint ")
            runCurrent()
            assertFalse(model.state.value.error)
            assertEquals(
                "Sprint",
                model.state.value.rows
                    .single()
                    .title,
            )
            assertEquals(2, model.state.value.revision)
            model.delete(id)
            runCurrent()
            assertTrue(
                model.state.value.rows
                    .isEmpty(),
            )
            assertTrue(checkNotNull(skills.get(id)).sync.isDeleted)
        }

    @Test
    fun `account changes clear editor data and reject queued writes from the previous owner`() =
        runTest {
            runCurrent()
            model.create("Private")
            runCurrent()
            val id =
                model.state.value.rows
                    .single()
                    .skillId
            model.rename(id, "Stale edit")
            auth.setUserId(UserId("another"))
            runCurrent()
            assertEquals(SkillUiState(owner = UserId("another"), loading = false), model.state.value)
            assertEquals("Private", skills.get(id)?.title)
            auth.setUserId(null)
            runCurrent()
            assertTrue(model.state.value.error)
            model.create("Signed out")
            runCurrent()
            assertTrue(
                model.state.value.rows
                    .isEmpty(),
            )
        }
}
