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
    private val syncStatus = MutableStateFlow("Перевірка...")
    private val _state = MutableStateFlow(ScheduleUiState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                repository.selectedQueue,
                repository.cachedSchedule,
                selectedDay,
                isRefreshing
            ) { queue, schedule, day, refreshing ->
                ScheduleUiState(queue, day, schedule, refreshing)
            }.let { coreState ->
                combine(
                    coreState,
                    lastError,
                    syncStatus,
                    repository.notificationPreferences
                ) { current, error, status, notifications ->
                    current.copy(lastError = error, syncStatus = status, notifications = notifications)
                }
            }.collect { _state.value = it }
        }
        refresh()
    }

    fun selectQueue(queue: String) {
        viewModelScope.launch {
            repository.setSelectedQueue(queue)
            com.kub.pixel_svitla.notifications.ScheduleMonitorWorker.enqueueNow(getApplication())
        }
    }

    fun selectDay(day: ScheduleDay) {
        selectedDay.value = day
    }

    fun setNotificationPreferences(
        scheduleChanges: Boolean,
        powerEvents: Boolean,
        outageReminder: Boolean
    ) {
        viewModelScope.launch {
            repository.setNotificationPreferences(scheduleChanges, powerEvents, outageReminder)
            com.kub.pixel_svitla.notifications.ScheduleMonitorWorker.enqueueNow(getApplication())
        }
    }

    fun sendTestNotification(): Boolean {
        val queue = _state.value.selectedQueue
        if (!com.kub.pixel_svitla.notifications.PixelNotifications.canPost(getApplication())) return false
        com.kub.pixel_svitla.notifications.PixelNotifications.showTest(getApplication(), queue)
        return true
    }

    fun refresh() {
        if (isRefreshing.value) return
        viewModelScope.launch {
            isRefreshing.value = true
            lastError.value = null
            val previousSchedule = _state.value.schedule
            val result = repository.refresh()
            lastError.value = result.exceptionOrNull()?.let { "Помилка мережі" }
            syncStatus.value = result.fold(
                onSuccess = { schedule ->
                    if (schedule == previousSchedule) "Змін немає" else "Оновлено щойно"
                },
                onFailure = { "Помилка мережі" }
            )
            com.kub.pixel_svitla.notifications.ScheduleMonitorWorker.enqueueNow(
                getApplication(),
                manual = true
            )
            isRefreshing.value = false
        }
    }
}
