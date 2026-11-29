package dev.matepad.saat.timer

import android.content.SharedPreferences
import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun TimerScreen() {
    val context = LocalContext.current
    val runtime = remember(context) { TimerRuntime(context.applicationContext) }
    var timers by remember(runtime) { mutableStateOf(runtime.items()) }
    var message by remember { mutableStateOf("") }

    DisposableEffect(runtime) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "items" || key == "boot") timers = runtime.items()
        }
        runtime.prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { runtime.prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var nowWall by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            nowWall = System.currentTimeMillis()
            delay(250)
        }
    }

    var durationParts by rememberSaveable(stateSaver = TimerDurationPartsSaver) {
        mutableStateOf(TimerDurationParts(hours = 0, minutes = 1, seconds = 0))
    }
    var label by rememberSaveable { mutableStateOf("") }
    var wheelDialogOpen by rememberSaveable { mutableStateOf(false) }
    var focusedTimerId by rememberSaveable { mutableStateOf<String?>(null) }

    val timerIds = remember(timers) { timers.map { it.id }.toSet() }
    LaunchedEffect(timerIds) {
        if (focusedTimerId != null && focusedTimerId !in timerIds) {
            focusedTimerId = null
        }
    }

    val layoutMode = resolveTimerLayoutMode(timers.size, focusedTimerId, timerIds)

    val startTimer: () -> Unit = {
        val duration = durationParts.toMillis()
        if (duration > 0L) {
            message = if (runtime.create(label.trim().ifEmpty { "Zamanlayıcı" }, duration)) {
                ""
            } else {
                "Sayaç kurulamadı. Kesin zamanlama ve bildirim izinlerini kontrol et."
            }
        }
    }

    val openPermissionSettings: () -> Unit = {
        runCatching { context.startActivity(runtime.settings()) }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(TimerPalette.CanvasBlack)
    ) {
        val isCompactPadding = maxWidth < 520.dp || maxHeight < 420.dp
        val stackPanes = shouldStackTimerPanes(maxWidth.value, maxHeight.value)
        val outerHorizontalPad = if (isCompactPadding) 12.dp else 24.dp
        val outerVerticalPad = if (isCompactPadding) 10.dp else 16.dp
        val contentHeight = (maxHeight - outerVerticalPad * 2).coerceAtLeast(240.dp)
        val contentWidth = (maxWidth - outerHorizontalPad * 2).coerceAtLeast(240.dp)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = outerHorizontalPad, vertical = outerVerticalPad)
        ) {
            when (layoutMode) {
                TimerLayoutMode.EMPTY_SETUP -> {
                    EmptyTimerSetupPane(
                        durationParts = durationParts,
                        label = label,
                        message = message,
                        onDurationClick = { wheelDialogOpen = true },
                        onLabelChange = { label = it },
                        onReset = {
                            durationParts = TimerDurationParts(hours = 0, minutes = 1, seconds = 0)
                            label = ""
                        },
                        onStart = startTimer,
                        onOpenSettings = openPermissionSettings
                    )
                }

                TimerLayoutMode.SINGLE_HERO -> {
                    val activeTimer = timers.firstOrNull { it.id == focusedTimerId } ?: timers.first()
                    if (stackPanes) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            val heroHeight = (contentHeight * 0.72f).coerceIn(280.dp, 460.dp)
                            HeroTimerRingPane(
                                timer = activeTimer,
                                nowElapsed = now,
                                nowWall = nowWall,
                                showBackToAll = timers.size > 1,
                                onBackToAll = { focusedTimerId = null },
                                onPauseOrResume = {
                                    if (!runtime.pauseOrResume(activeTimer.id)) {
                                        message = "Sayaç değiştirilemedi; izinleri kontrol et."
                                    }
                                },
                                onRepeat = {
                                    if (!runtime.repeat(activeTimer.id)) {
                                        message = "Sayaç yeniden kurulamadı; izinleri kontrol et."
                                    }
                                },
                                onRemove = {
                                    if (!runtime.remove(activeTimer.id)) {
                                        message = "Sayaç kaldırılamadı."
                                    } else if (focusedTimerId == activeTimer.id) {
                                        focusedTimerId = null
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(heroHeight)
                            )
                            CompactSetupSidebar(
                                durationParts = durationParts,
                                label = label,
                                message = message,
                                onDurationClick = { wheelDialogOpen = true },
                                onLabelChange = { label = it },
                                onStart = startTimer,
                                onOpenSettings = openPermissionSettings,
                                scrollable = false,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(24.dp)
                        ) {
                            CompactSetupSidebar(
                                durationParts = durationParts,
                                label = label,
                                message = message,
                                onDurationClick = { wheelDialogOpen = true },
                                onLabelChange = { label = it },
                                onStart = startTimer,
                                onOpenSettings = openPermissionSettings,
                                modifier = Modifier
                                    .weight(0.35f)
                                    .fillMaxHeight()
                            )
                            HeroTimerRingPane(
                                timer = activeTimer,
                                nowElapsed = now,
                                nowWall = nowWall,
                                showBackToAll = timers.size > 1,
                                onBackToAll = { focusedTimerId = null },
                                onPauseOrResume = {
                                    if (!runtime.pauseOrResume(activeTimer.id)) {
                                        message = "Sayaç değiştirilemedi; izinleri kontrol et."
                                    }
                                },
                                onRepeat = {
                                    if (!runtime.repeat(activeTimer.id)) {
                                        message = "Sayaç yeniden kurulamadı; izinleri kontrol et."
                                    }
                                },
                                onRemove = {
                                    if (!runtime.remove(activeTimer.id)) {
                                        message = "Sayaç kaldırılamadı."
                                    } else if (focusedTimerId == activeTimer.id) {
                                        focusedTimerId = null
                                    }
                                },
                                modifier = Modifier
                                    .weight(0.65f)
                                    .fillMaxHeight()
                            )
                        }
                    }
                }

                TimerLayoutMode.MULTI_GRID -> {
                    if (stackPanes) {
                        val minCardDp = resolveMultiGridMinCardSizeDp(contentWidth.value).dp
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = minCardDp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(bottom = 16.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item(key = "setup_header", span = { GridItemSpan(maxLineSpan) }) {
                                CompactSetupSidebar(
                                    durationParts = durationParts,
                                    label = label,
                                    message = message,
                                    onDurationClick = { wheelDialogOpen = true },
                                    onLabelChange = { label = it },
                                    onStart = startTimer,
                                    onOpenSettings = openPermissionSettings,
                                    scrollable = false,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            item(key = "timers_title", span = { GridItemSpan(maxLineSpan) }) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Sayaçlar",
                                        color = TimerPalette.TextPrimary,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${timers.size} aktif",
                                        color = TimerPalette.TextMuted,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                            items(timers, key = { it.id }) { timer ->
                                MultiTimerCard(
                                    timer = timer,
                                    nowElapsed = now,
                                    nowWall = nowWall,
                                    onSelect = { focusedTimerId = timer.id },
                                    onPauseOrResume = {
                                        if (!runtime.pauseOrResume(timer.id)) {
                                            message = "Sayaç değiştirilemedi; izinleri kontrol et."
                                        }
                                    },
                                    onRepeat = {
                                        if (!runtime.repeat(timer.id)) {
                                            message = "Sayaç yeniden kurulamadı; izinleri kontrol et."
                                        }
                                    },
                                    onRemove = {
                                        if (!runtime.remove(timer.id)) {
                                            message = "Sayaç kaldırılamadı."
                                        }
                                    }
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(24.dp)
                        ) {
                            CompactSetupSidebar(
                                durationParts = durationParts,
                                label = label,
                                message = message,
                                onDurationClick = { wheelDialogOpen = true },
                                onLabelChange = { label = it },
                                onStart = startTimer,
                                onOpenSettings = openPermissionSettings,
                                modifier = Modifier
                                    .weight(0.32f)
                                    .fillMaxHeight()
                            )
                            Column(
                                modifier = Modifier
                                    .weight(0.68f)
                                    .fillMaxHeight()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Sayaçlar",
                                        color = TimerPalette.TextPrimary,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${timers.size} aktif",
                                        color = TimerPalette.TextMuted,
                                        fontSize = 13.sp
                                    )
                                }
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(minSize = 228.dp),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                    contentPadding = PaddingValues(bottom = 16.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(timers, key = { it.id }) { timer ->
                                        MultiTimerCard(
                                            timer = timer,
                                            nowElapsed = now,
                                            nowWall = nowWall,
                                            onSelect = { focusedTimerId = timer.id },
                                            onPauseOrResume = {
                                                if (!runtime.pauseOrResume(timer.id)) {
                                                    message = "Sayaç değiştirilemedi; izinleri kontrol et."
                                                }
                                            },
                                            onRepeat = {
                                                if (!runtime.repeat(timer.id)) {
                                                    message = "Sayaç yeniden kurulamadı; izinleri kontrol et."
                                                }
                                            },
                                            onRemove = {
                                                if (!runtime.remove(timer.id)) {
                                                    message = "Sayaç kaldırılamadı."
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (wheelDialogOpen) {
        TimerDurationWheelDialog(
            initial = durationParts,
            onDismiss = { wheelDialogOpen = false },
            onConfirm = { picked ->
                durationParts = picked.clamped()
                wheelDialogOpen = false
            }
        )
    }
}

@Composable
private fun EmptyTimerSetupPane(
    durationParts: TimerDurationParts,
    label: String,
    message: String,
    onDurationClick: () -> Unit,
    onLabelChange: (String) -> Unit,
    onReset: () -> Unit,
    onStart: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val isDefault = durationParts == TimerDurationParts(0, 1, 0) && label.isEmpty()
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val stackActions = shouldStackEmptySetupActions(maxWidth.value)
        val isNarrow = maxWidth < 400.dp
        val isShort = maxHeight < 360.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .padding(vertical = if (isShort) 6.dp else 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TappableDurationCard(
                    durationParts = durationParts,
                    compact = isNarrow || isShort,
                    onClick = onDurationClick
                )

                Spacer(Modifier.height(if (isShort) 16.dp else 28.dp))

                if (stackActions) {
                    GroupedLabelField(
                        label = label,
                        onLabelChange = onLabelChange,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TimerCircleActionButton(
                            text = "Sıfırla",
                            containerColor = TimerPalette.ElevatedSurface,
                            contentColor = TimerPalette.TextPrimary,
                            enabled = !isDefault,
                            size = 72.dp,
                            onClick = onReset
                        )
                        TimerCircleActionButton(
                            text = "Başlat",
                            containerColor = TimerPalette.GreenTint,
                            contentColor = TimerPalette.Green,
                            enabled = durationParts.isValid,
                            size = 72.dp,
                            onClick = onStart
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TimerCircleActionButton(
                            text = "Sıfırla",
                            containerColor = TimerPalette.ElevatedSurface,
                            contentColor = TimerPalette.TextPrimary,
                            enabled = !isDefault,
                            size = 82.dp,
                            onClick = onReset
                        )

                        GroupedLabelField(
                            label = label,
                            onLabelChange = onLabelChange,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 24.dp)
                        )

                        TimerCircleActionButton(
                            text = "Başlat",
                            containerColor = TimerPalette.GreenTint,
                            contentColor = TimerPalette.Green,
                            enabled = durationParts.isValid,
                            size = 82.dp,
                            onClick = onStart
                        )
                    }
                }

                PermissionMessageBlock(message = message, onOpenSettings = onOpenSettings)
            }
        }
    }
}

@Composable
private fun CompactSetupSidebar(
    durationParts: TimerDurationParts,
    label: String,
    message: String,
    onDurationClick: () -> Unit,
    onLabelChange: (String) -> Unit,
    onStart: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = true
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = TimerPalette.CardSurface
    ) {
        val columnModifier = if (scrollable) {
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        } else {
            Modifier
                .fillMaxWidth()
                .padding(16.dp)
        }
        Column(
            modifier = columnModifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Yeni sayaç",
                color = TimerPalette.TextSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(14.dp))

            TappableDurationCard(
                durationParts = durationParts,
                compact = true,
                onClick = onDurationClick
            )

            Spacer(Modifier.height(16.dp))

            GroupedLabelField(
                label = label,
                onLabelChange = onLabelChange,
                modifier = Modifier.fillMaxWidth(),
                elevated = true
            )

            Spacer(Modifier.height(22.dp))

            TimerCircleActionButton(
                text = "Başlat",
                containerColor = TimerPalette.GreenTint,
                contentColor = TimerPalette.Green,
                enabled = durationParts.isValid,
                size = 76.dp,
                onClick = onStart
            )

            PermissionMessageBlock(message = message, onOpenSettings = onOpenSettings)
        }
    }
}

@Composable
private fun TappableDurationCard(
    durationParts: TimerDurationParts,
    compact: Boolean,
    onClick: () -> Unit
) {
    val safe = durationParts.clamped()
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TIMER_MIN_TOUCH_TARGET_DP.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = if (compact) TimerPalette.ElevatedSurface else TimerPalette.CardSurface,
        border = BorderStroke(1.dp, TimerPalette.Divider)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val ultraCompact = maxWidth < 230.dp
            val horizontalPad = when {
                ultraCompact -> 10.dp
                compact -> 16.dp
                else -> 28.dp
            }
            val verticalPad = when {
                ultraCompact -> 14.dp
                compact -> 18.dp
                else -> 24.dp
            }
            val itemSpacing = when {
                ultraCompact -> 6.dp
                compact -> 12.dp
                else -> 24.dp
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad, vertical = verticalPad),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(itemSpacing),
                    verticalAlignment = Alignment.Bottom
                ) {
                    DurationPartDisplay(safe.hours, "saat", compact, ultraCompact)
                    DurationPartDisplay(safe.minutes, "dk", compact, ultraCompact)
                    DurationPartDisplay(safe.seconds, "sn", compact, ultraCompact)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Süreyi değiştirmek için dokun",
                    color = TimerPalette.Orange,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun DurationPartDisplay(
    value: Int,
    unit: String,
    compact: Boolean,
    ultraCompact: Boolean = false
) {
    val digitSize = when {
        ultraCompact -> 22.sp
        compact -> 30.sp
        else -> 46.sp
    }
    val unitSize = when {
        ultraCompact -> 11.sp
        compact -> 13.sp
        else -> 16.sp
    }
    val unitBottomPad = when {
        ultraCompact -> 3.dp
        compact -> 5.dp
        else -> 8.dp
    }
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = "%02d".format(value),
            color = TimerPalette.TextPrimary,
            fontSize = digitSize,
            fontWeight = FontWeight.Light,
            maxLines = 1,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        Spacer(Modifier.width(if (ultraCompact) 2.dp else 4.dp))
        Text(
            text = unit,
            color = TimerPalette.TextSecondary,
            fontSize = unitSize,
            maxLines = 1,
            modifier = Modifier.padding(bottom = unitBottomPad)
        )
    }
}

@Composable
private fun GroupedLabelField(
    label: String,
    onLabelChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    elevated: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (elevated) TimerPalette.ElevatedSurface else TimerPalette.CardSurface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Etiket",
                color = TimerPalette.TextPrimary,
                fontSize = 15.sp
            )
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterEnd
            ) {
                if (label.isEmpty()) {
                    Text(
                        text = "Zamanlayıcı",
                        color = TimerPalette.TextMuted,
                        fontSize = 15.sp,
                        textAlign = TextAlign.End
                    )
                }
                BasicTextField(
                    value = label,
                    onValueChange = onLabelChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = TimerPalette.TextPrimary,
                        fontSize = 15.sp,
                        textAlign = TextAlign.End
                    ),
                    cursorBrush = SolidColor(TimerPalette.Orange),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun HeroTimerRingPane(
    timer: TimerItem,
    nowElapsed: Long,
    nowWall: Long,
    showBackToAll: Boolean,
    onBackToAll: () -> Unit,
    onPauseOrResume: () -> Unit,
    onRepeat: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val left = timer.left(nowElapsed)
    val isRunning = left > 0L && timer.start != null
    val isPaused = left > 0L && timer.start == null
    val isFinished = left == 0L
    val progress = timerProgressFraction(left, timer.total)
    val countdownText = formatCountdown(left)
    val endTimeText = formatEstimatedEndTime(nowWall, left)

    BoxWithConstraints(modifier = modifier) {
        val stackActions = shouldStackHeroActions(maxWidth.value, maxHeight.value)
        val ringDiameter = computeHeroRingDiameterDp(
            paneWidthDp = maxWidth.value,
            paneHeightDp = maxHeight.value,
            stackedActions = stackActions,
            showBackToAll = showBackToAll
        ).dp
        val isCompactRing = ringDiameter < 240.dp
        val actionButtonSize = if (stackActions) 68.dp else 78.dp

        val cancelOrCloseAction: @Composable () -> Unit = {
            TimerCircleActionButton(
                text = if (isFinished) "Kapat" else "İptal",
                containerColor = TimerPalette.ElevatedSurface,
                contentColor = TimerPalette.TextPrimary,
                size = actionButtonSize,
                onClick = onRemove
            )
        }

        val primaryAction: @Composable () -> Unit = {
            when {
                isRunning -> TimerCircleActionButton(
                    text = "Duraklat",
                    containerColor = TimerPalette.OrangeTint,
                    contentColor = TimerPalette.Orange,
                    size = actionButtonSize,
                    onClick = onPauseOrResume
                )
                isPaused -> TimerCircleActionButton(
                    text = "Devam",
                    containerColor = TimerPalette.GreenTint,
                    contentColor = TimerPalette.Green,
                    size = actionButtonSize,
                    onClick = onPauseOrResume
                )
                else -> TimerCircleActionButton(
                    text = "Tekrarla",
                    containerColor = TimerPalette.OrangeTint,
                    contentColor = TimerPalette.Orange,
                    enabled = timer.start == null,
                    size = actionButtonSize,
                    onClick = onRepeat
                )
            }
        }

        val ringView: @Composable () -> Unit = {
            TimerProgressRing(
                progress = progress,
                ringColor = TimerPalette.Orange,
                trackColor = TimerPalette.RingTrack,
                strokeWidth = if (isCompactRing) 6.dp else 8.dp,
                modifier = Modifier.size(ringDiameter)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = if (isCompactRing) 16.dp else 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (isFinished) {
                        Text(
                            text = "Süre doldu",
                            color = TimerPalette.Orange,
                            fontSize = if (isCompactRing) 12.sp else 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            val metaColor = if (isRunning) TimerPalette.TextSecondary else TimerPalette.TextDisabled
                            TimerBellGlyph(
                                color = metaColor,
                                modifier = Modifier.size(if (isCompactRing) 11.dp else 14.dp)
                            )
                            Text(
                                text = endTimeText,
                                color = metaColor,
                                fontSize = if (isCompactRing) 12.sp else 15.sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }

                    Spacer(Modifier.height(if (isCompactRing) 4.dp else 6.dp))

                    Text(
                        text = countdownText,
                        color = TimerPalette.TextPrimary,
                        fontSize = when {
                            isCompactRing && countdownText.length > 5 -> 28.sp
                            isCompactRing -> 38.sp
                            countdownText.length > 5 -> 44.sp
                            else -> 58.sp
                        },
                        fontWeight = FontWeight.Light,
                        maxLines = 1,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )

                    Spacer(Modifier.height(if (isCompactRing) 6.dp else 10.dp))

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = TimerPalette.CardSurface
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = if (isCompactRing) 10.dp else 14.dp,
                                vertical = if (isCompactRing) 4.dp else 7.dp
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = timer.label,
                                color = TimerPalette.TextPrimary,
                                fontSize = if (isCompactRing) 12.sp else 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = if (isCompactRing) 84.dp else 120.dp)
                            )
                            Text(
                                text = formatDurationSubtitle(timer.total),
                                color = TimerPalette.TextMuted,
                                fontSize = if (isCompactRing) 11.sp else 13.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            if (showBackToAll) {
                Surface(
                    modifier = Modifier
                        .heightIn(min = TIMER_MIN_TOUCH_TARGET_DP.dp)
                        .widthIn(min = TIMER_MIN_TOUCH_TARGET_DP.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(role = Role.Button, onClick = onBackToAll),
                    shape = RoundedCornerShape(18.dp),
                    color = TimerPalette.CardSurface
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "‹ Tüm sayaçlar",
                            color = TimerPalette.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            if (stackActions) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly
                ) {
                    ringView()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        cancelOrCloseAction()
                        primaryAction()
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    cancelOrCloseAction()
                    ringView()
                    primaryAction()
                }
            }
        }
    }
}

@Composable
private fun MultiTimerCard(
    timer: TimerItem,
    nowElapsed: Long,
    nowWall: Long,
    onSelect: () -> Unit,
    onPauseOrResume: () -> Unit,
    onRepeat: () -> Unit,
    onRemove: () -> Unit
) {
    val left = timer.left(nowElapsed)
    val isRunning = left > 0L && timer.start != null
    val isPaused = left > 0L && timer.start == null
    val isFinished = left == 0L
    val progress = timerProgressFraction(left, timer.total)
    val countdownText = formatCountdown(left)
    val endTimeText = formatEstimatedEndTime(nowWall, left)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onSelect),
        shape = RoundedCornerShape(24.dp),
        color = TimerPalette.CardSurface
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
        ) {
            val cardInnerSize = min(maxWidth, maxHeight)
            val isCompactCard = cardInnerSize < 190.dp
            val ringSize = (cardInnerSize - 36.dp).coerceAtLeast(104.dp)

            TimerProgressRing(
                progress = progress,
                ringColor = TimerPalette.Orange,
                trackColor = TimerPalette.RingTrack,
                strokeWidth = if (isCompactCard) 5.dp else 6.dp,
                modifier = Modifier
                    .size(ringSize)
                    .align(Alignment.TopCenter)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = if (isCompactCard) 10.dp else 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (isFinished) {
                        Text(
                            text = "Süre doldu",
                            color = TimerPalette.Orange,
                            fontSize = if (isCompactCard) 11.sp else 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val metaColor = if (isRunning) TimerPalette.TextSecondary else TimerPalette.TextDisabled
                            TimerBellGlyph(color = metaColor, modifier = Modifier.size(11.dp))
                            Text(
                                text = endTimeText,
                                color = metaColor,
                                fontSize = if (isCompactCard) 11.sp else 12.sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }

                    Spacer(Modifier.height(if (isCompactCard) 2.dp else 4.dp))

                    Text(
                        text = countdownText,
                        color = TimerPalette.TextPrimary,
                        fontSize = when {
                            isCompactCard && countdownText.length > 5 -> 20.sp
                            isCompactCard -> 26.sp
                            countdownText.length > 5 -> 26.sp
                            else -> 34.sp
                        },
                        fontWeight = FontWeight.Light,
                        maxLines = 1,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )

                    Spacer(Modifier.height(if (isCompactCard) 2.dp else 4.dp))

                    Text(
                        text = timer.label,
                        color = TimerPalette.TextSecondary,
                        fontSize = if (isCompactCard) 11.sp else 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatDurationSubtitle(timer.total),
                        color = TimerPalette.TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
            }

            Box(modifier = Modifier.align(Alignment.BottomStart)) {
                TimerCardIconButton(
                    contentDescriptionText = if (isFinished) "Kapat" else "İptal",
                    containerColor = TimerPalette.ElevatedSurface,
                    onClick = onRemove
                ) {
                    CloseGlyph(color = TimerPalette.TextPrimary)
                }
            }

            Box(modifier = Modifier.align(Alignment.BottomEnd)) {
                when {
                    isRunning -> TimerCardIconButton(
                        contentDescriptionText = "Duraklat",
                        containerColor = TimerPalette.OrangeTint,
                        onClick = onPauseOrResume
                    ) {
                        PauseGlyph(color = TimerPalette.Orange)
                    }
                    isPaused -> TimerCardIconButton(
                        contentDescriptionText = "Devam",
                        containerColor = TimerPalette.GreenTint,
                        onClick = onPauseOrResume
                    ) {
                        PlayGlyph(color = TimerPalette.Green)
                    }
                    timer.start == null -> TimerCardIconButton(
                        contentDescriptionText = "Tekrarla",
                        containerColor = TimerPalette.OrangeTint,
                        onClick = onRepeat
                    ) {
                        RepeatGlyph(color = TimerPalette.Orange)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionMessageBlock(
    message: String,
    onOpenSettings: () -> Unit
) {
    if (message.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        Text(
            text = message,
            color = TimerPalette.TextSecondary,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
        TextButton(
            onClick = onOpenSettings,
            modifier = Modifier.heightIn(min = TIMER_MIN_TOUCH_TARGET_DP.dp)
        ) {
            Text("İzin ayarlarını aç", color = TimerPalette.Orange)
        }
    }
}
