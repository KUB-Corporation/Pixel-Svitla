package com.kub.pixel_svitla.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kub.pixel_svitla.data.KYIV_ZONE
import com.kub.pixel_svitla.data.ScheduleDay
import com.kub.pixel_svitla.data.ScheduleRepository
import com.kub.pixel_svitla.data.ScheduleUiState
import com.kub.pixel_svitla.notifications.PixelNotifications
import com.kub.pixel_svitla.notifications.ScheduleMonitorWorker
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalCoroutinesApi::class)
class ScheduleViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ScheduleRepository(application)
    private val selectedDay = MutableStateFlow(ScheduleDay.TODAY)
    private val isRefreshing = MutableStateFlow(false)
    private val lastError = MutableStateFlow<String?>(null)
    private val syncStatus = MutableStateFlow("Перевірка...")
    private val lastSyncTimeText = MutableStateFlow("—")
    private val _state = MutableStateFlow(ScheduleUiState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val diffFlow = repository.selectedQueue.flatMapLatest { queue ->
                repository.diffForQueue(queue)
            }
            val coreFlow = combine(
                repository.selectedQueue,
                repository.cachedSchedule,
                repository.historyByDate,
                diffFlow,
                selectedDay
            ) { queue, schedule, history, diff, day ->
                ScheduleUiState(
                    selectedQueue = queue,
                    selectedDay = day,
                    schedule = schedule,
                    historyByDate = history,
                    scheduleDiff = diff
                )
            }
            val statusFlow = combine(
                isRefreshing,
                lastError,
                syncStatus,
                lastSyncTimeText,
                repository.notificationPreferences
            ) { refreshing, error, status, syncTime, notifications ->
                StatusBundle(refreshing, error, status, syncTime, notifications)
            }
            combine(coreFlow, statusFlow) { core, status ->
                core.copy(
                    isRefreshing = status.refreshing,
                    lastError = status.error,
                    syncStatus = status.syncStatus,
                    lastSyncTimeText = status.lastSyncTimeText,
                    notifications = status.notifications
                )
            }.collect { _state.value = it }
        }
        refresh()
    }

    fun selectQueue(queue: String) {
        viewModelScope.launch {
            repository.setSelectedQueue(queue)
            ScheduleMonitorWorker.enqueueNow(getApplication())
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
            ScheduleMonitorWorker.enqueueNow(getApplication())
        }
    }

    fun sendTestNotification(): Boolean {
        val queue = _state.value.selectedQueue
        if (!PixelNotifications.canPost(getApplication())) return false
        PixelNotifications.showTest(getApplication(), queue)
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
            val nowTime = DateTimeFormatter.ofPattern("HH:mm:ss")
                .withZone(KYIV_ZONE)
                .format(Instant.now())
            syncStatus.value = result.fold(
                onSuccess = { schedule ->
                    lastSyncTimeText.value = nowTime
                    if (schedule == previousSchedule) "Змін немає" else "Оновлено щойно"
                },
                onFailure = { "Помилка мережі" }
            )
            ScheduleMonitorWorker.enqueueNow(getApplication(), manual = true)
            isRefreshing.value = false
        }
    }

    private data class StatusBundle(
        val refreshing: Boolean,
        val error: String?,
        val syncStatus: String,
        val lastSyncTimeText: String,
        val notifications: com.kub.pixel_svitla.data.NotificationPreferences
    )
}
