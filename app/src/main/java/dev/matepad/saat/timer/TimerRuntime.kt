package dev.matepad.saat.timer

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.*
import android.provider.Settings
import dev.matepad.saat.R
import dev.matepad.saat.ongoing.OngoingNotificationCoordinator
import dev.matepad.saat.ongoing.OngoingNotificationIds
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal data class TimerItem(val id: String, val label: String, val total: Long, val remaining: Long,
    val start: Long? = null, val ringing: Long = 0L) {
    val deadline get() = start?.plus(remaining)
    fun left(now: Long) = start?.let { remainingMillis(remaining, it, now) } ?: remaining
}

internal class TimerRuntime(private val context: Context) {
    val prefs = context.getSharedPreferences("timer_runtime", Context.MODE_PRIVATE)
    private val manager = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val boot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
    private fun now() = SystemClock.elapsedRealtime()

    fun items(): List<TimerItem> = runCatching {
        val data = JSONArray(prefs.getString("items", "[]"))
        // BOOT_COUNT okunamazsa duvar saatini kıstas yapma: kullanıcı saati değiştirebilir.
        // BOOT_COMPLETED o durumda da çalışan sayaçları durdurur.
        val sameBoot = prefs.getInt("boot", -2) == boot
        (0 until data.length()).map { index ->
            val o = data.getJSONObject(index)
            val start = o.optLong("start", -1).takeIf { it >= 0 }
            val ringing = o.optLong("ringing")
            val expired = (!sameBoot || (start != null && start > now())) && (start != null || ringing != 0L)
            TimerItem(o.getString("id"), o.getString("label"), o.getLong("total"),
                if (expired) 0 else o.getLong("remaining"), start.takeIf { sameBoot }, if (expired) 0 else ringing)
        }
    }.getOrDefault(emptyList())

    private fun save(items: List<TimerItem>): Boolean {
        val data = JSONArray()
        for (item in items) data.put(JSONObject().put("id", item.id).put("label", item.label).put("total", item.total)
            .put("remaining", item.remaining).put("start", item.start ?: -1L).put("ringing", item.ringing))
        return prefs.edit().putString("items", data.toString()).putInt("boot", boot).commit()
    }

    fun channel() = notifications.createNotificationChannel(NotificationChannel(CHANNEL, "Zamanlayıcılar", NotificationManager.IMPORTANCE_HIGH).apply {
        setSound(null, null)
        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
    })
    fun exactAllowed() = Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()
    fun ready(): Boolean {
        channel()
        return exactAllowed() && notifications.areNotificationsEnabled() &&
            notifications.getNotificationChannel(CHANNEL).importance >= NotificationManager.IMPORTANCE_HIGH
    }
    fun settings(): Intent = if (!exactAllowed() && Build.VERSION.SDK_INT >= 31)
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
    else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    fun action(action: String, id: String, at: Long): PendingIntent = PendingIntent.getBroadcast(context, 0,
        Intent(context, TimerReceiver::class.java).setAction(action)
            .setData(Uri.Builder().scheme("matepad-timer").authority("event").appendPath(action).appendPath(id).appendPath(at.toString()).build())
            .putExtra("id", id).putExtra("at", at), PendingIntent.FLAG_IMMUTABLE)
    fun open(): PendingIntent = OngoingNotificationCoordinator.openTabIntent(
        context,
        OngoingNotificationIds.FINISHED_TIMER_TAB,
        OngoingNotificationIds.OPEN_FINISHED_TIMER_REQUEST_CODE
    )
    private fun arm(item: TimerItem) {
        val deadline = requireNotNull(item.deadline)
        // Süre monotoniktir; kilitli cihazı uyandıran RTC hedefi gerekirse saat değişiminde tekrar kurulur.
        val wall = System.currentTimeMillis() + (deadline - now()).coerceAtLeast(0L)
        manager.setAlarmClock(AlarmManager.AlarmClockInfo(wall, open()), action(FIRE, item.id, deadline))
    }
    private fun cancel(item: TimerItem) { item.deadline?.let { manager.cancel(action(FIRE, item.id, it)) } }
    private fun replace(before: List<TimerItem>, item: TimerItem): Boolean {
        val old = before.firstOrNull { it.id == item.id }
        val after = if (old == null) before + item else before.map { if (it.id == item.id) item else it }
        if (item.start != null && !ready()) return false
        if (!save(after)) return false
        try { if (item.start != null) arm(item) } catch (_: RuntimeException) { save(before); return false }
        if (old?.deadline != item.deadline && old != null) cancel(old)
        if (old?.ringing != null && old.ringing != 0L && item.ringing == 0L) dismiss(item.id)
        OngoingNotificationCoordinator.syncTimers(context, after)
        return true
    }
    fun create(label: String, duration: Long) = duration > 0 && replace(items(),
        TimerItem(UUID.randomUUID().toString(), label, duration, duration, now()))
    fun pause(id: String): Boolean {
        val before = items(); val item = before.firstOrNull { it.id == id && it.start != null } ?: return false
        val left = item.left(now())
        if (left <= 0L) return false
        return replace(before, item.copy(remaining = left, start = null))
    }
    fun pauseOrResume(id: String): Boolean {
        val before = items(); val item = before.firstOrNull { it.id == id } ?: return false
        val t = now(); val left = item.left(t)
        if (left <= 0) return false
        return replace(before, if (item.start == null) item.copy(start = t) else item.copy(remaining = left, start = null))
    }
    fun remove(id: String): Boolean {
        val before = items(); val item = before.firstOrNull { it.id == id } ?: return false
        val after = before.filterNot { it.id == id }
        if (!save(after)) return false
        cancel(item); dismiss(id)
        OngoingNotificationCoordinator.syncTimers(context, after)
        return true
    }
    fun repeat(id: String, expected: Long? = null): Boolean {
        val before = items(); val item = before.firstOrNull { it.id == id } ?: return false
        if (expected != null && item.ringing != expected) return false
        if (item.remaining != 0L || item.start != null) return false
        return replace(before, item.copy(remaining = item.total, start = now(), ringing = 0L))
    }
    fun stop(id: String, expected: Long): Boolean {
        val before = items(); val item = before.firstOrNull { it.id == id && it.ringing == expected && expected > 0L } ?: return false
        return replace(before, item.copy(ringing = 0L))
    }
    fun timeChanged() {
        val current = items()
        if (ready()) current.filter { it.start != null }.forEach { runCatching { arm(it) } }
        OngoingNotificationCoordinator.syncTimers(context, current)
    }
    fun bootCompleted() {
        val cleared = items().map { if (it.start != null || it.ringing != 0L) it.copy(start = null, remaining = 0L, ringing = 0L) else it }
        save(cleared)
        OngoingNotificationCoordinator.syncTimers(context, cleared)
    }
    fun fire(id: String, signal: Long): Boolean {
        val before = items(); val item = before.firstOrNull { it.id == id } ?: return false
        val time = now()
        if (item.deadline == signal && time < signal) {
            // RTC ve monotonik okuma arasındaki farkla erken teslim edilirse bekleyen olayı kaybetme.
            runCatching { arm(item) }
            return false
        }
        if (!timerDue(item.start, item.remaining, signal, time)) return false
        val due = before.filter { (it.deadline ?: Long.MAX_VALUE) <= time }
        val after = before.map { if (it in due) it.copy(remaining = 0, start = null, ringing = it.deadline ?: time) else it }
        if (!save(after)) return false
        due.forEach(::cancel)
        OngoingNotificationCoordinator.syncTimers(context, after)
        return true
    }
    private fun dismiss(id: String) {
        notifications.cancel(id, DETAIL)
        if (items().none { it.ringing > 0L }) context.stopService(Intent(context, TimerRingService::class.java))
    }
    fun finishAll() { items().filter { it.ringing > 0L }.forEach { stop(it.id, it.ringing) } }
    companion object {
        const val CHANNEL = "timer_notifications"
        const val FIRE = "dev.matepad.saat.timer.FIRE"
        const val STOP = "dev.matepad.saat.timer.STOP"
        const val REPEAT = "dev.matepad.saat.timer.REPEAT"
        const val PAUSE = "dev.matepad.saat.timer.PAUSE"
        const val CANCEL = "dev.matepad.saat.timer.CANCEL"
        const val DETAIL = 711
    }
}

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val runtime = TimerRuntime(context)
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            runtime.bootCompleted()
            OngoingNotificationCoordinator.syncStopwatch(context)
            return
        }
        if (intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED ||
            intent.action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        ) {
            runtime.timeChanged()
            OngoingNotificationCoordinator.syncStopwatch(context)
            return
        }
        val id = intent.getStringExtra("id") ?: return
        val at = intent.getLongExtra("at", 0L)
        when (intent.action) {
            TimerRuntime.FIRE -> if (runtime.fire(id, at)) {
                try { context.startForegroundService(Intent(context, TimerRingService::class.java)) }
                catch (_: RuntimeException) { runtime.finishAll() }
            }
            TimerRuntime.STOP -> runtime.stop(id, at)
            TimerRuntime.REPEAT -> runtime.repeat(id, at)
            TimerRuntime.PAUSE -> runtime.pause(id)
            TimerRuntime.CANCEL -> runtime.remove(id)
        }
    }
}

class TimerRingService : Service() {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val autoStop = mutableSetOf<Pair<String, Long>>()
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val runtime = TimerRuntime(this); runtime.channel()
        val manager = getSystemService(NotificationManager::class.java)
        val icon = android.R.drawable.ic_lock_idle_alarm
        val base = Notification.Builder(this, TimerRuntime.CHANNEL).setSmallIcon(icon)
            .setContentTitle("Zamanlayıcı bitti").setContentText("Biten sayaçları bildirimlerden yönetebilirsin.")
            .setOngoing(true).setContentIntent(runtime.open()).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(710, base, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(710, base)
        val active = runtime.items().filter { it.ringing > 0L }
        if (active.isEmpty()) { stopSelf(); return START_NOT_STICKY }
        for (item in active) {
            val note = Notification.Builder(this, TimerRuntime.CHANNEL).setSmallIcon(icon)
                .setContentTitle(item.label).setContentText("Süre doldu")
                .setContentIntent(runtime.open()).setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(true)
                .addAction(Notification.Action.Builder(null, "Durdur", runtime.action(TimerRuntime.STOP, item.id, item.ringing)).build())
                .addAction(Notification.Action.Builder(null, "Tekrarla", runtime.action(TimerRuntime.REPEAT, item.id, item.ringing)).build()).build()
            manager.notify(item.id, TimerRuntime.DETAIL, note)
            val key = item.id to item.ringing
            if (autoStop.add(key)) handler.postDelayed({
                autoStop.remove(key)
                runtime.stop(key.first, key.second)
            }, 90_000L)
        }
        if (player == null) {
            try {
                val audio = MediaPlayer().also { player = it }
                audio.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                audio.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
                resources.openRawResourceFd(R.raw.timer_tone).use { audio.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                audio.isLooping = true; audio.prepare(); audio.start()
            } catch (_: Exception) { runtime.finishAll(); stopSelf() }
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null); player?.release()
        stopForeground(STOP_FOREGROUND_REMOVE); super.onDestroy()
    }
}
