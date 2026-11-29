package dev.matepad.saat.alarm

import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class AlarmPlanTest {
    @Test fun `tek seferlik tarih yeni saat diliminde ayni yerel saate karsilik gelir`() {
        val zone = java.time.ZoneId.of("America/New_York")
        val now = ZonedDateTime.parse("2026-11-28T01:00:00-05:00[America/New_York]")
        val expected = ZonedDateTime.parse("2026-11-29T07:00:00-05:00[America/New_York]").toInstant().toEpochMilli()
        assertEquals(expected, oneShotTarget("2026-11-29", 7, 0, zone, now.toInstant().toEpochMilli()))
        assertEquals(0L, oneShotTarget("2026-11-29", 7, 0, zone, expected))
    }
    @Test fun `saat gecmisse tek seferlik alarm ertesi gune kurulur`() {
        val now = ZonedDateTime.parse("2026-11-28T08:00:00+03:00[Europe/Istanbul]")
        assertEquals(ZonedDateTime.parse("2026-11-29T07:00:00+03:00[Europe/Istanbul]"), nextOccurrence(now, 7, 0, emptySet()))
    }
    @Test fun `haftalik alarm secili sonraki yerel gune kurulur`() {
        val now = ZonedDateTime.parse("2026-11-28T08:00:00+03:00[Europe/Istanbul]")
        assertEquals(ZonedDateTime.parse("2026-11-30T07:00:00+03:00[Europe/Istanbul]"), nextOccurrence(now, 7, 0, setOf(java.time.DayOfWeek.MONDAY)))
    }
    @Test fun `esit saat sonraki haftaya gider`() {
        val now = ZonedDateTime.parse("2026-11-30T07:00:00+03:00[Europe/Istanbul]")
        assertEquals(ZonedDateTime.parse("2026-12-07T07:00:00+03:00[Europe/Istanbul]"), nextOccurrence(now, 7, 0, setOf(java.time.DayOfWeek.MONDAY)))
    }
}
