package com.kub.pixel_svitla.notifications

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.kub.pixel_svitla.data.ScheduleDocument
import com.kub.pixel_svitla.data.ScheduleRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class LiveStatusService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var repository: ScheduleRepository

    @Volatile
    private var latestSchedule: ScheduleDocument? = null

    @Volatile
    private var latestQueue: String = "1.1"

    @Volatile
    private var isScreenInteractive: Boolean = true

    private var tickerJob: Job? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    isScreenInteractive = true
                    startTicker()
                }
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    tickerJob?.cancel()
                    tickerJob = null
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = ScheduleRepository(applicationContext)
        PixelNotifications.initialize(applicationContext)

        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenInteractive = powerManager?.isInteractive ?: true

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        val initialNotification = PixelNotifications.buildLiveStatusNotification(
            applicationContext,
            latestSchedule,
            latestQueue
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                PixelNotifications.STATUS_ID,
                initialNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(PixelNotifications.STATUS_ID, initialNotification)
        }

        serviceScope.launch {
            combine(repository.cachedSchedule, repository.selectedQueue) { schedule, queue ->
                schedule to queue
            }.collect { (schedule, queue) ->
                latestSchedule = schedule
                latestQueue = queue
                postUpdate()
            }
        }

        if (isScreenInteractive) {
            startTicker()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!PixelNotifications.canPost(applicationContext)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenInteractive = powerManager?.isInteractive ?: true
        postUpdate()
        if (isScreenInteractive) {
            startTicker()
        }
        return START_STICKY
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = serviceScope.launch {
            while (isActive && isScreenInteractive) {
                postUpdate()
                val nowMillis = System.currentTimeMillis()
                val sleepMillis = 1000L - (nowMillis % 1000L)
                delay(sleepMillis.coerceIn(200L, 1000L))
            }
        }
    }

    private fun postUpdate() {
        if (!PixelNotifications.canPost(applicationContext)) return
        val notification = PixelNotifications.buildLiveStatusNotification(
            applicationContext,
            latestSchedule,
            latestQueue
        )
        runCatching {
            NotificationManagerCompat.from(applicationContext)
                .notify(PixelNotifications.STATUS_ID, notification)
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenReceiver) }
        tickerJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        fun startOrUpdate(context: Context) {
            if (!PixelNotifications.canPost(context)) return
            val intent = Intent(context, LiveStatusService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, LiveStatusService::class.java))
            }
        }
    }
}
