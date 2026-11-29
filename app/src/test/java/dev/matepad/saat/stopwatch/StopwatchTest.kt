package dev.matepad.saat.stopwatch

import org.junit.Assert.*
import org.junit.Test

class StopwatchTest {
    @Test fun baslatilan_sure_monoton_saatle_ilerler() {
        val state = StopwatchState().start(1000)
        assertEquals(1500L, state.elapsed(2500))
    }
    @Test fun durdur_ve_devam_et_duraklamayi_saymaz() {
        val paused = StopwatchState().start(1000).stop(2500)
        assertEquals(1500L, paused.elapsed(8000))
        assertEquals(2000L, paused.start(8000).elapsed(8500))
    }
    @Test fun turlar_arasi_fark_ve_sifirlama() {
        val state = StopwatchState().start(1000).lap(2000).lap(3500).stop(4000)
        assertEquals(listOf(1000L, 2500L), state.laps)
        assertEquals(1500L, state.laps[1] - state.laps[0])
        val reset = state.reset()
        assertEquals(0L, reset.elapsed(5000))
        assertNull(reset.startedAt)
        assertTrue(reset.laps.isEmpty())
    }
    @Test fun dururken_tur_ve_tekrarlanan_baslatma_etkisizdir() {
        val initial = StopwatchState().lap(1000)
        assertTrue(initial.laps.isEmpty())
        assertEquals(2000L, initial.start(1000).start(2000).elapsed(3000))
    }
    @Test fun chronometerBaseElapsed_monotonik_tabani_duraklama_sonrasi_dogru_hesaplar() {
        assertNull(StopwatchState().chronometerBaseElapsed(10_000L))
        val running = StopwatchState(accumulated = 5_000L, startedAt = 10_000L)
        // elapsed(13_000) = 8_000 -> monotonic base = 13_000 - 8_000 = 5_000
        assertEquals(5_000L, running.chronometerBaseElapsed(13_000L))
        val paused = running.stop(13_000L)
        assertNull(paused.chronometerBaseElapsed(20_000L))
        // 20_000'de devam edince 22_000 anında elapsed = 8_000 + 2_000 = 10_000 -> base = 12_000
        assertEquals(12_000L, paused.start(20_000L).chronometerBaseElapsed(22_000L))
    }
}
