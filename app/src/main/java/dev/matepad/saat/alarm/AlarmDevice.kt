package dev.matepad.saat.alarm

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import dev.matepad.saat.MainActivity
import dev.matepad.saat.R
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import java.time.ZonedDateTime

internal class AlarmDevice(private val context: Context) {
    private val manager = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    val store = AlarmStore(context)
    fun channel() { notifications.createNotificationChannel(NotificationChannel(CHANNEL, "Alarmlar", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); lockscreenVisibility = Notification.VISIBILITY_PUBLIC }) }
    fun ready(): Boolean {
        channel()
        return (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()) && notifications.areNotificationsEnabled() &&
            notifications.getNotificationChannel(CHANNEL).importance >= NotificationManager.IMPORTANCE_HIGH &&
            (Build.VERSION.SDK_INT < 34 || notifications.canUseFullScreenIntent())
    }
    fun settings(): Intent = when {
        Build.VERSION.SDK_INT >= 31 && !manager.canScheduleExactAlarms() -> Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
        Build.VERSION.SDK_INT >= 34 && !notifications.canUseFullScreenIntent() -> Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}"))
        else -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    private fun identity(action: String, id: String, at: Long) = Uri.Builder().scheme("matepad-alarm").authority(action).appendPath(id).appendPath(at.toString()).build()
    fun broadcast(action: String, id: String, at: Long): PendingIntent = PendingIntent.getBroadcast(context, 0,
        Intent(context, AlarmReceiver::class.java).setAction(action).setData(identity(action, id, at)).putExtra("id", id).putExtra("at", at), PendingIntent.FLAG_IMMUTABLE)
    fun open(id: String, at: Long): PendingIntent = PendingIntent.getActivity(context, 0,
        Intent(context, AlarmRingActivity::class.java).setData(identity("open", id, at)).putExtra("id", id).putExtra("at", at)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE)
    private fun showSchedule() = PendingIntent.getActivity(context, 601,
        Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    fun cancel(a: AlarmEntry) {
        if (a.target > 0) manager.cancel(broadcast(FIRE, a.id, a.target))
        if (a.snoozeAt > 0) manager.cancel(broadcast(FIRE_SNOOZE, a.id, a.snoozeAt))
    }
    fun dismiss(id: String) {
        notifications.cancel(id, 611)
        if (store.all().none { it.ringing != 0L }) context.stopService(Intent(context, AlarmRingService::class.java))
    }
    fun clearRinging(id: String, expected: Long): Boolean {
        val entry = store.get(id) ?: return false
        if (expected <= 0 || entry.ringing != expected || !store.put(entry.copy(ringing = 0))) return false
        dismiss(id)
        return true
    }
    fun schedule(entry: AlarmEntry, at: Long): Boolean {
        if (!ready() || at <= System.currentTimeMillis()) return false
        val date = if (entry.days.isEmpty()) java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString() else ""
        val updated = entry.copy(enabled = true, target = at, oneShotDate = date)
        if (!store.put(updated)) return false
        return try {
            manager.setAlarmClock(AlarmManager.AlarmClockInfo(at, showSchedule()), broadcast(FIRE, entry.id, at))
            if (entry.target > 0 && entry.target != at) manager.cancel(broadcast(FIRE, entry.id, entry.target))
            true
        } catch (_: RuntimeException) {
            store.put(entry); false
        }
    }
    fun scheduleSnooze(entry: AlarmEntry, at: Long): Boolean {
        if (!ready() || at <= System.currentTimeMillis()) return false
        val updated = entry.copy(enabled = true, snoozeAt = at, ringing = 0)
        if (!store.put(updated)) return false
        return try {
            manager.setAlarmClock(AlarmManager.AlarmClockInfo(at, showSchedule()), broadcast(FIRE_SNOOZE, entry.id, at))
            if (entry.snoozeAt > 0 && entry.snoozeAt != at) manager.cancel(broadcast(FIRE_SNOOZE, entry.id, entry.snoozeAt))
            true
        } catch (_: RuntimeException) { store.put(entry); false }
    }
    fun rescheduleAll() {
        val now = System.currentTimeMillis()
        val zone = java.time.ZoneId.systemDefault()
        store.all().forEach { a ->
            cancel(a)
            var clean = a.copy(ringing = 0, target = 0, snoozeAt = 0)
            if (!a.enabled) { store.put(clean); return@forEach }
            val at = if (a.days.isNotEmpty()) clean.next(ZonedDateTime.now(zone))
                else if (a.target > 0 && a.oneShotDate.isNotEmpty()) oneShotTarget(a.oneShotDate, a.hour, a.minute, zone, now)
                else if (a.target > now) a.target else 0L
            var regularOk = false
            if (at > 0) regularOk = schedule(clean, at)
            if (regularOk) clean = store.get(a.id) ?: clean
            val snoozeOk = a.snoozeAt > now && scheduleSnooze(clean, a.snoozeAt)
            if (!regularOk && !snoozeOk) store.put(clean.copy(enabled = false))
        }
    }
    companion object { const val CHANNEL = "alarm_notifications"; const val FIRE = "dev.matepad.saat.alarm.FIRE"; const val FIRE_SNOOZE = "dev.matepad.saat.alarm.FIRE_SNOOZE"; const val STOP = "dev.matepad.saat.alarm.STOP"; const val SNOOZE = "dev.matepad.saat.alarm.SNOOZE" }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val device = AlarmDevice(context)
        if (intent.action in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)) { device.rescheduleAll(); return }
        val id = intent.getStringExtra("id") ?: return
        val at = intent.getLongExtra("at", 0)
        val alarm = device.store.get(id) ?: return
        when (intent.action) {
            AlarmDevice.FIRE -> {
                if (!alarm.enabled || at == 0L || alarm.target != at || at > System.currentTimeMillis() + 1000) return
                val ringing = alarm.copy(target = 0, ringing = at, enabled = alarm.days.isNotEmpty() || alarm.snoozeAt > 0)
                                if (!device.store.put(ringing)) return
                                if (ringing.days.isNotEmpty() && !device.schedule(ringing, ringing.next(ZonedDateTime.now()))) device.store.put(ringing.copy(enabled = ringing.snoozeAt > 0))
                try { context.startForegroundService(Intent(context, AlarmRingService::class.java).putExtra("id", id).putExtra("at", at)) } catch (_: RuntimeException) { device.clearRinging(id, at) }
            }
            AlarmDevice.FIRE_SNOOZE -> {
                if (!alarm.enabled || alarm.snoozeAt != at || at == 0L || at > System.currentTimeMillis() + 1000) return
                val ringing = alarm.copy(snoozeAt = 0, ringing = at, enabled = alarm.target > 0)
                if (!device.store.put(ringing)) return
                try { context.startForegroundService(Intent(context, AlarmRingService::class.java).putExtra("id", id).putExtra("at", at)) } catch (_: RuntimeException) { device.clearRinging(id, at) }
            }
            AlarmDevice.STOP, AlarmDevice.SNOOZE -> {
                if (alarm.ringing != at) return
                if (intent.action == AlarmDevice.SNOOZE) {
                    if (!device.scheduleSnooze(alarm, System.currentTimeMillis() + 9 * 60_000L)) return
                } else if (!device.store.put(alarm.copy(ringing = 0))) return
                device.dismiss(id)
            }
        }
    }
}

class AlarmRingService : Service() {
    private var player: MediaPlayer? = null
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val d = AlarmDevice(this); d.channel()
        val active = d.store.all().filter { it.ringing != 0L }
        val manager = getSystemService(NotificationManager::class.java)
        val base = Notification.Builder(this, AlarmDevice.CHANNEL).setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Alarm çalıyor").setContentText("Alarmı durdurmak veya ertelemek için bildirimi açın.").setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(610, base, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(610, base)
        if (active.isEmpty()) { stopSelf(); return START_NOT_STICKY }
        active.forEach { a ->
            val open = d.open(a.id, a.ringing)
            val notification = Notification.Builder(this, AlarmDevice.CHANNEL).setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(a.label).setContentText("Durdur veya 9 dakika ertele").setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(true).setContentIntent(open)
                .addAction(Notification.Action.Builder(null, "Durdur", d.broadcast(AlarmDevice.STOP, a.id, a.ringing)).build())
                .addAction(Notification.Action.Builder(null, "Ertele", d.broadcast(AlarmDevice.SNOOZE, a.id, a.ringing)).build())
                .setFullScreenIntent(open, true).build()
            manager.notify(a.id, 611, notification)
        }
        // Artık çalmayan alarmların bildirimleri eylem alıcısında kaldırılır.
        if (player == null) try {
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setWakeMode(this@AlarmRingService, PowerManager.PARTIAL_WAKE_LOCK)
                resources.openRawResourceFd(R.raw.alarm_tone).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                isLooping = true; prepare(); start()
            }
        } catch (_: Exception) {
            active.forEach { d.clearRinging(it.id, it.ringing) }
            stopSelf()
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() { player?.release(); stopForeground(STOP_FOREGROUND_REMOVE); super.onDestroy() }
}

class AlarmRingActivity : Activity() {
    private lateinit var alarmStore: AlarmStore
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "entries" && !stillRinging()) finish()
    }
    override fun onCreate(state: android.os.Bundle?) {
        super.onCreate(state)
        alarmStore = AlarmStore(this)
        alarmStore.prefs.registerOnSharedPreferenceChangeListener(listener)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        showControls()
    }
    override fun onResume() { super.onResume(); if (!stillRinging()) finish() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); showControls() }
    override fun onDestroy() { alarmStore.prefs.unregisterOnSharedPreferenceChangeListener(listener); super.onDestroy() }
    private fun stillRinging(): Boolean {
        val id = intent.getStringExtra("id") ?: return false
        val at = intent.getLongExtra("at", 0L)
        return at > 0L && alarmStore.get(id)?.ringing == at
    }
    private fun showControls() {
        val id = intent.getStringExtra("id") ?: run { finish(); return }
        val at = intent.getLongExtra("at", 0)
        val alarm = AlarmStore(this).get(id)
        if (alarm?.ringing != at || at == 0L) { finish(); return }
        val layout = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER; setPadding(32, 32, 32, 32) }
        layout.addView(android.widget.TextView(this).apply { text = alarm.label; textSize = 30f; gravity = android.view.Gravity.CENTER })
        listOf("Durdur" to AlarmDevice.STOP, "9 dakika ertele" to AlarmDevice.SNOOZE).forEach { (text, action) ->
            layout.addView(android.widget.Button(this).apply { this.text = text; setOnClickListener { try { AlarmDevice(this@AlarmRingActivity).broadcast(action, id, at).send() }
                catch (_: PendingIntent.CanceledException) { if (!stillRinging()) finish() } } })
        }
        setContentView(layout)
    }
}
