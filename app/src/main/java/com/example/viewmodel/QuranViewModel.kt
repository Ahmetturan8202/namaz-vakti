package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.QuranCatalog
import com.example.data.local.QuranPdfPageMapper
import com.example.data.local.QuranPdfRepository
import com.example.data.local.QuranReadingTracker
import com.example.data.local.QuranSurah
import com.example.data.local.QuranTextDownloadState
import com.example.data.local.QuranTextRepository
import com.example.data.local.entity.QuranBookmarkEntity
import com.example.data.local.entity.QuranLastReadEntity
import com.example.ui.kuran.QuranTextFontOption
import com.example.ui.kuran.QuranTextPageUiState
import com.example.widget.KuranWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class QuranReaderMode(val id: String) {
    MUSHAF("mushaf"),
    TEXT("text")
}

enum class QuranPageTurnEffect(val id: String, val label: String) {
    CURL("curl", "Kıvrılma"),
    SLIDE("slide", "Kaydırma")
}

data class QuranCurlBitmaps(
    val current: Bitmap? = null,
    val next: Bitmap? = null,
    val prev: Bitmap? = null,
    val renderedForPage: Int = -1,
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

class QuranViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val quranDao = db.quranDao()
    private val prefs = application.getSharedPreferences("quran_prefs", Context.MODE_PRIVATE)
    val pdfRepository: QuranPdfRepository = QuranPdfRepository.getInstance(application)
    private val textRepository = QuranTextRepository(quranDao)

    companion object {
        const val PREF_KEY_LAST_PAGE = "last_read_page"
        const val PREF_KEY_LAST_SURAH = "last_read_surah"
        const val PREF_KEY_LAST_JUZ = "last_read_juz"
        const val PREF_KEY_READER_MODE = "reader_mode"
        const val PREF_KEY_PAGE_TURN_EFFECT = "page_turn_effect"
        const val PREF_KEY_TURN_SOUND = "page_turn_sound_enabled"
        const val PREF_KEY_TEXT_FONT_SIZE = "text_font_size_sp"
        const val PREF_KEY_TEXT_LINE_HEIGHT = "text_line_height"
        const val PREF_KEY_TEXT_FONT_FAMILY = "text_font_family"
        const val PREF_KEY_NIGHT_MODE = "night_mode"
        const val PREF_KEY_HIFZ_COLORS = "hifz_colors"
    }

    private val initialStoredPage = QuranPdfPageMapper.normalizeSavedPage(
        prefs.getInt(PREF_KEY_LAST_PAGE, 0)
    )

    private val _currentPage = MutableStateFlow(initialStoredPage)
    val currentPage: StateFlow<Int> = _currentPage.asStateFlow()

    private val _currentSurah = MutableStateFlow(QuranCatalog.getSurahForPage(initialStoredPage))
    val currentSurah: StateFlow<QuranSurah> = _currentSurah.asStateFlow()

    private val _currentJuz = MutableStateFlow(QuranCatalog.getJuzForPage(initialStoredPage))
    val currentJuz: StateFlow<Int> = _currentJuz.asStateFlow()

    private val _isCurrentPageBookmarked = MutableStateFlow(false)
    val isCurrentPageBookmarked: StateFlow<Boolean> = _isCurrentPageBookmarked.asStateFlow()

    private val _isInitialLoaded = MutableStateFlow(false)
    val isInitialLoaded: StateFlow<Boolean> = _isInitialLoaded.asStateFlow()

    // Okuma modu ve görünüm ayarları
    private val _readerMode = MutableStateFlow(
        if (prefs.getString(PREF_KEY_READER_MODE, QuranReaderMode.MUSHAF.id) == QuranReaderMode.TEXT.id) {
            QuranReaderMode.TEXT
        } else {
            QuranReaderMode.MUSHAF
        }
    )
    val readerMode: StateFlow<QuranReaderMode> = _readerMode.asStateFlow()

    private val _pageTurnEffect = MutableStateFlow(
        if (prefs.getString(PREF_KEY_PAGE_TURN_EFFECT, QuranPageTurnEffect.CURL.id) == QuranPageTurnEffect.SLIDE.id) {
            QuranPageTurnEffect.SLIDE
        } else {
            QuranPageTurnEffect.CURL
        }
    )
    val pageTurnEffect: StateFlow<QuranPageTurnEffect> = _pageTurnEffect.asStateFlow()

    private val _isTurnSoundEnabled = MutableStateFlow(
        prefs.getBoolean(PREF_KEY_TURN_SOUND, false)
    )
    val isTurnSoundEnabled: StateFlow<Boolean> = _isTurnSoundEnabled.asStateFlow()

    private val _textFontSizeSp = MutableStateFlow(
        prefs.getFloat(PREF_KEY_TEXT_FONT_SIZE, 28f).coerceIn(22f, 40f)
    )
    val textFontSizeSp: StateFlow<Float> = _textFontSizeSp.asStateFlow()

    private val _textLineHeight = MutableStateFlow(
        prefs.getFloat(PREF_KEY_TEXT_LINE_HEIGHT, 2.0f).coerceIn(1.8f, 2.2f)
    )
    val textLineHeight: StateFlow<Float> = _textLineHeight.asStateFlow()

    private val _textFontOption = MutableStateFlow(
        if (prefs.getString(PREF_KEY_TEXT_FONT_FAMILY, QuranTextFontOption.SERIF.id) == QuranTextFontOption.SANS_SERIF.id) {
            QuranTextFontOption.SANS_SERIF
        } else {
            QuranTextFontOption.SERIF
        }
    )
    val textFontOption: StateFlow<QuranTextFontOption> = _textFontOption.asStateFlow()

    private val _nightMode = MutableStateFlow(prefs.getBoolean(PREF_KEY_NIGHT_MODE, false))
    val nightMode: StateFlow<Boolean> = _nightMode.asStateFlow()

    // Hafızlık görünümü (müşabih ayetler renkli)
    private val _hifzColors = MutableStateFlow(
        prefs.getBoolean(PREF_KEY_HIFZ_COLORS, true).also { pdfRepository.hifzColorsEnabled = it }
    )
    val hifzColors: StateFlow<Boolean> = _hifzColors.asStateFlow()

    // PDF sayfa render durumu (sürükleme sırasında yeniden çizim yapmadan hazır bitmap)
    private val _curlBitmaps = MutableStateFlow(QuranCurlBitmaps())
    val curlBitmaps: StateFlow<QuranCurlBitmaps> = _curlBitmaps.asStateFlow()

    private var activeRenderWidthPx: Int = 1440
    private var bitmapLoadJob: Job? = null

    // Okunaklı metin modu sayfa durumları
    private val _textPageStates = MutableStateFlow<Map<Int, QuranTextPageUiState>>(emptyMap())
    val textPageStates: StateFlow<Map<Int, QuranTextPageUiState>> = _textPageStates.asStateFlow()

    val cachedTextPagesCount: StateFlow<Int> = textRepository.cachedPagesCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val textDownloadState: StateFlow<QuranTextDownloadState> = textRepository.downloadState

    private var fullDownloadJob: Job? = null
    private var hasOpenedInitialPage: Boolean = false

    val bookmarks: StateFlow<List<QuranBookmarkEntity>> = quranDao.getAllBookmarksFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        loadInitialLastRead()
        // PDF'i ilk açılışta arka planda filesDir'e hazırla
        viewModelScope.launch {
            pdfRepository.ensureInitialized()
        }
        viewModelScope.launch {
            com.example.data.backup.BackupManager.restoreRevision
                .drop(1)
                .collect {
                    reloadFromPreferences()
                }
        }
    }

    fun getInitialPage(): Int = _currentPage.value

    fun reloadFromPreferences() {
        val restoredMode = if (prefs.getString(PREF_KEY_READER_MODE, QuranReaderMode.MUSHAF.id) == QuranReaderMode.TEXT.id) {
            QuranReaderMode.TEXT
        } else {
            QuranReaderMode.MUSHAF
        }
        _readerMode.value = restoredMode
        _pageTurnEffect.value = if (prefs.getString(PREF_KEY_PAGE_TURN_EFFECT, QuranPageTurnEffect.CURL.id) == QuranPageTurnEffect.SLIDE.id) {
            QuranPageTurnEffect.SLIDE
        } else {
            QuranPageTurnEffect.CURL
        }
        _isTurnSoundEnabled.value = prefs.getBoolean(PREF_KEY_TURN_SOUND, false)
        _textFontSizeSp.value = prefs.getFloat(PREF_KEY_TEXT_FONT_SIZE, 28f).coerceIn(22f, 40f)
        _textLineHeight.value = prefs.getFloat(PREF_KEY_TEXT_LINE_HEIGHT, 2.0f).coerceIn(1.8f, 2.2f)
        _textFontOption.value = if (prefs.getString(PREF_KEY_TEXT_FONT_FAMILY, QuranTextFontOption.SERIF.id) == QuranTextFontOption.SANS_SERIF.id) {
            QuranTextFontOption.SANS_SERIF
        } else {
            QuranTextFontOption.SERIF
        }
        _nightMode.value = prefs.getBoolean(PREF_KEY_NIGHT_MODE, false)
        val restoredHifz = prefs.getBoolean(PREF_KEY_HIFZ_COLORS, true)
        pdfRepository.hifzColorsEnabled = restoredHifz
        _hifzColors.value = restoredHifz

        val prefPage = QuranPdfPageMapper.normalizeSavedPage(prefs.getInt(PREF_KEY_LAST_PAGE, 0))
        viewModelScope.launch {
            val roomLast = withContext(Dispatchers.IO) {
                quranDao.getLastReadDirect()
            }
            val safePage = if (roomLast != null && roomLast.pageNumber in QuranPdfPageMapper.MIN_MUSHAF_PAGE..QuranCatalog.TOTAL_PAGES) {
                QuranPdfPageMapper.normalizeSavedPage(roomLast.pageNumber)
            } else {
                prefPage
            }
            _currentPage.value = safePage
            _currentSurah.value = QuranCatalog.getSurahForPage(safePage)
            _currentJuz.value = QuranCatalog.getJuzForPage(safePage)
            checkBookmarkStatus(safePage)
        }
    }

    private fun loadInitialLastRead() {
        viewModelScope.launch {
            val roomLast = withContext(Dispatchers.IO) {
                quranDao.getLastReadDirect()
            }
            if (roomLast != null && roomLast.pageNumber in QuranPdfPageMapper.MIN_MUSHAF_PAGE..QuranCatalog.TOTAL_PAGES) {
                val safePage = QuranPdfPageMapper.normalizeSavedPage(roomLast.pageNumber)
                _currentPage.value = safePage
                _currentSurah.value = QuranCatalog.getSurahForPage(safePage)
                _currentJuz.value = QuranCatalog.getJuzForPage(safePage)
            }
            checkBookmarkStatus(_currentPage.value)
            _isInitialLoaded.value = true
        }
    }

    fun onPageChanged(page: Int) {
        val clamped = QuranPdfPageMapper.normalizeSavedPage(page)
        val previousPage = _currentPage.value
        if (previousPage == clamped && _isInitialLoaded.value && hasOpenedInitialPage) return

        val shouldRecordDailyRead = hasOpenedInitialPage && clamped != previousPage
        hasOpenedInitialPage = true

        _currentPage.value = clamped
        val surah = QuranCatalog.getSurahForPage(clamped)
        _currentSurah.value = surah
        val juz = QuranCatalog.getJuzForPage(clamped)
        _currentJuz.value = juz

        checkBookmarkStatus(clamped)

        // Yeni sayfanın PDF bitmap'lerini hemen hazırla
        if (_readerMode.value == QuranReaderMode.MUSHAF) {
            refreshCurlBitmaps(clamped, activeRenderWidthPx, _nightMode.value)
        } else {
            ensureTextPageLoaded(clamped)
        }

        viewModelScope.launch(Dispatchers.IO) {
            prefs.edit()
                .putInt(PREF_KEY_LAST_PAGE, clamped)
                .putString(PREF_KEY_LAST_SURAH, surah.nameTr)
                .putInt(PREF_KEY_LAST_JUZ, juz)
                .apply()

            if (shouldRecordDailyRead) {
                QuranReadingTracker.recordPageChanged(getApplication(), clamped)
            }

            quranDao.saveLastRead(
                QuranLastReadEntity(
                    id = 1,
                    pageNumber = clamped,
                    surahName = surah.nameTr,
                    juzNumber = juz,
                    updatedAt = System.currentTimeMillis()
                )
            )

            try {
                KuranWidgetProvider.updateAllWidgets(getApplication())
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Ekran genişliğinin 2 katı çözünürlükle mevcut, sonraki ve önceki sayfaları hazırlar.
     * Ardından ±2 sayfa ön yükleme (prefetch) başlatır.
     */
    fun refreshCurlBitmaps(
        mushafPage: Int = _currentPage.value,
        targetWidthPx: Int = activeRenderWidthPx,
        nightMode: Boolean = _nightMode.value
    ) {
        val safePage = QuranPdfPageMapper.normalizeSavedPage(mushafPage)
        val clampedWidth = pdfRepository.normalizeWidth(targetWidthPx)
        activeRenderWidthPx = clampedWidth

        // Önce önbellekte olanları anında UI'a ver (sıfır bekleme / 60fps geçiş)
        val cachedCur = pdfRepository.getCachedPage(safePage, clampedWidth, nightMode)
        val cachedNext = if (safePage < QuranCatalog.TOTAL_PAGES) {
            pdfRepository.getCachedPage(safePage + 1, clampedWidth, nightMode)
        } else null
        val cachedPrev = if (safePage > QuranPdfPageMapper.MIN_MUSHAF_PAGE) {
            pdfRepository.getCachedPage(safePage - 1, clampedWidth, nightMode)
        } else null

        _curlBitmaps.value = QuranCurlBitmaps(
            current = cachedCur ?: _curlBitmaps.value.current.takeIf { _curlBitmaps.value.renderedForPage == safePage },
            next = cachedNext,
            prev = cachedPrev,
            renderedForPage = safePage,
            isLoading = cachedCur == null,
            errorMessage = null
        )

        bitmapLoadJob?.cancel()
        bitmapLoadJob = viewModelScope.launch {
            val initResult = pdfRepository.ensureInitialized()
            if (initResult.isFailure) {
                _curlBitmaps.value = _curlBitmaps.value.copy(
                    isLoading = false,
                    errorMessage = "Kur'an PDF dosyası açılamadı."
                )
                return@launch
            }

            val cur = cachedCur ?: pdfRepository.renderPage(safePage, clampedWidth, nightMode)
            val next = if (safePage < QuranCatalog.TOTAL_PAGES) {
                cachedNext ?: pdfRepository.renderPage(safePage + 1, clampedWidth, nightMode)
            } else null
            val prev = if (safePage > QuranPdfPageMapper.MIN_MUSHAF_PAGE) {
                cachedPrev ?: pdfRepository.renderPage(safePage - 1, clampedWidth, nightMode)
            } else null

            _curlBitmaps.value = QuranCurlBitmaps(
                current = cur,
                next = next,
                prev = prev,
                renderedForPage = safePage,
                isLoading = false,
                errorMessage = if (cur == null) "Sayfa $safePage oluşturulamadı." else null
            )

            // ±2 sayfa ön yükleme
            pdfRepository.prefetchAround(safePage, clampedWidth, nightMode)
        }
    }

    fun setReaderMode(mode: QuranReaderMode) {
        _readerMode.value = mode
        prefs.edit().putString(PREF_KEY_READER_MODE, mode.id).apply()
        if (mode == QuranReaderMode.MUSHAF) {
            refreshCurlBitmaps(_currentPage.value, activeRenderWidthPx, _nightMode.value)
        } else {
            ensureTextPageLoaded(_currentPage.value)
        }
    }

    fun setPageTurnEffect(effect: QuranPageTurnEffect) {
        _pageTurnEffect.value = effect
        prefs.edit().putString(PREF_KEY_PAGE_TURN_EFFECT, effect.id).apply()
    }

    fun setTurnSoundEnabled(enabled: Boolean) {
        _isTurnSoundEnabled.value = enabled
        prefs.edit().putBoolean(PREF_KEY_TURN_SOUND, enabled).apply()
    }

    fun setTextFontSize(sizeSp: Float) {
        val clamped = sizeSp.coerceIn(22f, 40f)
        _textFontSizeSp.value = clamped
        prefs.edit().putFloat(PREF_KEY_TEXT_FONT_SIZE, clamped).apply()
    }

    fun setTextLineHeight(multiplier: Float) {
        val clamped = multiplier.coerceIn(1.8f, 2.2f)
        _textLineHeight.value = clamped
        prefs.edit().putFloat(PREF_KEY_TEXT_LINE_HEIGHT, clamped).apply()
    }

    fun setTextFontOption(option: QuranTextFontOption) {
        _textFontOption.value = option
        prefs.edit().putString(PREF_KEY_TEXT_FONT_FAMILY, option.id).apply()
    }

    fun setNightMode(enabled: Boolean) {
        if (_nightMode.value == enabled) return
        _nightMode.value = enabled
        prefs.edit().putBoolean(PREF_KEY_NIGHT_MODE, enabled).apply()
        if (_readerMode.value == QuranReaderMode.MUSHAF) {
            refreshCurlBitmaps(_currentPage.value, activeRenderWidthPx, enabled)
        }
    }

    fun setHifzColors(enabled: Boolean) {
        if (_hifzColors.value == enabled) return
        pdfRepository.hifzColorsEnabled = enabled
        _hifzColors.value = enabled
        prefs.edit().putBoolean(PREF_KEY_HIFZ_COLORS, enabled).apply()
        if (_readerMode.value == QuranReaderMode.MUSHAF) {
            refreshCurlBitmaps(_currentPage.value, activeRenderWidthPx, _nightMode.value)
        }
    }

    fun ensureTextPageLoaded(mushafPage: Int, forceRetry: Boolean = false) {
        val safePage = QuranPdfPageMapper.normalizeSavedPage(mushafPage)
        val existing = _textPageStates.value[safePage]
        if (!forceRetry && (existing is QuranTextPageUiState.Success || existing is QuranTextPageUiState.Loading)) {
            return
        }

        _textPageStates.value = _textPageStates.value + (safePage to QuranTextPageUiState.Loading)
        viewModelScope.launch {
            val result = textRepository.getPageAyahs(safePage)
            val newState = result.fold(
                onSuccess = { QuranTextPageUiState.Success(it) },
                onFailure = {
                    QuranTextPageUiState.Error(
                        it.localizedMessage ?: "İnternet bağlantısı kurulamadı."
                    )
                }
            )
            _textPageStates.value = _textPageStates.value + (safePage to newState)
        }
    }

    fun downloadAllTextPages() {
        if (fullDownloadJob?.isActive == true) return
        fullDownloadJob = viewModelScope.launch {
            textRepository.downloadAllPages()
        }
    }

    fun cancelTextDownload() {
        fullDownloadJob?.cancel()
        fullDownloadJob = null
    }

    fun dismissDownloadError() {
        textRepository.resetDownloadError()
    }

    private fun checkBookmarkStatus(page: Int) {
        viewModelScope.launch {
            val exists = withContext(Dispatchers.IO) {
                quranDao.isBookmarkedDirect(page)
            }
            _isCurrentPageBookmarked.value = exists
        }
    }

    fun toggleBookmark(page: Int, note: String = "") {
        val clamped = QuranPdfPageMapper.normalizeSavedPage(page)
        viewModelScope.launch(Dispatchers.IO) {
            val exists = quranDao.isBookmarkedDirect(clamped)
            if (exists) {
                quranDao.deleteBookmarkByPage(clamped)
                _isCurrentPageBookmarked.value = false
            } else {
                val surah = QuranCatalog.getSurahForPage(clamped)
                val juz = QuranCatalog.getJuzForPage(clamped)
                quranDao.insertBookmark(
                    QuranBookmarkEntity(
                        pageNumber = clamped,
                        surahName = surah.nameTr,
                        juzNumber = juz,
                        note = note,
                        createdAt = System.currentTimeMillis()
                    )
                )
                _isCurrentPageBookmarked.value = true
            }
        }
    }

    fun deleteBookmark(bookmark: QuranBookmarkEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            quranDao.deleteBookmark(bookmark)
            if (bookmark.pageNumber == _currentPage.value) {
                _isCurrentPageBookmarked.value = false
            }
        }
    }
}
