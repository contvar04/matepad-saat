package dev.matepad.saat.alarm

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.util.UUID

internal data class AlarmEntry(
    val id: String = UUID.randomUUID().toString(), val hour: Int = 7, val minute: Int = 0,
    val label: String = "Alarm", val days: Set<DayOfWeek> = emptySet(), val enabled: Boolean = true,
    val target: Long = 0L, val ringing: Long = 0L,
    val snoozeAt: Long = 0L, val oneShotDate: String = ""
)

internal class AlarmStore(context: Context) {
    val prefs = context.getSharedPreferences("alarm_entries", Context.MODE_PRIVATE)
    fun all(): List<AlarmEntry> {
        val array = JSONArray(prefs.getString("entries", "[]"))
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            AlarmEntry(o.getString("id"), o.getInt("hour"), o.getInt("minute"), o.optString("label", "Alarm"),
                o.optString("days").split(",").mapNotNull { it.toIntOrNull()?.let(DayOfWeek::of) }.toSet(),
                o.optBoolean("enabled"), o.optLong("target"), o.optLong("ringing"), o.optLong("snoozeAt"), o.optString("oneShotDate", ""))
        }
    }
    fun save(entries: List<AlarmEntry>): Boolean {
        val array = JSONArray()
        entries.forEach { a -> array.put(JSONObject().put("id", a.id).put("hour", a.hour).put("minute", a.minute)
            .put("label", a.label).put("days", a.days.joinToString(",") { it.value.toString() })
            .put("enabled", a.enabled).put("target", a.target).put("ringing", a.ringing)
            .put("snoozeAt", a.snoozeAt).put("oneShotDate", a.oneShotDate)) }
        return prefs.edit().putString("entries", array.toString()).commit()
    }
    fun put(entry: AlarmEntry) = save(all().filterNot { it.id == entry.id } + entry)
    fun get(id: String) = all().find { it.id == id }
}

internal fun AlarmEntry.next(now: ZonedDateTime) = nextOccurrence(now, hour, minute, days).toInstant().toEpochMilli()
