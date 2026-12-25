package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FeatureTourCatalog
import com.example.data.local.FeatureTourTargetScreen
import com.example.data.local.MosqueBackgroundCatalog
import com.example.data.local.MosqueBackgroundRepository
import com.example.data.local.MosqueCatalog
import com.example.data.local.MosqueCity
import com.example.data.local.MosqueEntry
import com.example.data.local.MosquePhoto
import com.example.data.local.MosquePhotoPeriod
import com.example.data.local.entity.PrayerDayEntity
import com.example.data.worker.MosqueBackgroundPrefetchScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MosqueBackgroundsTest {

    private fun sampleDay(
        fajr: String = "05:30",
        sunrise: String = "07:00",
        dhuhr: String = "13:00",
        asr: String = "16:00",
        maghrib: String = "18:30",
        isha: String = "20:00"
    ) = PrayerDayEntity(
        date = "2026-06-15",
        fajr = fajr,
        sunrise = sunrise,
        dhuhr = dhuhr,
        asr = asr,
        maghrib = maghrib,
        isha = isha,
        city = "İstanbul",
        district = "Fatih"
    )

    @Test
    fun assetJson_parsesSixCitiesAnd98Photos() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val catalog = MosqueBackgroundRepository.loadAssetCatalog(context)

        assertEquals(1, catalog.version)
        assertEquals(6, catalog.cities.size)
        assertEquals(98, catalog.totalPhotoCount())

        val expectedKeys = setOf("ISTANBUL", "ANKARA", "EDIRNE", "BURSA", "KONYA", "IZMIR")
        assertEquals(expectedKeys, catalog.cities.map { it.key }.toSet())

        catalog.cities.forEach { city ->
            assertTrue("City ${city.name} should have mosques", city.mosques.isNotEmpty())
            city.mosques.forEach { mosque ->
                assertTrue("Mosque ${mosque.name} should have photos", mosque.photos.isNotEmpty())
                mosque.photos.forEach { photo ->
                    val fullUrl = catalog.baseUrl + photo.path
                    assertTrue(
                        "Unexpected image URL prefix: $fullUrl",
                        fullUrl.startsWith("https://upload.wikimedia.org/wikipedia/commons/thumb/")
                    )
                    val commonsUrl = MosqueBackgroundCatalog.deriveCommonsUrl(photo.path)
                    assertTrue(
                        "Unexpected commons URL: $commonsUrl",
                        commonsUrl.startsWith("https://commons.wikimedia.org/wiki/File:")
                    )
                    assertFalse("Commons URL must not be empty file name", commonsUrl.endsWith("File:"))
                }
            }
        }
    }

    @Test
    fun normalizeCityKey_convertsTurkishCharactersToAsciiUppercase() {
        assertEquals("ISTANBUL", MosqueBackgroundCatalog.normalizeCityKey("İSTANBUL"))
        assertEquals("ISTANBUL", MosqueBackgroundCatalog.normalizeCityKey("istanbul"))
        assertEquals("IZMIR", MosqueBackgroundCatalog.normalizeCityKey("İZMİR"))
        assertEquals("IZMIR", MosqueBackgroundCatalog.normalizeCityKey("izmir"))
        assertEquals("SANLIURFA", MosqueBackgroundCatalog.normalizeCityKey("Şanlıurfa"))
        assertEquals("CANKAYA", MosqueBackgroundCatalog.normalizeCityKey("Çankaya"))
        assertEquals("KONYA", MosqueBackgroundCatalog.normalizeCityKey("Konya"))
        assertEquals("MUGLA", MosqueBackgroundCatalog.normalizeCityKey("Muğla"))
        assertEquals("USAK", MosqueBackgroundCatalog.normalizeCityKey("Uşak"))
    }

    @Test
    fun resolvePeriod_mapsEveryDiyanetIntervalCorrectly() {
        val day = sampleDay()

        // imsak öncesi: night
        assertEquals(MosquePhotoPeriod.NIGHT, MosqueBackgroundCatalog.resolvePeriod(LocalTime.of(0, 0), day))
        assertEquals(MosquePhotoPeriod.NIGHT, MosqueBackgroundCatalog.resolvePeriod(LocalTime.of(5, 29), day))
        // imsak..gunes: dawn
        assertEquals(MosquePhotoPeriod.DAWN, MosqueBackgroundCatalog.resolvePeriod(LocalTime.of(5, 30), day))
        assertEquals(MosquePhotoPeriod.DAWN, MosqueBackgroundCatalog.resolvePeriod(LocalTime.of(6, 59), day))
        // gunes..(aksam - 45 dk): day
        assertEquals(MosquePhotoPeriod.DAY, MosqueBackgroundCatalog.resolvePeriod(LocalTime.of(7, 0), day))
        assertEquals(MosquePhotoPeriod.DAY, MosqueBackgroundCatalog.resolvePeriod(LocalTime.of(13, 0), day))
        assertEquals(MosquePhotoPeriod.DAY, MosqueBackgroundCatalog.resolvePeriod(LocalTime.of(16, 0), day))
        assertEquals(MosquePhotoPeriod.DAY, MosqueBackgroundCatalog.resolvePeriod(LocalTime.of(17, 44), day))
        // (aksam - 45 dk)..aksam ve aksam..(aksam + 40 dk): sunset
        assertEquals(MosquePhotoPeriod.SUNSET, MosqueBackgroundCatalog.resolvePeriod(LocalTime.of(17, 45), day))
        assertEquals(MosquePhotoPeriod.SUNSET, MosqueBackgroundCatalog.resolvePeriod(LocalTime.of(18, 29), day))
        assertEquals(MosquePhotoPeriod.SUNSET, MosqueBackgroundCatalog.resolvePeriod(LocalTime.of(18, 30), day))
        assertEquals(MosquePhotoPeriod.SUNSET, MosqueBackgroundCatalog.resolvePeriod(LocalTime.of(19, 9), day))
        // sonra..yatsi ve yatsi..imsak: night
        assertEquals(MosquePhotoPeriod.NIGHT, MosqueBackgroundCatalog.resolvePeriod(LocalTime.of(19, 10), day))
        assertEquals(MosquePhotoPeriod.NIGHT, MosqueBackgroundCatalog.resolvePeriod(LocalTime.of(20, 0), day))
        assertEquals(MosquePhotoPeriod.NIGHT, MosqueBackgroundCatalog.resolvePeriod(LocalTime.of(23, 59), day))

        // yatsi aksam+40dk'dan erkense yatsi ile sınırlandırılmalı
        val shortEvening = sampleDay(maghrib = "18:30", isha = "18:55")
        assertEquals(MosquePhotoPeriod.SUNSET, MosqueBackgroundCatalog.resolvePeriod(LocalTime.of(18, 54), shortEvening))
        assertEquals(MosquePhotoPeriod.NIGHT, MosqueBackgroundCatalog.resolvePeriod(LocalTime.of(18, 55), shortEvening))
    }

    @Test
    fun dailyRotation_isDeterministicAndRotatesMosquesAndPhotos() {
        val synthetic = MosqueCatalog(
            version = 1,
            baseUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/",
            cities = listOf(
                MosqueCity(
                    key = "TEST",
                    name = "TestŞehir",
                    mosques = listOf(
                        MosqueEntry(
                            id = "m1",
                            name = "Cami Bir",
                            photos = listOf(
                                MosquePhoto(MosquePhotoPeriod.DAY, "a/ab/m1_a.jpg/1280px-m1_a.jpg", "Yazar1", "CC BY 4.0"),
                                MosquePhoto(MosquePhotoPeriod.DAY, "a/ab/m1_b.jpg/1280px-m1_b.jpg", "Yazar1", "CC BY 4.0")
                            )
                        ),
                        MosqueEntry(
                            id = "m2",
                            name = "Cami İki",
                            photos = listOf(
                                MosquePhoto(MosquePhotoPeriod.DAY, "c/cd/m2_a.jpg/1280px-m2_a.jpg", "Yazar2", "CC0")
                            )
                        )
                    )
                )
            )
        )

        val d0First = MosqueBackgroundCatalog.resolveBackgroundForEpochDay(synthetic, "TestŞehir", MosquePhotoPeriod.DAY, 0L)
        val d0Second = MosqueBackgroundCatalog.resolveBackgroundForEpochDay(synthetic, "TestŞehir", MosquePhotoPeriod.DAY, 0L)
        val d1 = MosqueBackgroundCatalog.resolveBackgroundForEpochDay(synthetic, "TestŞehir", MosquePhotoPeriod.DAY, 1L)
        val d2 = MosqueBackgroundCatalog.resolveBackgroundForEpochDay(synthetic, "TestŞehir", MosquePhotoPeriod.DAY, 2L)

        assertNotNull(d0First)
        assertEquals(d0First, d0Second)
        assertEquals("m1", d0First?.mosqueId)
        assertTrue(d0First?.imageUrl?.contains("m1_a.jpg") == true)
        assertFalse(d0First?.showCityInLabel ?: true)

        assertEquals("m2", d1?.mosqueId)
        assertEquals("m1", d2?.mosqueId)
        assertTrue("Cycle 1 should pick second photo for m1", d2?.imageUrl?.contains("m1_b.jpg") == true)
        assertNotEquals(d0First?.imageUrl, d2?.imageUrl)

        // Eşleşmeyen şehir -> Türkiye havuzu, şehir adı etikette gösterilmeli
        val unknown = MosqueBackgroundCatalog.resolveBackgroundForEpochDay(synthetic, "TRABZON", MosquePhotoPeriod.DAY, 0L)
        assertNotNull(unknown)
        assertTrue(unknown?.showCityInLabel == true)
        assertTrue(unknown?.attributionLabel?.contains("TestŞehir") == true)
    }

    @Test
    fun fallbackChain_followsExactOrderAndFlagsFallback() {
        assertEquals(
            listOf(MosquePhotoPeriod.DAWN, MosquePhotoPeriod.NIGHT, MosquePhotoPeriod.SUNSET, MosquePhotoPeriod.DAY),
            MosqueBackgroundCatalog.fallbackChain(MosquePhotoPeriod.DAWN)
        )
        assertEquals(
            listOf(MosquePhotoPeriod.SUNSET, MosquePhotoPeriod.NIGHT, MosquePhotoPeriod.DAY),
            MosqueBackgroundCatalog.fallbackChain(MosquePhotoPeriod.SUNSET)
        )
        assertEquals(
            listOf(MosquePhotoPeriod.NIGHT, MosquePhotoPeriod.SUNSET, MosquePhotoPeriod.DAY),
            MosqueBackgroundCatalog.fallbackChain(MosquePhotoPeriod.NIGHT)
        )
        assertEquals(
            listOf(MosquePhotoPeriod.DAY, MosquePhotoPeriod.SUNSET),
            MosqueBackgroundCatalog.fallbackChain(MosquePhotoPeriod.DAY)
        )

        val noDawnCatalog = MosqueCatalog(
            version = 1,
            baseUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/",
            cities = listOf(
                MosqueCity(
                    key = "SAMPLE",
                    name = "Örnek",
                    mosques = listOf(
                        MosqueEntry(
                            id = "only_night_day",
                            name = "Örnek Camii",
                            photos = listOf(
                                MosquePhoto(MosquePhotoPeriod.DAY, "1/11/day.jpg/1280px-day.jpg", "A", "CC0"),
                                MosquePhoto(MosquePhotoPeriod.NIGHT, "2/22/night.jpg/1280px-night.jpg", "B", "CC0")
                            )
                        )
                    )
                )
            )
        )

        val resolvedDawn = MosqueBackgroundCatalog.resolveBackgroundForEpochDay(
            noDawnCatalog, "Örnek", MosquePhotoPeriod.DAWN, 10L
        )
        assertNotNull(resolvedDawn)
        assertEquals(MosquePhotoPeriod.DAWN, resolvedDawn?.requestedPeriod)
        assertEquals(MosquePhotoPeriod.NIGHT, resolvedDawn?.actualPeriod)
        assertTrue(resolvedDawn?.usedFallbackPeriod == true)

        // Gerçek asset JSON: İZMİR için dawn yok, fallback devrede olmalı
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val realCatalog = MosqueBackgroundRepository.loadAssetCatalog(context)
        val izmirDawn = MosqueBackgroundCatalog.resolveBackground(realCatalog, "İZMİR", MosquePhotoPeriod.DAWN, LocalDate.of(2026, 6, 15))
        assertNotNull(izmirDawn)
        assertTrue(izmirDawn?.usedFallbackPeriod == true)
        assertNotEquals(MosquePhotoPeriod.DAWN, izmirDawn?.actualPeriod)
    }

    @Test
    fun deriveCommonsUrl_extractsThirdPathSegment() {
        val path = "1/12/Exterior_of_Sultan_Ahmed_I_Mosque_in_Istanbul%2C_Turkey_002.jpg/1280px-Exterior_of_Sultan_Ahmed_I_Mosque_in_Istanbul%2C_Turkey_002.jpg"
        assertEquals(
            "https://commons.wikimedia.org/wiki/File:Exterior_of_Sultan_Ahmed_I_Mosque_in_Istanbul%2C_Turkey_002.jpg",
            MosqueBackgroundCatalog.deriveCommonsUrl(path)
        )
    }

    @Test
    fun dailyPrefetch_returnsDeduplicatedUrlsOnlyForToday() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val catalog = MosqueBackgroundRepository.loadAssetCatalog(context)
        val items = MosqueBackgroundCatalog.resolveDailyPrefetchItems(
            catalog = catalog,
            selectedCityName = "İSTANBUL",
            date = LocalDate.of(2026, 6, 15)
        )
        assertTrue(items.isNotEmpty())
        assertTrue(items.size <= 4)
        assertEquals(items.size, items.map { it.imageUrl }.toSet().size)
    }

    @Test
    fun featureTourCatalog_v108IncludesMosqueHeroEntry() {
        val entries = FeatureTourCatalog.entriesForUpgrade(
            lastSeenVersionCode = 107,
            currentVersionCode = 108,
            isFreshInstall = false
        )
        val entry = entries.firstOrNull { it.id == "mosque_hero_background_v108" }
        assertNotNull(entry)
        assertEquals(FeatureTourTargetScreen.HOME, entry?.targetScreen)
        assertEquals(FeatureTourCatalog.ANCHOR_HERO_COUNTDOWN_CARD, entry?.targetKey)
    }

    @Test
    fun prefetchScheduler_computesDelayUntilNext3Am() {
        val before3 = LocalDateTime.of(2026, 6, 15, 1, 30)
        assertEquals(90L, MosqueBackgroundPrefetchScheduler.computeInitialDelayMinutes(before3))

        val after3 = LocalDateTime.of(2026, 6, 15, 10, 0)
        assertEquals(17L * 60L, MosqueBackgroundPrefetchScheduler.computeInitialDelayMinutes(after3))
    }
}
