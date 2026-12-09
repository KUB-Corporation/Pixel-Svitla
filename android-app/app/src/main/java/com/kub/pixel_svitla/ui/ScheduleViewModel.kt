package com.kub.pixel_svitla.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kub.pixel_svitla.data.ScheduleRepository
import com.kub.pixel_svitla.data.ScheduleUiState
import com.kub.pixel_svitla.data.ScheduleDay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ScheduleViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ScheduleRepository(application)
    private val selectedDay = MutableStateFlow(ScheduleDay.TODAY)
    private val isRefreshing = MutableStateFlow(false)
    private val lastError = MutableStateFlow<String?>(null)
    private val _state = MutableStateFlow(ScheduleUiState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                repository.selectedQueue,
                repository.cachedSchedule,
                selectedDay,
                isRefreshing,
                lastError
            ) { queue, schedule, day, refreshing, error ->
                ScheduleUiState(queue, day, schedule, refreshing, error)
            }.collect { _state.value = it }
        }
        refresh()
    }

    fun selectQueue(queue: String) {
        viewModelScope.launch { repository.setSelectedQueue(queue) }
    }

    fun selectDay(day: ScheduleDay) {
        selectedDay.value = day
    }

    fun refresh() {
        if (isRefreshing.value) return
        viewModelScope.launch {
            isRefreshing.value = true
            lastError.value = null
            val result = repository.refresh()
            lastError.value = result.exceptionOrNull()?.let { "Помилка мережі" }
            isRefreshing.value = false
        }
    }
}
