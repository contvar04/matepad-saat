package dev.matepad.saat.timer

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

internal const val TIMER_MIN_WHEEL_VALUE = 0
internal const val TIMER_MAX_HOURS = 99
internal const val TIMER_MAX_MINUTES = 59
internal const val TIMER_MAX_SECONDS = 59
internal const val TIMER_MIN_TOUCH_TARGET_DP = 48

internal enum class WheelColumn {
    HOURS,
    MINUTES,
    SECONDS
}

internal data class WheelPickerState(
    val settled: TimerDurationParts,
    val preview: TimerDurationParts = settled,
    val hoursScrolling: Boolean = false,
    val minutesScrolling: Boolean = false,
    val secondsScrolling: Boolean = false
) {
    val isAnyColumnScrolling: Boolean
        get() = hoursScrolling || minutesScrolling || secondsScrolling

    val canConfirm: Boolean
        get() = !isAnyColumnScrolling && settled.isValid
}

internal data class TimerDurationParts(
    val hours: Int = 0,
    val minutes: Int = 1,
    val seconds: Int = 0
) {
    fun clamped(): TimerDurationParts = TimerDurationParts(
        hours = clampWheelValue(hours, TIMER_MIN_WHEEL_VALUE, TIMER_MAX_HOURS),
        minutes = clampWheelValue(minutes, TIMER_MIN_WHEEL_VALUE, TIMER_MAX_MINUTES),
        seconds = clampWheelValue(seconds, TIMER_MIN_WHEEL_VALUE, TIMER_MAX_SECONDS)
    )

    fun toMillis(): Long {
        val safe = clamped()
        return (safe.hours * 3600L + safe.minutes * 60L + safe.seconds) * 1000L
    }

    val isValid: Boolean get() = toMillis() > 0L
}

internal data class WheelItemVisual(
    val alpha: Float,
    val scale: Float
)

internal enum class TimerLayoutMode {
    EMPTY_SETUP,
    SINGLE_HERO,
    MULTI_GRID
}

internal fun clampWheelValue(value: Int, min: Int, max: Int): Int {
    if (max < min) return min
    return value.coerceIn(min, max)
}

internal fun centerItemIndex(
    itemCentersPx: List<Pair<Int, Float>>,
    viewportCenterPx: Float
): Int? {
    if (itemCentersPx.isEmpty()) return null
    return itemCentersPx.minByOrNull { (_, centerPx) -> abs(centerPx - viewportCenterPx) }?.first
}

internal fun wheelItemVisualState(distanceFromCenter: Int): WheelItemVisual = when (abs(distanceFromCenter)) {
    0 -> WheelItemVisual(alpha = 1.0f, scale = 1.0f)
    1 -> WheelItemVisual(alpha = 0.45f, scale = 0.88f)
    2 -> WheelItemVisual(alpha = 0.20f, scale = 0.78f)
    else -> WheelItemVisual(alpha = 0.08f, scale = 0.72f)
}

internal fun timerProgressFraction(leftMs: Long, totalMs: Long): Float {
    if (totalMs <= 0L) return 0f
    return (leftMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
}

internal fun formatCountdown(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) + 999L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds / 60L) % 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

internal fun formatSetupSummary(parts: TimerDurationParts): String {
    val safe = parts.clamped()
    return String.format(Locale.US, "%02d:%02d:%02d", safe.hours, safe.minutes, safe.seconds)
}

internal fun formatDurationSubtitle(totalMs: Long): String {
    val totalSeconds = (totalMs.coerceAtLeast(0L) + 999L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds / 60L) % 60L
    val seconds = totalSeconds % 60L
    val parts = buildList {
        if (hours > 0L) add("$hours sa")
        if (minutes > 0L) add("$minutes dk")
        if (seconds > 0L || isEmpty()) add("$seconds sn")
    }
    return parts.joinToString(" ")
}

private val endTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

internal fun formatEstimatedEndTime(
    nowWallMs: Long,
    leftMs: Long,
    zoneId: ZoneId = ZoneId.systemDefault()
): String {
    val targetMs = nowWallMs + leftMs.coerceAtLeast(0L)
    return Instant.ofEpochMilli(targetMs).atZone(zoneId).format(endTimeFormatter)
}

internal fun resolveTimerLayoutMode(
    timerCount: Int,
    focusedTimerId: String?,
    timerIds: Set<String>
): TimerLayoutMode = when {
    timerCount <= 0 -> TimerLayoutMode.EMPTY_SETUP
    timerCount == 1 -> TimerLayoutMode.SINGLE_HERO
    focusedTimerId != null && focusedTimerId in timerIds -> TimerLayoutMode.SINGLE_HERO
    else -> TimerLayoutMode.MULTI_GRID
}

private fun TimerDurationParts.withColumn(column: WheelColumn, rawValue: Int): TimerDurationParts {
    val safe = clamped()
    return when (column) {
        WheelColumn.HOURS -> safe.copy(hours = clampWheelValue(rawValue, TIMER_MIN_WHEEL_VALUE, TIMER_MAX_HOURS))
        WheelColumn.MINUTES -> safe.copy(minutes = clampWheelValue(rawValue, TIMER_MIN_WHEEL_VALUE, TIMER_MAX_MINUTES))
        WheelColumn.SECONDS -> safe.copy(seconds = clampWheelValue(rawValue, TIMER_MIN_WHEEL_VALUE, TIMER_MAX_SECONDS))
    }
}

internal fun onWheelColumnPreview(
    state: WheelPickerState,
    column: WheelColumn,
    rawValue: Int
): WheelPickerState = state.copy(
    preview = state.preview.withColumn(column, rawValue)
)

internal fun onWheelColumnScrollState(
    state: WheelPickerState,
    column: WheelColumn,
    scrolling: Boolean,
    currentIndex: Int
): WheelPickerState {
    val withFlag = when (column) {
        WheelColumn.HOURS -> state.copy(hoursScrolling = scrolling)
        WheelColumn.MINUTES -> state.copy(minutesScrolling = scrolling)
        WheelColumn.SECONDS -> state.copy(secondsScrolling = scrolling)
    }
    return if (scrolling) {
        withFlag
    } else {
        withFlag.copy(
            settled = withFlag.settled.withColumn(column, currentIndex),
            preview = withFlag.preview.withColumn(column, currentIndex)
        )
    }
}

internal fun confirmWheelSelection(state: WheelPickerState): TimerDurationParts? =
    if (state.canConfirm) state.settled.clamped() else null

internal fun shouldStackTimerPanes(widthDp: Float, heightDp: Float): Boolean =
    widthDp < 720f

internal fun shouldStackEmptySetupActions(widthDp: Float): Boolean =
    widthDp < 480f

internal fun shouldStackHeroActions(paneWidthDp: Float, paneHeightDp: Float): Boolean =
    paneWidthDp < 420f

internal fun computeHeroRingDiameterDp(
    paneWidthDp: Float,
    paneHeightDp: Float,
    stackedActions: Boolean,
    showBackToAll: Boolean
): Float {
    val topReserve = if (showBackToAll) 64f else 16f
    return if (stackedActions) {
        val availW = (paneWidthDp - 16f).coerceAtLeast(112f)
        val availH = (paneHeightDp - topReserve - 96f).coerceAtLeast(112f)
        minOf(availW, availH, 340f)
    } else {
        val availW = (paneWidthDp - 188f).coerceAtLeast(112f)
        val availH = (paneHeightDp - topReserve - 16f).coerceAtLeast(112f)
        minOf(availW, availH, 340f)
    }
}

internal fun resolveWheelVisibleRows(availableHeightDp: Float): Int =
    if (availableHeightDp < 430f) 3 else 5

internal fun resolveMultiGridMinCardSizeDp(widthDp: Float): Float =
    if (widthDp < 520f) minOf(228f, (widthDp - 16f).coerceAtLeast(160f)) else 228f

internal fun encodeDurationParts(parts: TimerDurationParts): List<Int> {
    val safe = parts.clamped()
    return listOf(safe.hours, safe.minutes, safe.seconds)
}

internal fun decodeDurationParts(raw: List<Int>): TimerDurationParts {
    if (raw.size < 3) return TimerDurationParts(hours = 0, minutes = 1, seconds = 0)
    return TimerDurationParts(hours = raw[0], minutes = raw[1], seconds = raw[2]).clamped()
}
