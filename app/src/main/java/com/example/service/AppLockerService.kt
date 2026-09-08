package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.security.SecurityManager
import com.example.ui.lock.LockOverlayActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AppLockerService : Service() {

    companion object {
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "app_locker_foreground_channel"
        private const val CHANNEL_NAME = "App Locker Protection Service"
        const val ACTION_START = "ACTION_START_APP_LOCKER_SERVICE"
        const val ACTION_STOP = "ACTION_STOP_APP_LOCKER_SERVICE"

        fun start(context: Context) {
            val intent = Intent(context, AppLockerService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, AppLockerService::class.java).apply {
                action = ACTION_STOP
            }
            context.stopService(intent)
        }
    }

    private val serviceScope = CoroutineScope(Dispatchers.Default + Job())
    private lateinit var securityManager: SecurityManager
    private var usageStatsManager: UsageStatsManager? = null

    private var lockedPackages: Set<String> = emptySet()
    private var isServiceEnabled: Boolean = true
    private var relockTimeoutSeconds: Int = 0
    private var lastObservedForegroundPackage: String? = null
    private var launcherPackages: Set<String> = emptySet()

    override fun onCreate() {
        super.onCreate()
        securityManager = SecurityManager.getInstance(applicationContext)
        usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        launcherPackages = queryLauncherPackages()

        createNotificationChannel()
        val notification = createNotification()

        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            foregroundType
        )

        observeSettings()
        startMonitoringLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    private fun observeSettings() {
        serviceScope.launch {
            securityManager.lockedPackagesFlow.collectLatest { set ->
                lockedPackages = set
            }
        }

        serviceScope.launch {
            securityManager.isServiceEnabledFlow.collectLatest { enabled ->
                isServiceEnabled = enabled
            }
        }

        serviceScope.launch {
            securityManager.relockTimeoutFlow.collectLatest { timeout ->
                relockTimeoutSeconds = timeout
            }
        }
    }

    private fun startMonitoringLoop() {
        serviceScope.launch {
            while (isActive) {
                if (isServiceEnabled && lockedPackages.isNotEmpty()) {
                    checkForegroundApp()
                }
                delay(250) // Fast polling for snappy lock screen response
            }
        }
    }

    private fun checkForegroundApp() {
        val topPackage = getTopPackageName() ?: return
        val myPackage = packageName

        // If user returned to home launcher, reset temporary unlocked session
        if (launcherPackages.contains(topPackage)) {
            if (SecurityManager.currentUnlockedPackage != null && relockTimeoutSeconds == 0) {
                SecurityManager.clearUnlockedPackage()
            }
            lastObservedForegroundPackage = topPackage
            return
        }

        // If top package is our own app or lock overlay, ignore
        if (topPackage == myPackage || topPackage == "android" || topPackage == "com.android.systemui") {
            return
        }

        // If user switched away from previously unlocked package to a DIFFERENT app
        val previouslyUnlocked = SecurityManager.currentUnlockedPackage
        if (previouslyUnlocked != null && previouslyUnlocked != topPackage) {
            if (relockTimeoutSeconds == 0) {
                SecurityManager.clearUnlockedPackage()
            }
        }

        // Check if top package is locked
        if (lockedPackages.contains(topPackage)) {
            val isUnlocked = SecurityManager.isPackageUnlocked(topPackage, relockTimeoutSeconds)
            if (!isUnlocked) {
                launchLockScreen(topPackage)
            }
        }

        lastObservedForegroundPackage = topPackage
    }

    private fun getTopPackageName(): String? {
        val manager = usageStatsManager ?: return null
        val endTime = System.currentTimeMillis()
        val startTime = endTime - 10_000L

        val events = manager.queryEvents(startTime, endTime)
        val event = UsageEvents.Event()
        var topPackage: String? = null
        var lastEventTime = 0L

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val isForeground = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                        event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            } else {
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            }

            if (isForeground && event.timeStamp > lastEventTime) {
                lastEventTime = event.timeStamp
                topPackage = event.packageName
            }
        }

        if (topPackage != null) return topPackage

        // Fallback using queryUsageStats
        val statsList = manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startTime, endTime)
        return statsList?.maxByOrNull { it.lastTimeUsed }?.packageName
    }

    private fun launchLockScreen(targetPackage: String) {
        val intent = Intent(this, LockOverlayActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
            putExtra(LockOverlayActivity.EXTRA_PACKAGE_NAME, targetPackage)
        }
        startActivity(intent)
    }

    private fun queryLauncherPackages(): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
        }
        val resolveInfos = packageManager.queryIntentActivities(
            intent,
            PackageManager.MATCH_DEFAULT_ONLY
        )
        return resolveInfos.map { it.activityInfo.packageName }.toSet()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Monitors and locks protected applications"
                setShowBadge(false)
            }
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager?.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.service_notification_title))
            .setContentText(getString(R.string.service_notification_desc))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }
}
