package com.example.ui.kuran

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.MusabihRepository
import com.example.data.local.QuranCatalog
import com.example.data.local.QuranPdfPageMapper
import com.example.data.local.QuranPdfRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val STRIP_LEFT = 78f
private const val STRIP_RIGHT = 503f
private const val STRIP_RENDER_WIDTH = 1080

/**
 * Renkli bir parçaya dokununca açılan "Benzer ayetler" penceresi.
 * Her ayet, mushafın kendi baskısından kesilen satırlarla gösterilir.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusabihBottomSheet(
    data: MusabihRepository.Data,
    tapped: List<MusabihRepository.Region>,
    currentPage: Int,
    nightMode: Boolean,
    pdfRepository: QuranPdfRepository,
    onDismiss: () -> Unit,
    onOpenPage: (Int) -> Unit
) {
    val similar = remember(tapped) { MusabihRepository.similarAyahs(data, tapped) }
    val groups = remember(tapped) { tapped.map { it.group }.toSet() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("musabih_sheet"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(
                        text = "Benzer ayetler",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Bu cüzde ${similar.size} ayette benzer şekilde geçiyor.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(similar, key = { "${it.surah}:${it.ayah}" }) { ref ->
                MusabihAyahCard(
                    data = data,
                    ref = ref,
                    groups = groups,
                    isCurrent = ref == similar.first(),
                    canOpen = ref.mushafPage != currentPage,
                    nightMode = nightMode,
                    pdfRepository = pdfRepository,
                    onOpenPage = onOpenPage
                )
            }
            item {
                Text(
                    text = "Benzerlik bilgisi: Quran Mutashabihat (ahmadjz) ve Quran Mutashabihat Data (Waqar144).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun MusabihAyahCard(
    data: MusabihRepository.Data,
    ref: MusabihRepository.AyahRef,
    groups: Set<Int>,
    isCurrent: Boolean,
    canOpen: Boolean,
    nightMode: Boolean,
    pdfRepository: QuranPdfRepository,
    onOpenPage: (Int) -> Unit
) {
    val range = remember(ref, groups) { MusabihRepository.verticalRange(data, ref, groups) }
    val strip by produceState<Bitmap?>(initialValue = null, ref, nightMode) {
        if (range != null) {
            val page = pdfRepository.renderPage(ref.mushafPage, STRIP_RENDER_WIDTH, nightMode)
            value = page?.let { withContext(Dispatchers.Default) { cropStrip(it, range) } }
        }
    }
    val surahName = QuranCatalog.surahs.getOrNull(ref.surah - 1)?.nameTr ?: "${ref.surah}. Sure"

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = if (isCurrent) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("musabih_ayah_${ref.surah}_${ref.ayah}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$surahName Suresi, ${ref.ayah}. ayet",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isCurrent) {
                            "Dokunduğunuz ayet"
                        } else if (ref.mushafPage == QuranPdfPageMapper.MIN_MUSHAF_PAGE) {
                            "Mushafın ilk sayfası"
                        } else {
                            "Sayfa ${QuranPdfPageMapper.printedPageLabel(ref.mushafPage)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (canOpen) {
                    TextButton(
                        onClick = { onOpenPage(ref.mushafPage) },
                        modifier = Modifier.testTag("musabih_open_${ref.surah}_${ref.ayah}")
                    ) {
                        Text("Sayfaya git")
                    }
                }
            }
            if (range != null) {
                val ratio = (STRIP_RIGHT - STRIP_LEFT) / (range.second - range.first).coerceAtLeast(1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                        .clip(RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val image = strip
                    if (image != null) {
                        Image(
                            bitmap = image.asImageBitmap(),
                            contentDescription = "$surahName Suresi ${ref.ayah}. ayetin mushaftaki yeri",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}

private fun cropStrip(page: Bitmap, range: Pair<Float, Float>): Bitmap {
    val sx = page.width / MusabihRepository.PAGE_WIDTH
    val sy = page.height / MusabihRepository.PAGE_HEIGHT
    val left = (STRIP_LEFT * sx).roundToInt().coerceIn(0, page.width - 1)
    val top = (range.first * sy).roundToInt().coerceIn(0, page.height - 1)
    val width = ((STRIP_RIGHT - STRIP_LEFT) * sx).roundToInt().coerceIn(1, page.width - left)
    val height = ((range.second - range.first) * sy).roundToInt().coerceIn(1, page.height - top)
    return Bitmap.createBitmap(page, left, top, width, height)
}