package dev.matepad.saat.stopwatch

import android.content.SharedPreferences
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val StopwatchBg = Color.Black
private val StopwatchPrimaryText = Color(0xFFF5F5F7)
private val StopwatchHeaderText = Color(0xFF8E8E93)
private val StopwatchDividerColor = Color(0xFF262629)
private val StopwatchNeutralActiveBg = Color(0xFF333336)
private val StopwatchNeutralDisabledBg = Color(0xFF1C1C1E)
private val StopwatchNeutralDisabledText = Color(0xFF6E6E73)
private val StopwatchStartBg = Color(0xFF0F2E18)
private val StopwatchStartText = Color(0xFF30D158)
private val StopwatchStopBg = Color(0xFF341012)
private val StopwatchStopText = Color(0xFFFF453A)

@Composable
fun StopwatchScreen() {
    val context = LocalContext.current.applicationContext
    val store = remember(context) { StopwatchStore(context) }
    var state by remember(store) { mutableStateOf(store.load()) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    DisposableEffect(store) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            val currentNow = SystemClock.elapsedRealtime()
            val latest = store.load(currentNow)
            if (latest != state) {
                state = latest
            }
            now = currentNow
        }
        store.registerListener(listener)
        val initialNow = SystemClock.elapsedRealtime()
        val latest = store.load(initialNow)
        if (latest != state) {
            state = latest
        }
        now = initialNow
        onDispose { store.unregisterListener(listener) }
    }
    LaunchedEffect(state.startedAt) {
        while (state.startedAt != null) {
            now = SystemClock.elapsedRealtime()
            delay(33)
        }
        now = SystemClock.elapsedRealtime()
    }
    fun update(next: StopwatchState) { state = next; store.save(next); now = SystemClock.elapsedRealtime() }

    val running = state.startedAt != null
    val elapsed = state.elapsed(now)
    val formattedElapsed = formatStopwatchTime(elapsed)
    val hasHours = elapsed >= 3_600_000L
    val controls = buildStopwatchControls(state)

    val lapRows = buildStopwatchLapRows(state, now)

    val onLeftClick: () -> Unit = {
        update(if (running) state.lap(SystemClock.elapsedRealtime()) else state.reset())
    }
    val onRightClick: () -> Unit = {
        val t = SystemClock.elapsedRealtime()
        update(if (running) state.stop(t) else state.start(t))
    }

    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(StopwatchBg)
    ) {
        val metrics = computeStopwatchMetrics(
            maxWidthDp = maxWidth.value,
            maxHeightDp = maxHeight.value,
            hasHours = hasHours,
            fontScale = fontScale
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(metrics.topSpacerDp.dp))

            Text(
                text = formattedElapsed,
                color = Color.White,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Thin,
                    fontSize = metrics.timerFontSp.sp,
                    lineHeight = (metrics.timerFontSp * 1.05f).sp,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(metrics.timerToBodyGapDp.dp))

            if (metrics.compactLayout) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = metrics.horizontalInsetDp.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StopwatchCircleButton(
                        label = controls.leftLabel,
                        size = metrics.buttonSizeDp.dp,
                        fontSizeSp = metrics.buttonFontSp,
                        containerColor = StopwatchNeutralActiveBg,
                        contentColor = StopwatchPrimaryText,
                        disabledContainerColor = StopwatchNeutralDisabledBg,
                        disabledContentColor = StopwatchNeutralDisabledText,
                        enabled = controls.leftEnabled,
                        onClick = onLeftClick
                    )
                    StopwatchCircleButton(
                        label = controls.rightLabel,
                        size = metrics.buttonSizeDp.dp,
                        fontSizeSp = metrics.buttonFontSp,
                        containerColor = if (controls.rightStops) StopwatchStopBg else StopwatchStartBg,
                        contentColor = if (controls.rightStops) StopwatchStopText else StopwatchStartText,
                        disabledContainerColor = StopwatchStartBg,
                        disabledContentColor = StopwatchStartText,
                        enabled = true,
                        onClick = onRightClick
                    )
                }
                Spacer(Modifier.height(20.dp))
                StopwatchLapTable(
                    rows = lapRows,
                    fontSizeSp = metrics.tableFontSp,
                    modifier = Modifier
                        .width(metrics.tableWidthDp.dp)
                        .weight(1f)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = metrics.horizontalInsetDp.dp)
                ) {
                    StopwatchCircleButton(
                        label = controls.leftLabel,
                        size = metrics.buttonSizeDp.dp,
                        fontSizeSp = metrics.buttonFontSp,
                        containerColor = StopwatchNeutralActiveBg,
                        contentColor = StopwatchPrimaryText,
                        disabledContainerColor = StopwatchNeutralDisabledBg,
                        disabledContentColor = StopwatchNeutralDisabledText,
                        enabled = controls.leftEnabled,
                        onClick = onLeftClick,
                        modifier = Modifier.align(Alignment.TopStart)
                    )

                    StopwatchLapTable(
                        rows = lapRows,
                        fontSizeSp = metrics.tableFontSp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .width(metrics.tableWidthDp.dp)
                            .fillMaxHeight()
                            .padding(top = 10.dp)
                    )

                    StopwatchCircleButton(
                        label = controls.rightLabel,
                        size = metrics.buttonSizeDp.dp,
                        fontSizeSp = metrics.buttonFontSp,
                        containerColor = if (controls.rightStops) StopwatchStopBg else StopwatchStartBg,
                        contentColor = if (controls.rightStops) StopwatchStopText else StopwatchStartText,
                        disabledContainerColor = StopwatchStartBg,
                        disabledContentColor = StopwatchStartText,
                        enabled = true,
                        onClick = onRightClick,
                        modifier = Modifier.align(Alignment.TopEnd)
                    )
                }
            }
        }
    }
}

@Composable
private fun StopwatchCircleButton(
    label: String,
    size: Dp,
    fontSizeSp: Float,
    containerColor: Color,
    contentColor: Color,
    disabledContainerColor: Color,
    disabledContentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 4.dp),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            disabledElevation = 0.dp
        ),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = disabledContainerColor,
            disabledContentColor = disabledContentColor
        ),
        modifier = modifier.size(size)
    ) {
        Text(
            text = label,
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun StopwatchLapTable(
    rows: List<StopwatchLapRow>,
    fontSizeSp: Float,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TUR NO",
                color = StopwatchHeaderText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.4.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Start,
                modifier = Modifier.weight(0.95f)
            )
            Text(
                text = "TUR SÜRESİ",
                color = StopwatchHeaderText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.4.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1.15f)
            )
            Text(
                text = "TOPLAM",
                color = StopwatchHeaderText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.4.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1.05f)
            )
        }
        HorizontalDivider(thickness = 0.75.dp, color = StopwatchDividerColor)
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(
                items = rows,
                key = { row -> if (row.isCurrent) "current_${row.number}" else "lap_${row.number}" }
            ) { row ->
                LapRow(row = row, fontSizeSp = fontSizeSp)
            }
        }
    }
}

@Composable
private fun LapRow(row: StopwatchLapRow, fontSizeSp: Float) {
    val rowColor = when (row.highlight) {
        LapHighlight.Fastest -> StopwatchStartText
        LapHighlight.Slowest -> StopwatchStopText
        LapHighlight.Normal -> StopwatchPrimaryText
    }
    val numericStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = fontSizeSp.sp,
        fontFeatureSettings = "tnum"
    )
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tur ${row.number}",
                color = rowColor,
                fontSize = fontSizeSp.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Start,
                modifier = Modifier.weight(0.95f)
            )
            Text(
                text = formatStopwatchTime(row.splitMs),
                color = rowColor,
                style = numericStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1.15f)
            )
            Text(
                text = formatStopwatchTime(row.totalMs),
                color = rowColor,
                style = numericStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1.05f)
            )
        }
        HorizontalDivider(thickness = 0.75.dp, color = StopwatchDividerColor)
    }
}
