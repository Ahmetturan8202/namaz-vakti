package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.DiscoverCatalog
import com.example.data.local.DiscoverItem
import com.example.data.local.DiscoverTarget
import com.example.data.local.HatimRepository
import com.example.data.local.QuranCatalog
import com.example.data.local.QuranPdfPageMapper
import com.example.data.local.QuranReadingTracker
import com.example.ui.theme.AppDimens
import com.example.ui.theme.LiquidGlassSurface
import com.example.ui.theme.performExpressiveTick

@Composable
fun DiscoverScreen(
    listState: LazyListState = rememberLazyListState(),
    bottomContentPadding: Dp = AppDimens.FloatingBottomBarSpace,
    onOpenSettings: () -> Unit,
    onItemClick: (DiscoverTarget) -> Unit,
    onContinueQuran: (Int) -> Unit,
    onContinueHatim: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    var searchQuery by rememberSaveable { mutableStateOf("") }

    var lastReadPage by remember {
        mutableIntStateOf(
            QuranPdfPageMapper.normalizeSavedPage(
                context.getSharedPreferences(QuranReadingTracker.PREFS_NAME, Context.MODE_PRIVATE)
                    .getInt("last_read_page", 0)
            )
        )
    }

    LaunchedEffect(context) {
        HatimRepository.refresh(context)
    }
    LifecycleResumeEffect(Unit) {
        lastReadPage = QuranPdfPageMapper.normalizeSavedPage(
            context.getSharedPreferences(QuranReadingTracker.PREFS_NAME, Context.MODE_PRIVATE)
                .getInt("last_read_page", 0)
        )
        HatimRepository.refresh(context)
        onPauseOrDispose { }
    }

    val hatimSnapshot by HatimRepository.snapshot.collectAsStateWithLifecycle()
    val groups = remember(searchQuery) { DiscoverCatalog.groupedItems(searchQuery) }
    val lastSurah = remember(lastReadPage) { QuranCatalog.getSurahForPage(lastReadPage) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .testTag("discover_screen_root"),
        contentPadding = PaddingValues(
            start = AppDimens.ScreenHorizontal,
            end = AppDimens.ScreenHorizontal,
            top = AppDimens.SpaceXS,
            bottom = bottomContentPadding
        ),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Keşfet",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Kur'an, namaz araçları ve günlük kaynaklar",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = {
                        view.performExpressiveTick()
                        onOpenSettings()
                    },
                    modifier = Modifier.testTag("discover_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "Ayarları aç",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                placeholder = {
                    Text(
                        text = "Araç ara (ör. Meal, Kıble, Hatim)",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Ara"
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Aramayı temizle"
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(AppDimens.CardRadius),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("discover_search_input")
            )
        }

        if (searchQuery.isBlank()) {
            item {
                DiscoverContinueCard(
                    hasActiveHatim = hatimSnapshot.config.isActive,
                    hatimRead = hatimSnapshot.summary.pagesReadTotal,
                    hatimTotal = hatimSnapshot.summary.totalPagesInHatim,
                    hatimProgress = hatimSnapshot.summary.progressFraction,
                    lastSurahName = lastSurah.nameTr,
                    lastPage = lastReadPage,
                    onClick = {
                        view.performExpressiveTick()
                        if (hatimSnapshot.config.isActive) {
                            onContinueHatim()
                        } else {
                            onContinueQuran(lastReadPage)
                        }
                    }
                )
            }
        }

        if (groups.isEmpty()) {
            item {
                LiquidGlassSurface(
                    shape = RoundedCornerShape(AppDimens.CardRadius),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppDimens.SpaceLG),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                    ) {
                        Text(
                            text = "Sonuç bulunamadı",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Farklı bir araç adı deneyin.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            groups.forEach { group ->
                item(key = "header_${group.category.name}") {
                    Text(
                        text = group.category.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = AppDimens.SpaceXXS)
                    )
                }
                val rows = group.items.chunked(2)
                items(
                    items = rows,
                    key = { row -> row.joinToString("_") { it.id } }
                ) { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                    ) {
                        rowItems.forEach { item ->
                            DiscoverGridCard(
                                item = item,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    view.performExpressiveTick()
                                    onItemClick(item.target)
                                }
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun DiscoverContinueCard(
    hasActiveHatim: Boolean,
    hatimRead: Int,
    hatimTotal: Int,
    hatimProgress: Float,
    lastSurahName: String,
    lastPage: Int,
    onClick: () -> Unit
) {
    LiquidGlassSurface(
        shape = RoundedCornerShape(AppDimens.CardRadius),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("discover_continue_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppDimens.MinTouchTarget)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(AppDimens.SpaceMD),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (hasActiveHatim) Icons.Outlined.Checklist else Icons.Outlined.MenuBook,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Devam et",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (hasActiveHatim) {
                    Text(
                        text = "Aktif Hatim • $hatimRead / $hatimTotal sayfa",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    LinearProgressIndicator(
                        progress = { hatimProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                    )
                } else {
                    Text(
                        text = "$lastSurahName • Sayfa ${if (lastPage <= 0) "Fâtiha" else lastPage}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Devam et",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DiscoverGridCard(
    item: DiscoverItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    LiquidGlassSurface(
        shape = RoundedCornerShape(AppDimens.CardRadius),
        modifier = modifier.testTag("discover_card_${item.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 104.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(AppDimens.SpaceSM),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.title,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
