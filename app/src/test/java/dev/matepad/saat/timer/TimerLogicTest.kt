package dev.matepad.saat.timer

import org.junit.Assert.*
import org.junit.Test

class TimerLogicTest {
    @Test fun eskiErkenVeyaDuraklatilmisTetikCalmaz() {
        assertFalse(timerDue(null, 2_000L, 3_000L, 3_000L))
        assertFalse(timerDue(1_000L, 2_000L, 2_500L, 3_000L))
        assertFalse(timerDue(1_000L, 2_000L, 3_000L, 2_999L))
        assertTrue(timerDue(1_000L, 2_000L, 3_000L, 3_000L))
    }

    @Test fun gecersizEskiMonotonZamanYenidenCalmaz() {
        assertEquals(0L, remainingMillis(10000L, 7000L, 4000L))
    }

    @Test fun kalanSureMonotonZamanaGoreHesaplanir() {
        assertEquals(7000L, remainingMillis(10000L, 4000L, 7000L))
        assertEquals(0L, remainingMillis(10000L, 4000L, 15000L))
    }
}
