package com.stepwise.app.di

import com.stepwise.core.common.Clock
import com.stepwise.core.common.IdGenerator
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.GoalActivityLinkRepository
import com.stepwise.domain.repository.GoalRepository
import com.stepwise.domain.repository.SkillRepository
import com.stepwise.domain.repository.SkillSourceRepository
import com.stepwise.domain.usecase.AddSkillSourceUseCase
import com.stepwise.domain.usecase.CreateSkillUseCase
import com.stepwise.domain.usecase.DeleteSkillUseCase
import com.stepwise.domain.usecase.EditSkillUseCase
import com.stepwise.domain.usecase.GetLifetimePracticeHoursUseCase
import com.stepwise.domain.usecase.GetSkillLevelsUseCase
import com.stepwise.domain.usecase.RemoveSkillSourceUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** FB-D08 bucket 4's Skills Use Cases (`ADR-029`). */
@Module
@InstallIn(SingletonComponent::class)
object SkillUseCaseModule {
    @Provides
    fun provideCreateSkillUseCase(
        skillRepository: SkillRepository,
        idGenerator: IdGenerator,
        clock: Clock,
    ): CreateSkillUseCase = CreateSkillUseCase(skillRepository, idGenerator, clock)

    @Provides
    fun provideEditSkillUseCase(
        skillRepository: SkillRepository,
        clock: Clock,
    ): EditSkillUseCase = EditSkillUseCase(skillRepository, clock)

    @Provides
    fun provideDeleteSkillUseCase(
        skillRepository: SkillRepository,
        clock: Clock,
    ): DeleteSkillUseCase = DeleteSkillUseCase(skillRepository, clock)

    @Provides
    @Suppress("LongParameterList") // Hilt supplies the same collaborators as the use case constructor.
    fun provideAddSkillSourceUseCase(
        skillRepository: SkillRepository,
        skillSourceRepository: SkillSourceRepository,
        activityRepository: ActivityRepository,
        goalRepository: GoalRepository,
        idGenerator: IdGenerator,
        clock: Clock,
    ): AddSkillSourceUseCase =
        AddSkillSourceUseCase(
            skillRepository,
            skillSourceRepository,
            activityRepository,
            goalRepository,
            idGenerator,
            clock,
        )

    @Provides
    fun provideRemoveSkillSourceUseCase(
        skillRepository: SkillRepository,
        skillSourceRepository: SkillSourceRepository,
        clock: Clock,
    ): RemoveSkillSourceUseCase = RemoveSkillSourceUseCase(skillRepository, skillSourceRepository, clock)

    @Provides
    @Suppress("LongParameterList") // Hilt supplies the same collaborators as the use case constructor.
    fun provideGetSkillLevelsUseCase(
        skillRepository: SkillRepository,
        skillSourceRepository: SkillSourceRepository,
        activityRepository: ActivityRepository,
        goalRepository: GoalRepository,
        goalActivityLinkRepository: GoalActivityLinkRepository,
        getLifetimePracticeHoursUseCase: GetLifetimePracticeHoursUseCase,
    ): GetSkillLevelsUseCase =
        GetSkillLevelsUseCase(
            skillRepository,
            skillSourceRepository,
            activityRepository,
            goalRepository,
            goalActivityLinkRepository,
            getLifetimePracticeHoursUseCase,
        )
}
