package com.example.ui.kuran

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.QuranAyahItem
import com.example.data.local.QuranCatalog
import com.example.data.local.QuranPdfPageMapper
import com.example.data.local.QuranTextParser

enum class QuranTextFontOption(val id: String, val label: String) {
    SERIF("serif", "Klasik Nesih"),
    SANS_SERIF("sans_serif", "Modern Sade")
}

sealed interface QuranTextPageUiState {
    data object Loading : QuranTextPageUiState
    data class Success(val ayahs: List<QuranAyahItem>) : QuranTextPageUiState
    data class Error(val message: String) : QuranTextPageUiState
}

/**
 * Okunaklı Arapça metin modu: sistemin tam glif kapsamlı Arapça Nesih (FontFamily.Serif /
 * Noto Naskh Arabic) veya Sans-Serif yazı tipiyle, ayarlanabilir boyut (22-40sp),
 * satır aralığı (1.8-2.2), ayet sonu işareti ve gece modu.
 */
@Composable
fun QuranTextPageView(
    pageNumber: Int,
    state: QuranTextPageUiState,
    fontSizeSp: Float,
    lineHeightMultiplier: Float,
    fontOption: QuranTextFontOption,
    nightMode: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val arabicFont = remember(fontOption) {
        when (fontOption) {
            QuranTextFontOption.SERIF -> FontFamily.Serif
            QuranTextFontOption.SANS_SERIF -> FontFamily.SansSerif
        }
    }

    val backgroundColor = if (nightMode) Color(0xFF141210) else Color(0xFFFCF8F2)
    val inkColor = if (nightMode) Color(0xFFF3EAD8) else Color(0xFF1F1A14)
    val accentColor = if (nightMode) Color(0xFFE8B86D) else Color(0xFF8C6226)
    val bannerBgColor = if (nightMode) Color(0xFF231D17) else Color(0xFFF2E9DA)
    val bannerBorderColor = if (nightMode) Color(0x45E8B86D) else Color(0x408C6226)
    val mutedColor = if (nightMode) Color(0xFFB8AB98) else Color(0xFF6B5D4D)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        when (state) {
            is QuranTextPageUiState.Loading -> {
                val pageDesc = if (pageNumber == 0) "Fâtiha" else "Sayfa $pageNumber"
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        color = accentColor,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "$pageDesc metni hazırlanıyor...",
                        fontSize = 14.sp,
                        color = mutedColor
                    )
                }
            }

            is QuranTextPageUiState.Error -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudOff,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "Metin çevrimdışı bulunamadı",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = inkColor,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = state.message,
                        fontSize = 14.sp,
                        color = mutedColor,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "İsterseniz Mushaf moduna geçerek internet olmadan hemen okuyabilir veya ayarlardan tüm Kur'an metnini indirebilirsiniz.",
                        fontSize = 13.sp,
                        color = mutedColor,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    FilledTonalButton(
                        onClick = onRetry,
                        shape = RoundedCornerShape(com.example.ui.theme.AppDimens.ChipRadius),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = accentColor.copy(alpha = 0.2f),
                            contentColor = accentColor
                        ),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = "Tekrar Dene",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }

            is QuranTextPageUiState.Success -> {
                val groupedBySurah = remember(state.ayahs) {
                    buildList<Pair<Int, List<QuranAyahItem>>> {
                        var currentSurahNum = -1
                        var bucket = mutableListOf<QuranAyahItem>()
                        for (ayah in state.ayahs) {
                            if (ayah.surahNumber != currentSurahNum) {
                                if (bucket.isNotEmpty()) add(currentSurahNum to bucket.toList())
                                currentSurahNum = ayah.surahNumber
                                bucket = mutableListOf()
                            }
                            bucket.add(ayah)
                        }
                        if (bucket.isNotEmpty()) add(currentSurahNum to bucket.toList())
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(
                        modifier = Modifier
                            .statusBarsPadding()
                            .height(148.dp)
                    )

                    groupedBySurah.forEach { (surahNum, ayahs) ->
                        val startsSurah = ayahs.firstOrNull()?.numberInSurah == 1
                        val surahInfo = remember(surahNum) {
                            QuranCatalog.surahs.find { it.number == surahNum }
                        }

                        if (startsSurah) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = bannerBgColor,
                                border = BorderStroke(1.dp, bannerBorderColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp, bottom = 12.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp, horizontal = 16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = ayahs.first().surahNameAr.ifBlank { surahInfo?.nameAr ?: "" },
                                        fontFamily = arabicFont,
                                        fontSize = (fontSizeSp * 0.92f).coerceIn(22f, 32f).sp,
                                        color = accentColor,
                                        textAlign = TextAlign.Center
                                    )
                                    if (surahInfo != null) {
                                        Text(
                                            text = "${surahInfo.nameTr} Suresi • ${surahInfo.versesCount} Ayet",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = mutedColor
                                        )
                                    }
                                }
                            }

                            // Fâtiha (1) ve Tevbe (9) hariç sure başında Besmele
                            if (surahNum != 1 && surahNum != 9) {
                                Text(
                                    text = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",
                                    fontFamily = arabicFont,
                                    fontSize = (fontSizeSp * 0.90f).coerceIn(22f, 34f).sp,
                                    lineHeight = ((fontSizeSp * 0.90f).coerceIn(22f, 34f) * lineHeightMultiplier).sp,
                                    color = accentColor,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 14.dp)
                                )
                            }
                        }

                        val verseAnnotated = remember(ayahs, accentColor, inkColor, fontSizeSp) {
                            buildAnnotatedString {
                                ayahs.forEachIndexed { index, ayah ->
                                    withStyle(SpanStyle(color = inkColor)) {
                                        append(ayah.text)
                                    }
                                    append(" ")
                                    withStyle(
                                        SpanStyle(
                                            color = accentColor,
                                            fontSize = (fontSizeSp * 0.80f).coerceAtLeast(18f).sp
                                        )
                                    ) {
                                        append(QuranTextParser.formatAyahMarker(ayah.numberInSurah))
                                    }
                                    if (index < ayahs.lastIndex) {
                                        append("  ")
                                    }
                                }
                            }
                        }

                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = verseAnnotated,
                                fontFamily = arabicFont,
                                fontSize = fontSizeSp.sp,
                                lineHeight = (fontSizeSp * lineHeightMultiplier).sp,
                                textAlign = TextAlign.Justify,
                                color = inkColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 16.dp)
                            )
                        }
                    }

                    // Sayfa alt bilgisi
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (pageNumber <= 0) "— سورة الفاتحة —" else "— ${QuranTextParser.toArabicIndicDigits(pageNumber)} —",
                        fontFamily = arabicFont,
                        fontSize = 18.sp,
                        color = accentColor,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    Spacer(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .height(104.dp)
                    )
                }
            }
        }
    }
}
