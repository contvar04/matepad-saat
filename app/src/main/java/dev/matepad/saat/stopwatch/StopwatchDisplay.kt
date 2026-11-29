package dev.matepad.saat.stopwatch

import java.util.Locale
import kotlin.math.min

internal enum class LapHighlight {
    Normal,
    Fastest,
    Slowest
}

internal data class StopwatchLapRow(
    val number: Int,
    val splitMs: Long,
    val totalMs: Long,
    val highlight: LapHighlight,
    val isCurrent: Boolean
)

internal data class StopwatchControlsUi(
    val leftLabel: String,
    val leftEnabled: Boolean,
    val leftResets: Boolean,
    val rightLabel: String,
    val rightStops: Boolean
)

internal data class StopwatchLayoutMetrics(
    val timerFontSp: Float,
    val buttonSizeDp: Float,
    val buttonFontSp: Float,
    val tableFontSp: Float,
    val horizontalInsetDp: Float,
    val tableWidthDp: Float,
    val topSpacerDp: Float,
    val timerToBodyGapDp: Float,
    val compactLayout: Boolean
)

internal fun normalizeStopwatchLaps(laps: List<Long>): List<Long> {
    if (laps.isEmpty()) return emptyList()
    val normalized = ArrayList<Long>(laps.size)
    var runningMax = 0L
    for (lap in laps) {
        if (lap < 0L) continue
        val monotonic = maxOf(lap, runningMax)
        normalized.add(monotonic)
        runningMax = monotonic
    }
    return normalized
}

internal fun restoreStopwatchState(
    accumulated: Long,
    savedStart: Long,
    laps: List<Long>,
    sameBoot: Boolean,
    sessionId: Long = 0L
): StopwatchState {
    val normalizedLaps = normalizeStopwatchLaps(laps)
    val safeAccumulated = accumulated.coerceAtLeast(0L)
    val restoredStart = savedStart.takeIf { sameBoot && it >= 0L }
    val restoredAccumulated = if (restoredStart == null) {
        maxOf(safeAccumulated, normalizedLaps.lastOrNull() ?: 0L)
    } else {
        safeAccumulated
    }
    return StopwatchState(
        accumulated = restoredAccumulated,
        startedAt = restoredStart,
        laps = normalizedLaps,
        sessionId = sessionId.coerceAtLeast(0L)
    )
}

internal fun formatStopwatchTime(ms: Long): String {
    val hundredths = ms.coerceAtLeast(0L) / 10L
    val seconds = hundredths / 100L
    val hours = seconds / 3600L
    return if (hours > 0L) {
        String.format(
            Locale.ROOT,
            "%02d:%02d:%02d.%02d",
            hours,
            (seconds / 60L) % 60L,
            seconds % 60L,
            hundredths % 100L
        )
    } else {
        String.format(
            Locale.ROOT,
            "%02d:%02d.%02d",
            seconds / 60L,
            seconds % 60L,
            hundredths % 100L
        )
    }
}

internal fun buildStopwatchControls(state: StopwatchState): StopwatchControlsUi {
    val running = state.startedAt != null
    val hasProgress = state.accumulated > 0L || state.laps.isNotEmpty()
    val leftEnabled = running || hasProgress
    val leftResets = !running && hasProgress
    val leftLabel = if (leftResets) "Sıfırla" else "Tur"
    val rightLabel = when {
        running -> "Durdur"
        hasProgress -> "Devam"
        else -> "Başlat"
    }
    return StopwatchControlsUi(
        leftLabel = leftLabel,
        leftEnabled = leftEnabled,
        leftResets = leftResets,
        rightLabel = rightLabel,
        rightStops = running
    )
}

internal fun buildStopwatchLapRows(state: StopwatchState, now: Long): List<StopwatchLapRow> {
    val running = state.startedAt != null
    val normalizedLaps = normalizeStopwatchLaps(state.laps)
    val currentPrevious = normalizedLaps.lastOrNull() ?: 0L
    val elapsed = maxOf(state.elapsed(now), currentPrevious)
    val showCurrent = running || elapsed > 0L || normalizedLaps.isNotEmpty()
    if (!showCurrent) return emptyList()

    val completedSplits = normalizedLaps.mapIndexed { index, total ->
        val previous = if (index > 0) normalizedLaps[index - 1] else 0L
        (total - previous).coerceAtLeast(0L)
    }
    val minSplit = completedSplits.minOrNull()
    val maxSplit = completedSplits.maxOrNull()
    val canHighlight = completedSplits.size >= 2 && minSplit != null && maxSplit != null && minSplit < maxSplit

    val rows = ArrayList<StopwatchLapRow>(normalizedLaps.size + 1)
    rows.add(
        StopwatchLapRow(
            number = normalizedLaps.size + 1,
            splitMs = (elapsed - currentPrevious).coerceAtLeast(0L),
            totalMs = elapsed,
            highlight = LapHighlight.Normal,
            isCurrent = true
        )
    )

    for (index in normalizedLaps.lastIndex downTo 0) {
        val split = completedSplits[index]
        val highlight = when {
            !canHighlight -> LapHighlight.Normal
            split == minSplit -> LapHighlight.Fastest
            split == maxSplit -> LapHighlight.Slowest
            else -> LapHighlight.Normal
        }
        rows.add(
            StopwatchLapRow(
                number = index + 1,
                splitMs = split,
                totalMs = normalizedLaps[index],
                highlight = highlight,
                isCurrent = false
            )
        )
    }
    return rows
}

internal fun computeStopwatchMetrics(
    maxWidthDp: Float,
    maxHeightDp: Float,
    hasHours: Boolean,
    fontScale: Float = 1f
): StopwatchLayoutMetrics {
    val width = maxWidthDp.coerceAtLeast(320f)
    val height = maxHeightDp.coerceAtLeast(320f)
    val safeFontScale = fontScale.coerceAtLeast(1f)
    val baseTimerDp = if (hasHours) {
        min(width * 0.076f, height * 0.145f).coerceIn(36f, 92f)
    } else {
        min(width * 0.104f, height * 0.18f).coerceIn(48f, 122f)
    }
    val timerFontSp = (baseTimerDp / safeFontScale).coerceAtLeast(if (hasHours) 24f else 30f)
    val buttonSizeDp = min(width * 0.082f, height * 0.132f).coerceIn(72f, 88f)
    val horizontalInsetDp = (width * 0.037f).coerceIn(16f, 48f)
    val availableCenterDp = width - (horizontalInsetDp * 2f) - (buttonSizeDp * 2f) - 48f
    val minWideTableDp = 280f
    val compactLayout = availableCenterDp < minWideTableDp
    val tableWidthDp = if (compactLayout) {
        (width - horizontalInsetDp * 2f).coerceAtMost(420f)
    } else {
        val maxWideTableDp = min(430f, availableCenterDp).coerceAtLeast(minWideTableDp)
        (width * 0.355f).coerceIn(minWideTableDp, maxWideTableDp)
    }
    val buttonFontSp = min(15f, (buttonSizeDp * 0.22f) / safeFontScale).coerceAtLeast(11f)
    val tableFontSp = min(15f, (tableWidthDp * 0.056f) / safeFontScale).coerceAtLeast(11f)
    val topSpacerDp = (height * 0.10f).coerceIn(20f, 84f)
    val timerToBodyGapDp = (height * 0.105f).coerceIn(20f, 84f)
    return StopwatchLayoutMetrics(
        timerFontSp = timerFontSp,
        buttonSizeDp = buttonSizeDp,
        buttonFontSp = buttonFontSp,
        tableFontSp = tableFontSp,
        horizontalInsetDp = horizontalInsetDp,
        tableWidthDp = tableWidthDp,
        topSpacerDp = topSpacerDp,
        timerToBodyGapDp = timerToBodyGapDp,
        compactLayout = compactLayout
    )
}
