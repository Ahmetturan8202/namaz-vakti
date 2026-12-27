package com.example.ui.screens

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.BadgeCategory
import com.example.data.local.BadgeLogic
import com.example.data.local.BadgeManager
import com.example.data.local.BadgeProgressItem
import com.example.ui.theme.AppDimens
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LiquidGlassSurface
import com.example.ui.theme.TabularNumberSmall
import com.example.ui.theme.performExpressiveTick
import java.util.concurrent.CancellationException

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BadgesScreen(
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    var selectedCategory by remember { mutableStateOf<BadgeCategory?>(null) }

    LaunchedEffect(context) {
        BadgeManager.syncAndEvaluate(context)
    }

    val snapshot by BadgeManager.snapshot.collectAsStateWithLifecycle()

    PredictiveBackHandler { progress ->
        try {
            progress.collect { }
            onNavigateBack()
        } catch (_: CancellationException) {
        }
    }

    val filteredItems = remember(snapshot.items, selectedCategory) {
        val base = if (selectedCategory == null) {
            snapshot.items
        } else {
            snapshot.items.filter { it.definition.category == selectedCategory }
        }
        base.sortedByDescending { it.isUnlocked }
    }

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("badges_screen")
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(
                    start = AppDimens.ScreenHorizontal,
                    end = AppDimens.ScreenHorizontal,
                    top = AppDimens.SpaceXS,
                    bottom = AppDimens.SpaceXL
                ),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
            ) {
                item(key = "top_bar") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                    ) {
                        IconButton(
                            onClick = {
                                view.performExpressiveTick()
                                onNavigateBack()
                            },
                            modifier = Modifier.testTag("badges_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Geri",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Rozetler",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "İbadet ve okuma kilometre taşları",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (snapshot.pendingCelebrations.isNotEmpty()) {
                    item(key = "celebration_banner") {
                        Surface(
                            shape = RoundedCornerShape(AppDimens.CardRadius),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("badges_celebration_banner")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(AppDimens.SpaceMD),
                                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.EmojiEvents,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = BadgeLogic.formatBatchCelebrationTitle(snapshot.pendingCelebrations),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Text(
                                    text = BadgeLogic.formatBatchCelebrationMessage(snapshot.pendingCelebrations),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Button(
                                    onClick = {
                                        view.performExpressiveTick()
                                        BadgeManager.markCelebrationSeen(context)
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .heightIn(min = AppDimens.MinTouchTarget)
                                        .testTag("badges_celebration_ack_button")
                                ) {
                                    Text("Tamam")
                                }
                            }
                        }
                    }
                }

                item(key = "summary_hero") {
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(AppDimens.CardRadius),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("badges_summary_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppDimens.SpaceMD),
                            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Kazanılan Rozetler",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (snapshot.unlockedCount == 0) {
                                            "Düzenli ibadet ve okuma adımlarınızla rozetler zamanla açılır."
                                        } else {
                                            "Toplam ${snapshot.totalCount} hedeften ${snapshot.unlockedCount} tanesine ulaşıldı."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "${snapshot.unlockedCount} / ${snapshot.totalCount}",
                                        style = TabularNumberSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            LinearProgressIndicator(
                                progress = {
                                    if (snapshot.totalCount > 0) {
                                        snapshot.unlockedCount.toFloat() / snapshot.totalCount
                                    } else {
                                        0f
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(CircleShape)
                            )
                        }
                    }
                }

                item(key = "category_filters") {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS),
                        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXXS)
                    ) {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = {
                                view.performExpressiveTick()
                                selectedCategory = null
                            },
                            label = { Text("Tümü") },
                            modifier = Modifier
                                .heightIn(min = AppDimens.MinTouchTarget)
                                .testTag("badges_filter_all")
                        )
                        BadgeCategory.entries.forEach { category ->
                            FilterChip(
                                selected = selectedCategory == category,
                                onClick = {
                                    view.performExpressiveTick()
                                    selectedCategory = category
                                },
                                label = { Text(category.label) },
                                modifier = Modifier
                                    .heightIn(min = AppDimens.MinTouchTarget)
                                    .testTag("badges_filter_${category.name.lowercase()}")
                            )
                        }
                    }
                }

                items(
                    items = filteredItems,
                    key = { it.definition.id }
                ) { item ->
                    BadgeItemCard(item = item)
                }

                item(key = "bottom_space") {
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun BadgeItemCard(item: BadgeProgressItem) {
    val def = item.definition
    val containerColor = if (item.isUnlocked) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.9f)
    }
    val iconContainer = if (item.isUnlocked) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val iconTint = if (item.isUnlocked) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    LiquidGlassSurface(
        shape = RoundedCornerShape(AppDimens.CardRadius),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("badge_card_${def.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(containerColor)
                .padding(AppDimens.SpaceMD),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(iconContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = def.icon,
                        contentDescription = def.title,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = def.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = def.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (item.isUnlocked) Icons.Outlined.CheckCircle else Icons.Outlined.Lock,
                    contentDescription = if (item.isUnlocked) "Kazanıldı" else "Henüz açılmadı",
                    tint = if (item.isUnlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            LinearProgressIndicator(
                progress = { item.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = def.category.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = item.statusText,
                    style = TabularNumberSmall.copy(fontWeight = FontWeight.Medium),
                    color = if (item.isUnlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
