package dev.matepad.saat.world

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val worldBg = Color(0xFF000000)
private val cardSurface = Color(0xFF1C1C1E)
private val controlSurface = Color(0xFF2C2C2E)
private val dividerColor = Color(0xFF2C2C2E)
private val inkPrimary = Color(0xFFF5F5F7)
private val inkSecondary = Color(0xFF8E8E93)
private val accentOrange = Color(0xFFFF9F0A)
private val deleteRed = Color(0xFFFF453A)
private val landDayColor = Color(0xFF4F5158)
private val nightOverlayColor = Color(0x9A000000)
private val terminatorStrokeColor = Color(0x72FFFFFF)
private val meridianColor = Color(0x10FFFFFF)

@Composable
fun WorldClockScreen() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("world_clock", Context.MODE_PRIVATE) }
    var selected by remember {
        mutableStateOf(
            parseSavedCities(
                if (prefs.contains("cities")) prefs.getString("cities", "").orEmpty() else null
            )
        )
    }
    var editing by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var now by remember { mutableStateOf(Instant.now()) }

    fun save(value: List<WorldCity>) {
        selected = value
        if (value.isEmpty()) editing = false
        prefs.edit().putString("cities", serializeCities(value)).apply()
    }

    LaunchedEffect(Unit) {
        while (true) {
            now = Instant.now()
            delay(1000)
        }
    }

    val reference = ZoneId.systemDefault()
    val clockStates = remember(selected, now, reference) {
        selected.associate { it.zone to cityClockStateAt(now, it, reference) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(worldBg)
            .padding(horizontal = 20.dp)
    ) {
        WorldActionBar(
            editing = editing,
            canEdit = selected.isNotEmpty(),
            onToggleEdit = { editing = !editing },
            onAddCity = { choosing = true }
        )

        WorldMap(
            selected = selected,
            clockStates = clockStates,
            now = now,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(bottom = 10.dp)
        )

        if (selected.isEmpty()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(196.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Şehir ekleyerek başlayın",
                    color = inkSecondary,
                    fontSize = 15.sp
                )
            }
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                selected.forEachIndexed { index, city ->
                    val state = clockStates.getValue(city.zone)
                    WorldCityCard(
                        city = city,
                        state = state,
                        editing = editing,
                        canMoveLeft = index > 0,
                        canMoveRight = index < selected.lastIndex,
                        onMoveLeft = { save(moveCity(selected, index, index - 1)) },
                        onMoveRight = { save(moveCity(selected, index, index + 1)) },
                        onDelete = { save(removeCity(selected, city.zone)) }
                    )
                }
            }
        }
    }

    if (choosing) {
        CityPickerDialog(
            selectedZones = selected.map { it.zone }.toSet(),
            query = query,
            onQueryChange = { query = it },
            onSelectCity = { city ->
                save(selected + city)
                choosing = false
                query = ""
            },
            onDismiss = {
                choosing = false
                query = ""
            }
        )
    }
}

@Composable
private fun WorldActionBar(
    editing: Boolean,
    canEdit: Boolean,
    onToggleEdit: () -> Unit,
    onAddCity: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (editing) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(cardSurface)
                    .border(1.dp, controlSurface, CircleShape)
                    .clickable(onClick = onToggleEdit)
                    .semantics { contentDescription = "Düzenlemeyi bitir" },
                contentAlignment = Alignment.Center
            ) {
                Text("✓", color = inkPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
        } else {
            Box(
                Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(50))
                    .background(cardSurface)
                    .border(1.dp, controlSurface, RoundedCornerShape(50))
                    .clickable(enabled = canEdit, onClick = onToggleEdit)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Düzenle",
                    color = if (canEdit) inkPrimary else inkSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(cardSurface)
                .border(1.dp, controlSurface, CircleShape)
                .clickable(onClick = onAddCity)
                .semantics { contentDescription = "Şehir ekle" },
            contentAlignment = Alignment.Center
        ) {
            Text("+", color = inkPrimary, fontSize = 22.sp, fontWeight = FontWeight.Light)
        }
    }
}

@Composable
private fun WorldMap(
    selected: List<WorldCity>,
    clockStates: Map<String, WorldCityClockState>,
    now: Instant,
    modifier: Modifier
) {
    val solar = remember(now) { solarPositionAt(now) }

    BoxWithConstraints(
        modifier
            .semantics { contentDescription = "Seçili şehirlerin ve gece-gündüz sınırının gösterildiği dünya haritası" }
    ) {
        val mapWidth = maxWidth
        val mapHeight = maxHeight
        val placements = remember(selected, mapWidth, mapHeight) {
            computePinPlacements(selected, mapWidth.value, mapHeight.value)
        }

        Canvas(Modifier.fillMaxSize()) {
            fun geoToOffset(lon: Float, lat: Float): Offset {
                val (xf, yf) = projectGeo(lon, lat)
                return Offset(xf * size.width, yf * size.height)
            }

            // İnce dikey saat dilimi meridyen çizgileri (her 15°)
            for (lon in -165..165 step 15) {
                val x = ((lon - WorldMapGeometry.MIN_LON) / (WorldMapGeometry.MAX_LON - WorldMapGeometry.MIN_LON)) * size.width
                drawLine(
                    color = meridianColor,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Kara parçaları (gündüz tonu)
            WorldMapGeometry.landmasses.forEach { polygon ->
                val path = Path()
                polygon.forEachIndexed { idx, (lon, lat) ->
                    val p = geoToOffset(lon, lat)
                    if (idx == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                path.close()
                drawPath(path, landDayColor)
            }

            // Gece/gündüz gölgesi ve astronomik terminatör çizgisi
            if (abs(solar.declinationDeg) >= 0.05) {
                val terminatorPoints = ArrayList<Offset>(181)
                for (lonStep in -180..180 step 2) {
                    val lat = terminatorLatitudeDeg(lonStep.toDouble(), solar).toFloat()
                    terminatorPoints.add(geoToOffset(lonStep.toFloat(), lat))
                }
                val nightPath = Path()
                val strokePath = Path()
                terminatorPoints.forEachIndexed { i, pt ->
                    if (i == 0) {
                        nightPath.moveTo(pt.x, pt.y)
                        strokePath.moveTo(pt.x, pt.y)
                    } else {
                        nightPath.lineTo(pt.x, pt.y)
                        strokePath.lineTo(pt.x, pt.y)
                    }
                }
                // Güneş kuzey yarımküredeyken (decl > 0) güney kutbu (alt kenar) gecedir; tersinde kuzey kutbu (üst kenar)
                val darkPoleY = if (solar.declinationDeg > 0.0) size.height else 0f
                nightPath.lineTo(size.width, darkPoleY)
                nightPath.lineTo(0f, darkPoleY)
                nightPath.close()

                drawPath(nightPath, nightOverlayColor)
                drawPath(strokePath, terminatorStrokeColor, style = Stroke(width = 1.2.dp.toPx()))
            } else {
                // Ekinoks civarı: dikey gece bandı
                var inNight = false
                var bandStart = 0f
                for (lonStep in -180..180 step 2) {
                    val x = ((lonStep + 180f) / 360f) * size.width
                    val night = !isSunlitAt(0.0, lonStep.toDouble(), solar)
                    if (night && !inNight) {
                        bandStart = x
                        inNight = true
                    } else if (!night && inNight) {
                        drawRect(nightOverlayColor, Offset(bandStart, 0f), androidx.compose.ui.geometry.Size(x - bandStart, size.height))
                        drawLine(terminatorStrokeColor, Offset(bandStart, 0f), Offset(bandStart, size.height), strokeWidth = 1.2.dp.toPx())
                        drawLine(terminatorStrokeColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.2.dp.toPx())
                        inNight = false
                    }
                }
                if (inNight) {
                    drawRect(nightOverlayColor, Offset(bandStart, 0f), androidx.compose.ui.geometry.Size(size.width - bandStart, size.height))
                    drawLine(terminatorStrokeColor, Offset(bandStart, 0f), Offset(bandStart, size.height), strokeWidth = 1.2.dp.toPx())
                }
            }

            // Seçili şehir noktaları
            placements.forEach { placement ->
                val center = Offset(placement.xFraction * size.width, placement.yFraction * size.height)
                drawCircle(Color(0xB3000000), radius = 5.5.dp.toPx(), center = center)
                drawCircle(accentOrange, radius = 3.8.dp.toPx(), center = center)
            }
        }

        // Harita üstü şehir adı ve saat etiketleri (her iki eksende sınırlı, örtüşüyorsa gizli)
        placements.forEach { placement ->
            if (!placement.showLabel) return@forEach
            val state = clockStates[placement.city.zone] ?: return@forEach
            val isLeft = placement.labelSide == LabelSide.LEFT
            val offsetX = placement.labelLeftDp.dp
            val offsetY = placement.labelTopDp.dp
            val labelWidth = placement.labelWidthDp.dp

            Column(
                Modifier
                    .offset { IntOffset(offsetX.roundToPx(), offsetY.roundToPx()) }
                    .width(labelWidth),
                horizontalAlignment = if (isLeft) Alignment.End else Alignment.Start
            ) {
                Text(
                    text = placement.city.name,
                    color = inkPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (isLeft) TextAlign.End else TextAlign.Start
                )
                Text(
                    text = state.time,
                    color = Color(0xFFD1D1D6),
                    fontSize = 10.5.sp,
                    lineHeight = 12.sp,
                    maxLines = 1,
                    textAlign = if (isLeft) TextAlign.End else TextAlign.Start
                )
            }
        }
    }
}

@Composable
private fun WorldCityCard(
    city: WorldCity,
    state: WorldCityClockState,
    editing: Boolean,
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onDelete: () -> Unit
) {
    Box(
        Modifier
            .width(158.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(cardSurface)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                AnalogClockFace(
                    hour = state.hour,
                    minute = state.minute,
                    second = state.second,
                    isDaytime = state.isDaytime,
                    modifier = Modifier.size(102.dp)
                )
            }

            Text(
                text = "${city.name}, ${state.time}",
                color = inkPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = state.dayAndOffsetLabel,
                color = inkSecondary,
                fontSize = 11.5.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Gün doğumu: ${state.sunrise}",
                color = inkSecondary,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Gün batımı: ${state.sunset}",
                color = inkSecondary,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )

            if (editing) {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (canMoveLeft) controlSurface else Color(0xFF232326))
                            .clickable(enabled = canMoveLeft, onClick = onMoveLeft)
                            .semantics { contentDescription = "${city.name} sola taşı" },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "←",
                            color = if (canMoveLeft) inkPrimary else Color(0xFF55555A),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .height(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (canMoveRight) controlSurface else Color(0xFF232326))
                            .clickable(enabled = canMoveRight, onClick = onMoveRight)
                            .semantics { contentDescription = "${city.name} sağa taşı" },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "→",
                            color = if (canMoveRight) inkPrimary else Color(0xFF55555A),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        if (editing) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(deleteRed)
                    .clickable(onClick = onDelete)
                    .semantics { contentDescription = "${city.name} sil" },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .width(11.dp)
                        .height(2.2.dp)
                        .background(Color.White, RoundedCornerShape(1.dp))
                )
            }
        }
    }
}

@Composable
private fun AnalogClockFace(
    hour: Int,
    minute: Int,
    second: Int,
    isDaytime: Boolean,
    modifier: Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val faceColor = if (isDaytime) Color.White else Color(0xFF000000)
    val handColor = if (isDaytime) Color(0xFF111113) else Color.White
    val numeralColor = if (isDaytime) Color(0xFF111113) else Color.White
    val numeralStyle = remember(numeralColor) {
        TextStyle(
            color = numeralColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }

    Canvas(modifier) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)

        drawCircle(faceColor, radius = radius, center = center)
        if (!isDaytime) {
            drawCircle(
                color = Color(0xFF2C2C2E),
                radius = radius - 0.75.dp.toPx(),
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        // 1..12 kadran rakamları
        val numeralRadius = radius * 0.78f
        for (n in 1..12) {
            val angleRad = (n * 30.0 - 90.0) * PI / 180.0
            val layout = textMeasurer.measure(n.toString(), style = numeralStyle)
            val tx = center.x + (numeralRadius * cos(angleRad)).toFloat() - layout.size.width / 2f
            val ty = center.y + (numeralRadius * sin(angleRad)).toFloat() - layout.size.height / 2f
            drawText(layout, topLeft = Offset(tx, ty))
        }

        // Akrep, yelkovan ve saniye ibresi
        val hourAngleRad = (((hour % 12) + minute / 60.0) * 30.0 - 90.0) * PI / 180.0
        val minuteAngleRad = ((minute + second / 60.0) * 6.0 - 90.0) * PI / 180.0
        val secondAngleRad = (second * 6.0 - 90.0) * PI / 180.0

        drawLine(
            color = handColor,
            start = center,
            end = Offset(
                center.x + (radius * 0.48f * cos(hourAngleRad)).toFloat(),
                center.y + (radius * 0.48f * sin(hourAngleRad)).toFloat()
            ),
            strokeWidth = 2.8.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = handColor,
            start = center,
            end = Offset(
                center.x + (radius * 0.72f * cos(minuteAngleRad)).toFloat(),
                center.y + (radius * 0.72f * sin(minuteAngleRad)).toFloat()
            ),
            strokeWidth = 2.0.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = accentOrange,
            start = Offset(
                center.x - (radius * 0.16f * cos(secondAngleRad)).toFloat(),
                center.y - (radius * 0.16f * sin(secondAngleRad)).toFloat()
            ),
            end = Offset(
                center.x + (radius * 0.80f * cos(secondAngleRad)).toFloat(),
                center.y + (radius * 0.80f * sin(secondAngleRad)).toFloat()
            ),
            strokeWidth = 1.1.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawCircle(accentOrange, radius = 2.5.dp.toPx(), center = center)
        drawCircle(faceColor, radius = 1.0.dp.toPx(), center = center)
    }
}

@Composable
private fun CityPickerDialog(
    selectedZones: Set<String>,
    query: String,
    onQueryChange: (String) -> Unit,
    onSelectCity: (WorldCity) -> Unit,
    onDismiss: () -> Unit
) {
    val grouped = remember(selectedZones, query) {
        filterAndGroupCities(worldCities, selectedZones, query)
    }
    val sectionHeaders = remember(grouped) { grouped.keys.toList() }
    val sectionItemOffsets = remember(grouped) {
        val offsets = HashMap<Char, Int>()
        var idx = 0
        for ((header, citiesInGroup) in grouped) {
            offsets[header] = idx
            idx += 1 + citiesInGroup.size
        }
        offsets
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.52f)
                .widthIn(min = 340.dp, max = 500.dp)
                .fillMaxHeight(0.84f),
            shape = RoundedCornerShape(22.dp),
            color = cardSurface
        ) {
            Column(Modifier.fillMaxSize()) {
                // Başlık satırı: ortalı "Şehir Seç" + sağ üst dairesel kapatma
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = "Şehir Seç",
                        color = inkPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    Box(
                        Modifier
                            .align(Alignment.CenterEnd)
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(controlSurface)
                            .clickable(onClick = onDismiss)
                            .semantics { contentDescription = "Kapat" },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✕", color = inkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }

                // Arama kutusu
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 10.dp)
                        .height(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(controlSurface)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("⌕", color = inkSecondary, fontSize = 17.sp)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                "Şehir veya saat dilimi ara",
                                color = inkSecondary,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(color = inkPrimary, fontSize = 14.sp),
                            cursorBrush = SolidColor(accentOrange),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty()) {
                        Box(
                            Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF48484A))
                                .clickable { onQueryChange("") }
                                .semantics { contentDescription = "Aramayı temizle" },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("✕", color = inkPrimary, fontSize = 11.sp)
                        }
                    }
                }

                HorizontalDivider(color = dividerColor, thickness = 0.8.dp)

                // Şehir listesi + sağda A–Z hızlı indeks şeridi
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    if (grouped.isEmpty()) {
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Sonuç bulunamadı", color = inkSecondary, fontSize = 15.sp)
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(start = 16.dp, end = 6.dp)
                        ) {
                            grouped.forEach { (header, sectionCities) ->
                                item(key = "header_$header") {
                                    Text(
                                        text = header.toString(),
                                        color = inkSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp)
                                    )
                                }
                                items(sectionCities, key = { it.zone }) { city ->
                                    Column(
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable { onSelectCity(city) }
                                    ) {
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${city.name}, ${city.country}",
                                                color = inkPrimary,
                                                fontSize = 15.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        HorizontalDivider(color = dividerColor, thickness = 0.6.dp)
                                    }
                                }
                            }
                        }

                        if (query.isBlank() && sectionHeaders.size > 1) {
                            Column(
                                Modifier
                                    .fillMaxHeight()
                                    .width(22.dp)
                                    .padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceEvenly
                            ) {
                                sectionHeaders.forEach { letter ->
                                    Text(
                                        text = letter.toString(),
                                        color = accentOrange,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clickable {
                                                val target = sectionItemOffsets[letter] ?: return@clickable
                                                scope.launch { listState.animateScrollToItem(target) }
                                            }
                                            .padding(horizontal = 2.dp)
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
