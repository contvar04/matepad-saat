package dev.matepad.saat.stopwatch

internal data class StopwatchState(
    val accumulated: Long = 0,
    val startedAt: Long? = null,
    val laps: List<Long> = emptyList(),
    val sessionId: Long = 0L
) {
    val isRunning: Boolean get() = startedAt != null
    fun elapsed(now: Long): Long = accumulated + (startedAt?.let { (now - it).coerceAtLeast(0) } ?: 0)
    fun chronometerBase(wallNow: Long, monotonicNow: Long): Long? =
        if (startedAt == null) null else wallNow - elapsed(monotonicNow)
    fun chronometerBaseElapsed(monotonicNow: Long): Long? =
        if (startedAt == null) null else monotonicNow - elapsed(monotonicNow)
    fun start(now: Long) = if (startedAt == null) copy(startedAt = now, sessionId = sessionId + 1L) else this
    fun stop(now: Long) = if (startedAt != null) copy(accumulated = elapsed(now), startedAt = null) else this
    fun lap(now: Long) = if (startedAt != null) copy(laps = laps + elapsed(now)) else this
    fun reset() = StopwatchState(sessionId = sessionId + 1L)
}
