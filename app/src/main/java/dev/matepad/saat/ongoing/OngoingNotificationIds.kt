package dev.matepad.saat.ongoing

internal object OngoingNotificationIds {
    const val CHANNEL_ID = "ongoing_status_notifications"
    const val CHANNEL_NAME = "Çalışan Kronometre ve Sayaçlar"
    const val STOPWATCH_CHANNEL_ID = "stopwatch_running_notifications"
    const val STOPWATCH_CHANNEL_NAME = "Çalışan Kronometre"
    // NotificationManager.IMPORTANCE_DEFAULT (3): ses=null ve titreşim=false ile sessiz kalır,
    // ancak IMPORTANCE_LOW ("Gentle/Sessiz") nedeniyle kilit ekranından otomatik dışlanmaz.
    const val CHANNEL_DEFAULT_IMPORTANCE = 3

    // Alarm (610/611) ve biten sayaç (710/711) bildirimlerinden ayrı kimlik aralığı.
    const val STOPWATCH_NOTIFICATION_ID = 810
    const val TIMER_NOTIFICATION_ID = 820

    const val STOPWATCH_TAG = "stopwatch_ongoing"
    const val TIMER_TAG_PREFIX = "timer_ongoing_"

    const val OPEN_FINISHED_TIMER_REQUEST_CODE = 700
    const val OPEN_STOPWATCH_REQUEST_CODE = 801
    const val OPEN_TIMER_REQUEST_CODE = 802
    const val STOPWATCH_STOP_REQUEST_CODE = 803
    const val STOPWATCH_RESET_REQUEST_CODE = 804

    const val ACTION_STOPWATCH_STOP = "dev.matepad.saat.stopwatch.ACTION_STOP"
    const val ACTION_STOPWATCH_RESET = "dev.matepad.saat.stopwatch.ACTION_RESET"
    const val EXTRA_STOPWATCH_SESSION_ID = "dev.matepad.saat.stopwatch.EXTRA_SESSION_ID"
    const val EXTRA_STOPWATCH_STARTED_AT = "dev.matepad.saat.stopwatch.EXTRA_STARTED_AT"

    const val EXTRA_TAB = "dev.matepad.saat.EXTRA_TAB"
    const val TAB_STOPWATCH = 2
    const val TAB_TIMER = 3
    const val FINISHED_TIMER_TAB = TAB_TIMER

    fun timerTag(timerId: String): String = "$TIMER_TAG_PREFIX$timerId"
}
