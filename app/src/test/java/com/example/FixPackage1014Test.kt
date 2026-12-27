package com.example

import android.app.NotificationManager
import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.media3.common.Player
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.ArabicSurahTextState
import com.example.data.local.HatimLogic
import com.example.data.local.QuranAudioCache
import com.example.data.local.QuranAudioCatalog
import com.example.data.local.QuranAudioPosition
import com.example.data.local.QuranAyahItem
import com.example.data.local.QuranCatalog
import com.example.data.local.QuranMealRepository
import com.example.data.local.QuranMealTextUtils
import com.example.data.local.QuranPdfPageMapper
import com.example.data.local.QuranRepeatMode
import com.example.data.local.entity.QuranMealEntity
import com.example.service.QuranAudioController
import com.example.service.QuranAudioPlaybackLogic
import com.example.service.QuranAudioService
import com.example.service.QuranAudioUiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FixPackage1014Test {

    private class FakeLifecycleOwner : LifecycleOwner {
        val registry: LifecycleRegistry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
    }

    // 1. QuranAudioService + QuranAudioController (playlist, mediaId, repeat, paused next/prev, Media3 notification)
    @Test
    fun fix1_playbackLogicAndService_behavesCleanly() {
        val basmalaId = QuranAudioPlaybackLogic.encodeMediaId(QuranAudioPosition(2, 0, isBasmala = true))
        assertEquals("basmala:2", basmalaId)
        assertEquals(QuranAudioPosition(2, 0, isBasmala = true), QuranAudioPlaybackLogic.parseMediaId(basmalaId))

        val ayahId = QuranAudioPlaybackLogic.encodeMediaId(QuranAudioPosition(2, 255, isBasmala = false))
        assertEquals("2:255", ayahId)
        assertEquals(QuranAudioPosition(2, 255, isBasmala = false), QuranAudioPlaybackLogic.parseMediaId(ayahId))
        assertNull(QuranAudioPlaybackLogic.parseMediaId("invalid"))

        val bakaraQueue = QuranAudioCatalog.buildSurahQueue(2, includeBasmalaIfEligible = true)
        assertEquals(0, QuranAudioPlaybackLogic.resolvePlaylistStartIndex(bakaraQueue, 2, 1))
        assertEquals(5, QuranAudioPlaybackLogic.resolvePlaylistStartIndex(bakaraQueue, 2, 5))

        val tevbeQueue = QuranAudioCatalog.buildSurahQueue(9, includeBasmalaIfEligible = true)
        assertFalse(tevbeQueue.first().isBasmala)
        assertEquals(0, QuranAudioPlaybackLogic.resolvePlaylistStartIndex(tevbeQueue, 9, 1))

        assertEquals(Player.REPEAT_MODE_OFF, QuranAudioPlaybackLogic.mapRepeatModeToExo(QuranRepeatMode.OFF))
        assertEquals(Player.REPEAT_MODE_ONE, QuranAudioPlaybackLogic.mapRepeatModeToExo(QuranRepeatMode.AYAH))
        assertEquals(Player.REPEAT_MODE_ALL, QuranAudioPlaybackLogic.mapRepeatModeToExo(QuranRepeatMode.SURAH))

        val context = ApplicationProvider.getApplicationContext<Context>()
        QuranAudioController.updateState {
            QuranAudioUiState(hasActiveSession = false, isPlaying = false, surahNumber = 1, ayahNumber = 1)
        }
        QuranAudioController.nextAyah(context)
        assertEquals(1, QuranAudioController.state.value.surahNumber)
        assertEquals(2, QuranAudioController.state.value.ayahNumber)
        assertFalse(QuranAudioController.state.value.isPlaying)

        QuranAudioController.previousAyah(context)
        assertEquals(1, QuranAudioController.state.value.ayahNumber)
        assertFalse(QuranAudioController.state.value.isPlaying)

        val serviceController = Robolectric.buildService(QuranAudioService::class.java).create()
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = nm.getNotificationChannel(QuranAudioService.CHANNEL_ID)
            assertNotNull(channel)
            assertEquals(3001, QuranAudioService.NOTIFICATION_ID)
        } finally {
            serviceController.destroy()
        }
    }

    // 2. Arapca metin sure numarasina gore korunur, sure degisince eski metin temizlenir ve hata mesaji doner
    @Test
    fun fix2_arabicSurahTextState_guardsSurahBoundaryAndClearsStaleText() {
        val fatihaLoaded = ArabicSurahTextState.loadedFor(
            surahNumber = 1,
            items = listOf(
                QuranAyahItem(numberInQuran = 1, numberInSurah = 1, surahNumber = 1, surahNameAr = "الفاتحة", text = "بِسْمِ اللَّهِ", juz = 1),
                QuranAyahItem(numberInQuran = 9, numberInSurah = 2, surahNumber = 2, surahNameAr = "البقرة", text = "SURE_2_SIZINTISI", juz = 1)
            )
        )
        assertEquals("بِسْمِ اللَّهِ", fatihaLoaded.textFor(requestedSurah = 1, ayahNumber = 1))
        assertNull(fatihaLoaded.textFor(requestedSurah = 1, ayahNumber = 2))
        assertNull(fatihaLoaded.textFor(requestedSurah = 2, ayahNumber = 1))

        val switchingToBakara = ArabicSurahTextState.loadingFor(2)
        assertTrue(switchingToBakara.isLoading)
        assertNull(switchingToBakara.textFor(1, 1))
        assertNull(switchingToBakara.textFor(2, 1))
        assertNull(switchingToBakara.errorMessage)

        val failed = ArabicSurahTextState.errorFor(2)
        assertFalse(failed.isLoading)
        assertEquals(ArabicSurahTextState.ERROR_MESSAGE_TR, failed.errorMessage)
        assertNull(failed.textFor(2, 1))
    }

    // 3. Kuyruklu sura ses indirme + iptal + depolama alani kontrolu (ses ve meal)
    @Test
    fun fix3_downloadsQueueCancelAndCheckStorage() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val reciter = QuranAudioCatalog.defaultReciter
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val mealRepo = QuranMealRepository(db.quranMealDao())

        try {
            // Meal depolama kontrolu
            assertFalse(QuranMealRepository.hasEnoughStorageForMeal(QuranMealRepository.MIN_MEAL_FREE_BYTES - 1L))
            assertTrue(QuranMealRepository.hasEnoughStorageForMeal(QuranMealRepository.MIN_MEAL_FREE_BYTES))

            var fetcherCalled = false
            val lowSpaceResult = mealRepo.downloadAndSaveFullMeal(
                context = context,
                availableBytesOverride = 1024L,
                responseBodyFetcher = {
                    fetcherCalled = true
                    ""
                }
            )
            assertTrue(lowSpaceResult.isFailure)
            assertFalse(fetcherCalled)
            assertEquals(QuranMealRepository.LOW_STORAGE_MESSAGE, QuranMealRepository.downloadState.value.errorMessage)
            mealRepo.clearError()

            // Ses yetersiz depolama kontrolu
            QuranAudioCache.freeBytesProviderOverride = { 512L }
            assertFalse(QuranAudioCache.hasEnoughStorageForSurah(context, 1))
            QuranAudioCache.enqueueSurahDownload(context, reciter, 1)
            assertEquals(QuranAudioCache.LOW_STORAGE_WARNING_TR, QuranAudioCache.downloadProgress.value?.errorMessage)
            QuranAudioCache.clearDownloadError()

            // Ses sirali FIFO kuyruk ve kuyruktan iptal testi
            QuranAudioCache.freeBytesProviderOverride = { 500L * 1024L * 1024L }
            val startedFirst = CompletableDeferred<Unit>()
            val releaseFirst = CompletableDeferred<Unit>()
            val downloadedUrls = CopyOnWriteArrayList<String>()

            QuranAudioCache.fileDownloaderOverride = { url, dest ->
                downloadedUrls.add(url)
                if (!startedFirst.isCompleted) {
                    startedFirst.complete(Unit)
                    releaseFirst.await()
                }
                dest.parentFile?.mkdirs()
                dest.writeBytes(byteArrayOf(1, 2, 3, 4))
            }

            // 114 (Nas), 113 (Felak), 112 (Ihlas) sirasiyla kuyruga ekle
            QuranAudioCache.enqueueSurahDownload(context, reciter, 114)
            withTimeout(4_000) { startedFirst.await() }

            QuranAudioCache.enqueueSurahDownload(context, reciter, 113)
            QuranAudioCache.enqueueSurahDownload(context, reciter, 112)

            // 113 ve 112 kuyrukta beklemeli
            withTimeout(4_000) {
                while (QuranAudioCache.queuedKeys.value.size < 2) {
                    kotlinx.coroutines.delay(20)
                }
            }
            val queued = QuranAudioCache.queuedKeys.value
            assertTrue(queued.contains(QuranAudioCache.surahKey(reciter.id, 113)))
            assertTrue(queued.contains(QuranAudioCache.surahKey(reciter.id, 112)))

            // Kuyruktaki 113'u iptal et; aktif 114 ve siradaki 112 etkilenmemeli
            QuranAudioCache.cancelSurahDownload(reciter.id, 113)
            withTimeout(4_000) {
                while (QuranAudioCache.queuedKeys.value.contains(QuranAudioCache.surahKey(reciter.id, 113))) {
                    kotlinx.coroutines.delay(20)
                }
            }
            assertTrue(QuranAudioCache.queuedKeys.value.contains(QuranAudioCache.surahKey(reciter.id, 112)))

            // Ilk sureyi serbest birak -> 114 ve 112 tamamlanmali, 113 indirilmemis olmali
            releaseFirst.complete(Unit)
            withTimeout(5_000) {
                while (!QuranAudioCache.isSurahDownloaded(context, reciter.id, 112)) {
                    kotlinx.coroutines.delay(20)
                }
            }
            assertTrue(QuranAudioCache.isSurahDownloaded(context, reciter.id, 114))
            assertFalse(QuranAudioCache.isSurahDownloaded(context, reciter.id, 113))
        } finally {
            QuranAudioCache.cancelAllDownloads()
            QuranAudioCache.fileDownloaderOverride = null
            QuranAudioCache.freeBytesProviderOverride = null
            QuranAudioCache.clearDownloadError()
            File(context.filesDir, "quran_audio_offline").deleteRecursively()
            mealRepo.cancelDownload()
            db.close()
        }
    }

    // 4. Meal yer imi mushaf sayfasini tum 114 sure ve Amme 581-604 dahil dogru esler
    @Test
    fun fix4_mushafPageForAyah_matchesPdfPagesAcrossAllSurahsAndAmmeJuz() {
        assertEquals(0, QuranPdfPageMapper.mushafPageForAyah(1, 1))
        assertEquals(1, QuranPdfPageMapper.mushafPageForAyah(2, 1))
        assertEquals(41, QuranPdfPageMapper.mushafPageForAyah(2, 255))
        assertEquals(581, QuranPdfPageMapper.mushafPageForAyah(78, 1))
        assertEquals(582, QuranPdfPageMapper.mushafPageForAyah(78, 31))
        assertEquals(604, QuranPdfPageMapper.mushafPageForAyah(114, 6))

        for (surah in QuranCatalog.surahs) {
            for (ayah in listOf(1, surah.versesCount)) {
                val mappedPage = QuranPdfPageMapper.mushafPageForAyah(surah.number, ayah)
                val range = QuranPdfPageMapper.ayahRangeForMushafPage(mappedPage)
                assertTrue(
                    "Sayfa $mappedPage icinde ${surah.number}:$ayah bulunamadi (aralik=${range.startSurah}:${range.startAyah}..${range.endSurah}:${range.endAyah})",
                    range.contains(surah.number, ayah)
                )
            }
        }
    }

    // 5. 20 sn okuma sayaci yalnizca RESUMED durumunda calisir ve duraklatilinca sifirlanir
    @Test
    fun fix5_awaitActiveResumedRead_countsOnlyResumedAndResetsOnPause() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val owner = FakeLifecycleOwner()
            owner.registry.currentState = Lifecycle.State.CREATED
            var completedCount = 0

            val job = launch(dispatcher) {
                HatimLogic.awaitActiveResumedRead(owner.lifecycle, requiredMillis = 20_000L) {
                    completedCount++
                }
            }
            runCurrent()

            // Ekran henuz STARTED iken 25 sn gecsede sayilmaz
            owner.registry.currentState = Lifecycle.State.STARTED
            advanceTimeBy(25_000L)
            runCurrent()
            assertEquals(0, completedCount)

            // RESUMED iken 15 sn gecsin, sonra ekran kapansin/arka plana alinsin (STARTED)
            owner.registry.currentState = Lifecycle.State.RESUMED
            runCurrent()
            advanceTimeBy(15_000L)
            runCurrent()
            assertEquals(0, completedCount)

            owner.registry.currentState = Lifecycle.State.STARTED
            runCurrent()
            advanceTimeBy(5_000L)
            runCurrent()

            // Yeniden RESUMED olunca sure sifirdan baslamali -> 10 sn gecince hala tamamlanmamis olmali
            owner.registry.currentState = Lifecycle.State.RESUMED
            runCurrent()
            advanceTimeBy(10_000L)
            runCurrent()
            assertEquals(0, completedCount)

            // Ek 10 sn kesintisiz RESUMED -> 20 sn tamamlandi
            advanceTimeBy(10_000L)
            runCurrent()
            assertEquals(1, completedCount)

            job.cancel()
        } finally {
            Dispatchers.resetMain()
        }
    }

    // 6. quran_meal uzerinde gereksiz/tekrar indeksler yok (oda semasi 16 degismedi)
    @Test
    fun fix6_roomDatabase_hasNoRedundantQuranMealIndexesAndStaysAtVersion16() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val sqlDb = db.openHelper.writableDatabase
            assertEquals(16, sqlDb.version)

            val indexNames = mutableListOf<String>()
            sqlDb.query("PRAGMA index_list('quran_meal')").use { cursor ->
                while (cursor.moveToNext()) {
                    indexNames.add(cursor.getString(cursor.getColumnIndexOrThrow("name")))
                }
            }
            assertFalse(indexNames.contains("index_quran_meal_searchText"))
            assertFalse(indexNames.contains("index_quran_meal_surahNumber"))
            assertTrue(indexNames.all { it.startsWith("sqlite_autoindex_quran_meal") })
        } finally {
            db.close()
        }
    }

    // 7. SQLite LIKE ozel karakter kacisi (% , _ , \) ve getSurahFlow aramasinin guvenligi
    @Test
    fun fix7_mealSearch_escapesLikeWildcardsProperly() = runBlocking {
        assertEquals("\\%100\\_test\\\\son", QuranMealTextUtils.escapeLikePattern("%100_test\\son"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.quranMealDao()
            val repo = QuranMealRepository(dao)

            dao.replaceAll(
                listOf(
                    QuranMealEntity(1, 1, "Rahmet ve şükür içindedir.", QuranMealTextUtils.normalizeForSearch("Rahmet ve şükür içindedir.")),
                    QuranMealEntity(1, 2, "%100 şükür_test kaydı", QuranMealTextUtils.normalizeForSearch("%100 şükür_test kaydı"))
                )
            )

            // "%" veya "_" joker olarak davranip ilgisiz satirlari eslememeli
            assertTrue(repo.search("%%").isEmpty())
            assertTrue(repo.search("__").isEmpty())

            val percentHits = repo.search("%100")
            assertEquals(1, percentHits.size)
            assertEquals(2, percentHits.first().ayahNumber)

            val underscoreHits = repo.search("sukur_test")
            assertEquals(1, underscoreHits.size)
            assertEquals(2, underscoreHits.first().ayahNumber)
        } finally {
            db.close()
        }
    }

    // 8. Responsive tablet ortalama: tum ilgili ekranlarda Box(TopCenter) + widthIn -> fillMaxSize dogrulamasi
    @Test
    fun fix8_screenSourceLayouts_placeWidthInBeforeFillMaxSizeInsideCenteredContainers() {
        val checkedFiles = listOf(
            "HomeScreen.kt",
            "DiscoverScreen.kt",
            "SettingsScreen.kt",
            "HatimPlanScreen.kt",
            "DayTimelineScreen.kt",
            "ExtraCitiesScreen.kt",
            "QuranMealScreen.kt",
            "QuranAudioScreen.kt",
            "QuranDuasScreen.kt",
            "QiblaScreen.kt",
            "ZikirmatikScreen.kt",
            "KazaNamaziScreen.kt",
            "EsmaulHusnaScreen.kt",
            "PrayerStatsScreen.kt"
        )
        val projectDir = File(System.getProperty("user.dir") ?: ".")
        val screensDir = if (File(projectDir, "app/src/main/java/com/example/ui/screens").exists()) {
            File(projectDir, "app/src/main/java/com/example/ui/screens")
        } else {
            File(projectDir, "src/main/java/com/example/ui/screens")
        }
        assertTrue("Screens klasoru bulunamadi: ${screensDir.absolutePath}", screensDir.exists())

        for (name in checkedFiles) {
            val content = File(screensDir, name).readText()
            assertTrue("$name TopCenter ortalama icermiyor", content.contains("Alignment.TopCenter"))
            assertFalse(
                "$name icinde fillMaxSize() widthIn'den once yazilmis",
                Regex("""\.fillMaxSize\(\)\s*(?:\.[a-zA-Z]+\([^)]*\)\s*)*\.widthIn\(""").containsMatchIn(content)
            )
        }
    }
}
