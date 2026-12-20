package com.example.ui.screens

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.shape.CircleShape
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ReligiousDaysCatalog
import com.example.ui.components.IslamicPatternBackground
import com.example.ui.components.ReligiousDaysCard
import com.example.ui.components.ReligiousDaysScope
import com.example.ui.theme.AppDimens
import java.time.LocalDate

@Composable
fun ReligiousDaysScreen(
    onNavigateBack: () -> Unit
) {
    PredictiveBackHandler { progress ->
        try {
            progress.collect { }
            onNavigateBack()
        } catch (_: CancellationException) {
        }
    }

    val today = remember { LocalDate.now() }
    val years = remember(today) { ReligiousDaysCatalog.getAvailableYears(today) }
    val scopes = remember(years) {
        buildList {
            add(ReligiousDaysScope.Upcoming to "Yaklaşanlar")
            add(ReligiousDaysScope.AllYears to "Tüm Yıllar")
            years.forEach { year ->
                add(ReligiousDaysScope.Year(year) to year.toString())
            }
        }
    }

    var selectedScope by remember { mutableStateOf<ReligiousDaysScope>(ReligiousDaysScope.Upcoming) }
    var searchQuery by remember { mutableStateOf("") }

    val scopeRowState = rememberLazyListState()
    LaunchedEffect(selectedScope) {
        val idx = scopes.indexOfFirst { it.first == selectedScope }
        if (idx >= 0) {
            scopeRowState.animateScrollToItem(idx)
        }
    }

    IslamicPatternBackground {
        Scaffold(
            containerColor = Color.Transparent,
            modifier = Modifier.testTag("religious_days_screen"),
            topBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = AppDimens.SpaceXS, vertical = AppDimens.SpaceXS)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IconButton(
                                onClick = onNavigateBack,
                                modifier = Modifier.testTag("religious_days_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Geri",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Dini Günler & Hicri Takvim",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Diyanet resmi tarihleri ve 2028+ tahmini takvim",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        LazyRow(
                            state = scopeRowState,
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS),
                            contentPadding = PaddingValues(horizontal = AppDimens.SpaceXS),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("religious_days_scope_row")
                        ) {
                            itemsIndexed(
                                items = scopes,
                                key = { _, item -> item.second }
                            ) { _, (scope, label) ->
                                YearTabChip(
                                    text = label,
                                    isSelected = selectedScope == scope,
                                    onClick = { selectedScope = scope }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(AppDimens.SpaceXXS))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = AppDimens.ScreenHorizontal, vertical = AppDimens.SpaceSM),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "Kandil veya bayram ara",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "Ara",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Temizle"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("religious_days_search_input")
                )

                ReligiousDaysCard(
                    scope = selectedScope,
                    showHeader = false,
                    showNextHero = searchQuery.isBlank() &&
                        (selectedScope == ReligiousDaysScope.Upcoming ||
                            selectedScope == ReligiousDaysScope.AllYears ||
                            selectedScope == ReligiousDaysScope.Year(today.year)),
                    searchQuery = searchQuery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }
}

@Composable
private fun YearTabChip(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = isSelected,
        onClick = onClick,
        label = {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = isSelected,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = MaterialTheme.colorScheme.primary
        ),
        modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget)
    )
}
