package dev.matepad.saat.alarm

import java.time.DayOfWeek
import java.time.ZonedDateTime

fun nextOccurrence(now: ZonedDateTime, hour: Int, minute: Int, days: Set<DayOfWeek>): ZonedDateTime {
    require(hour in 0..23 && minute in 0..59)
    for (offset in 0L..7L) {
        val date = now.toLocalDate().plusDays(offset)
        if (days.isNotEmpty() && date.dayOfWeek !in days) continue
        val candidate = date.atTime(hour, minute).atZone(now.zone)
        if (candidate.toInstant().isAfter(now.toInstant())) return candidate
    }
    error("Gelecek alarm bulunamadı")
}

fun oneShotTarget(date: String, hour: Int, minute: Int, zone: java.time.ZoneId, now: Long): Long {
    val target = try { java.time.LocalDate.parse(date).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli() }
        catch (_: java.time.DateTimeException) { return 0L }
    return if (target > now) target else 0L
}
