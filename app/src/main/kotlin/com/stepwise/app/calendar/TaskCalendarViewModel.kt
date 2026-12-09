package com.stepwise.app.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.model.TaskId
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

internal data class CalendarUiState(
    val overview: CalendarOverview? = null,
    val busy: Boolean = false,
    val failed: Boolean = false,
)

@HiltViewModel
internal class TaskCalendarViewModel
    @Inject
    constructor(
        private val sync: TaskCalendarSync,
    ) : ViewModel() {
        private val mutable = MutableStateFlow(CalendarUiState())
        val state = mutable.asStateFlow()

        fun refresh() = update { true }

        fun connect(
            id: TaskId,
            calendar: PhoneCalendar,
            minutes: Int?,
        ) = update { sync.connect(id, calendar, minutes) }

        fun resolve(
            id: TaskId,
            conflict: CalendarStatus.Conflict,
            usePhoneDate: Boolean,
        ) = update { sync.resolve(id, conflict, usePhoneDate) }

        fun beginTaskEdit(id: TaskId) {
            sync.editedTask = id
        }

        fun endTaskEdit(id: TaskId) {
            if (sync.editedTask == id) sync.editedTask = null
        }

        fun afterTaskSave(
            id: TaskId,
            onDone: () -> Unit,
        ) {
            endTaskEdit(id)
            viewModelScope.launch {
                sync.refreshLinked()
                onDone()
            }
        }

        private fun update(operation: suspend () -> Boolean) {
            if (mutable.value.busy) return
            mutable.value = mutable.value.copy(busy = true, failed = false)
            viewModelScope.launch {
                try {
                    val success = operation()
                    mutable.value = CalendarUiState(sync.refresh(), failed = !success)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    mutable.value = mutable.value.copy(busy = false, failed = true)
                }
            }
        }
    }
