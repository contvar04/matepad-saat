package dev.matepad.saat.ongoing

import dev.matepad.saat.alarm.AlarmDevice
import dev.matepad.saat.stopwatch.StopwatchState
import dev.matepad.saat.timer.TimerRuntime
import org.junit.Assert.*
import org.junit.Test

class OngoingNotificationPlannerTest {

    @Test
    fun kronometre_calisirken_gecen_sure_tabanini_hesaplar_durunca_temizler() {
        val running = StopwatchState(accumulated = 5_000L, startedAt = 10_000L, laps = listOf(2_000L, 4_000L))
        val spec = planStopwatchNotification(
            state = running,
            wallNow = 1_000_000L,
            monotonicNow = 13_000L
        )
        assertNotNull(spec)
        assertEquals(OngoingNotificationIds.STOPWATCH_TAG, spec!!.tag)
        assertEquals(OngoingNotificationIds.STOPWATCH_NOTIFICATION_ID, spec.notificationId)
        assertEquals("Kronometre", spec.title)
        assertEquals("Geçen süre · 2 tur", spec.text)
        // Toplam geçen süre = 5_000 + (13_000 - 10_000) = 8_000 ms
        assertEquals(992_000L, spec.chronometerBaseWallMillis)
        assertEquals(5_000L, spec.chronometerBaseElapsedMillis)

        // Duvar saati sıçrasa bile monotonik RemoteViews Chronometer tabanı değişmez.
        val afterWallClockJump = planStopwatchNotification(
            state = running,
            wallNow = 9_999_000L,
            monotonicNow = 13_000L
        )
        assertEquals(5_000L, afterWallClockJump!!.chronometerBaseElapsedMillis)

        val paused = running.stop(13_000L)
        assertNull(planStopwatchNotification(paused, wallNow = 1_005_000L, monotonicNow = 18_000L))
        assertNull(planStopwatchNotification(paused.reset(), wallNow = 1_005_000L, monotonicNow = 18_000L))
    }

    @Test
    fun kronometre_kaydi_farkli_boot_veya_gelecek_baslangicta_calisir_sayilmaz() {
        val sameBoot = parseStopwatchState(
            accumulated = 1_000L,
            savedStart = 5_000L,
            savedBoot = 7,
            currentBoot = 7,
            lapsRaw = "1000,2500",
            monotonicNow = 8_000L
        )
        assertTrue(sameBoot.isRunning)
        assertEquals(listOf(1000L, 2500L), sameBoot.laps)

        val afterReboot = parseStopwatchState(
            accumulated = 1_000L,
            savedStart = 5_000L,
            savedBoot = 7,
            currentBoot = 8,
            lapsRaw = "1000",
            monotonicNow = 8_000L
        )
        assertFalse(afterReboot.isRunning)
        assertNull(planStopwatchNotification(afterReboot, wallNow = 100_000L, monotonicNow = 8_000L))
    }

    @Test
    fun birden_fazla_sayac_ayirt_edilebilir_ve_kalan_sureye_gore_siralanir() {
        val timers = listOf(
            TimerSnapshot("t-slow", "Zamanlayıcı", 300_000L, 300_000L, startedAt = 1_000L, ringing = 0L),
            TimerSnapshot("t-fast", "Zamanlayıcı", 180_000L, 180_000L, startedAt = 1_000L, ringing = 0L),
            TimerSnapshot("t-tea", "Çay", 240_000L, 240_000L, startedAt = 1_000L, ringing = 0L)
        )
        val plan = planTimerNotifications(
            timers = timers,
            activeTags = emptySet(),
            wallNow = 500_000L,
            monotonicNow = 11_000L,
            formatEndTime = { target -> "T$target" }
        )

        assertEquals(3, plan.toPost.size)
        assertTrue(plan.toCancelTags.isEmpty())

        // Kalan süre artan sırayla: t-fast (170s), t-tea (230s), t-slow (290s)
        assertEquals(listOf("t-fast", "t-tea", "t-slow"), plan.toPost.map { it.timerId })
        assertEquals("Zamanlayıcı · 03:00", plan.toPost[0].title)
        assertEquals(500_000L + 170_000L, plan.toPost[0].chronometerTargetWallMillis)
        assertEquals("Çay", plan.toPost[1].title)
        assertEquals("Bitiş T730000 · Toplam 04:00", plan.toPost[1].text)
        assertEquals("Zamanlayıcı · 05:00", plan.toPost[2].title)
        assertEquals(3, plan.toPost.map { it.tag }.toSet().size)
    }

    @Test
    fun ayni_etiket_ve_sureli_sayaclar_numaralanarak_ayirt_edilir() {
        val timers = listOf(
            TimerSnapshot("a", "Zamanlayıcı", 300_000L, 300_000L, startedAt = 1_000L, ringing = 0L),
            TimerSnapshot("b", "Zamanlayıcı", 300_000L, 250_000L, startedAt = 1_000L, ringing = 0L)
        )
        val plan = planTimerNotifications(
            timers = timers,
            activeTags = emptySet(),
            wallNow = 100_000L,
            monotonicNow = 2_000L,
            formatEndTime = { "18:30" }
        )

        assertEquals(2, plan.toPost.size)
        assertEquals("Zamanlayıcı #1 · 05:00", plan.toPost[0].title)
        assertEquals("Zamanlayıcı #2 · 05:00", plan.toPost[1].title)
        assertNotEquals(plan.toPost[0].tag, plan.toPost[1].tag)
    }

    @Test
    fun duraklatilan_iptal_edilen_ve_biten_sayac_bildirimleri_temizlenir() {
        val activeTags = setOf(
            OngoingNotificationIds.timerTag("running"),
            OngoingNotificationIds.timerTag("paused"),
            OngoingNotificationIds.timerTag("ringing"),
            OngoingNotificationIds.timerTag("removed")
        )
        val timers = listOf(
            TimerSnapshot("running", "Makarna", 600_000L, 500_000L, startedAt = 1_000L, ringing = 0L),
            TimerSnapshot("paused", "Kahve", 180_000L, 90_000L, startedAt = null, ringing = 0L),
            TimerSnapshot("ringing", "Yumurta", 120_000L, 0L, startedAt = null, ringing = 50_000L)
        )
        val plan = planTimerNotifications(
            timers = timers,
            activeTags = activeTags,
            wallNow = 200_000L,
            monotonicNow = 11_000L,
            formatEndTime = { "18:40" }
        )

        assertEquals(listOf("running"), plan.toPost.map { it.timerId })
        assertEquals(
            setOf(
                OngoingNotificationIds.timerTag("paused"),
                OngoingNotificationIds.timerTag("ringing"),
                OngoingNotificationIds.timerTag("removed")
            ),
            plan.toCancelTags
        )
    }

    @Test
    fun bildirim_kimlikleri_ve_kanallari_calma_bildirimleriyle_cakismaz() {
        assertNotEquals(OngoingNotificationIds.CHANNEL_ID, TimerRuntime.CHANNEL)
        assertNotEquals(OngoingNotificationIds.CHANNEL_ID, AlarmDevice.CHANNEL)

        val ringingIds = setOf(610, 611, 710, TimerRuntime.DETAIL)
        assertFalse(OngoingNotificationIds.STOPWATCH_NOTIFICATION_ID in ringingIds)
        assertFalse(OngoingNotificationIds.TIMER_NOTIFICATION_ID in ringingIds)
        assertNotEquals(
            OngoingNotificationIds.STOPWATCH_NOTIFICATION_ID,
            OngoingNotificationIds.TIMER_NOTIFICATION_ID
        )
        assertNotEquals("sample-id", OngoingNotificationIds.timerTag("sample-id"))
    }

    @Test
    fun izin_ve_kanal_kontrolu_android_surumlerine_gore_dogru_calisir() {
        // Android 12 (API 31): POST_NOTIFICATIONS runtime izni gerekmez; uygulama bildirimi açık olmalı.
        assertTrue(shouldPostOngoingNotifications(sdkInt = 31, postNotificationsGranted = false, notificationsEnabled = true, channelImportance = 2))
        assertFalse(shouldPostOngoingNotifications(sdkInt = 31, postNotificationsGranted = true, notificationsEnabled = false, channelImportance = 2))
        assertFalse(shouldPostOngoingNotifications(sdkInt = 31, postNotificationsGranted = true, notificationsEnabled = true, channelImportance = 0))

        // Android 13+ (API 33): POST_NOTIFICATIONS izni şarttır.
        assertFalse(shouldPostOngoingNotifications(sdkInt = 33, postNotificationsGranted = false, notificationsEnabled = true, channelImportance = 2))
        assertTrue(shouldPostOngoingNotifications(sdkInt = 33, postNotificationsGranted = true, notificationsEnabled = true, channelImportance = 2))
    }

    @Test
    fun sure_bicimlendirme_saatli_ve_saatsiz_dogru_calisir() {
        assertEquals("00:05", formatDurationCompact(4_200L))
        assertEquals("05:00", formatDurationCompact(300_000L))
        assertEquals("01:02:03", formatDurationCompact(3_723_000L))
    }

    @Test
    fun android_13_kalici_izin_reddinde_sistem_ayarlarina_yonlendirir() {
        val firstAsk = planNotificationBanner(
            sdkInt = 33,
            postNotificationsGranted = false,
            hasRequestedPostNotifications = false,
            shouldShowPostNotificationsRationale = false,
            notificationsEnabled = false,
            ongoingChannelImportance = 2
        )
        assertNotNull(firstAsk)
        assertEquals(NotificationBannerAction.REQUEST_PERMISSION, firstAsk!!.action)
        assertTrue(2 in firstAsk.tabs && 3 in firstAsk.tabs && 1 in firstAsk.tabs)

        val deniedOnce = planNotificationBanner(
            sdkInt = 33,
            postNotificationsGranted = false,
            hasRequestedPostNotifications = true,
            shouldShowPostNotificationsRationale = true,
            notificationsEnabled = false,
            ongoingChannelImportance = 2
        )
        assertNotNull(deniedOnce)
        assertEquals(NotificationBannerAction.REQUEST_PERMISSION, deniedOnce!!.action)

        val permanentlyDenied = planNotificationBanner(
            sdkInt = 33,
            postNotificationsGranted = false,
            hasRequestedPostNotifications = true,
            shouldShowPostNotificationsRationale = false,
            notificationsEnabled = false,
            ongoingChannelImportance = 2
        )
        assertNotNull(permanentlyDenied)
        assertEquals(NotificationBannerAction.OPEN_APP_SETTINGS, permanentlyDenied!!.action)
        assertNull(permanentlyDenied.channelId)
    }

    @Test
    fun android_12_dahil_uygulama_ve_kanal_engelinde_uyari_ve_ayar_kisayolu_verir() {
        val appBlockedAndroid12 = planNotificationBanner(
            sdkInt = 31,
            postNotificationsGranted = false,
            hasRequestedPostNotifications = false,
            shouldShowPostNotificationsRationale = false,
            notificationsEnabled = false,
            ongoingChannelImportance = 2
        )
        assertNotNull(appBlockedAndroid12)
        assertEquals(NotificationBannerAction.OPEN_APP_SETTINGS, appBlockedAndroid12!!.action)
        assertTrue(1 in appBlockedAndroid12.tabs && 2 in appBlockedAndroid12.tabs && 3 in appBlockedAndroid12.tabs)

        val channelBlockedAndroid12 = planNotificationBanner(
            sdkInt = 31,
            postNotificationsGranted = false,
            hasRequestedPostNotifications = false,
            shouldShowPostNotificationsRationale = false,
            notificationsEnabled = true,
            ongoingChannelImportance = 0
        )
        assertNotNull(channelBlockedAndroid12)
        assertEquals(NotificationBannerAction.OPEN_CHANNEL_SETTINGS, channelBlockedAndroid12!!.action)
        assertEquals(OngoingNotificationIds.CHANNEL_ID, channelBlockedAndroid12.channelId)
        assertTrue(2 in channelBlockedAndroid12.tabs && 3 in channelBlockedAndroid12.tabs)

        val allAllowedAndroid12 = planNotificationBanner(
            sdkInt = 31,
            postNotificationsGranted = false,
            hasRequestedPostNotifications = false,
            shouldShowPostNotificationsRationale = false,
            notificationsEnabled = true,
            ongoingChannelImportance = 3
        )
        assertNull(allAllowedAndroid12)
    }

    @Test
    fun devam_eden_kanal_kimligi_korunur_ve_varsayilan_onemi_kilit_ekranina_uygundur() {
        assertEquals("ongoing_status_notifications", OngoingNotificationIds.CHANNEL_ID)
        // IMPORTANCE_DEFAULT = 3 (sessiz ses=null + titreşim=false ile kilit ekranı uyumlu)
        assertEquals(3, OngoingNotificationIds.CHANNEL_DEFAULT_IMPORTANCE)
    }

    @Test
    fun zamanlayicida_dusuk_oncelik_uyarisi_yok_ama_kapali_kanal_uyarisi_kalir() {
        fun banner(importance: Int) = planNotificationBanner(
            sdkInt = 31,
            postNotificationsGranted = true,
            hasRequestedPostNotifications = false,
            shouldShowPostNotificationsRationale = false,
            notificationsEnabled = true,
            ongoingChannelImportance = importance,
            channelTabs = OngoingNotificationIds.TAB_TIMER..OngoingNotificationIds.TAB_TIMER
        )
        assertNull(banner(2))
        assertEquals(NotificationBannerAction.OPEN_CHANNEL_SETTINGS, banner(0)?.action)
    }

    @Test
    fun dusuk_oncelik_veya_gizli_kilit_ekrani_kanal_ayarlarina_yonlendirir_yayini_kesmez() {
        val lowImportanceBanner = planNotificationBanner(
            sdkInt = 31,
            postNotificationsGranted = false,
            hasRequestedPostNotifications = false,
            shouldShowPostNotificationsRationale = false,
            notificationsEnabled = true,
            ongoingChannelImportance = 2,
            ongoingChannelLockscreenVisibility = 1
        )
        assertNotNull(lowImportanceBanner)
        assertEquals(NotificationBannerAction.OPEN_CHANNEL_SETTINGS, lowImportanceBanner!!.action)
        assertEquals(OngoingNotificationIds.CHANNEL_ID, lowImportanceBanner.channelId)
        assertEquals(2..3, lowImportanceBanner.tabs)

        val secretLockscreenBanner = planNotificationBanner(
            sdkInt = 31,
            postNotificationsGranted = false,
            hasRequestedPostNotifications = false,
            shouldShowPostNotificationsRationale = false,
            notificationsEnabled = true,
            ongoingChannelImportance = 3,
            ongoingChannelLockscreenVisibility = -1
        )
        assertNotNull(secretLockscreenBanner)
        assertEquals(NotificationBannerAction.OPEN_CHANNEL_SETTINGS, secretLockscreenBanner!!.action)
        assertEquals(OngoingNotificationIds.CHANNEL_ID, secretLockscreenBanner.channelId)
        assertEquals(2..3, secretLockscreenBanner.tabs)

        val noOverrideAllowed = planNotificationBanner(
            sdkInt = 31,
            postNotificationsGranted = false,
            hasRequestedPostNotifications = false,
            shouldShowPostNotificationsRationale = false,
            notificationsEnabled = true,
            ongoingChannelImportance = 3,
            ongoingChannelLockscreenVisibility = -1000
        )
        assertNull(noOverrideAllowed)

        // Düşük öncelikli kanalda bile bildirim yayını kesilmez.
        assertTrue(
            shouldPostOngoingNotifications(
                sdkInt = 31,
                postNotificationsGranted = false,
                notificationsEnabled = true,
                channelImportance = 2
            )
        )
    }

    @Test
    fun kesin_alarm_izni_geri_alininca_calisan_sayac_bildirimi_kalkar_izin_gelince_geri_gelir() {
        val timers = listOf(
            TimerSnapshot("t1", "Çay", 300_000L, 240_000L, startedAt = 1_000L, ringing = 0L)
        )
        val existingTags = setOf(OngoingNotificationIds.timerTag("t1"))

        val revokedPlan = planTimerNotifications(
            timers = timers,
            activeTags = existingTags,
            wallNow = 500_000L,
            monotonicNow = 11_000L,
            formatEndTime = { "18:30" },
            exactAlarmAllowed = false
        )
        assertTrue(revokedPlan.toPost.isEmpty())
        assertEquals(existingTags, revokedPlan.toCancelTags)

        val restoredPlan = planTimerNotifications(
            timers = timers,
            activeTags = emptySet(),
            wallNow = 500_000L,
            monotonicNow = 11_000L,
            formatEndTime = { "18:30" },
            exactAlarmAllowed = true
        )
        assertEquals(listOf("t1"), restoredPlan.toPost.map { it.timerId })
        assertTrue(restoredPlan.toCancelTags.isEmpty())
    }

    @Test
    fun biten_sayac_bildirimi_zamanlayici_sekmesini_ve_ayri_istek_kodunu_hedefler() {
        assertEquals(OngoingNotificationIds.TAB_TIMER, OngoingNotificationIds.FINISHED_TIMER_TAB)
        val requestCodes = setOf(
            OngoingNotificationIds.OPEN_STOPWATCH_REQUEST_CODE,
            OngoingNotificationIds.OPEN_TIMER_REQUEST_CODE,
            OngoingNotificationIds.OPEN_FINISHED_TIMER_REQUEST_CODE
        )
        assertEquals(3, requestCodes.size)
    }

    @Test
    fun temiz_kurulumda_kronometre_ayri_sessiz_default_kanal_kullanir_ve_bitis_kanallarini_bozmaz() {
        assertEquals("stopwatch_running_notifications", OngoingNotificationIds.STOPWATCH_CHANNEL_ID)
        assertNotEquals(OngoingNotificationIds.STOPWATCH_CHANNEL_ID, OngoingNotificationIds.CHANNEL_ID)
        assertNotEquals(OngoingNotificationIds.STOPWATCH_CHANNEL_ID, AlarmDevice.CHANNEL)
        assertNotEquals(OngoingNotificationIds.STOPWATCH_CHANNEL_ID, TimerRuntime.CHANNEL)
        assertEquals("alarm_notifications", AlarmDevice.CHANNEL)
        assertEquals("timer_notifications", TimerRuntime.CHANNEL)

        val spec = stopwatchChannelSpec()
        assertEquals(OngoingNotificationIds.STOPWATCH_CHANNEL_ID, spec.id)
        assertEquals(3, spec.importance)
        assertFalse(spec.hasSound)
        assertFalse(spec.vibrationEnabled)
        assertFalse(spec.lightsEnabled)
        assertFalse(spec.showBadge)

        val cleanInstall = resolveStopwatchChannelPlan(
            dedicatedChannel = null,
            legacyChannel = null,
            migrationDeclined = false
        )
        assertEquals(OngoingNotificationIds.STOPWATCH_CHANNEL_ID, cleanInstall.activeChannelId)
        assertEquals(StopwatchChannelResolutionMode.CREATE_DEDICATED_CLEAN_INSTALL, cleanInstall.mode)
        assertFalse(cleanInstall.canOfferOptInMigration)

        val cleanBanner = planStopwatchNotificationBanner(
            sdkInt = 31,
            postNotificationsGranted = false,
            hasRequestedPostNotifications = false,
            shouldShowPostNotificationsRationale = false,
            notificationsEnabled = true,
            resolution = cleanInstall,
            activeChannelImportance = 3,
            activeChannelLockscreenVisibility = -1000
        )
        assertNull(cleanBanner)
    }

    @Test
    fun eski_kurulum_api31_low_kanali_sessizce_atlatmaz_acik_onayli_gecis_onerir_ve_onayda_yeni_kanali_secer() {
        val legacyLowDefault = ChannelStateSnapshot(
            id = OngoingNotificationIds.CHANNEL_ID,
            importance = 2,
            lockscreenVisibility = -1000,
            hasSound = false,
            vibrationEnabled = false,
            userSetImportance = false,
            userSetSound = false
        )

        val upgradeBeforeConsent = resolveStopwatchChannelPlan(
            dedicatedChannel = null,
            legacyChannel = legacyLowDefault,
            migrationDeclined = false
        )
        assertEquals(OngoingNotificationIds.CHANNEL_ID, upgradeBeforeConsent.activeChannelId)
        assertEquals(StopwatchChannelResolutionMode.USE_LEGACY, upgradeBeforeConsent.mode)
        assertTrue(upgradeBeforeConsent.canOfferOptInMigration)

        val optInBanner = planStopwatchNotificationBanner(
            sdkInt = 31,
            postNotificationsGranted = false,
            hasRequestedPostNotifications = false,
            shouldShowPostNotificationsRationale = false,
            notificationsEnabled = true,
            resolution = upgradeBeforeConsent,
            activeChannelImportance = legacyLowDefault.importance,
            activeChannelLockscreenVisibility = legacyLowDefault.lockscreenVisibility
        )
        assertNotNull(optInBanner)
        assertEquals(NotificationBannerAction.MIGRATE_STOPWATCH_CHANNEL, optInBanner!!.action)
        assertEquals(OngoingNotificationIds.CHANNEL_ID, optInBanner.channelId)
        assertEquals(OngoingNotificationIds.TAB_STOPWATCH..OngoingNotificationIds.TAB_STOPWATCH, optInBanner.tabs)
        assertNotNull(optInBanner.primaryActionLabel)
        assertNotNull(optInBanner.dismissActionLabel)

        // API 26-28 gibi userSetImportance bilgisinin olmadığı ortamda da sessiz geçiş yok, açık onay şart.
        val api28UnknownUserLock = resolveStopwatchChannelPlan(
            dedicatedChannel = null,
            legacyChannel = legacyLowDefault.copy(userSetImportance = null, userSetSound = null),
            migrationDeclined = false
        )
        assertEquals(OngoingNotificationIds.CHANNEL_ID, api28UnknownUserLock.activeChannelId)
        assertTrue(api28UnknownUserLock.canOfferOptInMigration)

        // Kullanıcı açık onayla yeni kanalı oluşturduktan sonra etkin kanal yeni kanaldır.
        val dedicatedDefault = ChannelStateSnapshot(
            id = OngoingNotificationIds.STOPWATCH_CHANNEL_ID,
            importance = 3,
            lockscreenVisibility = -1000,
            hasSound = false,
            vibrationEnabled = false,
            userSetImportance = false,
            userSetSound = false
        )
        val afterConsent = resolveStopwatchChannelPlan(
            dedicatedChannel = dedicatedDefault,
            legacyChannel = legacyLowDefault,
            migrationDeclined = false
        )
        assertEquals(OngoingNotificationIds.STOPWATCH_CHANNEL_ID, afterConsent.activeChannelId)
        assertEquals(StopwatchChannelResolutionMode.USE_DEDICATED, afterConsent.mode)
        assertFalse(afterConsent.canOfferOptInMigration)

        val bannerAfterConsent = planStopwatchNotificationBanner(
            sdkInt = 31,
            postNotificationsGranted = false,
            hasRequestedPostNotifications = false,
            shouldShowPostNotificationsRationale = false,
            notificationsEnabled = true,
            resolution = afterConsent,
            activeChannelImportance = 3,
            activeChannelLockscreenVisibility = -1000
        )
        assertNull(bannerAfterConsent)

        // OEM veya kullanıcı yeni kanalı düşük tutarsa tekrar geçiş döngüsüne girmez, yeni kanalın ayarını açar.
        val bannerDedicatedLowered = planStopwatchNotificationBanner(
            sdkInt = 31,
            postNotificationsGranted = false,
            hasRequestedPostNotifications = false,
            shouldShowPostNotificationsRationale = false,
            notificationsEnabled = true,
            resolution = afterConsent,
            activeChannelImportance = 2,
            activeChannelLockscreenVisibility = 1
        )
        assertNotNull(bannerDedicatedLowered)
        assertEquals(NotificationBannerAction.OPEN_CHANNEL_SETTINGS, bannerDedicatedLowered!!.action)
        assertEquals(OngoingNotificationIds.STOPWATCH_CHANNEL_ID, bannerDedicatedLowered.channelId)
    }

    @Test
    fun ret_kapali_gizli_ve_kullanici_ozellestirmesinde_gecis_onerilmez_ve_tercih_atlatilmaz() {
        val legacyLowDefault = ChannelStateSnapshot(
            id = OngoingNotificationIds.CHANNEL_ID,
            importance = 2,
            lockscreenVisibility = 1,
            hasSound = false,
            vibrationEnabled = false,
            userSetImportance = false,
            userSetSound = false
        )

        // 1) Kullanıcı geçişi reddettiyse eski kanalda kalır ve tekrar öneri çıkmaz.
        val declined = resolveStopwatchChannelPlan(
            dedicatedChannel = null,
            legacyChannel = legacyLowDefault,
            migrationDeclined = true
        )
        assertEquals(OngoingNotificationIds.CHANNEL_ID, declined.activeChannelId)
        assertFalse(declined.canOfferOptInMigration)
        assertNull(
            planStopwatchNotificationBanner(
                sdkInt = 31,
                postNotificationsGranted = false,
                hasRequestedPostNotifications = false,
                shouldShowPostNotificationsRationale = false,
                notificationsEnabled = true,
                resolution = declined,
                activeChannelImportance = 2,
                activeChannelLockscreenVisibility = 1,
                migrationDeclined = true
            )
        )

        // 2) Kanal kapalıysa (importance = 0) geçiş önerilmez; etkin kanalın ayarını açar.
        val blockedLegacy = legacyLowDefault.copy(importance = 0)
        val blockedPlan = resolveStopwatchChannelPlan(null, blockedLegacy, migrationDeclined = false)
        assertFalse(blockedPlan.canOfferOptInMigration)
        val blockedBanner = planStopwatchNotificationBanner(
            sdkInt = 31,
            postNotificationsGranted = false,
            hasRequestedPostNotifications = false,
            shouldShowPostNotificationsRationale = false,
            notificationsEnabled = true,
            resolution = blockedPlan,
            activeChannelImportance = 0,
            activeChannelLockscreenVisibility = 1
        )
        assertNotNull(blockedBanner)
        assertEquals(NotificationBannerAction.OPEN_CHANNEL_SETTINGS, blockedBanner!!.action)
        assertEquals(OngoingNotificationIds.CHANNEL_ID, blockedBanner.channelId)

        // 3) Kilit ekranında gizliyse (VISIBILITY_SECRET = -1) geçiş önerilmez; ayar kısayolu etkin kanalı açar.
        val secretLegacy = legacyLowDefault.copy(lockscreenVisibility = -1)
        val secretPlan = resolveStopwatchChannelPlan(null, secretLegacy, migrationDeclined = false)
        assertFalse(secretPlan.canOfferOptInMigration)
        val secretBanner = planStopwatchNotificationBanner(
            sdkInt = 31,
            postNotificationsGranted = false,
            hasRequestedPostNotifications = false,
            shouldShowPostNotificationsRationale = false,
            notificationsEnabled = true,
            resolution = secretPlan,
            activeChannelImportance = 2,
            activeChannelLockscreenVisibility = -1
        )
        assertNotNull(secretBanner)
        assertEquals(NotificationBannerAction.OPEN_CHANNEL_SETTINGS, secretBanner!!.action)
        assertEquals(OngoingNotificationIds.CHANNEL_ID, secretBanner.channelId)

        // 4) Kullanıcı önemi kilitlediyse, MIN seçtiyse veya ses/titreşim özelleştirdiyse geçiş önerilmez.
        assertFalse(resolveStopwatchChannelPlan(null, legacyLowDefault.copy(userSetImportance = true), false).canOfferOptInMigration)
        assertFalse(resolveStopwatchChannelPlan(null, legacyLowDefault.copy(importance = 1), false).canOfferOptInMigration)
        assertFalse(resolveStopwatchChannelPlan(null, legacyLowDefault.copy(hasSound = true), false).canOfferOptInMigration)
        assertFalse(resolveStopwatchChannelPlan(null, legacyLowDefault.copy(vibrationEnabled = true), false).canOfferOptInMigration)
        assertFalse(resolveStopwatchChannelPlan(null, legacyLowDefault.copy(userSetSound = true), false).canOfferOptInMigration)

        // 5) Eski kanal zaten DEFAULT (3) ise yeni kanal gerekmez.
        val alreadyDefault = resolveStopwatchChannelPlan(null, legacyLowDefault.copy(importance = 3), false)
        assertEquals(OngoingNotificationIds.CHANNEL_ID, alreadyDefault.activeChannelId)
        assertFalse(alreadyDefault.canOfferOptInMigration)

        // 6) Uygulama bildirimleri kapalıysa veya API 33 izni yoksa geçiş önerilmez.
        val eligibleUpgrade = resolveStopwatchChannelPlan(null, legacyLowDefault, migrationDeclined = false)
        assertTrue(eligibleUpgrade.canOfferOptInMigration)
        val appBlockedBanner = planStopwatchNotificationBanner(
            sdkInt = 31,
            postNotificationsGranted = false,
            hasRequestedPostNotifications = false,
            shouldShowPostNotificationsRationale = false,
            notificationsEnabled = false,
            resolution = eligibleUpgrade,
            activeChannelImportance = 2,
            activeChannelLockscreenVisibility = 1
        )
        assertEquals(NotificationBannerAction.OPEN_APP_SETTINGS, appBlockedBanner?.action)

        val api33DeniedBanner = planStopwatchNotificationBanner(
            sdkInt = 33,
            postNotificationsGranted = false,
            hasRequestedPostNotifications = false,
            shouldShowPostNotificationsRationale = false,
            notificationsEnabled = true,
            resolution = eligibleUpgrade,
            activeChannelImportance = 2,
            activeChannelLockscreenVisibility = 1
        )
        assertEquals(NotificationBannerAction.REQUEST_PERMISSION, api33DeniedBanner?.action)
    }

    @Test
    fun kanal_gecisinde_ve_durunca_eski_kimlikler_temizlenir_yinelenen_bildirim_kalmaz() {
        val running = StopwatchState(accumulated = 2_000L, startedAt = 10_000L)
        val spec = requireNotNull(planStopwatchNotification(running, wallNow = 500_000L, monotonicNow = 15_000L))

        // Eski kanalda aktif bildirim varken yeni kanala geçilince önce eski bildirim temizlenir.
        val migrationSync = planStopwatchSync(
            spec = spec,
            canPost = true,
            activeChannelId = OngoingNotificationIds.STOPWATCH_CHANNEL_ID,
            activeNotifications = listOf(
                ActiveStopwatchNotification(
                    tag = OngoingNotificationIds.STOPWATCH_TAG,
                    notificationId = OngoingNotificationIds.STOPWATCH_NOTIFICATION_ID,
                    channelId = OngoingNotificationIds.CHANNEL_ID
                )
            )
        )
        assertEquals(
            listOf(NotificationKey(OngoingNotificationIds.STOPWATCH_TAG, OngoingNotificationIds.STOPWATCH_NOTIFICATION_ID)),
            migrationSync.toCancel
        )
        assertEquals(spec, migrationSync.toPost)
        assertEquals(OngoingNotificationIds.STOPWATCH_CHANNEL_ID, migrationSync.postChannelId)

        // Farklı/bayat etiketli bildirim kalmışsa temizlenir; güncel kanaldaki tek bildirim korunur.
        val staleCleanupSync = planStopwatchSync(
            spec = spec,
            canPost = true,
            activeChannelId = OngoingNotificationIds.STOPWATCH_CHANNEL_ID,
            activeNotifications = listOf(
                ActiveStopwatchNotification(
                    tag = null,
                    notificationId = OngoingNotificationIds.STOPWATCH_NOTIFICATION_ID,
                    channelId = OngoingNotificationIds.CHANNEL_ID
                ),
                ActiveStopwatchNotification(
                    tag = OngoingNotificationIds.STOPWATCH_TAG,
                    notificationId = OngoingNotificationIds.STOPWATCH_NOTIFICATION_ID,
                    channelId = OngoingNotificationIds.STOPWATCH_CHANNEL_ID
                )
            )
        )
        assertEquals(
            listOf(NotificationKey(null, OngoingNotificationIds.STOPWATCH_NOTIFICATION_ID)),
            staleCleanupSync.toCancel
        )
        assertEquals(OngoingNotificationIds.STOPWATCH_CHANNEL_ID, staleCleanupSync.postChannelId)

        // Aynı kanalda tek bildirim güncellenirken gereksiz iptal yapılmaz.
        val steadySync = planStopwatchSync(
            spec = spec,
            canPost = true,
            activeChannelId = OngoingNotificationIds.STOPWATCH_CHANNEL_ID,
            activeNotifications = listOf(
                ActiveStopwatchNotification(
                    tag = OngoingNotificationIds.STOPWATCH_TAG,
                    notificationId = OngoingNotificationIds.STOPWATCH_NOTIFICATION_ID,
                    channelId = OngoingNotificationIds.STOPWATCH_CHANNEL_ID
                )
            )
        )
        assertTrue(steadySync.toCancel.isEmpty())
        assertEquals(OngoingNotificationIds.STOPWATCH_CHANNEL_ID, steadySync.postChannelId)

        // Durdurulunca veya kanal kapalıyken tüm aktif kronometre kimlikleri temizlenir.
        val stoppedSync = planStopwatchSync(
            spec = null,
            canPost = true,
            activeChannelId = OngoingNotificationIds.STOPWATCH_CHANNEL_ID,
            activeNotifications = listOf(
                ActiveStopwatchNotification(null, OngoingNotificationIds.STOPWATCH_NOTIFICATION_ID, OngoingNotificationIds.CHANNEL_ID),
                ActiveStopwatchNotification(OngoingNotificationIds.STOPWATCH_TAG, OngoingNotificationIds.STOPWATCH_NOTIFICATION_ID, OngoingNotificationIds.STOPWATCH_CHANNEL_ID)
            )
        )
        assertNull(stoppedSync.toPost)
        assertNull(stoppedSync.postChannelId)
        assertEquals(
            setOf(
                NotificationKey(null, OngoingNotificationIds.STOPWATCH_NOTIFICATION_ID),
                NotificationKey(OngoingNotificationIds.STOPWATCH_TAG, OngoingNotificationIds.STOPWATCH_NOTIFICATION_ID)
            ),
            stoppedSync.toCancel.toSet()
        )
    }
}
