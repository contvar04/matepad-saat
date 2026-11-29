package dev.matepad.saat.timer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class TimerUiHelpersTest {
    @Test
    fun sureSinirlariVeGecerlilikKontrolEdilir() {
        val clamped = TimerDurationParts(hours = 150, minutes = -4, seconds = 75).clamped()
        assertEquals(TimerDurationParts(hours = 99, minutes = 0, seconds = 59), clamped)
        assertTrue(clamped.isValid)

        val zero = TimerDurationParts(hours = 0, minutes = 0, seconds = 0)
        assertFalse(zero.isValid)
        assertEquals(0L, zero.toMillis())

        val sample = TimerDurationParts(hours = 1, minutes = 4, seconds = 30)
        assertEquals((3600L + 240L + 30L) * 1000L, sample.toMillis())
        assertEquals("01:04:30", formatSetupSummary(sample))
    }

    @Test
    fun carkMerkezOgesiEnYakinDegereOturur() {
        assertNull(centerItemIndex(emptyList(), 110f))

        val visibleCenters = listOf(
            0 to 22f,
            1 to 66f,
            2 to 110f,
            3 to 154f,
            4 to 198f
        )
        assertEquals(2, centerItemIndex(visibleCenters, 110f))
        assertEquals(2, centerItemIndex(visibleCenters, 125f))
        assertEquals(3, centerItemIndex(visibleCenters, 140f))
        assertEquals(0, centerItemIndex(visibleCenters, 10f))
    }

    @Test
    fun carkGorselDerinligiMerkezdenUzaklastikcaAzalir() {
        val center = wheelItemVisualState(0)
        val near = wheelItemVisualState(1)
        val far = wheelItemVisualState(-2)
        val outer = wheelItemVisualState(3)

        assertEquals(1.0f, center.alpha, 0.001f)
        assertEquals(1.0f, center.scale, 0.001f)
        assertTrue(center.alpha > near.alpha)
        assertTrue(near.alpha > far.alpha)
        assertTrue(far.alpha > outer.alpha)
        assertTrue(center.scale > near.scale)
        assertTrue(near.scale > far.scale)
    }

    @Test
    fun halkaIlerlemeOraniSinirlardaGuvenliKalir() {
        assertEquals(0f, timerProgressFraction(1000L, 0L), 0.0001f)
        assertEquals(0f, timerProgressFraction(-500L, 10_000L), 0.0001f)
        assertEquals(0.5f, timerProgressFraction(5_000L, 10_000L), 0.0001f)
        assertEquals(1f, timerProgressFraction(15_000L, 10_000L), 0.0001f)
    }

    @Test
    fun geriSayimVeAltBaslikTurkceVeSaatDuyarliBicimlenir() {
        assertEquals("00:00", formatCountdown(0L))
        assertEquals("00:01", formatCountdown(1L))
        assertEquals("03:40", formatCountdown(220_000L))
        assertEquals("01:00:00", formatCountdown(3_600_000L))
        assertEquals("01:02:03", formatCountdown(3_723_000L))

        assertEquals("4 dk", formatDurationSubtitle(240_000L))
        assertEquals("1 sa 5 dk", formatDurationSubtitle(3_900_000L))
        assertEquals("30 sn", formatDurationSubtitle(30_000L))
        assertEquals("0 sn", formatDurationSubtitle(0L))
    }

    @Test
    fun tahminiBitisSaatiDogruHesaplanir() {
        val base = ZonedDateTime.of(2026, 11, 28, 17, 53, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
        assertEquals("17:57", formatEstimatedEndTime(base, 4 * 60_000L, ZoneOffset.UTC))
        assertEquals("17:53", formatEstimatedEndTime(base, -1000L, ZoneOffset.UTC))
    }

    @Test
    fun yerlesimModuTekliVeCokluSayaclaraGoreSecilir() {
        assertEquals(TimerLayoutMode.EMPTY_SETUP, resolveTimerLayoutMode(0, null, emptySet()))
        assertEquals(TimerLayoutMode.SINGLE_HERO, resolveTimerLayoutMode(1, null, setOf("a")))
        assertEquals(TimerLayoutMode.MULTI_GRID, resolveTimerLayoutMode(2, null, setOf("a", "b")))
        assertEquals(TimerLayoutMode.SINGLE_HERO, resolveTimerLayoutMode(2, "b", setOf("a", "b")))
        assertEquals(TimerLayoutMode.MULTI_GRID, resolveTimerLayoutMode(2, "deleted", setOf("a", "b")))
    }

    @Test
    fun carkKaydirmaBiteneKadarOnayKapaliVeYalnizOturmusDegerKaydolur() {
        val initial = TimerDurationParts(hours = 0, minutes = 5, seconds = 0)
        var state = WheelPickerState(settled = initial)
        assertTrue(state.canConfirm)
        assertEquals(initial, confirmWheelSelection(state))

        // Kaydırma başlar ve ara değer (00:00:00 dahil) geçer: onay kapanır, settled korunur
        state = onWheelColumnScrollState(state, WheelColumn.MINUTES, scrolling = true, currentIndex = 5)
        state = onWheelColumnPreview(state, WheelColumn.MINUTES, rawValue = 0)
        assertTrue(state.isAnyColumnScrolling)
        assertFalse(state.canConfirm)
        assertNull(confirmWheelSelection(state))
        assertEquals(initial, state.settled)

        // Başka sütun da kayarken ilk sütun dursa bile onay hâlâ kapalı kalır
        state = onWheelColumnScrollState(state, WheelColumn.SECONDS, scrolling = true, currentIndex = 0)
        state = onWheelColumnScrollState(state, WheelColumn.MINUTES, scrolling = false, currentIndex = 12)
        assertTrue(state.isAnyColumnScrolling)
        assertFalse(state.canConfirm)
        assertNull(confirmWheelSelection(state))

        // İkinci sütun da oturunca onay açılır ve yalnız oturmuş değer döner
        state = onWheelColumnScrollState(state, WheelColumn.SECONDS, scrolling = false, currentIndex = 30)
        assertFalse(state.isAnyColumnScrolling)
        assertTrue(state.canConfirm)
        assertEquals(TimerDurationParts(hours = 0, minutes = 12, seconds = 30), confirmWheelSelection(state))

        // 00:00:00 değerine oturursa onay kapalı kalır
        state = onWheelColumnScrollState(state, WheelColumn.MINUTES, scrolling = false, currentIndex = 0)
        state = onWheelColumnScrollState(state, WheelColumn.SECONDS, scrolling = false, currentIndex = 0)
        assertFalse(state.canConfirm)
        assertNull(confirmWheelSelection(state))
    }

    @Test
    fun darDikVeKisaPenceredeYerlesimVeDiyalogTasmaz() {
        // MatePad geniş yatay (1228x800dp): iki sütunlu yerleşim ve 5 satırlı çark korunur
        assertFalse(shouldStackTimerPanes(widthDp = 1228f, heightDp = 800f))
        assertFalse(shouldStackEmptySetupActions(widthDp = 600f))
        assertFalse(shouldStackHeroActions(paneWidthDp = 760f, paneHeightDp = 720f))
        assertEquals(5, resolveWheelVisibleRows(availableHeightDp = 760f))
        assertEquals(228f, resolveMultiGridMinCardSizeDp(widthDp = 800f), 0.01f)

        // Dar/bölünmüş/dik pencere: üst üste kırılır, diyalog 3 satıra iner, halka sığar
        assertTrue(shouldStackTimerPanes(widthDp = 600f, heightDp = 800f))
        assertTrue(shouldStackTimerPanes(widthDp = 360f, heightDp = 640f))
        assertTrue(shouldStackEmptySetupActions(widthDp = 360f))
        assertTrue(shouldStackHeroActions(paneWidthDp = 340f, paneHeightDp = 500f))
        assertEquals(3, resolveWheelVisibleRows(availableHeightDp = 360f))
        assertTrue(resolveMultiGridMinCardSizeDp(widthDp = 320f) <= 228f)

        val compactHeroDiameter = computeHeroRingDiameterDp(
            paneWidthDp = 320f,
            paneHeightDp = 360f,
            stackedActions = true,
            showBackToAll = true
        )
        assertTrue(compactHeroDiameter <= 320f)
        assertTrue(compactHeroDiameter + 120f <= 360f)

        val narrowRowDiameter = computeHeroRingDiameterDp(
            paneWidthDp = 440f,
            paneHeightDp = 300f,
            stackedActions = false,
            showBackToAll = true
        )
        assertTrue(narrowRowDiameter + 172f <= 440f)
        assertTrue(narrowRowDiameter + 64f <= 300f)

        assertTrue(TIMER_MIN_TOUCH_TARGET_DP >= 48)
    }

    @Test
    fun sureParcalariSaveableKodlamaVeCozmeIleKorunur() {
        val original = TimerDurationParts(hours = 2, minutes = 45, seconds = 19)
        val encoded = encodeDurationParts(original)
        assertEquals(listOf(2, 45, 19), encoded)
        assertEquals(original, decodeDurationParts(encoded))

        // Bozuk veya sınır dışı kayıt güvenli biçimde çözülür
        assertEquals(TimerDurationParts(0, 1, 0), decodeDurationParts(emptyList()))
        assertEquals(TimerDurationParts(99, 0, 59), decodeDurationParts(listOf(150, -3, 99)))
    }
}
