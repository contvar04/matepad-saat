package dev.matepad.saat.ongoing

import dev.matepad.saat.stopwatch.StopwatchState
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test
import org.w3c.dom.Element

class StopwatchNotificationActionTest {

    @Test
    fun calisan_kronometre_bildirimi_durdur_ve_sifirla_eylemlerini_farkli_kimliklerle_planlar() {
        val running = StopwatchState().start(10_000L).lap(12_000L)
        val spec = requireNotNull(
            planStopwatchNotification(
                state = running,
                wallNow = 1_000_000L,
                monotonicNow = 15_000L
            )
        )

        assertEquals(2, spec.actions.size)

        val stop = spec.actions[0]
        val reset = spec.actions[1]

        assertEquals(StopwatchNotificationActionKind.STOP, stop.kind)
        assertEquals("Durdur", stop.label)
        assertEquals(OngoingNotificationIds.ACTION_STOPWATCH_STOP, stop.intentAction)
        assertEquals(OngoingNotificationIds.STOPWATCH_STOP_REQUEST_CODE, stop.requestCode)
        assertFalse(stop.authenticationRequired)
        assertEquals(running.sessionId, stop.sessionId)
        assertEquals(10_000L, stop.startedAtElapsedMillis)

        assertEquals(StopwatchNotificationActionKind.RESET, reset.kind)
        assertEquals("Sıfırla", reset.label)
        assertEquals(OngoingNotificationIds.ACTION_STOPWATCH_RESET, reset.intentAction)
        assertEquals(OngoingNotificationIds.STOPWATCH_RESET_REQUEST_CODE, reset.requestCode)
        assertFalse(reset.authenticationRequired)
        assertEquals(running.sessionId, reset.sessionId)
        assertEquals(10_000L, reset.startedAtElapsedMillis)

        val requestCodes = setOf(
            OngoingNotificationIds.OPEN_FINISHED_TIMER_REQUEST_CODE,
            OngoingNotificationIds.OPEN_STOPWATCH_REQUEST_CODE,
            OngoingNotificationIds.OPEN_TIMER_REQUEST_CODE,
            OngoingNotificationIds.STOPWATCH_STOP_REQUEST_CODE,
            OngoingNotificationIds.STOPWATCH_RESET_REQUEST_CODE
        )
        assertEquals(5, requestCodes.size)
        assertNotEquals(stop.intentAction, reset.intentAction)
    }

    @Test
    fun durdur_eylemi_sure_ve_turlari_koruyarak_duraklatir_ve_bildirimi_kaldirir() {
        val running = StopwatchState().start(10_000L).lap(12_500L).lap(14_000L)
        val result = applyStopwatchNotificationAction(
            current = running,
            intentAction = OngoingNotificationIds.ACTION_STOPWATCH_STOP,
            expectedSessionId = running.sessionId,
            expectedStartedAt = requireNotNull(running.startedAt),
            monotonicNow = 16_200L
        )

        assertTrue(result.applied)
        assertFalse(result.nextState.isRunning)
        assertNull(result.nextState.startedAt)
        assertEquals(6_200L, result.nextState.accumulated)
        assertEquals(listOf(2_500L, 4_000L), result.nextState.laps)
        assertNull(planStopwatchNotification(result.nextState, wallNow = 2_000_000L, monotonicNow = 17_000L))
    }

    @Test
    fun sifirla_eylemi_sure_ve_turlari_sifirlar_durdurur_ve_bildirimi_kaldirir() {
        val running = StopwatchState().start(10_000L).lap(12_500L)
        val result = applyStopwatchNotificationAction(
            current = running,
            intentAction = OngoingNotificationIds.ACTION_STOPWATCH_RESET,
            expectedSessionId = running.sessionId,
            expectedStartedAt = requireNotNull(running.startedAt),
            monotonicNow = 16_200L
        )

        assertTrue(result.applied)
        assertFalse(result.nextState.isRunning)
        assertNull(result.nextState.startedAt)
        assertEquals(0L, result.nextState.accumulated)
        assertTrue(result.nextState.laps.isEmpty())
        assertNull(planStopwatchNotification(result.nextState, wallNow = 2_000_000L, monotonicNow = 17_000L))
    }

    @Test
    fun gecikmis_veya_bayat_eylemler_yeni_oturumu_veya_duraklatilmis_kaydi_degistirmez() {
        val session1 = StopwatchState().start(10_000L).lap(12_000L)
        val paused = session1.stop(15_000L)
        val session2 = paused.start(20_000L)

        // 1) Duraklatılıp yeni oturum başlatıldıktan sonra eski oturumun Durdur veya Sıfırla eylemi etkisizdir.
        val staleStopOnSession2 = applyStopwatchNotificationAction(
            current = session2,
            intentAction = OngoingNotificationIds.ACTION_STOPWATCH_STOP,
            expectedSessionId = session1.sessionId,
            expectedStartedAt = requireNotNull(session1.startedAt),
            monotonicNow = 25_000L
        )
        assertFalse(staleStopOnSession2.applied)
        assertEquals(session2, staleStopOnSession2.nextState)

        val staleResetOnSession2 = applyStopwatchNotificationAction(
            current = session2,
            intentAction = OngoingNotificationIds.ACTION_STOPWATCH_RESET,
            expectedSessionId = session1.sessionId,
            expectedStartedAt = requireNotNull(session1.startedAt),
            monotonicNow = 25_000L
        )
        assertFalse(staleResetOnSession2.applied)
        assertEquals(session2, staleResetOnSession2.nextState)

        // 2) Sıfırlanıp aynı milisaniyede yeniden başlatılsa bile eski oturum eylemi yeni oturumu bozmaz.
        val sameMsNewSession = session1.reset().start(10_000L)
        assertNotEquals(session1.sessionId, sameMsNewSession.sessionId)
        val staleSameMs = applyStopwatchNotificationAction(
            current = sameMsNewSession,
            intentAction = OngoingNotificationIds.ACTION_STOPWATCH_STOP,
            expectedSessionId = session1.sessionId,
            expectedStartedAt = 10_000L,
            monotonicNow = 12_000L
        )
        assertFalse(staleSameMs.applied)
        assertEquals(sameMsNewSession, staleSameMs.nextState)

        // 3) Zaten duraklatılmış kayda eski Sıfırla eylemi gelirse süre ve turlar silinmez.
        val staleResetOnPaused = applyStopwatchNotificationAction(
            current = paused,
            intentAction = OngoingNotificationIds.ACTION_STOPWATCH_RESET,
            expectedSessionId = session1.sessionId,
            expectedStartedAt = requireNotNull(session1.startedAt),
            monotonicNow = 18_000L
        )
        assertFalse(staleResetOnPaused.applied)
        assertEquals(paused, staleResetOnPaused.nextState)

        // 4) Bilinmeyen eylem veya geçersiz oturum verisi etkisizdir.
        val unknownAction = applyStopwatchNotificationAction(
            current = session2,
            intentAction = "dev.matepad.saat.stopwatch.UNKNOWN",
            expectedSessionId = session2.sessionId,
            expectedStartedAt = requireNotNull(session2.startedAt),
            monotonicNow = 25_000L
        )
        assertFalse(unknownAction.applied)
        assertEquals(session2, unknownAction.nextState)
    }

    @Test
    fun manifestte_kronometre_eylem_alicisi_non_exported_ve_intent_filtersiz_tanimlidir() {
        val manifestFile = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        ).firstOrNull { it.isFile }
            ?: error("AndroidManifest.xml bulunamadı")

        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val doc = factory.newDocumentBuilder().parse(manifestFile)
        val receivers = doc.getElementsByTagName("receiver")
        var matched: Element? = null
        for (i in 0 until receivers.length) {
            val el = receivers.item(i) as Element
            val name = el.getAttributeNS(ANDROID_NS, "name")
            if (name == ".stopwatch.StopwatchActionReceiver" ||
                name == "dev.matepad.saat.stopwatch.StopwatchActionReceiver"
            ) {
                matched = el
                break
            }
        }
        assertNotNull("StopwatchActionReceiver manifestte tanımlı olmalı.", matched)
        assertEquals("false", matched!!.getAttributeNS(ANDROID_NS, "exported"))
        assertEquals(0, matched.getElementsByTagName("intent-filter").length)
    }

    @Test
    fun kronometre_bildirim_layoutu_cift_dugme_dizisi_icermeden_canli_chronometer_korur() {
        val layoutFile = listOf(
            File("src/main/res/layout/notification_stopwatch.xml"),
            File("app/src/main/res/layout/notification_stopwatch.xml")
        ).firstOrNull { it.isFile }
            ?: error("notification_stopwatch.xml bulunamadı")

        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(layoutFile)
        assertEquals(1, doc.getElementsByTagName("Chronometer").length)
        assertEquals(0, doc.getElementsByTagName("Button").length)
        assertEquals(0, doc.getElementsByTagName("ImageButton").length)
    }

    private companion object {
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    }
}
