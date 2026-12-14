package com.stepwise.app

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.CreateActivityCommand
import com.stepwise.domain.usecase.CreateActivityUseCase
import com.stepwise.domain.usecase.CreateProjectCommand
import com.stepwise.domain.usecase.CreateProjectUseCase
import com.stepwise.domain.usecase.SaveRoutineCommand
import com.stepwise.domain.usecase.SaveRoutineUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import javax.inject.Inject

/**
 * Seeds the owner-requested morning/evening grooming Routines, a blank "Зал" Routine draft and
 * the "Алмаз" Project, once, on the local `dev`-flavor build's single fixed owner
 * ([LocalProfileRepository]) - a real install only ever has an empty database the first time
 * this runs, and [PREFERENCES]'s own flag (not "zero Routines exist", which a later deletion
 * would also satisfy) keeps a second launch from recreating what the owner already edited away.
 * Never runs outside [isLocalOnlyBuild] - [SaveRoutineUseCase]/[CreateProjectUseCase] write
 * through the same repositories every real user's data goes through, so this must stay
 * unreachable there.
 */
@HiltViewModel
internal class LocalDefaultsSeederViewModel
    @Inject
    constructor(
        @ApplicationContext context: Context,
        private val auth: AuthRepository,
        private val createActivity: CreateActivityUseCase,
        private val saveRoutine: SaveRoutineUseCase,
        private val createProject: CreateProjectUseCase,
        private val clock: Clock,
    ) : ViewModel() {
        private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

        init {
            if (isLocalOnlyBuild && !preferences.getBoolean(KEY_SEEDED, false)) {
                viewModelScope.launch {
                    auth.observeUserId().first()?.let { seed(it) }
                    preferences.edit().putBoolean(KEY_SEEDED, true).apply()
                }
            }
        }

        private suspend fun seed(userId: UserId) {
            val today = clock.todayIn(TimeZone.currentSystemDefault())
            val zone = TimeZone.currentSystemDefault()
            createRoutine(userId, zone, "Утренняя рутина", today, MORNING_STEPS)
            createRoutine(userId, zone, "Вечерняя рутина", today, EVENING_STEPS)
            createRoutine(userId, zone, "Зал", today, listOf("Разминка" to RecurrencePattern.Daily))
            createProject.execute(CreateProjectCommand(userId = userId, title = "Алмаз"))
        }

        private suspend fun createRoutine(
            userId: UserId,
            zone: TimeZone,
            title: String,
            startsOn: LocalDate,
            steps: List<Pair<String, RecurrencePattern>>,
        ) {
            val children = mutableListOf<CompositionPlacement>()
            for ((stepTitle, pattern) in steps) {
                val result = createActivity.execute(CreateActivityCommand(userId = userId, title = stepTitle))
                val activity = (result as? AppResult.Success)?.value ?: return
                children += placement(activity.id, pattern, startsOn)
            }
            saveRoutine.execute(SaveRoutineCommand(userId, null, title, children, zone))
        }

        private fun placement(
            activityId: ActivityId,
            pattern: RecurrencePattern,
            startsOn: LocalDate,
        ): CompositionPlacement =
            CompositionPlacement(
                id = activityId.value,
                sourceType = ExecutableKind.ACTIVITY,
                sourceId = activityId.value,
                ruleId = null,
                pattern = pattern,
                startsOn = startsOn,
                endsOn = null,
                time = null,
            )

        private companion object {
            const val PREFERENCES = "local_defaults"
            const val KEY_SEEDED = "seeded"
            val MORNING_STEPS =
                listOf(
                    "Умыться" to RecurrencePattern.Daily,
                    "Почистить зубы" to RecurrencePattern.Daily,
                    "Бороду маслом" to RecurrencePattern.Daily,
                    "Массаж головы с лосьоном" to RecurrencePattern.Daily,
                )
            val EVENING_STEPS =
                listOf(
                    "Скраб для бороды" to RecurrencePattern.Weekly(setOf(DayOfWeek.TUESDAY, DayOfWeek.SATURDAY)),
                    "Шампунь для бороды" to RecurrencePattern.EveryNDays(2),
                )
        }
    }
