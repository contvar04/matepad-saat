package dev.matepad.saat.world

import java.text.Collator
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

data class ClockReading(val time: String, val dayDifference: Int)

fun clockAt(instant: Instant, zone: ZoneId, referenceZone: ZoneId): ClockReading {
    val local = instant.atZone(zone)
    val reference = instant.atZone(referenceZone)
    return ClockReading(
        local.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)),
        ChronoUnit.DAYS.between(reference.toLocalDate(), local.toLocalDate()).toInt()
    )
}

data class WorldCity(
    val name: String,
    val country: String,
    val zone: String,
    val latitude: Float,
    val longitude: Float
)

val defaultCityZones: List<String> = listOf(
    "Europe/Istanbul",
    "Europe/London",
    "America/New_York",
    "Asia/Tokyo"
)

val worldCities: List<WorldCity> = listOf(
    // İlk 18 mevcut şehir (IANA bölge kimlikleri ve adları birebir korunur)
    WorldCity("İstanbul", "Türkiye", "Europe/Istanbul", 41.0f, 29.0f),
    WorldCity("Londra", "Birleşik Krallık", "Europe/London", 51.5f, -0.1f),
    WorldCity("New York", "ABD", "America/New_York", 40.7f, -74.0f),
    WorldCity("Los Angeles", "ABD", "America/Los_Angeles", 34.0f, -118.2f),
    WorldCity("Paris", "Fransa", "Europe/Paris", 48.9f, 2.3f),
    WorldCity("Berlin", "Almanya", "Europe/Berlin", 52.5f, 13.4f),
    WorldCity("Tokyo", "Japonya", "Asia/Tokyo", 35.7f, 139.7f),
    WorldCity("Sidney", "Avustralya", "Australia/Sydney", -33.9f, 151.2f),
    WorldCity("Yeni Delhi", "Hindistan", "Asia/Kolkata", 28.6f, 77.2f),
    WorldCity("Katmandu", "Nepal", "Asia/Kathmandu", 27.7f, 85.3f),
    WorldCity("Adelaide", "Avustralya", "Australia/Adelaide", -34.9f, 138.6f),
    WorldCity("Tahran", "İran", "Asia/Tehran", 35.7f, 51.4f),
    WorldCity("Dubai", "BAE", "Asia/Dubai", 25.2f, 55.3f),
    WorldCity("Kahire", "Mısır", "Africa/Cairo", 30.0f, 31.2f),
    WorldCity("São Paulo", "Brezilya", "America/Sao_Paulo", -23.5f, -46.6f),
    WorldCity("Toronto", "Kanada", "America/Toronto", 43.7f, -79.4f),
    WorldCity("Auckland", "Yeni Zelanda", "Pacific/Auckland", -36.8f, 174.8f),
    WorldCity("Moskova", "Rusya", "Europe/Moscow", 55.8f, 37.6f),
    // Ek dünya şehirleri (çevrimdışı A-Z seçici için)
    WorldCity("Acapulco", "Meksika", "America/Mexico_City", 16.9f, -99.9f),
    WorldCity("Amsterdam", "Hollanda", "Europe/Amsterdam", 52.4f, 4.9f),
    WorldCity("Atina", "Yunanistan", "Europe/Athens", 38.0f, 23.7f),
    WorldCity("Bakü", "Azerbaycan", "Asia/Baku", 40.4f, 49.9f),
    WorldCity("Bangkok", "Tayland", "Asia/Bangkok", 13.8f, 100.5f),
    WorldCity("Buenos Aires", "Arjantin", "America/Argentina/Buenos_Aires", -34.6f, -58.4f),
    WorldCity("Cakarta", "Endonezya", "Asia/Jakarta", -6.2f, 106.8f),
    WorldCity("Dallas", "ABD", "America/Chicago", 32.8f, -96.8f),
    WorldCity("Doha", "Katar", "Asia/Qatar", 25.3f, 51.5f),
    WorldCity("Dublin", "İrlanda", "Europe/Dublin", 53.3f, -6.3f),
    WorldCity("Hong Kong", "Çin", "Asia/Hong_Kong", 22.3f, 114.2f),
    WorldCity("Honolulu", "ABD", "Pacific/Honolulu", 21.3f, -157.8f),
    WorldCity("Johannesburg", "Güney Afrika", "Africa/Johannesburg", -26.2f, 28.0f),
    WorldCity("Juneau", "ABD", "America/Juneau", 58.3f, -134.4f),
    WorldCity("Kazablanka", "Fas", "Africa/Casablanca", 33.6f, -7.6f),
    WorldCity("Lagos", "Nijerya", "Africa/Lagos", 6.5f, 3.4f),
    WorldCity("Lizbon", "Portekiz", "Europe/Lisbon", 38.7f, -9.1f),
    WorldCity("Madrid", "İspanya", "Europe/Madrid", 40.4f, -3.7f),
    WorldCity("Nairobi", "Kenya", "Africa/Nairobi", -1.3f, 36.8f),
    WorldCity("Pekin", "Çin", "Asia/Shanghai", 39.9f, 116.4f),
    WorldCity("Reykjavik", "İzlanda", "Atlantic/Reykjavik", 64.1f, -21.9f),
    WorldCity("Riyad", "Suudi Arabistan", "Asia/Riyadh", 24.7f, 46.7f),
    WorldCity("Roma", "İtalya", "Europe/Rome", 41.9f, 12.5f),
    WorldCity("Seul", "Güney Kore", "Asia/Seoul", 37.6f, 127.0f),
    WorldCity("Singapur", "Singapur", "Asia/Singapore", 1.3f, 103.8f),
    WorldCity("Stockholm", "İsveç", "Europe/Stockholm", 59.3f, 18.1f),
    WorldCity("Vancouver", "Kanada", "America/Vancouver", 49.3f, -123.1f),
    WorldCity("Varşova", "Polonya", "Europe/Warsaw", 52.2f, 21.0f),
    WorldCity("Viyana", "Avusturya", "Europe/Vienna", 48.2f, 16.4f),
    WorldCity("Zürih", "İsviçre", "Europe/Zurich", 47.4f, 8.5f)
).distinctBy { it.zone }

fun parseSavedCities(raw: String?, catalog: List<WorldCity> = worldCities): List<WorldCity> {
    if (raw == null) {
        return defaultCityZones.mapNotNull { zone -> catalog.find { it.zone == zone } }
    }
    if (raw.isEmpty()) return emptyList()
    return raw.split('|')
        .mapNotNull { zone -> catalog.find { it.zone == zone } }
        .distinctBy { it.zone }
}

fun serializeCities(cities: List<WorldCity>): String = cities.joinToString("|") { it.zone }

fun moveCity(cities: List<WorldCity>, fromIndex: Int, toIndex: Int): List<WorldCity> {
    if (fromIndex !in cities.indices || toIndex !in cities.indices || fromIndex == toIndex) return cities
    val mutable = cities.toMutableList()
    val item = mutable.removeAt(fromIndex)
    mutable.add(toIndex, item)
    return mutable
}

fun removeCity(cities: List<WorldCity>, zone: String): List<WorldCity> =
    cities.filterNot { it.zone == zone }

private val turkishLocale: Locale = Locale.forLanguageTag("tr-TR")
private val combiningMarksRegex = Regex("\\p{Mn}+")
private val whitespaceRegex = Regex("\\s+")

internal fun normalizeSearchText(input: String): String {
    if (input.isBlank()) return ""
    val folded = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                'ı', 'İ', 'I' -> append('i')
                '_' -> append(' ')
                else -> append(ch)
            }
        }
    }
    val decomposed = Normalizer.normalize(folded, Normalizer.Form.NFD)
    val withoutMarks = combiningMarksRegex.replace(decomposed, "")
    return whitespaceRegex.replace(withoutMarks.lowercase(Locale.ROOT).trim(), " ")
}

fun filterAndGroupCities(
    catalog: List<WorldCity>,
    selectedZones: Set<String>,
    query: String
): Map<Char, List<WorldCity>> {
    val normalizedQuery = normalizeSearchText(query)
    val collator = Collator.getInstance(turkishLocale)
    val filtered = catalog
        .filter { city ->
            city.zone !in selectedZones && (
                normalizedQuery.isEmpty() ||
                    normalizeSearchText(city.name).contains(normalizedQuery) ||
                    normalizeSearchText(city.country).contains(normalizedQuery) ||
                    normalizeSearchText(city.zone).contains(normalizedQuery)
                )
        }
        .sortedWith { a, b -> collator.compare(a.name, b.name) }

    val grouped = LinkedHashMap<Char, MutableList<WorldCity>>()
    for (city in filtered) {
        val header = city.name.first().toString().uppercase(turkishLocale).first()
        grouped.getOrPut(header) { mutableListOf() }.add(city)
    }
    return grouped
}

data class SolarPosition(
    val declinationDeg: Double,
    val subsolarLongitudeDeg: Double
)

fun solarPositionAt(instant: Instant): SolarPosition {
    val utc = instant.atZone(ZoneOffset.UTC)
    val daysInYear = if (utc.toLocalDate().isLeapYear) 366.0 else 365.0
    val utcHours = utc.hour + utc.minute / 60.0 + utc.second / 3600.0
    val gamma = 2.0 * PI / daysInYear * (utc.dayOfYear - 1 + (utcHours - 12.0) / 24.0)

    val eqTime = 229.18 * (
        0.000075 +
            0.001868 * cos(gamma) -
            0.032077 * sin(gamma) -
            0.014615 * cos(2.0 * gamma) -
            0.040849 * sin(2.0 * gamma)
        )
    val declRad = 0.006918 -
        0.399912 * cos(gamma) +
        0.070257 * sin(gamma) -
        0.006758 * cos(2.0 * gamma) +
        0.000907 * sin(2.0 * gamma) -
        0.002697 * cos(3.0 * gamma) +
        0.00148 * sin(3.0 * gamma)

    val rawLon = (12.0 - utcHours) * 15.0 - eqTime * 0.25
    val subsolarLon = normalizeLongitude(rawLon)
    return SolarPosition(Math.toDegrees(declRad), subsolarLon)
}

fun terminatorLatitudeDeg(longitudeDeg: Double, solar: SolarPosition): Double {
    val declRad = Math.toRadians(solar.declinationDeg)
    val lonDiffRad = Math.toRadians(longitudeDeg - solar.subsolarLongitudeDeg)
    val tanDecl = tan(declRad)
    if (abs(tanDecl) < 1e-4) {
        return if (cos(lonDiffRad) >= 0.0) 89.9 else -89.9
    }
    val latRad = atan(-cos(lonDiffRad) / tanDecl)
    return Math.toDegrees(latRad).coerceIn(-89.9, 89.9)
}

fun isSunlitAt(latitudeDeg: Double, longitudeDeg: Double, solar: SolarPosition): Boolean {
    val latRad = Math.toRadians(latitudeDeg)
    val declRad = Math.toRadians(solar.declinationDeg)
    val lonDiffRad = Math.toRadians(longitudeDeg - solar.subsolarLongitudeDeg)
    val sinElevation = sin(latRad) * sin(declRad) + cos(latRad) * cos(declRad) * cos(lonDiffRad)
    return sinElevation > 0.0
}

data class SunTimes(val sunrise: String?, val sunset: String?)

fun sunTimesFor(
    instant: Instant,
    zone: ZoneId,
    latitudeDeg: Double,
    longitudeDeg: Double
): SunTimes {
    val local = instant.atZone(zone)
    val localDate = local.toLocalDate()
    val daysInYear = if (localDate.isLeapYear) 366.0 else 365.0
    val gamma = 2.0 * PI / daysInYear * (localDate.dayOfYear - 1)

    val eqTime = 229.18 * (
        0.000075 +
            0.001868 * cos(gamma) -
            0.032077 * sin(gamma) -
            0.014615 * cos(2.0 * gamma) -
            0.040849 * sin(2.0 * gamma)
        )
    val declRad = 0.006918 -
        0.399912 * cos(gamma) +
        0.070257 * sin(gamma) -
        0.006758 * cos(2.0 * gamma) +
        0.000907 * sin(2.0 * gamma) -
        0.002697 * cos(3.0 * gamma) +
        0.00148 * sin(3.0 * gamma)

    val latRad = Math.toRadians(latitudeDeg)
    val zenithRad = Math.toRadians(90.833)
    val cosHa = (cos(zenithRad) / (cos(latRad) * cos(declRad))) - tan(latRad) * tan(declRad)
    if (cosHa > 1.0 || cosHa < -1.0 || cosHa.isNaN()) {
        return SunTimes(null, null)
    }

    val haDeg = Math.toDegrees(acos(cosHa))
    val offsetMinutes = local.offset.totalSeconds / 60.0
    val sunriseMinutes = 720.0 - 4.0 * (longitudeDeg + haDeg) - eqTime + offsetMinutes
    val sunsetMinutes = 720.0 - 4.0 * (longitudeDeg - haDeg) - eqTime + offsetMinutes
    return SunTimes(formatMinutesOfDay(sunriseMinutes), formatMinutesOfDay(sunsetMinutes))
}

data class WorldCityClockState(
    val time: String,
    val hour: Int,
    val minute: Int,
    val second: Int,
    val dayDifference: Int,
    val offsetLabel: String,
    val dayAndOffsetLabel: String,
    val sunrise: String,
    val sunset: String,
    val isDaytime: Boolean
)

fun formatDayLabel(dayDifference: Int): String = when (dayDifference) {
    -1 -> "Dün"
    0 -> "Bugün"
    1 -> "Yarın"
    else -> "$dayDifference gün"
}

fun formatOffsetLabel(offsetSecondsDiff: Int): String {
    if (offsetSecondsDiff == 0) return "+0 sa"
    val sign = if (offsetSecondsDiff > 0) "+" else "-"
    val totalMinutes = abs(offsetSecondsDiff) / 60
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        minutes == 0 -> "$sign$hours sa"
        hours == 0 -> "$sign$minutes dk"
        else -> "$sign$hours sa $minutes dk"
    }
}

fun cityClockStateAt(
    instant: Instant,
    city: WorldCity,
    referenceZone: ZoneId
): WorldCityClockState {
    val zone = ZoneId.of(city.zone)
    val local = instant.atZone(zone)
    val reference = instant.atZone(referenceZone)
    val reading = clockAt(instant, zone, referenceZone)
    val offsetDiffSeconds = local.offset.totalSeconds - reference.offset.totalSeconds
    val offsetLabel = formatOffsetLabel(offsetDiffSeconds)
    val dayLabel = formatDayLabel(reading.dayDifference)
    val sunTimes = sunTimesFor(instant, zone, city.latitude.toDouble(), city.longitude.toDouble())
    val solar = solarPositionAt(instant)
    val isDay = isSunlitAt(city.latitude.toDouble(), city.longitude.toDouble(), solar)

    return WorldCityClockState(
        time = reading.time,
        hour = local.hour,
        minute = local.minute,
        second = local.second,
        dayDifference = reading.dayDifference,
        offsetLabel = offsetLabel,
        dayAndOffsetLabel = "$dayLabel, $offsetLabel",
        sunrise = sunTimes.sunrise ?: "—",
        sunset = sunTimes.sunset ?: "—",
        isDaytime = isDay
    )
}

const val DEFAULT_PIN_LABEL_WIDTH_DP = 112f
const val DEFAULT_PIN_LABEL_HEIGHT_DP = 28f
private const val PIN_LABEL_MARGIN_DP = 4f
private const val PIN_LABEL_GAP_DP = 8f
private const val PIN_LABEL_ROW_STEP_DP = 32f
private const val PIN_LABEL_COLLISION_PAD_X_DP = 4f
private const val PIN_LABEL_COLLISION_PAD_Y_DP = 2f
private const val PIN_LABEL_MAX_VERTICAL_DRIFT_DP = 72f

enum class LabelSide { RIGHT, LEFT }

data class CityPinPlacement(
    val city: WorldCity,
    val xFraction: Float,
    val yFraction: Float,
    val labelSide: LabelSide,
    val yOffsetDp: Float,
    val labelLeftDp: Float = 0f,
    val labelTopDp: Float = 0f,
    val labelWidthDp: Float = DEFAULT_PIN_LABEL_WIDTH_DP,
    val labelHeightDp: Float = DEFAULT_PIN_LABEL_HEIGHT_DP,
    val showLabel: Boolean = true
)

private data class LabelBox(val left: Float, val top: Float, val right: Float, val bottom: Float)

fun projectGeo(longitude: Float, latitude: Float): Pair<Float, Float> {
    val x = ((longitude - WorldMapGeometry.MIN_LON) / (WorldMapGeometry.MAX_LON - WorldMapGeometry.MIN_LON))
        .coerceIn(0f, 1f)
    val y = ((WorldMapGeometry.MAX_LAT - latitude) / (WorldMapGeometry.MAX_LAT - WorldMapGeometry.MIN_LAT))
        .coerceIn(0f, 1f)
    return x to y
}

fun computePinPlacements(
    cities: List<WorldCity>,
    mapWidthDp: Float = 960f,
    mapHeightDp: Float = 360f
): List<CityPinPlacement> {
    val projected = cities.map { city ->
        val (x, y) = projectGeo(city.longitude, city.latitude)
        Triple(city, x, y)
    }
    if (mapWidthDp <= 0f || mapHeightDp <= 0f) {
        return projected.map { (city, x, y) ->
            CityPinPlacement(
                city = city,
                xFraction = x,
                yFraction = y,
                labelSide = if (x > 0.78f) LabelSide.LEFT else LabelSide.RIGHT,
                yOffsetDp = 0f,
                labelLeftDp = 0f,
                labelTopDp = 0f,
                labelWidthDp = 0f,
                labelHeightDp = DEFAULT_PIN_LABEL_HEIGHT_DP,
                showLabel = false
            )
        }
    }

    val usableWidth = (mapWidthDp - 2f * PIN_LABEL_MARGIN_DP).coerceAtLeast(0f)
    val usableHeight = (mapHeightDp - 2f * PIN_LABEL_MARGIN_DP).coerceAtLeast(0f)
    val labelWidth = minOf(DEFAULT_PIN_LABEL_WIDTH_DP, usableWidth)
    val labelHeight = DEFAULT_PIN_LABEL_HEIGHT_DP
    val canShowAny = labelWidth >= 44f && usableHeight >= labelHeight
    val minLeft = PIN_LABEL_MARGIN_DP
    val maxLeft = (mapWidthDp - PIN_LABEL_MARGIN_DP - labelWidth).coerceAtLeast(minLeft)
    val minTop = PIN_LABEL_MARGIN_DP
    val maxTop = (mapHeightDp - PIN_LABEL_MARGIN_DP - labelHeight).coerceAtLeast(minTop)
    val rowOffsets = listOf(
        0f,
        -PIN_LABEL_ROW_STEP_DP,
        PIN_LABEL_ROW_STEP_DP,
        -2f * PIN_LABEL_ROW_STEP_DP,
        2f * PIN_LABEL_ROW_STEP_DP
    )

    val occupiedBoxes = mutableListOf<LabelBox>()
    val placed = mutableListOf<CityPinPlacement>()

    for ((city, x, y) in projected) {
        val pinX = x * mapWidthDp
        val pinY = y * mapHeightDp
        val rightFits = pinX + PIN_LABEL_GAP_DP + labelWidth <= mapWidthDp - PIN_LABEL_MARGIN_DP
        val leftFits = pinX - PIN_LABEL_GAP_DP - labelWidth >= PIN_LABEL_MARGIN_DP
        val rightNeighbor = projected.any { (other, ox, oy) ->
            other.zone != city.zone && ox > x && (ox - x) < 0.14f && abs(oy - y) < 0.09f
        }
        val preferredSide = when {
            !rightFits && leftFits -> LabelSide.LEFT
            !leftFits && rightFits -> LabelSide.RIGHT
            x > 0.78f || rightNeighbor -> LabelSide.LEFT
            else -> LabelSide.RIGHT
        }
        val alternateSide = if (preferredSide == LabelSide.LEFT) LabelSide.RIGHT else LabelSide.LEFT
        val sides = listOf(preferredSide, alternateSide)

        var chosen: CityPinPlacement? = null
        if (canShowAny) {
            search@ for (dy in rowOffsets) {
                for (side in sides) {
                    val rawLeft = if (side == LabelSide.LEFT) {
                        pinX - labelWidth - PIN_LABEL_GAP_DP
                    } else {
                        pinX + PIN_LABEL_GAP_DP
                    }
                    val clampedLeft = rawLeft.coerceIn(minLeft, maxLeft)
                    val clampedTop = (pinY - labelHeight / 2f + dy).coerceIn(minTop, maxTop)
                    val centerY = clampedTop + labelHeight / 2f
                    if (abs(centerY - pinY) > PIN_LABEL_MAX_VERTICAL_DRIFT_DP) continue

                    val candidateBox = LabelBox(
                        left = clampedLeft,
                        top = clampedTop,
                        right = clampedLeft + labelWidth,
                        bottom = clampedTop + labelHeight
                    )
                    val overlaps = occupiedBoxes.any { box ->
                        candidateBox.left < box.right + PIN_LABEL_COLLISION_PAD_X_DP &&
                            candidateBox.right + PIN_LABEL_COLLISION_PAD_X_DP > box.left &&
                            candidateBox.top < box.bottom + PIN_LABEL_COLLISION_PAD_Y_DP &&
                            candidateBox.bottom + PIN_LABEL_COLLISION_PAD_Y_DP > box.top
                    }
                    if (!overlaps) {
                        occupiedBoxes.add(candidateBox)
                        chosen = CityPinPlacement(
                            city = city,
                            xFraction = x,
                            yFraction = y,
                            labelSide = side,
                            yOffsetDp = centerY - pinY,
                            labelLeftDp = clampedLeft,
                            labelTopDp = clampedTop,
                            labelWidthDp = labelWidth,
                            labelHeightDp = labelHeight,
                            showLabel = true
                        )
                        break@search
                    }
                }
            }
        }

        if (chosen != null) {
            placed.add(chosen)
        } else {
            val fallbackLeft = (if (preferredSide == LabelSide.LEFT) {
                pinX - labelWidth - PIN_LABEL_GAP_DP
            } else {
                pinX + PIN_LABEL_GAP_DP
            }).coerceIn(minLeft, maxLeft)
            val fallbackTop = (pinY - labelHeight / 2f).coerceIn(minTop, maxTop)
            placed.add(
                CityPinPlacement(
                    city = city,
                    xFraction = x,
                    yFraction = y,
                    labelSide = preferredSide,
                    yOffsetDp = 0f,
                    labelLeftDp = fallbackLeft,
                    labelTopDp = fallbackTop,
                    labelWidthDp = labelWidth,
                    labelHeightDp = labelHeight,
                    showLabel = false
                )
            )
        }
    }
    return placed
}

private fun normalizeLongitude(lonDeg: Double): Double {
    var lon = ((lonDeg + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
    if (lon == -180.0) lon = 180.0
    return lon
}

private fun formatMinutesOfDay(minutes: Double): String {
    val rounded = ((minutes.roundToInt() % 1440) + 1440) % 1440
    val hh = rounded / 60
    val mm = rounded % 60
    return String.format(Locale.ROOT, "%02d:%02d", hh, mm)
}
