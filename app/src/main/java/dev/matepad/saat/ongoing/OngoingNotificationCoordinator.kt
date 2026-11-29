package dev.matepad.saat.ongoing

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.widget.RemoteViews
import dev.matepad.saat.MainActivity
import dev.matepad.saat.R
import dev.matepad.saat.stopwatch.StopwatchActionReceiver
import dev.matepad.saat.stopwatch.StopwatchStore
import dev.matepad.saat.timer.TimerItem
import dev.matepad.saat.timer.TimerRuntime
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object OngoingNotificationCoordinator {
    private const val STOPWATCH_PREFS = "stopwatch_state"
    private const val MIGRATION_PREFS = "ongoing_channel_migration"
    private const val KEY_STOPWATCH_MIGRATION_DECLINED = "stopwatch_migration_declined"

    private val lock = Any()
    private var attachedAppContext: Context? = null
    private var stopwatchListener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private val trackedTimerTags = mutableSetOf<String>()

    private data class ResolvedStopwatchChannel(
        val resolution: StopwatchChannelResolution,
        val channel: NotificationChannel?
    )

    fun attach(context: Context) {
        val appContext = context.applicationContext
        synchronized(lock) {
            if (attachedAppContext == null) {
                val prefs = appContext.getSharedPreferences(STOPWATCH_PREFS, Context.MODE_PRIVATE)
                val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
                    syncStopwatch(appContext)
                }
                prefs.registerOnSharedPreferenceChangeListener(listener)
                stopwatchListener = listener
                attachedAppContext = appContext
            }
        }
        syncAll(appContext)
    }

    fun syncAll(context: Context) {
        val appContext = context.applicationContext
        syncStopwatch(appContext)
        TimerRuntime(appContext).timeChanged()
    }

    fun acceptStopwatchChannelMigration(context: Context) {
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
        appContext.getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_STOPWATCH_MIGRATION_DECLINED, false)
            .apply()
        createChannel(manager, stopwatchChannelSpec())
        collectActiveStopwatchNotifications(manager).forEach { active ->
            safeCancel(manager, active.tag, active.notificationId)
        }
        safeCancel(manager, OngoingNotificationIds.STOPWATCH_TAG, OngoingNotificationIds.STOPWATCH_NOTIFICATION_ID)
        syncStopwatch(appContext)
    }

    fun declineStopwatchChannelMigration(context: Context) {
        val appContext = context.applicationContext
        appContext.getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_STOPWATCH_MIGRATION_DECLINED, true)
            .apply()
    }

    fun inspectBanners(
        context: Context,
        hasRequestedPostNotifications: Boolean,
        shouldShowPostNotificationsRationale: Boolean
    ): List<NotificationBannerSpec> {
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return emptyList()
        val granted = Build.VERSION.SDK_INT < 33 ||
            appContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val notificationsEnabled = manager.areNotificationsEnabled()
        val appLevelBanner = planNotificationBanner(
            sdkInt = Build.VERSION.SDK_INT,
            postNotificationsGranted = granted,
            hasRequestedPostNotifications = hasRequestedPostNotifications,
            shouldShowPostNotificationsRationale = shouldShowPostNotificationsRationale,
            notificationsEnabled = notificationsEnabled,
            ongoingChannelImportance = OngoingNotificationIds.CHANNEL_DEFAULT_IMPORTANCE
        )
        if (appLevelBanner != null) return listOf(appLevelBanner)

        val banners = mutableListOf<NotificationBannerSpec>()
        val declined = isStopwatchMigrationDeclined(appContext)
        val resolvedStopwatch = resolveActiveStopwatchChannel(appContext, manager)
        val stopwatchImportance = resolvedStopwatch.channel?.importance ?: NotificationManager.IMPORTANCE_NONE
        val stopwatchVisibility = resolvedStopwatch.channel?.lockscreenVisibility ?: Notification.VISIBILITY_PUBLIC
        planStopwatchNotificationBanner(
            sdkInt = Build.VERSION.SDK_INT,
            postNotificationsGranted = granted,
            hasRequestedPostNotifications = hasRequestedPostNotifications,
            shouldShowPostNotificationsRationale = shouldShowPostNotificationsRationale,
            notificationsEnabled = notificationsEnabled,
            resolution = resolvedStopwatch.resolution,
            activeChannelImportance = stopwatchImportance,
            activeChannelLockscreenVisibility = stopwatchVisibility,
            migrationDeclined = declined
        )?.let(banners::add)

        val legacyTimerChannel = manager.getNotificationChannel(OngoingNotificationIds.CHANNEL_ID)
        if (legacyTimerChannel != null) {
            planNotificationBanner(
                sdkInt = Build.VERSION.SDK_INT,
                postNotificationsGranted = granted,
                hasRequestedPostNotifications = hasRequestedPostNotifications,
                shouldShowPostNotificationsRationale = shouldShowPostNotificationsRationale,
                notificationsEnabled = notificationsEnabled,
                ongoingChannelImportance = legacyTimerChannel.importance,
                ongoingChannelLockscreenVisibility = legacyTimerChannel.lockscreenVisibility,
                channelId = OngoingNotificationIds.CHANNEL_ID,
                channelTabs = OngoingNotificationIds.TAB_TIMER..OngoingNotificationIds.TAB_TIMER
            )?.let(banners::add)
        }
        return banners
    }

    fun syncStopwatch(context: Context) {
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
        val resolved = resolveActiveStopwatchChannel(appContext, manager)
        val activeChannelId = resolved.resolution.activeChannelId
        val canPostStopwatch = canPostOnChannel(appContext, manager, resolved.channel)
        val activeNotifications = collectActiveStopwatchNotifications(manager)

        val spec = if (canPostStopwatch) {
            val prefs = appContext.getSharedPreferences(STOPWATCH_PREFS, Context.MODE_PRIVATE)
            val currentBoot = Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT, -1)
            val monotonicNow = SystemClock.elapsedRealtime()
            val state = parseStopwatchState(
                accumulated = prefs.getLong(StopwatchStore.KEY_ACCUMULATED, 0L),
                savedStart = prefs.getLong(StopwatchStore.KEY_STARTED, -1L),
                savedBoot = prefs.getInt(StopwatchStore.KEY_BOOT, -2),
                currentBoot = currentBoot,
                lapsRaw = prefs.getString(StopwatchStore.KEY_LAPS, ""),
                monotonicNow = monotonicNow,
                sessionId = prefs.getLong(StopwatchStore.KEY_SESSION_ID, 0L)
            )
            planStopwatchNotification(
                state = state,
                wallNow = System.currentTimeMillis(),
                monotonicNow = monotonicNow
            )
        } else {
            null
        }

        val syncPlan = planStopwatchSync(
            spec = spec,
            canPost = canPostStopwatch,
            activeChannelId = activeChannelId,
            activeNotifications = activeNotifications
        )
        syncPlan.toCancel.forEach { key ->
            safeCancel(manager, key.tag, key.notificationId)
        }
        val postSpec = syncPlan.toPost ?: return
        val postChannelId = syncPlan.postChannelId ?: return

        val category = if (Build.VERSION.SDK_INT >= 31) {
            Notification.CATEGORY_STOPWATCH
        } else {
            Notification.CATEGORY_PROGRESS
        }
        val collapsedView = buildStopwatchRemoteViews(appContext, postSpec)
        val expandedView = buildStopwatchRemoteViews(appContext, postSpec)
        val builder = Notification.Builder(appContext, postChannelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(postSpec.title)
            .setContentText(postSpec.text)
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setCustomContentView(collapsedView)
            .setCustomBigContentView(expandedView)
            .setUsesChronometer(false)
            .setShowWhen(false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(category)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(
                openTabIntent(
                    appContext,
                    OngoingNotificationIds.TAB_STOPWATCH,
                    OngoingNotificationIds.OPEN_STOPWATCH_REQUEST_CODE
                )
            )
        postSpec.actions.forEach { actionSpec ->
            val actionBuilder = Notification.Action.Builder(
                null,
                actionSpec.label,
                stopwatchActionIntent(appContext, actionSpec)
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                actionBuilder.setAuthenticationRequired(actionSpec.authenticationRequired)
            }
            builder.addAction(actionBuilder.build())
        }
        safeNotify(manager, postSpec.tag, postSpec.notificationId, builder.build())
    }

    fun syncTimers(context: Context, items: List<TimerItem>) {
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
        val activeTags = collectActiveTimerTags(manager)
        val hasRunningTimer = items.any { it.start != null && it.ringing == 0L }
        if (!hasRunningTimer && activeTags.isEmpty()) {
            return
        }
        val timerChannel = createChannel(manager, legacyOngoingChannelSpec())
        if (!canPostOnChannel(appContext, manager, timerChannel)) {
            activeTags.forEach { tag ->
                safeCancel(manager, tag, OngoingNotificationIds.TIMER_NOTIFICATION_ID)
            }
            synchronized(lock) { trackedTimerTags.clear() }
            return
        }

        val runtime = TimerRuntime(appContext)
        val wallNow = System.currentTimeMillis()
        val monotonicNow = SystemClock.elapsedRealtime()
        val zone = ZoneId.systemDefault()
        val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
        val snapshots = items.map {
            TimerSnapshot(
                id = it.id,
                label = it.label,
                totalMillis = it.total,
                remainingMillis = it.remaining,
                startedAt = it.start,
                ringing = it.ringing
            )
        }
        val plan = planTimerNotifications(
            timers = snapshots,
            activeTags = activeTags,
            wallNow = wallNow,
            monotonicNow = monotonicNow,
            formatEndTime = { targetWall ->
                Instant.ofEpochMilli(targetWall).atZone(zone).format(timeFormatter)
            },
            exactAlarmAllowed = runtime.exactAllowed()
        )

        for (tag in plan.toCancelTags) {
            safeCancel(manager, tag, OngoingNotificationIds.TIMER_NOTIFICATION_ID)
        }

        val openTimers = openTabIntent(
            appContext,
            OngoingNotificationIds.TAB_TIMER,
            OngoingNotificationIds.OPEN_TIMER_REQUEST_CODE
        )
        for (spec in plan.toPost) {
            val notification = Notification.Builder(appContext, OngoingNotificationIds.CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(spec.title)
                .setContentText(spec.text)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setShowWhen(true)
                .setWhen(spec.chronometerTargetWallMillis)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSortKey(spec.sortKey)
                .setCategory(Notification.CATEGORY_PROGRESS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(openTimers)
                .addAction(
                    Notification.Action.Builder(
                        null,
                        "Duraklat",
                        runtime.action(TimerRuntime.PAUSE, spec.timerId, 0L)
                    ).build()
                )
                .addAction(
                    Notification.Action.Builder(
                        null,
                        "İptal",
                        runtime.action(TimerRuntime.CANCEL, spec.timerId, 0L)
                    ).build()
                )
                .build()
            safeNotify(manager, spec.tag, spec.notificationId, notification)
        }

        synchronized(lock) {
            trackedTimerTags.removeAll(plan.toCancelTags)
            plan.toPost.forEach { trackedTimerTags.add(it.tag) }
        }
    }

    private fun buildStopwatchRemoteViews(
        context: Context,
        spec: StopwatchNotificationSpec
    ): RemoteViews = RemoteViews(context.packageName, R.layout.notification_stopwatch).apply {
        setTextViewText(R.id.stopwatch_notification_title, spec.title)
        setTextViewText(R.id.stopwatch_notification_subtitle, spec.text)
        setChronometerCountDown(R.id.stopwatch_notification_chronometer, false)
        setChronometer(
            R.id.stopwatch_notification_chronometer,
            spec.chronometerBaseElapsedMillis,
            null,
            true
        )
    }

    private fun isStopwatchMigrationDeclined(context: Context): Boolean =
        context.getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_STOPWATCH_MIGRATION_DECLINED, false)

    private fun NotificationChannel.toSnapshot(): ChannelStateSnapshot {
        val userSetImp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            hasUserSetImportance()
        } else {
            null
        }
        val userSetSnd = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            hasUserSetSound()
        } else {
            null
        }
        return ChannelStateSnapshot(
            id = id,
            importance = importance,
            lockscreenVisibility = lockscreenVisibility,
            hasSound = sound != null,
            vibrationEnabled = shouldVibrate(),
            userSetImportance = userSetImp,
            userSetSound = userSetSnd
        )
    }

    private fun resolveActiveStopwatchChannel(
        appContext: Context,
        manager: NotificationManager
    ): ResolvedStopwatchChannel {
        val dedicated = manager.getNotificationChannel(OngoingNotificationIds.STOPWATCH_CHANNEL_ID)
        val legacy = manager.getNotificationChannel(OngoingNotificationIds.CHANNEL_ID)
        val declined = isStopwatchMigrationDeclined(appContext)
        val resolution = resolveStopwatchChannelPlan(
            dedicatedChannel = dedicated?.toSnapshot(),
            legacyChannel = legacy?.toSnapshot(),
            migrationDeclined = declined
        )
        val channel = when (resolution.mode) {
            StopwatchChannelResolutionMode.USE_DEDICATED,
            StopwatchChannelResolutionMode.CREATE_DEDICATED_CLEAN_INSTALL ->
                createChannel(manager, stopwatchChannelSpec())
            StopwatchChannelResolutionMode.USE_LEGACY ->
                legacy ?: createChannel(manager, legacyOngoingChannelSpec())
        }
        return ResolvedStopwatchChannel(resolution = resolution, channel = channel)
    }

    private fun createChannel(
        manager: NotificationManager,
        spec: NotificationChannelSpec
    ): NotificationChannel? {
        val channel = NotificationChannel(spec.id, spec.name, spec.importance).apply {
            if (!spec.hasSound) setSound(null, null)
            enableVibration(spec.vibrationEnabled)
            enableLights(spec.lightsEnabled)
            setShowBadge(spec.showBadge)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
        return manager.getNotificationChannel(spec.id)
    }

    private fun canPostOnChannel(
        context: Context,
        manager: NotificationManager,
        channel: NotificationChannel?
    ): Boolean {
        val granted = Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val importance = channel?.importance ?: NotificationManager.IMPORTANCE_NONE
        return shouldPostOngoingNotifications(
            sdkInt = Build.VERSION.SDK_INT,
            postNotificationsGranted = granted,
            notificationsEnabled = manager.areNotificationsEnabled(),
            channelImportance = importance
        )
    }

    private fun collectActiveStopwatchNotifications(
        manager: NotificationManager
    ): List<ActiveStopwatchNotification> = runCatching {
        manager.activeNotifications
            .filter {
                it.id == OngoingNotificationIds.STOPWATCH_NOTIFICATION_ID ||
                    it.tag == OngoingNotificationIds.STOPWATCH_TAG
            }
            .map {
                ActiveStopwatchNotification(
                    tag = it.tag,
                    notificationId = it.id,
                    channelId = it.notification?.channelId
                )
            }
    }.getOrDefault(emptyList())

    private fun collectActiveTimerTags(manager: NotificationManager): Set<String> {
        val tags = mutableSetOf<String>()
        synchronized(lock) { tags.addAll(trackedTimerTags) }
        runCatching {
            manager.activeNotifications
                .filter { it.id == OngoingNotificationIds.TIMER_NOTIFICATION_ID }
                .mapNotNullTo(tags) { it.tag }
        }
        return tags
    }

    internal fun openTabIntent(context: Context, tabIndex: Int, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(OngoingNotificationIds.EXTRA_TAB, tabIndex)
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun stopwatchActionIntent(
        context: Context,
        action: StopwatchNotificationActionSpec
    ): PendingIntent {
        val intent = Intent(context, StopwatchActionReceiver::class.java)
            .setAction(action.intentAction)
            .putExtra(OngoingNotificationIds.EXTRA_STOPWATCH_SESSION_ID, action.sessionId)
            .putExtra(OngoingNotificationIds.EXTRA_STOPWATCH_STARTED_AT, action.startedAtElapsedMillis)
        return PendingIntent.getBroadcast(
            context,
            action.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun safeNotify(
        manager: NotificationManager,
        tag: String,
        id: Int,
        notification: Notification
    ) {
        try {
            manager.notify(tag, id, notification)
        } catch (_: SecurityException) {
            // Bildirim izni çalışma anında geri alındıysa uygulamayı düşürme.
        }
    }

    private fun safeCancel(manager: NotificationManager, tag: String?, id: Int) {
        runCatching {
            if (tag == null) manager.cancel(id) else manager.cancel(tag, id)
        }
    }
}
