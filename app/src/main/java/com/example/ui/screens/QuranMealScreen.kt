package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppDatabase
import com.example.data.local.ArabicSurahTextState
import com.example.data.local.QuranCatalog
import com.example.data.local.QuranMealRepository
import com.example.data.local.QuranMealTextUtils
import com.example.data.local.QuranPdfPageMapper
import com.example.data.local.QuranSurahTextLoader
import com.example.data.local.entity.QuranBookmarkEntity
import com.example.data.local.entity.QuranMealEntity
import com.example.ui.theme.AppDimens
import com.example.ui.theme.LiquidGlassSurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuranMealScreen(
    onNavigateBack: () -> Unit,
    onListenFromAyah: (surahNumber: Int, ayahNumber: Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember(context) { AppDatabase.getInstance(context) }
    val mealRepo = remember(context) { QuranMealRepository.getInstance(context) }
    val surahTextLoader = remember(context) { QuranSurahTextLoader(db.quranDao()) }

    val mealCount by mealRepo.countFlow.collectAsStateWithLifecycle(initialValue = 0)
    val downloadState by QuranMealRepository.downloadState.collectAsStateWithLifecycle()
    val isReady = mealCount == QuranMealTextUtils.EXPECTED_TOTAL_AYAH_COUNT

    var selectedSurah by rememberSaveable { mutableIntStateOf(1) }
    var showArabic by rememberSaveable { mutableStateOf(true) }
    var mealFontSp by rememberSaveable { mutableFloatStateOf(16f) }
    var showSurahPicker by remember { mutableStateOf(false) }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<QuranMealEntity>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var pendingScrollAyah by remember { mutableStateOf<Int?>(null) }

    val surahMealsFlow = remember(mealRepo, selectedSurah) {
        mealRepo.getSurahFlow(selectedSurah)
    }
    val surahMeals by surahMealsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    var arabicState by remember { mutableStateOf(ArabicSurahTextState()) }
    var arabicRetryNonce by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    val currentSurahInfo = remember(selectedSurah) {
        QuranCatalog.surahs.firstOrNull { it.number == selectedSurah } ?: QuranCatalog.surahs.first()
    }

    LaunchedEffect(selectedSurah, showArabic, isReady, arabicRetryNonce) {
        val targetSurah = selectedSurah
        if (!isReady || !showArabic) {
            arabicState = ArabicSurahTextState(surahNumber = targetSurah)
            return@LaunchedEffect
        }
        arabicState = ArabicSurahTextState.loadingFor(targetSurah)
        val result = surahTextLoader.getSurahAyahs(targetSurah)
        arabicState = result.fold(
            onSuccess = { loaded -> ArabicSurahTextState.loadedFor(targetSurah, loaded) },
            onFailure = { ArabicSurahTextState.errorFor(targetSurah) }
        )
    }

    // Debounced arka plan araması
    LaunchedEffect(searchQuery, isReady) {
        if (!isReady || searchQuery.trim().length < 2) {
            searchResults = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        delay(280L)
        searchResults = mealRepo.search(searchQuery)
        isSearching = false
    }

    LaunchedEffect(pendingScrollAyah, surahMeals) {
        val target = pendingScrollAyah ?: return@LaunchedEffect
        val idx = surahMeals.indexOfFirst { it.ayahNumber == target }
        if (idx >= 0) {
            listState.animateScrollToItem(idx)
            pendingScrollAyah = null
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
    Column(
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("quran_meal_screen_root")
    ) {
        // Üst çubuk
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpaceXS, vertical = AppDimens.SpaceXXS),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onNavigateBack,
                modifier = Modifier.testTag("quran_meal_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Geri dön"
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Kur'an Meali",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = QuranMealTextUtils.MEAL_SOURCE_LABEL,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isReady) {
                TextButton(
                    onClick = { showSurahPicker = true },
                    modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                ) {
                    Text(
                        text = currentSurahInfo.nameTr,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (!isReady) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(AppDimens.ScreenHorizontal),
                contentAlignment = Alignment.Center
            ) {
                LiquidGlassSurface(
                    shape = RoundedCornerShape(AppDimens.CardRadius),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppDimens.SpaceLG),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "Diyanet Meali İndir",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "114 sure ve 6236 ayetin tamamı tek seferde cihazınıza indirilir (~1,6 MB). Sonrasında çevrimdışı okuyabilir ve arama yapabilirsiniz.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        downloadState.errorMessage?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center
                            )
                        }
                        if (downloadState.isDownloading) {
                            CircularProgressIndicator()
                            Text(
                                text = "İndiriliyor ve doğrulanıyor...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = { mealRepo.cancelDownload() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = AppDimens.MinTouchTarget)
                                    .testTag("meal_download_cancel_button")
                            ) {
                                Text("İptal")
                            }
                        } else {
                            Button(
                                onClick = { mealRepo.startFullMealDownload(context) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = AppDimens.MinTouchTarget)
                                    .testTag("meal_download_button")
                            ) {
                                Text("Meali İndir")
                            }
                        }
                    }
                }
            }
            return@Box
        }

        // Arama kutusu
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            singleLine = true,
            placeholder = { Text("Meal içinde ara (ör. şükür, sabır)") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Ara") },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = "Temizle")
                    }
                }
            },
            shape = RoundedCornerShape(AppDimens.CardRadius),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.ScreenHorizontal)
                .testTag("meal_search_input")
        )

        if (searchQuery.trim().length < 2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.ScreenHorizontal, vertical = AppDimens.SpaceXXS),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
            ) {
                FilterChip(
                    selected = showArabic,
                    onClick = { showArabic = !showArabic },
                    label = { Text("Arapça") },
                    modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = { mealFontSp = (mealFontSp - 1.5f).coerceAtLeast(13f) }
                ) {
                    Icon(Icons.Filled.TextDecrease, contentDescription = "Yazıyı küçült")
                }
                IconButton(
                    onClick = { mealFontSp = (mealFontSp + 1.5f).coerceAtMost(26f) }
                ) {
                    Icon(Icons.Filled.TextIncrease, contentDescription = "Yazıyı büyüt")
                }
            }
        }

        if (searchQuery.trim().length >= 2) {
            // Arama sonuçları
            if (isSearching) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppDimens.SpaceLG),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            } else if (searchResults.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppDimens.SpaceLG),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Eşleşen ayet bulunamadı.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = AppDimens.ScreenHorizontal,
                        vertical = AppDimens.SpaceXS
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                ) {
                    item {
                        Text(
                            text = "${searchResults.size} sonuç gösteriliyor",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    items(
                        items = searchResults,
                        key = { "${it.surahNumber}:${it.ayahNumber}" }
                    ) { meal ->
                        val surahName = QuranCatalog.surahs
                            .firstOrNull { it.number == meal.surahNumber }?.nameTr ?: "${meal.surahNumber}. Sure"
                        val display = QuranMealTextUtils.displayTextOrFallback(meal.text)
                        val highlights = remember(display, searchQuery) {
                            QuranMealTextUtils.findHighlightRanges(display, searchQuery)
                        }
                        val highlightBg = MaterialTheme.colorScheme.primaryContainer
                        val highlightFg = MaterialTheme.colorScheme.onPrimaryContainer
                        val annotated = remember(display, highlights, highlightBg, highlightFg) {
                            buildAnnotatedString {
                                append(display)
                                highlights.forEach { range ->
                                    addStyle(
                                        SpanStyle(
                                            background = highlightBg,
                                            color = highlightFg,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        start = range.first,
                                        end = (range.last + 1).coerceAtMost(display.length)
                                    )
                                }
                            }
                        }

                        LiquidGlassSurface(
                            shape = RoundedCornerShape(AppDimens.CardRadius),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button) {
                                        selectedSurah = meal.surahNumber
                                        pendingScrollAyah = meal.ayahNumber
                                        searchQuery = ""
                                    }
                                    .padding(AppDimens.SpaceSM),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "$surahName ${meal.surahNumber}:${meal.ayahNumber}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = annotated,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Sure okuma listesi
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    horizontal = AppDimens.ScreenHorizontal,
                    vertical = AppDimens.SpaceXS
                ),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
            ) {
                if (showArabic && arabicState.surahNumber == selectedSurah && arabicState.errorMessage != null) {
                    item(key = "arabic_error_$selectedSurah") {
                        LiquidGlassSurface(
                            shape = RoundedCornerShape(AppDimens.CardRadius),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceXS),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = arabicState.errorMessage ?: ArabicSurahTextState.ERROR_MESSAGE_TR,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = { arabicRetryNonce++ },
                                    modifier = Modifier
                                        .heightIn(min = AppDimens.MinTouchTarget)
                                        .testTag("meal_arabic_retry_button")
                                ) {
                                    Text("Tekrar dene")
                                }
                            }
                        }
                    }
                }
                items(
                    items = surahMeals,
                    key = { "${it.surahNumber}:${it.ayahNumber}" }
                ) { meal ->
                    var menuExpanded by remember { mutableStateOf(false) }
                    val mealDisplay = QuranMealTextUtils.displayTextOrFallback(meal.text)
                    val arabicText = arabicState.textFor(meal.surahNumber, meal.ayahNumber)
                    val shareText = buildString {
                        if (!arabicText.isNullOrBlank()) {
                            append(arabicText)
                            append("\n\n")
                        }
                        append(mealDisplay)
                        append("\n(${currentSurahInfo.nameTr} ${meal.surahNumber}:${meal.ayahNumber} - ${QuranMealTextUtils.MEAL_SOURCE_LABEL})")
                    }

                    Box {
                        LiquidGlassSurface(
                            shape = RoundedCornerShape(AppDimens.CardRadius),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = {},
                                        onLongClick = { menuExpanded = true }
                                    )
                                    .padding(AppDimens.SpaceMD),
                                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                            ) {
                                Text(
                                    text = "${meal.ayahNumber}. Ayet",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (showArabic && !arabicText.isNullOrBlank()) {
                                    Text(
                                        text = arabicText,
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontSize = (mealFontSp + 8f).sp,
                                            lineHeight = (mealFontSp + 20f).sp,
                                            textDirection = TextDirection.Rtl
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Text(
                                    text = mealDisplay,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = mealFontSp.sp,
                                        lineHeight = (mealFontSp + 8f).sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "İşlemler için basılı tutun",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Kopyala") },
                                leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Ayet Meali", shareText))
                                    Toast.makeText(context, "Kopyalandı", Toast.LENGTH_SHORT).show()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Paylaş") },
                                leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    context.startActivity(Intent.createChooser(send, "Ayeti paylaş"))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Yer imi ekle") },
                                leadingIcon = { Icon(Icons.Filled.Bookmark, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    scope.launch {
                                        val actualMushafPage = QuranPdfPageMapper.mushafPageForAyah(
                                            meal.surahNumber,
                                            meal.ayahNumber
                                        )
                                        val juz = QuranCatalog.getJuzForPage(actualMushafPage)
                                        db.quranDao().insertBookmark(
                                            QuranBookmarkEntity(
                                                pageNumber = actualMushafPage,
                                                surahName = "${currentSurahInfo.nameTr} ${meal.surahNumber}:${meal.ayahNumber}",
                                                juzNumber = juz,
                                                createdAt = System.currentTimeMillis()
                                            )
                                        )
                                        Toast.makeText(context, "Yer imi eklendi", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Buradan dinle") },
                                leadingIcon = { Icon(Icons.Filled.Headphones, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onListenFromAyah(meal.surahNumber, meal.ayahNumber)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
    }

    if (showSurahPicker) {
        AlertDialog(
            onDismissRequest = { showSurahPicker = false },
            title = { Text("Sure Seçin") },
            text = {
                LazyColumn(modifier = Modifier.height(380.dp)) {
                    items(QuranCatalog.surahs, key = { it.number }) { surah ->
                        val active = surah.number == selectedSurah
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = AppDimens.MinTouchTarget)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (active) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surface
                                )
                                .clickable {
                                    selectedSurah = surah.number
                                    showSurahPicker = false
                                }
                                .padding(horizontal = AppDimens.SpaceSM, vertical = AppDimens.SpaceXS),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${surah.number}. ${surah.nameTr}",
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${surah.versesCount} ayet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSurahPicker = false }) {
                    Text("Kapat")
                }
            }
        )
    }
}
