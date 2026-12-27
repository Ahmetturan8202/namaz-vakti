package com.example.ui.screens

import android.app.Activity
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.HatimLogic
import com.example.data.local.HatimRepository
import com.example.data.local.MusabihRepository
import com.example.data.local.QuranCatalog
import com.example.data.local.QuranPdfPageMapper
import com.example.ui.kuran.MushafPageCurlView
import com.example.ui.kuran.MusabihBottomSheet
import com.example.ui.kuran.PageCurlController
import com.example.ui.kuran.PageCurlSoundPlayer
import com.example.ui.kuran.QuranBookmarksBottomSheet
import com.example.ui.kuran.QuranIndexBottomSheet
import com.example.ui.kuran.QuranSettingsBottomSheet
import com.example.ui.kuran.QuranTextPageUiState
import com.example.ui.kuran.QuranTextPageView
import com.example.ui.theme.AppDimens
import com.example.ui.theme.LiquidGlassSurface
import com.example.ui.theme.performExpressiveTick
import com.example.viewmodel.QuranPageTurnEffect
import com.example.viewmodel.QuranReaderMode
import com.example.viewmodel.QuranViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.util.concurrent.CancellationException
import kotlin.math.roundToInt

// Reader bars use MaterialTheme.colorScheme tokens via LiquidGlassSurface

@Composable
fun KuranScreen(
    initialPage: Int = 0,
    onNavigateBack: () -> Unit,
    viewModel: QuranViewModel = viewModel()
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()

    // Ekran açıkken kapanmasın (FLAG_KEEP_SCREEN_ON)
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            view.keepScreenOn = false
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // İsteğe bağlı hafif kağıt çevirme sesi
    val soundPlayer = remember { PageCurlSoundPlayer(context) }
    DisposableEffect(Unit) {
        onDispose { soundPlayer.release() }
    }

    val currentPage by viewModel.currentPage.collectAsState()
    val currentSurah by viewModel.currentSurah.collectAsState()
    val currentJuz by viewModel.currentJuz.collectAsState()
    val isBookmarked by viewModel.isCurrentPageBookmarked.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()

    val readerMode by viewModel.readerMode.collectAsState()
    val pageTurnEffect by viewModel.pageTurnEffect.collectAsState()
    val isTurnSoundEnabled by viewModel.isTurnSoundEnabled.collectAsState()
    val nightMode by viewModel.nightMode.collectAsState()
    val hifzColors by viewModel.hifzColors.collectAsState()
    val textFontSizeSp by viewModel.textFontSizeSp.collectAsState()
    val textLineHeight by viewModel.textLineHeight.collectAsState()
    val textFontOption by viewModel.textFontOption.collectAsState()
    val curlBitmaps by viewModel.curlBitmaps.collectAsState()
    val textPageStates by viewModel.textPageStates.collectAsState()
    val cachedTextPagesCount by viewModel.cachedTextPagesCount.collectAsState()
    val textDownloadState by viewModel.textDownloadState.collectAsState()

    val totalPages = QuranCatalog.TOTAL_PAGES
    val paperBgColor = if (nightMode) Color(0xFF141210) else Color(0xFFF3ECE1)

    // Başlangıç sayfası senkronu
    val resolvedStartPage = remember {
        if (initialPage in QuranPdfPageMapper.MIN_MUSHAF_PAGE..totalPages) initialPage else viewModel.getInitialPage()
    }
    LaunchedEffect(Unit) {
        viewModel.onPageChanged(resolvedStartPage)
    }

    // Hatim Planı: yalnızca ekran açık ve ön planda (RESUMED) iken bir sayfada 20 sn kalındığında kaydet
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(currentPage, lifecycleOwner) {
        if (currentPage >= 1) {
            HatimLogic.awaitActiveResumedRead(lifecycleOwner.lifecycle) {
                HatimRepository.recordPageRead(context, currentPage)
            }
        }
    }

    // Tek doğruluk kaynağı viewModel.currentPage'dir.
    // Okuma modu veya çevirme efekti değiştiğinde Pager, o anki currentPage'den
    // initialPage alarak sıfırdan oluşturulur; ilk kompozisyondaki değer ViewModel'e geri yazılmaz.
    val usesSlidePager = readerMode == QuranReaderMode.TEXT || pageTurnEffect == QuranPageTurnEffect.SLIDE
    val slidePagerState = androidx.compose.runtime.key(readerMode, pageTurnEffect) {
        rememberPagerState(
            initialPage = currentPage.coerceIn(0, totalPages),
            pageCount = { totalPages + 1 }
        )
    }

    // ViewModel -> slidePager senkronu (fihrist, yer imi veya kaydırıcı atlaması sonrası)
    LaunchedEffect(slidePagerState, currentPage, usesSlidePager) {
        if (!usesSlidePager) return@LaunchedEffect
        val targetIndex = currentPage.coerceIn(0, totalPages)
        if (slidePagerState.currentPage != targetIndex) {
            slidePagerState.scrollToPage(targetIndex)
        }
    }

    // slidePager -> ViewModel senkronu (ilk kompozisyon emisyonunu yutarak yarış durumunu önle)
    LaunchedEffect(slidePagerState, usesSlidePager) {
        if (!usesSlidePager) return@LaunchedEffect
        snapshotFlow { slidePagerState.currentPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { pageIdx ->
                if (pageIdx != viewModel.currentPage.value) {
                    if (isTurnSoundEnabled) soundPlayer.play()
                    viewModel.onPageChanged(pageIdx)
                }
            }
    }

    val curlController = remember { PageCurlController() }

    var showControls by remember { mutableStateOf(true) }
    var showIndexSheet by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var tappedMusabih by remember { mutableStateOf<List<MusabihRepository.Region>>(emptyList()) }

    // Hafızlık görünümünde renkli bir yere dokunulduysa benzer ayetleri açar
    fun handlePageTap(page: Int, tap: Offset, width: Int, height: Int, zoom: Float, pan: Offset): Boolean {
        if (!viewModel.hifzColors.value) return false
        val point = MusabihRepository.screenToPage(
            tap.x, tap.y, width.toFloat(), height.toFloat(), zoom, pan.x, pan.y
        ) ?: return false
        val hits = MusabihRepository.regionsAt(MusabihRepository.load(context), page, point.first, point.second)
        if (hits.isEmpty()) return false
        view.performExpressiveTick()
        tappedMusabih = hits
        return true
    }

    val anySheetOpen = showSettingsSheet || showIndexSheet || showBookmarksSheet
    BackHandler(enabled = anySheetOpen) {
        when {
            showSettingsSheet -> showSettingsSheet = false
            showIndexSheet -> showIndexSheet = false
            showBookmarksSheet -> showBookmarksSheet = false
        }
    }

    PredictiveBackHandler(enabled = !anySheetOpen) { progress ->
        try {
            progress.collect { }
            onNavigateBack()
        } catch (_: CancellationException) {
        }
    }

    fun jumpToPage(page: Int) {
        val safe = page.coerceIn(0, totalPages)
        viewModel.onPageChanged(safe)
        coroutineScope.launch {
            slidePagerState.scrollToPage(safe)
        }
    }

    Scaffold(
        containerColor = paperBgColor,
        contentColor = if (nightMode) Color(0xFFF3EAD8) else Color(0xFF1F1A14)
    ) { _ ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(paperBgColor)
        ) {
            // Ekran genişliğinin 2 katı keskin PDF render hedefi
            val screenWidthPx = with(density) { maxWidth.toPx().roundToInt() }.coerceAtLeast(360)
            val targetRenderWidthPx = screenWidthPx * 2

            LaunchedEffect(targetRenderWidthPx, readerMode, nightMode) {
                if (readerMode == QuranReaderMode.MUSHAF) {
                    viewModel.refreshCurlBitmaps(currentPage, targetRenderWidthPx, nightMode)
                }
            }

            // 1. Ana İçerik Alanı
            when (readerMode) {
                QuranReaderMode.MUSHAF -> {
                    if (pageTurnEffect == QuranPageTurnEffect.CURL) {
                        MushafPageCurlView(
                            currentPage = currentPage,
                            totalPages = totalPages,
                            currentBitmap = curlBitmaps.current,
                            nextBitmap = curlBitmaps.next,
                            prevBitmap = curlBitmaps.prev,
                            nightMode = nightMode,
                            controller = curlController,
                            onPageChanged = { newPage -> viewModel.onPageChanged(newPage) },
                            onToggleControls = { showControls = !showControls },
                            onPlayTurnSound = { if (isTurnSoundEnabled) soundPlayer.play() },
                            modifier = Modifier.fillMaxSize(),
                            onPageTap = { tap, viewSize, zoom, pan ->
                                handlePageTap(currentPage, tap, viewSize.width, viewSize.height, zoom, pan)
                            }
                        )
                    } else {
                        // Düz Kaydırma (rotationY YOK) + zoomlu PDF sayfası
                        HorizontalPager(
                            state = slidePagerState,
                            reverseLayout = true,
                            beyondViewportPageCount = 1,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("quran_slide_pager")
                        ) { pageIndex ->
                            PdfSlidePageItem(
                                pageNumber = pageIndex,
                                targetWidthPx = targetRenderWidthPx,
                                nightMode = nightMode,
                                hifzColors = hifzColors,
                                viewModel = viewModel,
                                onPageTap = { tap, width, height, zoom, pan ->
                                    handlePageTap(pageIndex, tap, width, height, zoom, pan)
                                },
                                onToggleControls = { showControls = !showControls }
                            )
                        }
                    }

                    // İlk PDF açılış göstergesi
                    if (curlBitmaps.isLoading && curlBitmaps.current == null) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(38.dp)
                                )
                                Text(
                                    text = "Mushaf hazırlanıyor...",
                                    fontSize = 14.sp,
                                    color = if (nightMode) Color(0xFFD8CBB8) else Color(0xFF5A4A3A)
                                )
                            }
                        }
                    }
                    curlBitmaps.errorMessage?.let { err ->
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp)
                        ) {
                            Text(
                                text = err,
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                QuranReaderMode.TEXT -> {
                    HorizontalPager(
                        state = slidePagerState,
                        reverseLayout = true,
                        beyondViewportPageCount = 1,
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures(onTap = { showControls = !showControls })
                            }
                            .testTag("quran_text_pager")
                    ) { pageIndex ->
                        val safeMushafPage = pageIndex.coerceIn(QuranPdfPageMapper.MIN_MUSHAF_PAGE, totalPages)
                        LaunchedEffect(safeMushafPage) {
                            viewModel.ensureTextPageLoaded(safeMushafPage)
                        }
                        val uiState = textPageStates[safeMushafPage] ?: QuranTextPageUiState.Loading
                        QuranTextPageView(
                            pageNumber = safeMushafPage,
                            state = uiState,
                            fontSizeSp = textFontSizeSp,
                            lineHeightMultiplier = textLineHeight,
                            fontOption = textFontOption,
                            nightMode = nightMode,
                            onRetry = { viewModel.ensureTextPageLoaded(safeMushafPage, forceRetry = true) }
                        )
                    }
                }
            }

            // 2. Üst Yüzen Bar + Mushaf / Metin Geçişi
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(AppDimens.CardRadius),
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quran_top_floating_bar")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = onNavigateBack,
                                modifier = Modifier.testTag("quran_back_button")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Geri",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { showIndexSheet = true }
                            ) {
                                Text(
                                    text = "${currentSurah.nameTr} Suresi",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${currentJuz}. Cüz • ${QuranPdfPageMapper.printedPageLabel(currentPage)}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { showIndexSheet = true },
                                    modifier = Modifier.testTag("quran_index_button")
                                ) {
                                    Icon(
                                        Icons.Default.Search,
                                        contentDescription = "Fihrist",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.toggleBookmark(currentPage) },
                                    modifier = Modifier.testTag("quran_bookmark_toggle_button")
                                ) {
                                    Icon(
                                        imageVector = if (isBookmarked) Icons.Default.Star else Icons.Default.StarBorder,
                                        contentDescription = "Yer imi",
                                        tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { showBookmarksSheet = true },
                                    modifier = Modifier.testTag("quran_saved_bookmarks_button")
                                ) {
                                    Icon(
                                        Icons.Default.Bookmark,
                                        contentDescription = "Yer imlerim",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { showSettingsSheet = true },
                                    modifier = Modifier.testTag("quran_settings_button")
                                ) {
                                    Icon(
                                        Icons.Default.Settings,
                                        contentDescription = "Okuma ayarları",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Mushaf / Okunaklı Metin geçiş anahtarı
                    LiquidGlassSurface(
                        shape = CircleShape,
                        shadowElevation = 8.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ModeTogglePill(
                                label = "Mushaf",
                                selected = readerMode == QuranReaderMode.MUSHAF && !hifzColors,
                                onClick = {
                                    view.performExpressiveTick()
                                    viewModel.setHifzColors(false)
                                    viewModel.setReaderMode(QuranReaderMode.MUSHAF)
                                },
                                testTag = "quran_mode_mushaf"
                            )
                            ModeTogglePill(
                                label = "Hafızlık",
                                selected = readerMode == QuranReaderMode.MUSHAF && hifzColors,
                                onClick = {
                                    view.performExpressiveTick()
                                    viewModel.setHifzColors(true)
                                    viewModel.setReaderMode(QuranReaderMode.MUSHAF)
                                },
                                testTag = "quran_mode_hifz"
                            )
                            ModeTogglePill(
                                label = "Metin",
                                selected = readerMode == QuranReaderMode.TEXT,
                                onClick = {
                                    view.performExpressiveTick()
                                    viewModel.setReaderMode(QuranReaderMode.TEXT)
                                },
                                testTag = "quran_mode_text"
                            )
                        }
                    }

                    if (readerMode == QuranReaderMode.MUSHAF && hifzColors) {
                        LiquidGlassSurface(shape = CircleShape, shadowElevation = 6.dp) {
                            Text(
                                text = "Renkli yazıya dokunun, bu cüzdeki benzerlerini görün",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // 3. Alt Yüzen Bar (RTL Slider & Sayfa Atlama Butonları)
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn() + slideInVertically { it },
                exit = fadeOut() + slideOutVertically { it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                LiquidGlassSurface(
                    shape = RoundedCornerShape(AppDimens.CardRadius),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quran_bottom_floating_bar")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("$totalPages. Sayfa (Son)", fontSize = 11.5.sp, color = Color(0xFFD8CBB8))
                            Text("Fâtiha (Başlangıç)", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.primary)
                        }

                        val sliderEdgeBleedPx = with(density) { 48.dp.toPx() }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .systemGestureExclusion { coords ->
                                    Rect(
                                        left = -sliderEdgeBleedPx,
                                        top = 0f,
                                        right = coords.size.width + sliderEdgeBleedPx,
                                        bottom = coords.size.height.toFloat()
                                    )
                                }
                        ) {
                            // Sol: Sonraki sayfa (RTL)
                            IconButton(
                                onClick = {
                                    if (readerMode == QuranReaderMode.MUSHAF && pageTurnEffect == QuranPageTurnEffect.CURL) {
                                        curlController.turnNext()
                                    } else if (currentPage < totalPages) {
                                        coroutineScope.launch {
                                            slidePagerState.animateScrollToPage((currentPage + 1).coerceAtMost(totalPages))
                                        }
                                    }
                                },
                                enabled = currentPage < totalPages,
                                modifier = Modifier.testTag("quran_next_page_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Sonraki Sayfa",
                                    tint = if (currentPage < totalPages) MaterialTheme.colorScheme.primary else Color(0x55FFFBF4)
                                )
                            }

                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Slider(
                                    value = currentPage.toFloat(),
                                    onValueChange = { target ->
                                        jumpToPage(target.roundToInt())
                                    },
                                    valueRange = 0f..totalPages.toFloat(),
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 24.dp)
                                        .testTag("quran_page_slider")
                                )
                            }

                            // Sağ: Önceki sayfa (RTL)
                            IconButton(
                                onClick = {
                                    if (readerMode == QuranReaderMode.MUSHAF && pageTurnEffect == QuranPageTurnEffect.CURL) {
                                        curlController.turnPrev()
                                    } else if (currentPage > 0) {
                                        coroutineScope.launch {
                                            slidePagerState.animateScrollToPage((currentPage - 1).coerceAtLeast(0))
                                        }
                                    }
                                },
                                enabled = currentPage > 0,
                                modifier = Modifier.testTag("quran_prev_page_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Önceki Sayfa",
                                    tint = if (currentPage > 0) MaterialTheme.colorScheme.primary else Color(0x55FFFBF4)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${currentSurah.nameTr} Suresi",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = QuranPdfPageMapper.pageBadgeLabel(currentPage),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = "${currentJuz}. Cüz",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showIndexSheet) {
        QuranIndexBottomSheet(
            onDismiss = { showIndexSheet = false },
            onSelectPage = { page ->
                jumpToPage(page)
                showIndexSheet = false
            }
        )
    }

    if (showBookmarksSheet) {
        QuranBookmarksBottomSheet(
            bookmarks = bookmarks,
            onDismiss = { showBookmarksSheet = false },
            onSelectBookmark = { page ->
                jumpToPage(page)
                showBookmarksSheet = false
            },
            onDeleteBookmark = { viewModel.deleteBookmark(it) }
        )
    }

    if (tappedMusabih.isNotEmpty()) {
        MusabihBottomSheet(
            data = MusabihRepository.load(context),
            tapped = tappedMusabih,
            currentPage = currentPage,
            nightMode = nightMode,
            pdfRepository = viewModel.pdfRepository,
            onDismiss = { tappedMusabih = emptyList() },
            onOpenPage = { page ->
                tappedMusabih = emptyList()
                jumpToPage(page)
            }
        )
    }

    if (showSettingsSheet) {
        QuranSettingsBottomSheet(
            pageTurnEffect = pageTurnEffect,
            isTurnSoundEnabled = isTurnSoundEnabled,
            nightMode = nightMode,
            textFontSizeSp = textFontSizeSp,
            textLineHeight = textLineHeight,
            textFontOption = textFontOption,
            cachedTextPagesCount = cachedTextPagesCount,
            downloadState = textDownloadState,
            onDismiss = { showSettingsSheet = false },
            onEffectSelected = { viewModel.setPageTurnEffect(it) },
            onTurnSoundToggle = { viewModel.setTurnSoundEnabled(it) },
            onNightModeToggle = { viewModel.setNightMode(it) },
            onFontSizeChange = { viewModel.setTextFontSize(it) },
            onLineHeightChange = { viewModel.setTextLineHeight(it) },
            onFontOptionSelected = { viewModel.setTextFontOption(it) },
            onDownloadAllClick = { viewModel.downloadAllTextPages() },
            onCancelDownloadClick = { viewModel.cancelTextDownload() }
        )
    }
}

@Composable
private fun ModeTogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(AppDimens.ControlRadius),
        color = if (selected) accent else Color.Transparent,
        modifier = Modifier
            .heightIn(min = AppDimens.MinTouchTarget)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 20.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * Kaydırma (slide) modunda düz PDF sayfası + pinch/double-tap zoom (1x-3x).
 */
@Composable
private fun PdfSlidePageItem(
    pageNumber: Int,
    targetWidthPx: Int,
    nightMode: Boolean,
    hifzColors: Boolean,
    viewModel: QuranViewModel,
    onPageTap: (tap: Offset, width: Int, height: Int, zoom: Float, pan: Offset) -> Boolean,
    onToggleControls: () -> Unit
) {
    var bitmap by remember(pageNumber, targetWidthPx, nightMode, hifzColors) {
        mutableStateOf<Bitmap?>(viewModel.pdfRepository.getCachedPage(pageNumber, targetWidthPx, nightMode))
    }
    var zoomScale by remember(pageNumber) { mutableFloatStateOf(1f) }
    var panOffset by remember(pageNumber) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(pageNumber, targetWidthPx, nightMode, hifzColors) {
        if (bitmap == null) {
            bitmap = viewModel.pdfRepository.renderPage(pageNumber, targetWidthPx, nightMode)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (nightMode) Color(0xFF141210) else Color(0xFFF3ECE1))
            .pointerInput(pageNumber) {
                detectTapGestures(
                    onDoubleTap = {
                        if (zoomScale > 1.2f) {
                            zoomScale = 1f
                            panOffset = Offset.Zero
                        } else {
                            zoomScale = 2.2f
                        }
                    },
                    onTap = { tap ->
                        if (!onPageTap(tap, size.width, size.height, zoomScale, panOffset)) onToggleControls()
                    }
                )
            }
            .pointerInput(pageNumber) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (pressed.size >= 2) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val nextScale = (zoomScale * zoomChange).coerceIn(1f, 3f)
                            zoomScale = nextScale
                            if (nextScale > 1.02f) {
                                val maxX = (size.width * (nextScale - 1f)) / 2f
                                val maxY = (size.height * (nextScale - 1f)) / 2f
                                panOffset = Offset(
                                    x = (panOffset.x + panChange.x).coerceIn(-maxX, maxX),
                                    y = (panOffset.y + panChange.y).coerceIn(-maxY, maxY)
                                )
                            } else {
                                panOffset = Offset.Zero
                            }
                            event.changes.forEach { it.consume() }
                        } else if (zoomScale > 1.05f) {
                            val change = pressed.first()
                            val delta = change.positionChange()
                            val maxX = (size.width * (zoomScale - 1f)) / 2f
                            val maxY = (size.height * (zoomScale - 1f)) / 2f
                            panOffset = Offset(
                                x = (panOffset.x + delta.x).coerceIn(-maxX, maxX),
                                y = (panOffset.y + delta.y).coerceIn(-maxY, maxY)
                            )
                            change.consume()
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val currentBmp = bitmap
        if (currentBmp != null && !currentBmp.isRecycled) {
            Image(
                bitmap = currentBmp.asImageBitmap(),
                contentDescription = "Kur'an-ı Kerim Sayfa $pageNumber",
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.High,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = panOffset.x
                        translationY = panOffset.y
                    }
            )
        } else {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp,
                modifier = Modifier.size(34.dp)
            )
        }
    }
}
