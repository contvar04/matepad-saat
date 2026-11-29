package dev.matepad.saat.timer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

internal object TimerPalette {
    val CanvasBlack = Color(0xFF000000)
    val CardSurface = Color(0xFF1C1C1E)
    val ElevatedSurface = Color(0xFF2C2C2E)
    val Divider = Color(0xFF38383A)
    val RingTrack = Color(0xFF2C2C2E)
    val Orange = Color(0xFFFF9F0A)
    val OrangeTint = Color(0x38FF9F0A)
    val Green = Color(0xFF30D158)
    val GreenTint = Color(0x3830D158)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFAEAEB2)
    val TextMuted = Color(0xFF8E8E93)
    val TextDisabled = Color(0xFF5A5A5E)
}

private val WheelRowHeight = 44.dp

internal val TimerDurationPartsSaver: Saver<TimerDurationParts, List<Int>> = Saver(
    save = { encodeDurationParts(it) },
    restore = { decodeDurationParts(it) }
)

@Composable
internal fun TimerDurationWheelDialog(
    initial: TimerDurationParts,
    onDismiss: () -> Unit,
    onConfirm: (TimerDurationParts) -> Unit
) {
    val safeInitial = remember(initial) { initial.clamped() }
    var savedSettled by rememberSaveable(
        safeInitial.hours,
        safeInitial.minutes,
        safeInitial.seconds,
        stateSaver = TimerDurationPartsSaver
    ) {
        mutableStateOf(safeInitial)
    }
    var pickerState by remember(safeInitial) {
        mutableStateOf(WheelPickerState(settled = savedSettled))
    }

    val updatePreview: (WheelColumn, Int) -> Unit = { column, value ->
        pickerState = onWheelColumnPreview(pickerState, column, value)
    }
    val updateScrollState: (WheelColumn, Boolean, Int) -> Unit = { column, scrolling, index ->
        val updated = onWheelColumnScrollState(pickerState, column, scrolling, index)
        pickerState = updated
        if (!scrolling) {
            savedSettled = updated.settled
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val visibleRows = resolveWheelVisibleRows(maxHeight.value)
            val compactVertical = visibleRows < 5
            val compactWidth = maxWidth < 360.dp
            val wheelHeight = WheelRowHeight * visibleRows
            val fadeHeight = if (compactVertical) WheelRowHeight * 0.9f else WheelRowHeight * 1.4f

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp)
                    .heightIn(max = maxHeight),
                shape = RoundedCornerShape(24.dp),
                color = TimerPalette.CardSurface,
                border = BorderStroke(1.dp, TimerPalette.ElevatedSurface)
            ) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = if (compactWidth) 14.dp else 24.dp,
                        vertical = if (compactVertical) 12.dp else 20.dp
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Süre seç",
                            color = TimerPalette.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = formatSetupSummary(pickerState.preview),
                            color = if (pickerState.canConfirm) TimerPalette.Orange else TimerPalette.TextMuted,
                            fontSize = 16.sp,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(Modifier.height(if (compactVertical) 8.dp else 16.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(wheelHeight),
                            contentAlignment = Alignment.Center
                        ) {
                            // Center selection band matching iPad wheel highlight
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(WheelRowHeight)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(TimerPalette.ElevatedSurface)
                            )

                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SnappingNumberWheelColumn(
                                    value = savedSettled.hours,
                                    maxValue = TIMER_MAX_HOURS,
                                    unitLabel = "saat",
                                    visibleRows = visibleRows,
                                    compactWidth = compactWidth,
                                    modifier = Modifier.weight(1f),
                                    onPreviewChange = { updatePreview(WheelColumn.HOURS, it) },
                                    onScrollStateChange = { scrolling, index ->
                                        updateScrollState(WheelColumn.HOURS, scrolling, index)
                                    }
                                )
                                SnappingNumberWheelColumn(
                                    value = savedSettled.minutes,
                                    maxValue = TIMER_MAX_MINUTES,
                                    unitLabel = "dk",
                                    visibleRows = visibleRows,
                                    compactWidth = compactWidth,
                                    modifier = Modifier.weight(1f),
                                    onPreviewChange = { updatePreview(WheelColumn.MINUTES, it) },
                                    onScrollStateChange = { scrolling, index ->
                                        updateScrollState(WheelColumn.MINUTES, scrolling, index)
                                    }
                                )
                                SnappingNumberWheelColumn(
                                    value = savedSettled.seconds,
                                    maxValue = TIMER_MAX_SECONDS,
                                    unitLabel = "sn",
                                    visibleRows = visibleRows,
                                    compactWidth = compactWidth,
                                    modifier = Modifier.weight(1f),
                                    onPreviewChange = { updatePreview(WheelColumn.SECONDS, it) },
                                    onScrollStateChange = { scrolling, index ->
                                        updateScrollState(WheelColumn.SECONDS, scrolling, index)
                                    }
                                )
                            }

                            // Top & bottom subtle fade gradients for cylinder depth
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(fadeHeight)
                                    .align(Alignment.TopCenter)
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(TimerPalette.CardSurface, Color.Transparent)
                                        )
                                    )
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(fadeHeight)
                                    .align(Alignment.BottomCenter)
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(Color.Transparent, TimerPalette.CardSurface)
                                        )
                                    )
                            )
                        }

                        Spacer(Modifier.height(if (compactVertical) 6.dp else 10.dp))

                        val hintText = when {
                            pickerState.isAnyColumnScrolling -> "Seçim oturuyor…"
                            !pickerState.settled.isValid -> "En az 1 saniye seçin"
                            else -> "Kaydırarak saat, dakika ve saniye seçin"
                        }
                        Text(
                            text = hintText,
                            color = if (!pickerState.isAnyColumnScrolling && !pickerState.settled.isValid) {
                                TimerPalette.Orange
                            } else {
                                TimerPalette.TextMuted
                            },
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(Modifier.height(if (compactVertical) 8.dp else 16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.heightIn(min = TIMER_MIN_TOUCH_TARGET_DP.dp)
                        ) {
                            Text("İptal", color = TimerPalette.TextSecondary, fontSize = 15.sp)
                        }
                        Button(
                            onClick = { confirmWheelSelection(pickerState)?.let(onConfirm) },
                            enabled = pickerState.canConfirm,
                            modifier = Modifier.heightIn(min = TIMER_MIN_TOUCH_TARGET_DP.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TimerPalette.Orange,
                                contentColor = Color(0xFF1A0E00),
                                disabledContainerColor = TimerPalette.ElevatedSurface,
                                disabledContentColor = TimerPalette.TextDisabled
                            )
                        ) {
                            Text("Onayla", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SnappingNumberWheelColumn(
    value: Int,
    maxValue: Int,
    unitLabel: String,
    visibleRows: Int,
    compactWidth: Boolean,
    modifier: Modifier = Modifier,
    onPreviewChange: (Int) -> Unit,
    onScrollStateChange: (scrolling: Boolean, settledIndex: Int) -> Unit
) {
    val safeInitial = clampWheelValue(value, TIMER_MIN_WHEEL_VALUE, maxValue)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = safeInitial)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val scope = rememberCoroutineScope()
    val latestOnPreview by rememberUpdatedState(onPreviewChange)
    val latestOnScrollState by rememberUpdatedState(onScrollStateChange)
    var centeredIndex by remember(maxValue) { mutableIntStateOf(safeInitial) }
    var isTapAnimating by remember { mutableStateOf(false) }
    val paddingRows = (visibleRows / 2).coerceAtLeast(1)

    LaunchedEffect(listState, maxValue) {
        snapshotFlow {
            val info = listState.layoutInfo
            val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2f
            val centers = info.visibleItemsInfo.map { item ->
                item.index to (item.offset + item.size / 2f)
            }
            val center = centerItemIndex(centers, viewportCenter) ?: centeredIndex
            val scrolling = listState.isScrollInProgress || isTapAnimating
            center to scrolling
        }
            .distinctUntilChanged()
            .collect { (rawCenter, scrolling) ->
                val clamped = clampWheelValue(rawCenter, TIMER_MIN_WHEEL_VALUE, maxValue)
                centeredIndex = clamped
                latestOnPreview(clamped)
                latestOnScrollState(scrolling, clamped)
            }
    }

    Box(
        modifier = modifier.height(WheelRowHeight * visibleRows),
        contentAlignment = Alignment.Center
    ) {
        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(vertical = WheelRowHeight * paddingRows),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize()
        ) {
            items(count = maxValue + 1, key = { it }) { index ->
                val visual = wheelItemVisualState(index - centeredIndex)
                val isSelected = index == centeredIndex
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(WheelRowHeight)
                        .clickable {
                            scope.launch {
                                isTapAnimating = true
                                latestOnScrollState(true, centeredIndex)
                                try {
                                    listState.animateScrollToItem(index)
                                } finally {
                                    isTapAnimating = false
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.graphicsLayer {
                            alpha = visual.alpha
                            scaleX = visual.scale
                            scaleY = visual.scale
                        }
                    ) {
                        Text(
                            text = "%02d".format(index),
                            color = TimerPalette.TextPrimary,
                            fontSize = if (compactWidth) 20.sp else 23.sp,
                            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                            textAlign = TextAlign.End,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        Spacer(Modifier.width(if (compactWidth) 3.dp else 4.dp))
                        // Reserve identical horizontal width for unit alignment across rows
                        Text(
                            text = if (isSelected) unitLabel else "",
                            color = TimerPalette.TextSecondary,
                            fontSize = if (compactWidth) 12.sp else 14.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.width(if (compactWidth) 28.dp else 34.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TimerProgressRing(
    progress: Float,
    ringColor: Color,
    trackColor: Color,
    strokeWidth: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            if (clamped > 0f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * clamped,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        content()
    }
}

@Composable
internal fun TimerCircleActionButton(
    text: String,
    containerColor: Color,
    contentColor: Color,
    enabled: Boolean = true,
    size: Dp = 76.dp,
    onClick: () -> Unit
) {
    val bg = if (enabled) containerColor else TimerPalette.CardSurface
    val fg = if (enabled) contentColor else TimerPalette.TextDisabled
    val safeSize = size.coerceAtLeast(TIMER_MIN_TOUCH_TARGET_DP.dp)
    Box(
        modifier = Modifier
            .size(safeSize)
            .clip(CircleShape)
            .background(bg)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun TimerBellGlyph(color: Color, modifier: Modifier = Modifier.size(13.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val bellPath = Path().apply {
            moveTo(w * 0.50f, h * 0.12f)
            cubicTo(w * 0.25f, h * 0.14f, w * 0.20f, h * 0.36f, w * 0.20f, h * 0.56f)
            lineTo(w * 0.12f, h * 0.74f)
            lineTo(w * 0.88f, h * 0.74f)
            lineTo(w * 0.80f, h * 0.56f)
            cubicTo(w * 0.80f, h * 0.36f, w * 0.75f, h * 0.14f, w * 0.50f, h * 0.12f)
            close()
        }
        drawPath(bellPath, color = color)
        drawCircle(color = color, radius = w * 0.11f, center = Offset(w * 0.50f, h * 0.85f))
    }
}

@Composable
internal fun TimerCardIconButton(
    contentDescriptionText: String,
    containerColor: Color,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(TIMER_MIN_TOUCH_TARGET_DP.dp)
            .clip(CircleShape)
            .background(containerColor)
            .semantics { contentDescription = contentDescriptionText }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        icon()
    }
}

@Composable
internal fun CloseGlyph(color: Color, modifier: Modifier = Modifier.size(15.dp)) {
    Canvas(modifier = modifier) {
        val stroke = 2.2.dp.toPx()
        val pad = size.width * 0.16f
        drawLine(color, Offset(pad, pad), Offset(size.width - pad, size.height - pad), stroke, StrokeCap.Round)
        drawLine(color, Offset(size.width - pad, pad), Offset(pad, size.height - pad), stroke, StrokeCap.Round)
    }
}

@Composable
internal fun PlayGlyph(color: Color, modifier: Modifier = Modifier.size(16.dp)) {
    Canvas(modifier = modifier) {
        val path = Path().apply {
            moveTo(size.width * 0.26f, size.height * 0.14f)
            lineTo(size.width * 0.86f, size.height * 0.50f)
            lineTo(size.width * 0.26f, size.height * 0.86f)
            close()
        }
        drawPath(path, color = color)
    }
}

@Composable
internal fun PauseGlyph(color: Color, modifier: Modifier = Modifier.size(15.dp)) {
    Canvas(modifier = modifier) {
        val barWidth = size.width * 0.26f
        val barHeight = size.height * 0.76f
        val top = (size.height - barHeight) / 2f
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        drawRoundRect(color, Offset(size.width * 0.18f, top), Size(barWidth, barHeight), radius)
        drawRoundRect(color, Offset(size.width * 0.56f, top), Size(barWidth, barHeight), radius)
    }
}

@Composable
internal fun RepeatGlyph(color: Color, modifier: Modifier = Modifier.size(17.dp)) {
    Canvas(modifier = modifier) {
        val stroke = 2.2.dp.toPx()
        val inset = stroke
        drawArc(
            color = color,
            startAngle = -55f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(size.width - inset * 2, size.height - inset * 2),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        val arrow = Path().apply {
            moveTo(size.width * 0.76f, size.height * 0.12f)
            lineTo(size.width * 0.90f, size.height * 0.34f)
            lineTo(size.width * 0.64f, size.height * 0.34f)
            close()
        }
        drawPath(arrow, color = color)
    }
}
