package dev.matepad.saat

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.matepad.saat.alarm.AlarmScreen
import dev.matepad.saat.ongoing.NotificationBannerAction
import dev.matepad.saat.ongoing.NotificationBannerSpec
import dev.matepad.saat.ongoing.OngoingNotificationCoordinator
import dev.matepad.saat.ongoing.OngoingNotificationIds
import dev.matepad.saat.stopwatch.StopwatchScreen
import dev.matepad.saat.timer.TimerScreen
import dev.matepad.saat.world.WorldClockScreen

class MainActivity : ComponentActivity() {
    private var notificationBanners by mutableStateOf<List<NotificationBannerSpec>>(emptyList())
    private var requestedTab by mutableStateOf<Int?>(null)
    private val notificationRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshPermissions()
        OngoingNotificationCoordinator.syncAll(applicationContext)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        OngoingNotificationCoordinator.attach(applicationContext)
        consumeTabIntent(intent)
        refreshPermissions()
        setContent {
            ClockApp(
                notificationBanners = notificationBanners,
                requestedTab = requestedTab,
                onTabConsumed = { requestedTab = null },
                onNotificationBannerClick = ::handleNotificationBannerClick,
                onNotificationBannerDismiss = ::handleNotificationBannerDismiss,
                onNotificationBannerSettings = ::openChannelNotificationSettings
            )
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeTabIntent(intent)
    }
    override fun onResume() {
        super.onResume()
        refreshPermissions()
        OngoingNotificationCoordinator.syncAll(applicationContext)
    }
    private fun consumeTabIntent(intent: Intent?) {
        val tab = intent?.getIntExtra(OngoingNotificationIds.EXTRA_TAB, -1) ?: -1
        if (tab in tabs.indices) {
            requestedTab = tab
            intent?.removeExtra(OngoingNotificationIds.EXTRA_TAB)
        }
    }
    private fun bannerPrefs() = getSharedPreferences("notification_banner_state", MODE_PRIVATE)
    private fun refreshPermissions() {
        val hasRequested = bannerPrefs().getBoolean("post_notifications_requested", false)
        val showRationale = Build.VERSION.SDK_INT >= 33 &&
            shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
        notificationBanners = OngoingNotificationCoordinator.inspectBanners(
            context = this,
            hasRequestedPostNotifications = hasRequested,
            shouldShowPostNotificationsRationale = showRationale
        )
    }
    private fun handleNotificationBannerClick(banner: NotificationBannerSpec) {
        when (banner.action) {
            NotificationBannerAction.REQUEST_PERMISSION -> {
                if (Build.VERSION.SDK_INT >= 33) {
                    bannerPrefs().edit().putBoolean("post_notifications_requested", true).apply()
                    notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            NotificationBannerAction.OPEN_APP_SETTINGS -> openAppNotificationSettings()
            NotificationBannerAction.OPEN_CHANNEL_SETTINGS -> openChannelNotificationSettings(banner.channelId)
            NotificationBannerAction.MIGRATE_STOPWATCH_CHANNEL -> {
                OngoingNotificationCoordinator.acceptStopwatchChannelMigration(applicationContext)
                refreshPermissions()
            }
        }
    }
    private fun handleNotificationBannerDismiss(banner: NotificationBannerSpec) {
        if (banner.action == NotificationBannerAction.MIGRATE_STOPWATCH_CHANNEL) {
            OngoingNotificationCoordinator.declineStopwatchChannelMigration(applicationContext)
            refreshPermissions()
        }
    }
    private fun openChannelNotificationSettings(channelId: String?) {
        val opened = if (channelId != null) {
            runCatching {
                startActivity(
                    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
                )
            }.isSuccess
        } else {
            false
        }
        if (!opened) openAppNotificationSettings()
    }
    private fun openAppNotificationSettings() {
        runCatching {
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            )
        }
    }
}

private val clockColors = darkColorScheme(
    primary = Color(0xFFFF9F0A), background = Color(0xFF111113), surface = Color(0xFF252528),
    surfaceVariant = Color(0xFF343438), onSurfaceVariant = Color(0xFFA9A9AF),
    onBackground = Color(0xFFF5F5F7), onSurface = Color(0xFFF5F5F7), onPrimary = Color(0xFF241200)
)
private val tabs = listOf("Dünya Saati", "Alarm", "Kronometre", "Zamanlayıcı")

@Composable
private fun ClockApp(
    notificationBanners: List<NotificationBannerSpec>,
    requestedTab: Int?,
    onTabConsumed: () -> Unit,
    onNotificationBannerClick: (NotificationBannerSpec) -> Unit,
    onNotificationBannerDismiss: (NotificationBannerSpec) -> Unit,
    onNotificationBannerSettings: (String?) -> Unit
) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(requestedTab) {
        val target = requestedTab
        if (target != null && target in tabs.indices) {
            selected = target
            onTabConsumed()
        }
    }
    val activeBanner = notificationBanners.firstOrNull { selected in it.tabs }
    MaterialTheme(colorScheme = clockColors) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.systemBarsPadding().fillMaxSize()) {
                Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp, start = 12.dp, end = 12.dp),
                    contentAlignment = Alignment.Center) {
                    Row(Modifier.widthIn(max = 600.dp).fillMaxWidth().selectableGroup()
                        .clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface).padding(4.dp)) {
                        tabs.forEachIndexed { i, title ->
                            val active = selected == i
                            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
                                .background(if (active) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                                .selectable(active, role = Role.Tab, onClick = { selected = i })
                                .padding(horizontal = 3.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                                Text(title, color = if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                if (activeBanner != null) {
                    if (activeBanner.action == NotificationBannerAction.MIGRATE_STOPWATCH_CHANNEL) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .widthIn(max = 600.dp)
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = activeBanner.message,
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { onNotificationBannerClick(activeBanner) }) {
                                    Text(activeBanner.primaryActionLabel ?: "Yeni kanala geç")
                                }
                                TextButton(onClick = { onNotificationBannerDismiss(activeBanner) }) {
                                    Text(activeBanner.dismissActionLabel ?: "Kalsın")
                                }
                                TextButton(onClick = { onNotificationBannerSettings(activeBanner.channelId) }) {
                                    Text("Kanal ayarları")
                                }
                            }
                        }
                    } else {
                        TextButton(
                            onClick = { onNotificationBannerClick(activeBanner) },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text(activeBanner.message)
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    when (selected) {
                        0 -> WorldClockScreen()
                        1 -> AlarmScreen()
                        2 -> StopwatchScreen()
                        3 -> TimerScreen()
                        else -> Text(tabs[selected], style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
        }
    }
}
