package dev.matepad.saat.world

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldClockTest {
    @Test fun `sehir saati yerel gun farkini gosterir`() {
        val result = clockAt(Instant.parse("2026-01-01T23:30:00Z"), ZoneId.of("Europe/Istanbul"), ZoneId.of("America/New_York"))
        assertEquals("02:30", result.time)
        assertEquals(1, result.dayDifference)
    }

    @Test fun `kayitli sehirler varsayilan bos ve sira koruyarak yuklenir`() {
        val defaults = parseSavedCities(null)
        assertEquals(defaultCityZones, defaults.map { it.zone })

        val empty = parseSavedCities("")
        assertTrue(empty.isEmpty())

        val raw = serializeCities(listOf(worldCities[6], worldCities[1], worldCities[0])) + "|Invalid/Zone|Asia/Tokyo"
        val restored = parseSavedCities(raw)
        assertEquals(listOf("Asia/Tokyo", "Europe/London", "Europe/Istanbul"), restored.map { it.zone })
    }

    @Test fun `duzenleme modunda sira degistirme ve silme calisir`() {
        val initial = parseSavedCities(null)
        val movedRight = moveCity(initial, 0, 1)
        assertEquals(listOf("Europe/London", "Europe/Istanbul", "America/New_York", "Asia/Tokyo"), movedRight.map { it.zone })

        val unchanged = moveCity(initial, 0, -1)
        assertEquals(initial, unchanged)

        val removed = removeCity(movedRight, "America/New_York")
        assertEquals(listOf("Europe/London", "Europe/Istanbul", "Asia/Tokyo"), removed.map { it.zone })
    }

    @Test fun `sehir secici turkce arama ve A-Z gruplama yapar`() {
        val selected = setOf("Europe/London")
        val allGrouped = filterAndGroupCities(worldCities, selected, "")
        assertFalse(allGrouped.values.flatten().any { it.zone == "Europe/London" })
        assertTrue(allGrouped.containsKey('İ'))

        val byZone = filterAndGroupCities(worldCities, emptySet(), "kathmandu")
        assertEquals(listOf("Katmandu"), byZone.values.flatten().map { it.name })

        val byTurkish = filterAndGroupCities(worldCities, emptySet(), "ist")
        assertTrue(byTurkish.values.flatten().any { it.zone == "Europe/Istanbul" })

        val noMatch = filterAndGroupCities(worldCities, emptySet(), "zzzzz")
        assertTrue(noMatch.isEmpty())
    }

    @Test fun `saat farki etiketi tam ve kusuratli dilimleri bicimlendirir`() {
        assertEquals("+0 sa", formatOffsetLabel(0))
        assertEquals("-3 sa", formatOffsetLabel(-3 * 3600))
        assertEquals("+6 sa", formatOffsetLabel(6 * 3600))
        assertEquals("+2 sa 30 dk", formatOffsetLabel(2 * 3600 + 30 * 60))
        assertEquals("+2 sa 45 dk", formatOffsetLabel(2 * 3600 + 45 * 60))
        assertEquals("-30 dk", formatOffsetLabel(-30 * 60))
    }

    @Test fun `gunes konumu ve gece gunduz siniri astronomik olarak tutarlidir`() {
        val juneNoonUtc = Instant.parse("2026-06-21T12:00:00Z")
        val summerSolar = solarPositionAt(juneNoonUtc)
        assertTrue("Yaz gundonumunde deklinasyon +22..+24 olmali", summerSolar.declinationDeg in 22.0..24.0)
        assertTrue("12:00 UTC'de alt-gunes boylami 0 civarinda olmali", summerSolar.subsolarLongitudeDeg in -5.0..5.0)
        assertTrue(isSunlitAt(51.5, -0.1, summerSolar)) // Londra ogle vakti gunduz
        assertFalse(isSunlitAt(35.7, 139.7, summerSolar)) // Tokyo 21:00 gece

        val winterSolar = solarPositionAt(Instant.parse("2026-12-21T12:00:00Z"))
        assertTrue("Kis gundonumunde deklinasyon -24..-22 olmali", winterSolar.declinationDeg in -24.0..-22.0)

        val equinoxSolar = solarPositionAt(Instant.parse("2026-03-20T12:00:00Z"))
        for (lon in -180..180 step 15) {
            val latSummer = terminatorLatitudeDeg(lon.toDouble(), summerSolar)
            val latEquinox = terminatorLatitudeDeg(lon.toDouble(), equinoxSolar)
            assertTrue(latSummer in -90.0..90.0)
            assertTrue(latEquinox in -90.0..90.0)
        }
    }

    @Test fun `gun dogumu ve gun batimi makul saatler ve kutup durumu uretir`() {
        val springEquinox = Instant.parse("2026-03-21T09:00:00Z")
        val istanbulSun = sunTimesFor(springEquinox, ZoneId.of("Europe/Istanbul"), 41.0, 29.0)
        assertNotNull(istanbulSun.sunrise)
        assertNotNull(istanbulSun.sunset)
        assertTrue("Istanbul ekinoks gun dogumu 07:xx civari olmali: ${istanbulSun.sunrise}", istanbulSun.sunrise!!.startsWith("07:"))
        assertTrue("Istanbul ekinoks gun batimi 19:xx civari olmali: ${istanbulSun.sunset}", istanbulSun.sunset!!.startsWith("19:"))

        val polarWinter = sunTimesFor(Instant.parse("2026-12-21T12:00:00Z"), ZoneId.of("UTC"), 80.0, 0.0)
        assertNull(polarWinter.sunrise)
        assertNull(polarWinter.sunset)
    }

    @Test fun `sehir kart durumu analog saat ve metin alanlarini uretir`() {
        val instant = Instant.parse("2026-06-21T12:15:30Z")
        val london = worldCities.first { it.zone == "Europe/London" }
        val state = cityClockStateAt(instant, london, ZoneId.of("Europe/Istanbul"))
        assertEquals("13:15", state.time)
        assertEquals(13, state.hour)
        assertEquals(15, state.minute)
        assertEquals(30, state.second)
        assertEquals("Bugün, -2 sa", state.dayAndOffsetLabel)
        assertTrue(state.isDaytime)
        assertFalse(state.sunrise == "—")
        assertFalse(state.sunset == "—")
    }

    @Test fun `harita geometrisi ve pin yerlesimi gecerli sinirlardadir`() {
        assertTrue(WorldMapGeometry.landmasses.size >= 20)
        WorldMapGeometry.landmasses.forEach { polygon ->
            assertTrue(polygon.size >= 3)
            polygon.forEach { (lon, lat) ->
                assertTrue(lon in -180f..180f)
                assertTrue(lat in -90f..90f)
            }
        }

        val defaults = parseSavedCities(null)
        val placements = computePinPlacements(defaults)
        assertEquals(defaults.size, placements.size)
        placements.forEach {
            assertTrue(it.xFraction in 0f..1f)
            assertTrue(it.yFraction in 0f..1f)
        }
        val tokyoPlacement = placements.first { it.city.zone == "Asia/Tokyo" }
        assertEquals(LabelSide.LEFT, tokyoPlacement.labelSide)
    }

    @Test fun `sehir aramasi aksansiz turkce harfleri ve iana alt cizgisini destekler`() {
        val iceland = filterAndGroupCities(worldCities, emptySet(), "IZLANDA").values.flatten()
        assertTrue("IZLANDA -> Reykjavik bulunmali", iceland.any { it.zone == "Atlantic/Reykjavik" })

        val turkey = filterAndGroupCities(worldCities, emptySet(), "TURKIYE").values.flatten()
        assertTrue("TURKIYE -> Istanbul bulunmali", turkey.any { it.zone == "Europe/Istanbul" })

        val zurich = filterAndGroupCities(worldCities, emptySet(), "ZURIH").values.flatten()
        assertTrue("ZURIH -> Zurih bulunmali", zurich.any { it.zone == "Europe/Zurich" })

        val warsaw = filterAndGroupCities(worldCities, emptySet(), "VARSOVA").values.flatten()
        assertTrue("VARSOVA -> Varsova bulunmali", warsaw.any { it.zone == "Europe/Warsaw" })

        val saoPaulo = filterAndGroupCities(worldCities, emptySet(), "Sao Paulo").values.flatten()
        assertTrue("Sao Paulo -> America/Sao_Paulo bulunmali", saoPaulo.any { it.zone == "America/Sao_Paulo" })

        val mexicoCity = filterAndGroupCities(worldCities, emptySet(), "mexico city").values.flatten()
        assertTrue("mexico city -> America/Mexico_City bulunmali", mexicoCity.any { it.zone == "America/Mexico_City" })
    }

    @Test fun `yogun kume ve bes sehir pin etiketleri sinir icinde ve cakismasizdir`() {
        fun assertNoOverlapAndInBounds(placements: List<CityPinPlacement>, mapWidth: Float, mapHeight: Float) {
            val visible = placements.filter { it.showLabel }
            for (i in visible.indices) {
                val a = visible[i]
                assertTrue("Sol sinir asilmamali (${a.city.name}): ${a.labelLeftDp}", a.labelLeftDp >= 0f)
                assertTrue("Sag sinir asilmamali (${a.city.name}): ${a.labelLeftDp + a.labelWidthDp} > $mapWidth", a.labelLeftDp + a.labelWidthDp <= mapWidth)
                assertTrue("Ust sinir asilmamali (${a.city.name}): ${a.labelTopDp}", a.labelTopDp >= 0f)
                assertTrue("Alt sinir asilmamali (${a.city.name}): ${a.labelTopDp + a.labelHeightDp} > $mapHeight", a.labelTopDp + a.labelHeightDp <= mapHeight)
                for (j in i + 1 until visible.size) {
                    val b = visible[j]
                    val overlapX = a.labelLeftDp < b.labelLeftDp + b.labelWidthDp && b.labelLeftDp < a.labelLeftDp + a.labelWidthDp
                    val overlapY = a.labelTopDp < b.labelTopDp + b.labelHeightDp && b.labelTopDp < a.labelTopDp + a.labelHeightDp
                    assertFalse("Gorunur etiketler cakismamali (${a.city.name} vs ${b.city.name})", overlapX && overlapY)
                }
            }
        }

        // 5 sehir regresyonu (iPad 02:45 senaryosu)
        val fiveCities = listOf(
            "America/Chicago",
            "America/Mexico_City",
            "America/Los_Angeles",
            "America/Juneau",
            "Europe/London"
        ).map { z -> worldCities.first { it.zone == z } }
        val fivePlacements = computePinPlacements(fiveCities, mapWidthDp = 960f, mapHeightDp = 360f)
        assertEquals(5, fivePlacements.size)
        assertEquals(5, fivePlacements.count { it.showLabel })
        assertNoOverlapAndInBounds(fivePlacements, 960f, 360f)

        // 3'ten fazla yogun Avrupa kumesi (cok sirali yerlesim / kontrollu gizleme)
        val denseEurope = listOf(
            "Europe/London",
            "Europe/Paris",
            "Europe/Amsterdam",
            "Europe/Berlin",
            "Europe/Zurich",
            "Europe/Rome"
        ).map { z -> worldCities.first { it.zone == z } }
        val densePlacements = computePinPlacements(denseEurope, mapWidthDp = 960f, mapHeightDp = 360f)
        assertEquals(denseEurope.size, densePlacements.size)
        assertTrue("Yogun kumede en az 4 etiket cok sirali yerlesmeli", densePlacements.count { it.showLabel } >= 4)
        assertNoOverlapAndInBounds(densePlacements, 960f, 360f)

        // Dar olcu + kenar sehirler (Honolulu bati, Bangkok/Tokyo dogu + yogun Avrupa)
        val narrowCities = listOf(
            "Pacific/Honolulu",
            "Asia/Bangkok",
            "Asia/Tokyo",
            "Europe/London",
            "Europe/Paris",
            "Europe/Amsterdam",
            "Europe/Berlin",
            "Europe/Zurich"
        ).map { z -> worldCities.first { it.zone == z } }
        val narrowPlacements = computePinPlacements(narrowCities, mapWidthDp = 320f, mapHeightDp = 180f)
        assertEquals(narrowCities.size, narrowPlacements.size)
        assertNoOverlapAndInBounds(narrowPlacements, 320f, 180f)
        val honolulu = narrowPlacements.first { it.city.zone == "Pacific/Honolulu" }
        assertTrue("Honolulu etiketi dar olcude gorunur ve sagda olmali", honolulu.showLabel && honolulu.labelLeftDp >= 0f)
        val bangkok = narrowPlacements.first { it.city.zone == "Asia/Bangkok" }
        assertTrue("Bangkok etiketi dar olcude sag kenari asmamali", bangkok.labelLeftDp + bangkok.labelWidthDp <= 320f)
    }
}
