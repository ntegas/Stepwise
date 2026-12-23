package com.stepwise.feature.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.SkillId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

// AddSkillSourceUseCase checks for duplicates before inserting. Serialize UI writes across screen instances.
private val skillWriteLock = Mutex()

@HiltViewModel
class SkillViewModel
    @Inject
    constructor(
        private val auth: AuthRepository,
        private val reader: SkillReader,
        private val actions: SkillActions,
    ) : ViewModel() {
        private val current = MutableStateFlow(SkillUiState())
        internal val state = current.asStateFlow()
        private var observer: Job? = null
        private var write: Job? = null

        fun refresh() {
            if (current.value.busy) return
            observer?.cancel()
            observer =
                viewModelScope.launch {
                    auth
                        .observeUserId()
                        .distinctUntilChanged()
                        .catch { emit(null) }
                        .collectLatest { owner ->
                            write?.cancel()
                            if (owner == null) {
                                current.value = SkillUiState(loading = false, error = true)
                            } else {
                                val prior = current.value
                                current.value =
                                    if (prior.owner == owner) {
                                        prior.copy(loading = true, error = false)
                                    } else {
                                        SkillUiState(owner = owner)
                                    }
                                reload(owner)
                            }
                        }
                }
        }

        fun create(title: String) = submit { actions.create(it, title) }

        fun rename(
            id: SkillId,
            title: String,
        ) = submit(id) { actions.rename(it, id, title) }

        fun delete(id: SkillId) = submit(id) { actions.delete(it, id) }

        internal fun toggle(
            id: SkillId,
            source: SkillChoice,
        ) {
            if (source in current.value.choices[id].orEmpty()) {
                submit(id) { actions.toggle(it, id, source) }
            }
        }

        fun clearError() = current.update { it.copy(error = false) }

        fun consumeCreated() = current.update { it.copy(createdId = null) }

        private fun submit(
            id: SkillId? = null,
            action: suspend (UserId) -> AppResult<SkillId?>,
        ) {
            val before = current.value
            val owner = before.owner ?: return
            val unknownSkill = id != null && before.rows.none { it.skillId == id }
            if (before.loading || before.busy || unknownSkill) return
            current.value = before.copy(busy = true, error = false, createdId = null)
            write =
                viewModelScope.launch {
                    flow {
                        val result =
                            skillWriteLock.withLock {
                                if (auth.observeUserId().first() == owner) action(owner) else null
                            }
                        emit(result)
                    }.catch { failed(owner) }.collect { result ->
                        if (current.value.owner == owner) {
                            if (result is AppResult.Success) {
                                current.update { it.copy(revision = it.revision + 1, createdId = result.value) }
                                reload(owner)
                            } else {
                                failed(owner)
                            }
                        }
                    }
                }
        }

        private suspend fun reload(owner: UserId) {
            flow { emit(reader.read(owner)) }.catch { failed(owner) }.collect { result ->
                if (result is AppResult.Success) {
                    current.update { prior ->
                        if (prior.owner == owner) {
                            result.value.copy(revision = prior.revision, createdId = prior.createdId)
                        } else {
                            prior
                        }
                    }
                } else {
                    failed(owner)
                }
            }
        }

        private fun failed(owner: UserId) {
            current.update {
                if (it.owner == owner) it.copy(busy = false, loading = false, error = true) else it
            }
        }
    }
