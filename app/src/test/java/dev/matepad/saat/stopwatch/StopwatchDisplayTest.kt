package dev.matepad.saat.stopwatch

import org.junit.Assert.*
import org.junit.Test

class StopwatchDisplayTest {

    @Test
    fun hazir_durumda_tablo_bos_ve_dugmeler_tur_devre_disi_baslat_etkin() {
        val ready = StopwatchState()
        val controls = buildStopwatchControls(ready)
        val rows = buildStopwatchLapRows(ready, now = 5_000L)

        assertTrue(rows.isEmpty())
        assertEquals("Tur", controls.leftLabel)
        assertFalse(controls.leftEnabled)
        assertFalse(controls.leftResets)
        assertEquals("Başlat", controls.rightLabel)
        assertFalse(controls.rightStops)
    }

    @Test
    fun calisirken_ilk_tur_satiri_canli_gorunur_ve_dugmeler_tur_durdur_olur() {
        val running = StopwatchState().start(1_000L)
        val controls = buildStopwatchControls(running)
        val rows = buildStopwatchLapRows(running, now = 2_350L)

        assertEquals("Tur", controls.leftLabel)
        assertTrue(controls.leftEnabled)
        assertFalse(controls.leftResets)
        assertEquals("Durdur", controls.rightLabel)
        assertTrue(controls.rightStops)

        assertEquals(1, rows.size)
        assertEquals(1, rows[0].number)
        assertEquals(1_350L, rows[0].splitMs)
        assertEquals(1_350L, rows[0].totalMs)
        assertEquals(LapHighlight.Normal, rows[0].highlight)
        assertTrue(rows[0].isCurrent)
    }

    @Test
    fun tek_tamamlanan_turda_hizli_yavas_vurgusu_uygulanmaz() {
        val state = StopwatchState()
            .start(1_000L)
            .lap(7_150L)
        val rows = buildStopwatchLapRows(state, now = 10_000L)

        assertEquals(2, rows.size)
        assertEquals(2, rows[0].number)
        assertTrue(rows[0].isCurrent)
        assertEquals(2_850L, rows[0].splitMs)
        assertEquals(9_000L, rows[0].totalMs)
        assertEquals(LapHighlight.Normal, rows[0].highlight)

        assertEquals(1, rows[1].number)
        assertFalse(rows[1].isCurrent)
        assertEquals(6_150L, rows[1].splitMs)
        assertEquals(6_150L, rows[1].totalMs)
        assertEquals(LapHighlight.Normal, rows[1].highlight)
    }

    @Test
    fun duraklatilmis_cok_turlu_durumda_en_hizli_ve_en_yavas_yalniz_tamamlanan_turlarda_vurgulanir() {
        // iPad referans 0613 senaryosu: Tur 1 = 06.15 (en yavas), Tur 2 = 04.66 (en hizli),
        // aktif/duraklatilmis Tur 3 = 06.97 (en uzun olmasina ragmen Normal kalir).
        val paused = StopwatchState()
            .start(1_000L)
            .lap(7_150L)
            .lap(11_810L)
            .stop(18_780L)

        val controls = buildStopwatchControls(paused)
        val rows = buildStopwatchLapRows(paused, now = 30_000L)

        assertEquals("Sıfırla", controls.leftLabel)
        assertTrue(controls.leftEnabled)
        assertTrue(controls.leftResets)
        assertEquals("Devam", controls.rightLabel)
        assertFalse(controls.rightStops)

        assertEquals(3, rows.size)

        // Tur 3 (mevcut / duraklatilmis)
        assertEquals(3, rows[0].number)
        assertTrue(rows[0].isCurrent)
        assertEquals(6_970L, rows[0].splitMs)
        assertEquals(17_780L, rows[0].totalMs)
        assertEquals(LapHighlight.Normal, rows[0].highlight)

        // Tur 2 (en hizli tamamlanan)
        assertEquals(2, rows[1].number)
        assertFalse(rows[1].isCurrent)
        assertEquals(4_660L, rows[1].splitMs)
        assertEquals(10_810L, rows[1].totalMs)
        assertEquals(LapHighlight.Fastest, rows[1].highlight)

        // Tur 1 (en yavas tamamlanan)
        assertEquals(1, rows[2].number)
        assertFalse(rows[2].isCurrent)
        assertEquals(6_150L, rows[2].splitMs)
        assertEquals(6_150L, rows[2].totalMs)
        assertEquals(LapHighlight.Slowest, rows[2].highlight)
    }

    @Test
    fun esit_tamamlanan_turlarda_vurgu_yapilmaz() {
        val paused = StopwatchState()
            .start(0L)
            .lap(2_000L)
            .lap(4_000L)
            .stop(5_000L)

        val rows = buildStopwatchLapRows(paused, now = 5_000L)
        assertEquals(3, rows.size)
        assertTrue(rows.all { it.highlight == LapHighlight.Normal })
    }

    @Test
    fun sure_bicimlendirme_saatli_ve_saatsiz_ve_negatif_sinir() {
        assertEquals("00:00.00", formatStopwatchTime(-250L))
        assertEquals("00:00.00", formatStopwatchTime(0L))
        assertEquals("00:06.15", formatStopwatchTime(6_150L))
        assertEquals("01:02:03.45", formatStopwatchTime(3_723_450L))
    }

    @Test
    fun yatay_tablet_yerlesim_olculeri_dar_tablo_ve_kucuk_daire_sinirlarini_korur() {
        val tablet = computeStopwatchMetrics(maxWidthDp = 1228f, maxHeightDp = 700f, hasHours = false)
        assertFalse(tablet.compactLayout)
        assertTrue(tablet.timerFontSp in 100f..122f)
        assertTrue(tablet.buttonSizeDp in 72f..88f)
        assertTrue(tablet.tableWidthDp in 360f..430f)

        val tabletWithHours = computeStopwatchMetrics(maxWidthDp = 1228f, maxHeightDp = 700f, hasHours = true)
        assertTrue(tabletWithHours.timerFontSp < tablet.timerFontSp)

        val narrow = computeStopwatchMetrics(maxWidthDp = 420f, maxHeightDp = 700f, hasHours = false)
        assertTrue(narrow.compactLayout)
    }

    @Test
    fun bolunmus_ekran_500dp_ve_488_510dp_araliginda_coerceIn_cokmez() {
        for (width in 488..510) {
            for (hasHours in listOf(false, true)) {
                val metrics = computeStopwatchMetrics(
                    maxWidthDp = width.toFloat(),
                    maxHeightDp = 700f,
                    hasHours = hasHours
                )
                assertTrue("width=$width tablo genisligi pozitif olmali", metrics.tableWidthDp > 0f)
                assertTrue("width=$width tablo ekrana sigmali", metrics.tableWidthDp <= width.toFloat())
                if (!metrics.compactLayout) {
                    assertTrue(
                        "width=$width genis duzende tablo 280..430dp araliginda olmali",
                        metrics.tableWidthDp in 280f..430f
                    )
                }
            }
        }
    }

    @Test
    fun duraklatilmis_turlu_durumda_sifir_birikim_ve_sirasi_bozuk_turlarda_dugme_ve_toplam_tutarli_kalir() {
        val afterRebootWithLaps = StopwatchState(
            accumulated = 0L,
            startedAt = null,
            laps = listOf(4_000L, 8_000L)
        )
        val controls = buildStopwatchControls(afterRebootWithLaps)
        assertEquals("Sıfırla", controls.leftLabel)
        assertTrue(controls.leftEnabled)
        assertTrue(controls.leftResets)
        assertEquals("Devam", controls.rightLabel)
        assertFalse(controls.rightStops)

        val rows = buildStopwatchLapRows(afterRebootWithLaps, now = 15_000L)
        assertEquals(3, rows.size)
        assertEquals(3, rows[0].number)
        assertTrue(rows[0].isCurrent)
        assertEquals(0L, rows[0].splitMs)
        assertEquals(8_000L, rows[0].totalMs)
        assertEquals(8_000L, rows[1].totalMs)
        assertEquals(4_000L, rows[2].totalMs)

        val outOfOrder = StopwatchState(
            accumulated = 2_000L,
            startedAt = null,
            laps = listOf(8_000L, 4_000L)
        )
        val outOfOrderRows = buildStopwatchLapRows(outOfOrder, now = 20_000L)
        assertEquals(3, outOfOrderRows.size)
        assertEquals(8_000L, outOfOrderRows[0].totalMs)
        assertEquals(8_000L, outOfOrderRows[1].totalMs)
        assertEquals(8_000L, outOfOrderRows[2].totalMs)
        assertTrue(outOfOrderRows[0].totalMs >= outOfOrderRows[1].totalMs)
        assertTrue(outOfOrderRows[1].totalMs >= outOfOrderRows[2].totalMs)
    }

    @Test
    fun yeniden_baslatma_politikasi_korunur_ve_duraklamis_birikim_son_turla_esitlenir() {
        // Cihaz yeniden baslatildi (sameBoot = false): calisan sure devam ettirilmez (startedAt = null),
        // ancak kaydedilmis turlar varsa duraklamis birikim en az son tur toplami olur.
        val rebootedWithLaps = restoreStopwatchState(
            accumulated = 0L,
            savedStart = 1_000L,
            laps = listOf(4_000L, 8_000L),
            sameBoot = false
        )
        assertNull(rebootedWithLaps.startedAt)
        assertEquals(8_000L, rebootedWithLaps.accumulated)
        assertEquals(listOf(4_000L, 8_000L), rebootedWithLaps.laps)

        // Devam edilince 8_000L uzerinden ilerler, tur toplamlari geriye dusmez.
        val resumed = rebootedWithLaps.start(10_000L).lap(12_500L)
        assertEquals(listOf(4_000L, 8_000L, 10_500L), resumed.laps)

        // Ayni boot icinde calisan sayac (sameBoot = true): birikim cift sayilmaz!
        val sameBootRunning = restoreStopwatchState(
            accumulated = 0L,
            savedStart = 1_000L,
            laps = listOf(4_000L, 8_000L),
            sameBoot = true
        )
        assertEquals(1_000L, sameBootRunning.startedAt)
        assertEquals(0L, sameBootRunning.accumulated)
        assertEquals(9_000L, sameBootRunning.elapsed(10_000L))

        // Yeniden baslatma + tur yok: temiz hazir duruma doner.
        val rebootedNoLaps = restoreStopwatchState(
            accumulated = 0L,
            savedStart = 1_000L,
            laps = emptyList(),
            sameBoot = false
        )
        assertNull(rebootedNoLaps.startedAt)
        assertEquals(0L, rebootedNoLaps.accumulated)
        assertTrue(rebootedNoLaps.laps.isEmpty())
    }

    @Test
    fun erisilebilir_yazi_olceginde_kucuk_ve_buyuk_olceklerde_okunurluk_sinirlari_korunur() {
        val smallScale = computeStopwatchMetrics(
            maxWidthDp = 420f,
            maxHeightDp = 700f,
            hasHours = false,
            fontScale = 0.85f
        )
        assertEquals(15f, smallScale.buttonFontSp)
        assertEquals(15f, smallScale.tableFontSp)
        assertTrue(smallScale.timerFontSp >= 48f)

        val largeScale = computeStopwatchMetrics(
            maxWidthDp = 420f,
            maxHeightDp = 700f,
            hasHours = false,
            fontScale = 1.6f
        )
        assertTrue(largeScale.buttonFontSp in 11f..15f)
        assertTrue(largeScale.tableFontSp in 11f..15f)
        assertTrue(largeScale.timerFontSp * 1.6f <= smallScale.timerFontSp + 0.1f)
    }
}
