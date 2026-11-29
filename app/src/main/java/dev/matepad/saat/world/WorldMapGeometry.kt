package dev.matepad.saat.world

/**
 * Özgün, çevrimdışı stilize dünya kara parçaları koordinat seti (boylam, enlem — derece).
 * Bu proje için sıfırdan hazırlanmış basitleştirilmiş coğrafi taslak verisidir;
 * herhangi bir üçüncü taraf veya tescilli harita varlığı içermez.
 * Coğrafi navigasyon amacı taşımaz.
 */
internal object WorldMapGeometry {
    const val MIN_LON = -180f
    const val MAX_LON = 180f
    const val MAX_LAT = 83f
    const val MIN_LAT = -58f

    val landmasses: List<List<Pair<Float, Float>>> = listOf(
        // Kuzey ve Orta Amerika
        listOf(
            -168f to 65.5f, -162f to 70f, -152f to 71f, -138f to 69.5f, -124f to 70f,
            -110f to 68.5f, -95f to 68f, -84f to 66f, -90f to 62f, -94f to 58f,
            -88f to 54f, -80f to 52f, -77f to 58f, -72f to 61f, -65f to 59f,
            -56f to 52f, -53f to 47f, -60f to 46f, -66f to 44f, -70f to 42f,
            -75f to 36f, -81f to 31f, -80f to 25f, -82.5f to 27f, -84f to 30f,
            -90f to 29.5f, -97f to 26f, -96f to 19f, -91f to 18.5f, -87f to 21.5f,
            -88.5f to 16f, -83.5f to 15f, -83f to 10f, -78f to 8.5f, -80f to 7.5f,
            -85f to 10f, -92f to 14.5f, -104f to 19f, -109f to 24f, -112f to 31f,
            -114f to 28f, -110f to 23f, -112f to 24.5f, -117f to 32.5f, -122.5f to 37.5f,
            -124.5f to 42f, -124.5f to 48f, -130f to 54f, -137f to 59f, -148f to 61f,
            -155f to 58f, -163f to 55f, -166f to 60f
        ),
        // Kanada Arktik Adaları (Baffin)
        listOf(
            -84f to 73f, -72f to 72f, -62f to 66f, -66f to 62f, -76f to 64f, -82f to 69f
        ),
        // Kanada Arktik Adaları (Victoria)
        listOf(
            -118f to 72f, -105f to 73.5f, -101f to 69.5f, -114f to 68.5f
        ),
        // Kanada Arktik Adaları (Ellesmere)
        listOf(
            -88f to 81f, -65f to 82.5f, -74f to 76.5f, -88f to 76.5f
        ),
        // Grönland
        listOf(
            -72f to 77f, -52f to 82.5f, -24f to 82f, -16f to 76f, -22f to 70f,
            -35f to 66f, -44f to 60f, -52f to 64f, -55f to 70f, -60f to 75f
        ),
        // Küba
        listOf(
            -84.5f to 22f, -79f to 22.8f, -74.5f to 20.2f, -77.5f to 19.8f, -82.5f to 21.5f
        ),
        // Hispanyola
        listOf(
            -74f to 18.5f, -68.5f to 18.6f, -69f to 17.8f, -73.5f to 18f
        ),
        // Güney Amerika
        listOf(
            -78f to 9f, -72f to 11.5f, -62f to 10.5f, -52f to 4.5f, -49f to 0f,
            -35f to -6f, -35f to -10f, -39f to -15f, -41f to -23f, -48f to -26f,
            -53f to -34f, -58f to -38f, -65f to -43f, -68f to -52f, -67f to -55.5f,
            -73f to -53f, -75f to -46f, -72f to -36f, -70.5f to -22f, -76f to -14f,
            -81f to -5f, -80f to 1f, -77.5f to 5f
        ),
        // İzlanda
        listOf(
            -24f to 65.5f, -15f to 66.2f, -13.5f to 64.5f, -22f to 63.8f
        ),
        // Büyük Britanya
        listOf(
            -5.5f to 58.5f, -2f to 58.5f, 1.5f to 52.5f, -5.5f to 50.2f, -4.5f to 54f
        ),
        // İrlanda
        listOf(
            -9.5f to 54.5f, -6f to 54.5f, -6.5f to 52f, -10f to 52f
        ),
        // Avrasya (Avrupa + Asya ana karası)
        listOf(
            -9.5f to 37f, -9f to 43f, -2f to 43.5f, -4.5f to 48f, 2f to 51f,
            8.5f to 54f, 8.5f to 57f, 10.5f to 57.5f, 12f to 55f, 18f to 55f,
            21f to 58f, 24f to 60f, 21f to 65f, 14f to 62f, 11f to 59f,
            5f to 60f, 6f to 63f, 16f to 69f, 28f to 71f, 34f to 69f,
            42f to 66.5f, 52f to 68f, 68f to 71f, 82f to 73.5f, 104f to 77.5f,
            122f to 73f, 142f to 72f, 168f to 69f, 179.5f to 66f, 172f to 61f,
            162f to 59f, 160f to 52f, 156f to 51f, 154f to 58f, 142f to 59f,
            136f to 54f, 141f to 48f, 135f to 43f, 129f to 40f, 129f to 35f,
            126f to 35f, 125f to 39f, 120f to 40f, 122f to 37f, 121.5f to 31f,
            120f to 25f, 114f to 22f, 108f to 21f, 109f to 12f, 105f to 9f,
            101f to 13f, 103.5f to 1.5f, 100f to 5f, 98f to 16f, 92f to 21f,
            88f to 22f, 80f to 14f, 77.5f to 8f, 72.5f to 21f, 67f to 25f,
            57f to 25.5f, 50f to 30f, 56f to 24f, 60f to 22f, 52f to 16f,
            44f to 12.5f, 39f to 21f, 35f to 29f, 36f to 36f, 27f to 36.5f,
            26f to 40f, 29f to 41.5f, 38f to 41f, 41f to 43f, 36f to 46f,
            30f to 46f, 26f to 41f, 23f to 37f, 19f to 41f, 14f to 45.5f,
            18f to 40f, 15f to 38f, 12f to 42f, 9f to 44.5f, 3f to 43f,
            -1f to 37.5f, -5.5f to 36f
        ),
        // Afrika
        listOf(
            -17f to 15f, -13f to 28f, -6f to 35.5f, 10f to 37f, 12f to 33f,
            25f to 31.5f, 33f to 31f, 35f to 26f, 43f to 12f, 51f to 11.5f,
            46f to 3f, 41f to -2f, 40f to -11f, 35f to -18f, 33f to -26f,
            28f to -33f, 19f to -34.5f, 15f to -26f, 12f to -16f, 12f to -6f,
            9f to 4f, 2f to 6f, -8f to 4.5f, -15f to 11f
        ),
        // Madagaskar
        listOf(
            49f to -12f, 50.5f to -16f, 47f to -25f, 44f to -25f, 44.5f to -17f
        ),
        // Sri Lanka
        listOf(
            80f to 9.8f, 81.8f to 7.5f, 80.5f to 6f, 79.8f to 7.8f
        ),
        // Japonya (Hokkaido)
        listOf(
            141f to 45.2f, 145.5f to 43.3f, 141f to 41.8f, 140f to 43.2f
        ),
        // Japonya (Honshu + Kyushu)
        listOf(
            140.5f to 41f, 141.5f to 38f, 140.5f to 35.5f, 136f to 33.8f,
            131f to 31.2f, 129.5f to 33f, 134f to 35.5f, 138.5f to 37.5f
        ),
        // Tayvan
        listOf(
            121.5f to 25.2f, 121.8f to 22.8f, 120.5f to 22f, 120.2f to 24.2f
        ),
        // Filipinler (Luzon + Mindanao)
        listOf(
            120.5f to 18.5f, 122.5f to 17f, 124f to 13f, 121f to 13.5f, 120f to 16f
        ),
        listOf(
            123f to 9.5f, 126.5f to 9f, 125.5f to 6f, 122f to 7f
        ),
        // Sumatra
        listOf(
            95.5f to 5.5f, 100f to 2.5f, 105.5f to -5.5f, 103f to -5.5f, 97.5f to 1.5f
        ),
        // Cava
        listOf(
            106f to -6f, 114.5f to -7.8f, 114f to -8.7f, 106f to -7f
        ),
        // Borneo
        listOf(
            115f to 6.8f, 118.5f to 4.5f, 116f to -3.5f, 110f to -3f, 109.5f to 1.5f
        ),
        // Yeni Gine
        listOf(
            131f to -1.5f, 141f to -2.5f, 150f to -10f, 145f to -8.5f, 136f to -5f
        ),
        // Avustralya
        listOf(
            114f to -22f, 122f to -17f, 130f to -12f, 136.5f to -12.5f, 136f to -15.5f,
            141f to -17f, 142.5f to -11f, 146f to -18f, 153.5f to -28f, 150f to -37.5f,
            141f to -38.5f, 136f to -35f, 131f to -31.5f, 122f to -34f, 115f to -34f,
            113.5f to -26f
        ),
        // Tazmanya
        listOf(
            145f to -40.8f, 148.2f to -41.2f, 147f to -43.5f, 145.5f to -42.5f
        ),
        // Yeni Zelanda (Kuzey + Güney Adası)
        listOf(
            173f to -34.5f, 178f to -37.8f, 175.5f to -41.4f, 174f to -39f
        ),
        listOf(
            173f to -41.2f, 174f to -42.5f, 168.5f to -46.5f, 166.5f to -45.5f, 171f to -42.5f
        )
    )
}
