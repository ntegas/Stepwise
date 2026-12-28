package com.stepwise.app.di

import com.stepwise.app.LocalListOrganizationStore
import com.stepwise.app.LocalTodayOrderStore
import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.common.IdGenerator
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.GoalRepository
import com.stepwise.domain.repository.LifeAreaRepository
import com.stepwise.domain.repository.ProjectRepository
import com.stepwise.domain.repository.RecurrenceRuleRepository
import com.stepwise.domain.repository.SessionRepository
import com.stepwise.domain.repository.TaskRepository
import com.stepwise.domain.usecase.CancelReminderUseCase
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.CreateTaskUseCase
import com.stepwise.domain.usecase.DeleteTaskUseCase
import com.stepwise.domain.usecase.EditTaskUseCase
import com.stepwise.domain.usecase.GetTaskByIdUseCase
import com.stepwise.domain.usecase.GetTaskInboxUseCase
import com.stepwise.domain.usecase.GetTasksUseCase
import com.stepwise.domain.usecase.ScheduleListTasksUseCase
import com.stepwise.domain.usecase.SetTaskStepCheckedUseCase
import com.stepwise.feature.tasksinbox.ListOrganizationStore
import com.stepwise.feature.today.TodayOrderStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * DEV-025's Task Use Cases — read side ([GetTasksUseCase]/[GetTaskInboxUseCase]/
 * [GetTaskByIdUseCase], new this task) and write side ([CreateTaskUseCase]/[EditTaskUseCase],
 * DEV-013; [DeleteTaskUseCase], new this task), plus two device-local store bindings
 * ([ListOrganizationStore], [TodayOrderStore]) that share this module's "not a synced domain
 * repository" theme. Kept as one module rather than split into Read/Write the way
 * [GoalReadUseCaseModule]/[ActivityReadUseCaseModule] were — ten providers is still under the
 * detekt `TooManyFunctions` threshold those two modules actually crossed before splitting.
 */
@Module
@InstallIn(SingletonComponent::class)
object TaskUseCaseModule {
    @Provides
    internal fun provideListOrganization(store: LocalListOrganizationStore): ListOrganizationStore = store

    // ERR-007 (`ERROR_REGISTER.md`) - kept here rather than in RepositoryModule (which already
    // provides every other :domain repository `:feature:today` needs): the same device-local,
    // SharedPreferences-backed store shape as provideListOrganization just above, and adding it
    // to RepositoryModule instead would have pushed that object past detekt's own TooManyFunctions
    // threshold (that module's own doc comment already documents the same split once before).
    @Provides
    internal fun provideTodayOrderStore(store: LocalTodayOrderStore): TodayOrderStore = store

    @Provides
    fun provideScheduleListTasksUseCase(
        projects: ProjectRepository,
        tasks: GetTaskInboxUseCase,
        edit: EditTaskUseCase,
        transaction: CompositionBatchTransaction,
        clock: Clock,
    ): ScheduleListTasksUseCase = ScheduleListTasksUseCase(projects, tasks, edit, transaction, clock)

    @Provides
    @Suppress("LongParameterList") // Mirrors the use case's contracts.
    fun provideSetTaskStepCheckedUseCase(
        tasks: TaskRepository,
        rules: RecurrenceRuleRepository,
        sessions: SessionRepository,
        transaction: CompositionBatchTransaction,
        complete: CompleteOccurrenceUseCase,
        clock: Clock,
        events: DomainEventBus,
        occurrences: com.stepwise.domain.repository.RecurrenceOccurrenceRepository,
        deleteSession: com.stepwise.domain.usecase.DeleteSessionUseCase,
    ): SetTaskStepCheckedUseCase =
        SetTaskStepCheckedUseCase(
            tasks,
            rules,
            sessions,
            transaction,
            complete,
            clock,
            events,
            occurrences,
            deleteSession,
        )

    @Provides
    fun provideGetTasksUseCase(taskRepository: TaskRepository): GetTasksUseCase = GetTasksUseCase(taskRepository)

    @Provides
    fun provideGetTaskInboxUseCase(
        taskRepository: TaskRepository,
        sessionRepository: SessionRepository,
    ): GetTaskInboxUseCase = GetTaskInboxUseCase(taskRepository, sessionRepository)

    @Provides
    fun provideGetTaskByIdUseCase(taskRepository: TaskRepository): GetTaskByIdUseCase =
        GetTaskByIdUseCase(taskRepository)

    @Provides
    @Suppress("LongParameterList") // One parameter per CreateTaskUseCase constructor arg - see its own KDoc.
    fun provideCreateTaskUseCase(
        taskRepository: TaskRepository,
        goalRepository: GoalRepository,
        projectRepository: ProjectRepository,
        lifeAreaRepository: LifeAreaRepository,
        idGenerator: IdGenerator,
        clock: Clock,
    ): CreateTaskUseCase =
        CreateTaskUseCase(taskRepository, goalRepository, projectRepository, lifeAreaRepository, idGenerator, clock)

    @Provides
    @Suppress("LongParameterList") // One parameter per EditTaskUseCase constructor arg - see its own KDoc.
    fun provideEditTaskUseCase(
        taskRepository: TaskRepository,
        goalRepository: GoalRepository,
        projectRepository: ProjectRepository,
        lifeAreaRepository: LifeAreaRepository,
        clock: Clock,
        transaction: CompositionBatchTransaction,
        recurrenceRules: RecurrenceRuleRepository,
    ): EditTaskUseCase =
        EditTaskUseCase(
            taskRepository,
            goalRepository,
            projectRepository,
            lifeAreaRepository,
            clock,
            transaction,
            recurrenceRules,
        )

    @Provides
    fun provideDeleteTaskUseCase(
        taskRepository: TaskRepository,
        cancelReminderUseCase: CancelReminderUseCase,
        clock: Clock,
    ): DeleteTaskUseCase = DeleteTaskUseCase(taskRepository, cancelReminderUseCase, clock)
}
