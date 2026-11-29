package dev.matepad.saat.stopwatch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import dev.matepad.saat.ongoing.OngoingNotificationCoordinator
import dev.matepad.saat.ongoing.OngoingNotificationIds
import dev.matepad.saat.ongoing.applyStopwatchNotificationAction

class StopwatchActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val expectedSessionId = intent.getLongExtra(OngoingNotificationIds.EXTRA_STOPWATCH_SESSION_ID, -1L)
        val expectedStartedAt = intent.getLongExtra(OngoingNotificationIds.EXTRA_STOPWATCH_STARTED_AT, -1L)
        val store = StopwatchStore(context)
        val now = SystemClock.elapsedRealtime()
        val current = store.load(now)
        val result = applyStopwatchNotificationAction(
            current = current,
            intentAction = action,
            expectedSessionId = expectedSessionId,
            expectedStartedAt = expectedStartedAt,
            monotonicNow = now
        )
        if (!result.applied) return
        store.save(result.nextState, synchronous = true)
        OngoingNotificationCoordinator.syncStopwatch(context)
    }
}
