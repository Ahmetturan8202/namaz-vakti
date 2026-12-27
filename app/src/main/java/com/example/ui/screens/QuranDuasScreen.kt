package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppDatabase
import com.example.data.local.ArabicSurahTextState
import com.example.data.local.QuranDuaRef
import com.example.data.local.QuranDuasCatalog
import com.example.data.local.QuranDuasPreferences
import com.example.data.local.QuranMealRepository
import com.example.data.local.QuranMealTextUtils
import com.example.data.local.QuranSurahTextLoader
import com.example.ui.theme.AppDimens
import com.example.ui.theme.LiquidGlassSurface

private data class LoadedDuaContent(
    val arabicText: String?,
    val mealText: String?
)

@Composable
fun QuranDuasScreen(
    onNavigateBack: () -> Unit,
    onOpenMealScreen: () -> Unit,
    onListenDua: (surahNumber: Int, startAyah: Int) -> Unit
) {
    val context = LocalContext.current
    val db = remember(context) { AppDatabase.getInstance(context) }
    val mealRepo = remember(context) { QuranMealRepository.getInstance(context) }
    val surahTextLoader = remember(context) { QuranSurahTextLoader(db.quranDao()) }

    val favorites by QuranDuasPreferences.favorites.collectAsStateWithLifecycle()
    val mealCount by mealRepo.countFlow.collectAsStateWithLifecycle(initialValue = 0)
    var showOnlyFavorites by rememberSaveable { mutableStateOf(false) }
    var loadedMap by remember { mutableStateOf<Map<String, LoadedDuaContent>>(emptyMap()) }
    var arabicLoadFailed by remember { mutableStateOf(false) }
    var arabicRetryNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(context) {
        QuranDuasPreferences.refresh(context)
    }

    LaunchedEffect(mealCount, arabicRetryNonce) {
        arabicLoadFailed = false
        val result = mutableMapOf<String, LoadedDuaContent>()
        val uniqueSurahs = QuranDuasCatalog.entries.map { it.surahNumber }.distinct()
        val arabicBySurah = mutableMapOf<Int, ArabicSurahTextState>()
        var anyFailed = false
        for (surah in uniqueSurahs) {
            val loaded = surahTextLoader.getSurahAyahs(surah)
            arabicBySurah[surah] = loaded.fold(
                onSuccess = { items -> ArabicSurahTextState.loadedFor(surah, items) },
                onFailure = {
                    anyFailed = true
                    ArabicSurahTextState.errorFor(surah)
                }
            )
        }
        for (ref in QuranDuasCatalog.entries) {
            val arabicState = arabicBySurah[ref.surahNumber]
            val arabicJoined = (ref.startAyah..ref.endAyah)
                .mapNotNull { ayah -> arabicState?.textFor(ref.surahNumber, ayah) }
                .joinToString(" ")
                .takeIf { it.isNotBlank() }

            val meals = mealRepo.getRangeDirect(ref.surahNumber, ref.startAyah, ref.endAyah)
            val mealJoined = if (meals.isNotEmpty()) {
                meals.joinToString(" ") { QuranMealTextUtils.displayTextOrFallback(it.text) }
            } else {
                null
            }
            result[ref.id] = LoadedDuaContent(arabicText = arabicJoined, mealText = mealJoined)
        }
        arabicLoadFailed = anyFailed
        loadedMap = result
    }

    val groups = remember(showOnlyFavorites, favorites) {
        QuranDuasCatalog.groupedByTopic(if (showOnlyFavorites) favorites else null)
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
            .testTag("quran_duas_screen_root")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpaceXS, vertical = AppDimens.SpaceXXS),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onNavigateBack,
                modifier = Modifier.testTag("quran_duas_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri dön")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Kur'an'dan Dualar",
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
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.ScreenHorizontal),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
        ) {
            FilterChip(
                selected = !showOnlyFavorites,
                onClick = { showOnlyFavorites = false },
                label = { Text("Tümü") },
                modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
            )
            FilterChip(
                selected = showOnlyFavorites,
                onClick = { showOnlyFavorites = true },
                label = { Text("Favoriler (${favorites.size})") },
                modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = AppDimens.ScreenHorizontal,
                vertical = AppDimens.SpaceSM
            ),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
        ) {
            if (arabicLoadFailed) {
                item(key = "duas_arabic_error") {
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
                                text = ArabicSurahTextState.ERROR_MESSAGE_TR,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { arabicRetryNonce++ },
                                modifier = Modifier
                                    .heightIn(min = AppDimens.MinTouchTarget)
                                    .testTag("duas_arabic_retry_button")
                            ) {
                                Text("Tekrar dene")
                            }
                        }
                    }
                }
            }
            if (mealCount < QuranMealTextUtils.EXPECTED_TOTAL_AYAH_COUNT) {
                item {
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(AppDimens.CardRadius),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppDimens.SpaceMD),
                            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                        ) {
                            Text(
                                text = "Türkçe meal henüz indirilmedi",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Diyanet meal metinlerini görmek için Meal ekranından tek seferlik indirmeyi tamamlayın.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onOpenMealScreen,
                                modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
                            ) {
                                Text("Meali İndirmeye Git")
                            }
                        }
                    }
                }
            }

            if (groups.isEmpty()) {
                item {
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(AppDimens.CardRadius),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Henüz favori dua eklenmedi.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(AppDimens.SpaceMD)
                        )
                    }
                }
            } else {
                groups.forEach { group ->
                    item(key = "topic_${group.topic}") {
                        Text(
                            text = group.topic,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = AppDimens.SpaceXXS)
                        )
                    }
                    items(group.refs, key = { it.id }) { ref ->
                        val content = loadedMap[ref.id]
                        val isFav = ref.id in favorites
                        DuaCard(
                            ref = ref,
                            content = content,
                            isFavorite = isFav,
                            onToggleFavorite = {
                                QuranDuasPreferences.toggleFavorite(context, ref.id)
                            },
                            onShare = {
                                val text = buildString {
                                    if (!content?.arabicText.isNullOrBlank()) {
                                        append(content?.arabicText)
                                        append("\n\n")
                                    }
                                    if (!content?.mealText.isNullOrBlank()) {
                                        append(content?.mealText)
                                        append("\n")
                                    }
                                    append("(${ref.referenceLabel} - ${QuranMealTextUtils.MEAL_SOURCE_LABEL})")
                                }
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                context.startActivity(Intent.createChooser(send, "Duayı paylaş"))
                            },
                            onListen = {
                                onListenDua(ref.surahNumber, ref.startAyah)
                            }
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun DuaCard(
    ref: QuranDuaRef,
    content: LoadedDuaContent?,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit,
    onListen: () -> Unit
) {
    LiquidGlassSurface(
        shape = RoundedCornerShape(AppDimens.CardRadius),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dua_card_${ref.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppDimens.SpaceMD),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = ref.referenceLabel,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (isFavorite) "Favoriden çıkar" else "Favoriye ekle",
                        tint = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onListen) {
                    Icon(
                        imageVector = Icons.Filled.Headphones,
                        contentDescription = "Dinle",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = "Paylaş",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (!content?.arabicText.isNullOrBlank()) {
                Text(
                    text = content?.arabicText.orEmpty(),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        textDirection = TextDirection.Rtl
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (!content?.mealText.isNullOrBlank()) {
                Text(
                    text = content?.mealText.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            } else {
                Spacer(modifier = Modifier.size(2.dp))
                Text(
                    text = "Ayet meali indirildiğinde burada görünecektir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
