package dev.matepad.saat.stopwatch

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings

// Yalnız kronometre özelliğine ait kayıt; cihaz yeniden başlatılırsa çalışan süre devam ettirilmez.
internal class StopwatchStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun currentBoot(): Int =
        Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT, -1)

    fun load(monotonicNow: Long = SystemClock.elapsedRealtime()): StopwatchState {
        val accumulated = prefs.getLong(KEY_ACCUMULATED, 0L).coerceAtLeast(0L)
        val laps = prefs.getString(KEY_LAPS, "").orEmpty()
            .split(',')
            .mapNotNull { it.toLongOrNull() }
            .filter { it >= 0L }
        val savedStart = prefs.getLong(KEY_STARTED, -1L)
        val boot = currentBoot()
        val sameBoot = boot >= 0 && prefs.getInt(KEY_BOOT, -2) == boot && savedStart <= monotonicNow
        val sessionId = prefs.getLong(KEY_SESSION_ID, 0L)
        return restoreStopwatchState(
            accumulated = accumulated,
            savedStart = savedStart,
            laps = laps,
            sameBoot = sameBoot,
            sessionId = sessionId
        )
    }

    fun save(state: StopwatchState, synchronous: Boolean = false) {
        val editor = prefs.edit()
            .putLong(KEY_ACCUMULATED, state.accumulated)
            .putLong(KEY_STARTED, state.startedAt ?: -1L)
            .putInt(KEY_BOOT, currentBoot())
            .putString(KEY_LAPS, state.laps.joinToString(","))
            .putLong(KEY_SESSION_ID, state.sessionId)
        if (synchronous) {
            editor.commit()
        } else {
            editor.apply()
        }
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        const val PREFS_NAME = "stopwatch_state"
        const val KEY_ACCUMULATED = "accumulated"
        const val KEY_STARTED = "started"
        const val KEY_BOOT = "boot"
        const val KEY_LAPS = "laps"
        const val KEY_SESSION_ID = "session_id"
    }
}
