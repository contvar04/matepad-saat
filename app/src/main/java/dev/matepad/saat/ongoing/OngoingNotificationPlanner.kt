package dev.matepad.saat.ongoing

import dev.matepad.saat.stopwatch.StopwatchState
import dev.matepad.saat.timer.remainingMillis
import java.util.Locale

internal enum class StopwatchNotificationActionKind {
    STOP,
    RESET
}

internal data class StopwatchNotificationActionSpec(
    val kind: StopwatchNotificationActionKind,
    val intentAction: String,
    val label: String,
    val requestCode: Int,
    val authenticationRequired: Boolean,
    val sessionId: Long,
    val startedAtElapsedMillis: Long
)

internal data class StopwatchActionResult(
    val applied: Boolean,
    val nextState: StopwatchState
)

internal data class StopwatchNotificationSpec(
    val tag: String,
    val notificationId: Int,
    val title: String,
    val text: String,
    val chronometerBaseWallMillis: Long,
    val chronometerBaseElapsedMillis: Long,
    val lapCount: Int,
    val actions: List<StopwatchNotificationActionSpec> = emptyList()
)

internal data class TimerSnapshot(
    val id: String,
    val label: String,
    val totalMillis: Long,
    val remainingMillis: Long,
    val startedAt: Long?,
    val ringing: Long
)

internal data class TimerNotificationSpec(
    val timerId: String,
    val tag: String,
    val notificationId: Int,
    val title: String,
    val text: String,
    val chronometerTargetWallMillis: Long,
    val sortKey: String
)

internal data class TimerSyncPlan(
    val toPost: List<TimerNotificationSpec>,
    val toCancelTags: Set<String>
)

internal enum class NotificationBannerAction {
    REQUEST_PERMISSION,
    OPEN_APP_SETTINGS,
    OPEN_CHANNEL_SETTINGS,
    MIGRATE_STOPWATCH_CHANNEL
}

internal data class NotificationBannerSpec(
    val message: String,
    val action: NotificationBannerAction,
    val tabs: IntRange,
    val channelId: String? = null,
    val primaryActionLabel: String? = null,
    val dismissActionLabel: String? = null
)

internal data class NotificationChannelSpec(
    val id: String,
    val name: String,
    val importance: Int,
    val hasSound: Boolean,
    val vibrationEnabled: Boolean,
    val lightsEnabled: Boolean,
    val showBadge: Boolean
)

internal data class ChannelStateSnapshot(
    val id: String,
    val importance: Int,
    val lockscreenVisibility: Int = 1,
    val hasSound: Boolean = false,
    val vibrationEnabled: Boolean = false,
    val userSetImportance: Boolean? = null,
    val userSetSound: Boolean? = null
)

internal enum class StopwatchChannelResolutionMode {
    USE_DEDICATED,
    CREATE_DEDICATED_CLEAN_INSTALL,
    USE_LEGACY
}

internal data class StopwatchChannelResolution(
    val activeChannelId: String,
    val mode: StopwatchChannelResolutionMode,
    val canOfferOptInMigration: Boolean
)

internal data class ActiveStopwatchNotification(
    val tag: String?,
    val notificationId: Int,
    val channelId: String?
)

internal data class NotificationKey(
    val tag: String?,
    val notificationId: Int
)

internal data class StopwatchSyncPlan(
    val toCancel: List<NotificationKey>,
    val toPost: StopwatchNotificationSpec?,
    val postChannelId: String?
)

internal fun stopwatchChannelSpec(): NotificationChannelSpec = NotificationChannelSpec(
    id = OngoingNotificationIds.STOPWATCH_CHANNEL_ID,
    name = OngoingNotificationIds.STOPWATCH_CHANNEL_NAME,
    importance = OngoingNotificationIds.CHANNEL_DEFAULT_IMPORTANCE,
    hasSound = false,
    vibrationEnabled = false,
    lightsEnabled = false,
    showBadge = false
)

internal fun legacyOngoingChannelSpec(): NotificationChannelSpec = NotificationChannelSpec(
    id = OngoingNotificationIds.CHANNEL_ID,
    name = OngoingNotificationIds.CHANNEL_NAME,
    importance = OngoingNotificationIds.CHANNEL_DEFAULT_IMPORTANCE,
    hasSound = false,
    vibrationEnabled = false,
    lightsEnabled = false,
    showBadge = false
)

internal fun resolveStopwatchChannelPlan(
    dedicatedChannel: ChannelStateSnapshot?,
    legacyChannel: ChannelStateSnapshot?,
    migrationDeclined: Boolean
): StopwatchChannelResolution {
    if (dedicatedChannel != null) {
        return StopwatchChannelResolution(
            activeChannelId = OngoingNotificationIds.STOPWATCH_CHANNEL_ID,
            mode = StopwatchChannelResolutionMode.USE_DEDICATED,
            canOfferOptInMigration = false
        )
    }
    if (legacyChannel == null) {
        return StopwatchChannelResolution(
            activeChannelId = OngoingNotificationIds.STOPWATCH_CHANNEL_ID,
            mode = StopwatchChannelResolutionMode.CREATE_DEDICATED_CLEAN_INSTALL,
            canOfferOptInMigration = false
        )
    }
    // API 31'de getOriginalImportance() public değildir ve hasUserSetImportance()==false tek başına
    // kullanıcının "Sessiz bildirimler"i bilerek açık bırakmasıyla ayrıştırılamaz; bu yüzden
    // eski LOW varsayılanında otomatik geçiş yapılmaz, yalnızca açık onaylı isteğe bağlı geçiş önerilir.
    val matchesLegacySilentLowDefault =
        legacyChannel.importance == 2 &&
            legacyChannel.lockscreenVisibility != -1 &&
            legacyChannel.userSetImportance != true &&
            legacyChannel.userSetSound != true &&
            !legacyChannel.hasSound &&
            !legacyChannel.vibrationEnabled
    return StopwatchChannelResolution(
        activeChannelId = OngoingNotificationIds.CHANNEL_ID,
        mode = StopwatchChannelResolutionMode.USE_LEGACY,
        canOfferOptInMigration = matchesLegacySilentLowDefault && !migrationDeclined
    )
}

internal fun planStopwatchNotificationBanner(
    sdkInt: Int,
    postNotificationsGranted: Boolean,
    hasRequestedPostNotifications: Boolean,
    shouldShowPostNotificationsRationale: Boolean,
    notificationsEnabled: Boolean,
    resolution: StopwatchChannelResolution,
    activeChannelImportance: Int,
    activeChannelLockscreenVisibility: Int = 1,
    migrationDeclined: Boolean = false
): NotificationBannerSpec? = planNotificationBanner(
    sdkInt = sdkInt,
    postNotificationsGranted = postNotificationsGranted,
    hasRequestedPostNotifications = hasRequestedPostNotifications,
    shouldShowPostNotificationsRationale = shouldShowPostNotificationsRationale,
    notificationsEnabled = notificationsEnabled,
    ongoingChannelImportance = activeChannelImportance,
    ongoingChannelLockscreenVisibility = activeChannelLockscreenVisibility,
    channelId = resolution.activeChannelId,
    channelTabs = OngoingNotificationIds.TAB_STOPWATCH..OngoingNotificationIds.TAB_STOPWATCH,
    offerChannelMigration = resolution.canOfferOptInMigration,
    suppressLowImportancePrompt = resolution.mode == StopwatchChannelResolutionMode.USE_LEGACY &&
        migrationDeclined &&
        activeChannelImportance == 2
)

internal fun planStopwatchSync(
    spec: StopwatchNotificationSpec?,
    canPost: Boolean,
    activeChannelId: String,
    activeNotifications: List<ActiveStopwatchNotification>
): StopwatchSyncPlan {
    val defaultKey = NotificationKey(
        tag = OngoingNotificationIds.STOPWATCH_TAG,
        notificationId = OngoingNotificationIds.STOPWATCH_NOTIFICATION_ID
    )
    if (!canPost || spec == null) {
        val keysToCancel = linkedSetOf<NotificationKey>()
        activeNotifications.forEach { keysToCancel.add(NotificationKey(it.tag, it.notificationId)) }
        keysToCancel.add(defaultKey)
        return StopwatchSyncPlan(
            toCancel = keysToCancel.toList(),
            toPost = null,
            postChannelId = null
        )
    }
    val desiredKey = NotificationKey(spec.tag, spec.notificationId)
    val keysToCancel = linkedSetOf<NotificationKey>()
    for (active in activeNotifications) {
        val key = NotificationKey(active.tag, active.notificationId)
        if (key != desiredKey || active.channelId != activeChannelId) {
            keysToCancel.add(key)
        }
    }
    return StopwatchSyncPlan(
        toCancel = keysToCancel.toList(),
        toPost = spec,
        postChannelId = activeChannelId
    )
}

internal fun planNotificationBanner(
    sdkInt: Int,
    postNotificationsGranted: Boolean,
    hasRequestedPostNotifications: Boolean,
    shouldShowPostNotificationsRationale: Boolean,
    notificationsEnabled: Boolean,
    ongoingChannelImportance: Int,
    ongoingChannelLockscreenVisibility: Int = 1,
    channelId: String = OngoingNotificationIds.CHANNEL_ID,
    channelTabs: IntRange = 2..3,
    offerChannelMigration: Boolean = false,
    suppressLowImportancePrompt: Boolean = false
): NotificationBannerSpec? {
    if (sdkInt >= 33 && !postNotificationsGranted) {
        val permanentlyDenied = hasRequestedPostNotifications && !shouldShowPostNotificationsRationale
        return if (permanentlyDenied) {
            NotificationBannerSpec(
                message = "Bildirim izni kapalı — Bildirim ayarlarını aç",
                action = NotificationBannerAction.OPEN_APP_SETTINGS,
                tabs = 1..3
            )
        } else {
            NotificationBannerSpec(
                message = "Alarm, kronometre ve sayaç için bildirim izni ver",
                action = NotificationBannerAction.REQUEST_PERMISSION,
                tabs = 1..3
            )
        }
    }
    if (!notificationsEnabled) {
        return NotificationBannerSpec(
            message = "Uygulama bildirimleri kapalı — Bildirim ayarlarını aç",
            action = NotificationBannerAction.OPEN_APP_SETTINGS,
            tabs = 1..3
        )
    }
    if (ongoingChannelImportance <= 0) {
        return NotificationBannerSpec(
            message = "Kronometre ve sayaç bildirim kanalı kapalı — Kanal ayarlarını aç",
            action = NotificationBannerAction.OPEN_CHANNEL_SETTINGS,
            tabs = channelTabs,
            channelId = channelId
        )
    }
    if (ongoingChannelLockscreenVisibility == -1) {
        return NotificationBannerSpec(
            message = "Kilit ekranı bildirimleri bu kanalda gizli — Kanal ayarlarını aç",
            action = NotificationBannerAction.OPEN_CHANNEL_SETTINGS,
            tabs = channelTabs,
            channelId = channelId
        )
    }
    if (ongoingChannelImportance < OngoingNotificationIds.CHANNEL_DEFAULT_IMPORTANCE) {
        if (offerChannelMigration) {
            return NotificationBannerSpec(
                message = "Kronometre eski sessiz kanalda — Kilit ekranı için yeni sessiz kanala geçilsin mi?",
                action = NotificationBannerAction.MIGRATE_STOPWATCH_CHANNEL,
                tabs = channelTabs,
                channelId = channelId,
                primaryActionLabel = "Yeni kanala geç",
                dismissActionLabel = "Kalsın"
            )
        }
        if (suppressLowImportancePrompt || channelTabs == OngoingNotificationIds.TAB_TIMER..OngoingNotificationIds.TAB_TIMER) {
            return null
        }
        return NotificationBannerSpec(
            message = "Kilit ekranı için kanal önceliği düşük — Kanal ayarlarını aç",
            action = NotificationBannerAction.OPEN_CHANNEL_SETTINGS,
            tabs = channelTabs,
            channelId = channelId
        )
    }
    return null
}

internal fun shouldPostOngoingNotifications(
    sdkInt: Int,
    postNotificationsGranted: Boolean,
    notificationsEnabled: Boolean,
    channelImportance: Int
): Boolean {
    if (sdkInt >= 33 && !postNotificationsGranted) return false
    if (!notificationsEnabled) return false
    return channelImportance > 0
}

internal fun parseStopwatchState(
    accumulated: Long,
    savedStart: Long,
    savedBoot: Int,
    currentBoot: Int,
    lapsRaw: String?,
    monotonicNow: Long,
    sessionId: Long = 0L
): StopwatchState {
    val cleanAccumulated = accumulated.coerceAtLeast(0L)
    val laps = lapsRaw.orEmpty()
        .split(',')
        .mapNotNull { it.toLongOrNull() }
        .filter { it >= 0L }
    val sameBoot = currentBoot >= 0 && savedBoot == currentBoot && savedStart <= monotonicNow
    return StopwatchState(
        accumulated = cleanAccumulated,
        startedAt = savedStart.takeIf { sameBoot && it >= 0L },
        laps = laps,
        sessionId = sessionId.coerceAtLeast(0L)
    )
}

internal fun formatDurationCompact(durationMillis: Long): String {
    val totalSeconds = (durationMillis.coerceAtLeast(0L) + 999L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds / 60L) % 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.ROOT, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
    }
}

internal fun planStopwatchNotification(
    state: StopwatchState,
    wallNow: Long,
    monotonicNow: Long
): StopwatchNotificationSpec? {
    val startedAt = state.startedAt ?: return null
    val wallBase = state.chronometerBase(wallNow, monotonicNow) ?: return null
    val elapsedBase = state.chronometerBaseElapsed(monotonicNow) ?: return null
    val lapCount = state.laps.size
    val text = if (lapCount == 0) {
        "Geçen süre"
    } else {
        "Geçen süre · $lapCount tur"
    }
    val actions = listOf(
        StopwatchNotificationActionSpec(
            kind = StopwatchNotificationActionKind.STOP,
            intentAction = OngoingNotificationIds.ACTION_STOPWATCH_STOP,
            label = "Durdur",
            requestCode = OngoingNotificationIds.STOPWATCH_STOP_REQUEST_CODE,
            authenticationRequired = false,
            sessionId = state.sessionId,
            startedAtElapsedMillis = startedAt
        ),
        StopwatchNotificationActionSpec(
            kind = StopwatchNotificationActionKind.RESET,
            intentAction = OngoingNotificationIds.ACTION_STOPWATCH_RESET,
            label = "Sıfırla",
            requestCode = OngoingNotificationIds.STOPWATCH_RESET_REQUEST_CODE,
            authenticationRequired = false,
            sessionId = state.sessionId,
            startedAtElapsedMillis = startedAt
        )
    )
    return StopwatchNotificationSpec(
        tag = OngoingNotificationIds.STOPWATCH_TAG,
        notificationId = OngoingNotificationIds.STOPWATCH_NOTIFICATION_ID,
        title = "Kronometre",
        text = text,
        chronometerBaseWallMillis = wallBase,
        chronometerBaseElapsedMillis = elapsedBase,
        lapCount = lapCount,
        actions = actions
    )
}

internal fun applyStopwatchNotificationAction(
    current: StopwatchState,
    intentAction: String?,
    expectedSessionId: Long,
    expectedStartedAt: Long,
    monotonicNow: Long
): StopwatchActionResult {
    val activeStart = current.startedAt
    if (activeStart == null ||
        expectedSessionId < 0L ||
        expectedStartedAt < 0L ||
        current.sessionId != expectedSessionId ||
        activeStart != expectedStartedAt
    ) {
        return StopwatchActionResult(applied = false, nextState = current)
    }
    return when (intentAction) {
        OngoingNotificationIds.ACTION_STOPWATCH_STOP ->
            StopwatchActionResult(applied = true, nextState = current.stop(monotonicNow))
        OngoingNotificationIds.ACTION_STOPWATCH_RESET ->
            StopwatchActionResult(applied = true, nextState = current.reset())
        else ->
            StopwatchActionResult(applied = false, nextState = current)
    }
}

internal fun planTimerNotifications(
    timers: List<TimerSnapshot>,
    activeTags: Set<String>,
    wallNow: Long,
    monotonicNow: Long,
    formatEndTime: (Long) -> String,
    exactAlarmAllowed: Boolean = true
): TimerSyncPlan {
    if (!exactAlarmAllowed) {
        return TimerSyncPlan(toPost = emptyList(), toCancelTags = activeTags)
    }
    data class RunningTimer(
        val snapshot: TimerSnapshot,
        val remaining: Long,
        val baseLabel: String,
        val durationLabel: String
    )

    val running = timers.mapNotNull { timer ->
        val started = timer.startedAt ?: return@mapNotNull null
        if (timer.ringing > 0L) return@mapNotNull null
        val left = remainingMillis(timer.remainingMillis, started, monotonicNow)
        if (left <= 0L) return@mapNotNull null
        RunningTimer(
            snapshot = timer,
            remaining = left,
            baseLabel = timer.label.trim().ifEmpty { "Zamanlayıcı" },
            durationLabel = formatDurationCompact(timer.totalMillis)
        )
    }.sortedWith(compareBy<RunningTimer>({ it.remaining }, { it.snapshot.id }))

    val labelCounts = running.groupingBy { it.baseLabel }.eachCount()
    val labelDurationCounts = running.groupingBy { it.baseLabel to it.durationLabel }.eachCount()
    val duplicateCounters = mutableMapOf<Pair<String, String>, Int>()

    val specs = running.map { entry ->
        val hasDuplicateLabel = (labelCounts[entry.baseLabel] ?: 0) > 1
        val key = entry.baseLabel to entry.durationLabel
        val hasDuplicateLabelAndDuration = (labelDurationCounts[key] ?: 0) > 1
        val title = when {
            hasDuplicateLabelAndDuration -> {
                val index = (duplicateCounters[key] ?: 0) + 1
                duplicateCounters[key] = index
                "${entry.baseLabel} #${index} · ${entry.durationLabel}"
            }
            hasDuplicateLabel -> "${entry.baseLabel} · ${entry.durationLabel}"
            else -> entry.baseLabel
        }
        val targetWall = wallNow + entry.remaining
        val endTime = formatEndTime(targetWall)
        val text = if (hasDuplicateLabel) {
            "Kalan süre · Bitiş $endTime"
        } else {
            "Bitiş $endTime · Toplam ${entry.durationLabel}"
        }
        TimerNotificationSpec(
            timerId = entry.snapshot.id,
            tag = OngoingNotificationIds.timerTag(entry.snapshot.id),
            notificationId = OngoingNotificationIds.TIMER_NOTIFICATION_ID,
            title = title,
            text = text,
            chronometerTargetWallMillis = targetWall,
            sortKey = String.format(Locale.ROOT, "%020d_%s", entry.remaining, entry.snapshot.id)
        )
    }

    val desiredTags = specs.mapTo(mutableSetOf()) { it.tag }
    val toCancel = activeTags - desiredTags
    return TimerSyncPlan(toPost = specs, toCancelTags = toCancel)
}
