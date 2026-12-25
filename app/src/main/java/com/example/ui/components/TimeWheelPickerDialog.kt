package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import kotlinx.coroutines.launch

/**
 * Format minutes into readable Turkish string:
 * e.g. 72 -> "01 saat 12 dakika önce"
 *      15 -> "15 dakika önce"
 *       0 -> "Tam Vaktinde (0 dk)"
 */
fun formatOffsetDisplay(totalMinutes: Int): String {
    if (totalMinutes <= 0) return "Tam Vaktinde (0 dk)"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 && minutes > 0 -> "${hours.toString().padStart(2, '0')} saat ${minutes.toString().padStart(2, '0')} dakika önce"
        hours > 0 -> "${hours.toString().padStart(2, '0')} saat önce"
        else -> "$minutes dakika önce"
    }
}

fun formatSunriseOffsetDisplay(totalMinutes: Int): String {
    if (totalMinutes <= 0) return "Güneş doğarken (0 dk)"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 && minutes > 0 -> "Güneşten ${hours.toString().padStart(2, '0')} saat ${minutes.toString().padStart(2, '0')} dakika önce"
        hours > 0 -> "Güneşten ${hours.toString().padStart(2, '0')} saat önce"
        else -> "Güneşten $minutes dakika önce"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeWheelPickerSheet(
    title: String,
    subtitle: String = "Saat ve dakikayı yukarı-aşağı kaydırarak serbestçe belirleyin",
    initialTotalMinutes: Int,
    isSunriseAlarm: Boolean = false,
    onConfirm: (totalMinutes: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()

    val initialHours = (initialTotalMinutes / 60).coerceIn(0, 5)
    val initialMinutes = (initialTotalMinutes % 60).coerceIn(0, 59)

    var selectedHour by remember(initialTotalMinutes) { mutableIntStateOf(initialHours) }
    var selectedMinute by remember(initialTotalMinutes) { mutableIntStateOf(initialMinutes) }

    val currentTotalMinutes by remember(selectedHour, selectedMinute) {
        derivedStateOf { selectedHour * 60 + selectedMinute }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            LiquidGlassSheetHeader {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = subtitle,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = {
                            coroutineScope.launch { sheetState.hide() }
                            onDismiss()
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Kapat",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 36.dp, top = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            // Big Live Selection Preview Card
            Surface(
                shape = RoundedCornerShape(AppDimens.ControlRadius),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AccessTime,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (isSunriseAlarm) {
                                formatSunriseOffsetDisplay(currentTotalMinutes)
                            } else {
                                formatOffsetDisplay(currentTotalMinutes)
                            },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (currentTotalMinutes > 0) {
                                "Toplam: $currentTotalMinutes dakika"
                            } else {
                                "Erken bildirim kapalı, tam vaktinde çalar"
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Quick Preset Row for standard prayer offset (Removed for sunrise alarm to prevent conflict)
            if (!isSunriseAlarm) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val presets = listOf(
                        0 to "Vakitte",
                        10 to "10 dk",
                        15 to "15 dk",
                        30 to "30 dk",
                        45 to "45 dk",
                        60 to "01:00"
                    )

                    presets.forEach { (mins, label) ->
                        val isSelected = currentTotalMinutes == mins
                        Surface(
                            shape = RoundedCornerShape(AppDimens.PillRadius),
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    selectedHour = mins / 60
                                    selectedMinute = mins % 60
                                }
                        ) {
                            Text(
                                text = label,
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Dual Column Wheel Picker Card (Hours and Minutes) - Sabit 150.dp yükseklik
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Hours Column
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        ScrollableWheel(
                            items = (0..5).toList(),
                            initialValue = selectedHour,
                            label = "Saat",
                            onValueChange = { selectedHour = it }
                        )
                    }

                    // Divider :
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    ) {
                        Text(
                            text = ":",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    // Minutes Column
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        ScrollableWheel(
                            items = (0..59).toList(),
                            initialValue = selectedMinute,
                            label = "Dakika",
                            onValueChange = { selectedMinute = it }
                        )
                    }
                }
            }

            // Action Buttons (İptal ve Uygula)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        coroutineScope.launch { sheetState.hide() }
                        onDismiss()
                    },
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("time_wheel_cancel_button")
                ) {
                    Text(
                        text = "İptal",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    onClick = {
                        onConfirm(currentTotalMinutes)
                        coroutineScope.launch { sheetState.hide() }
                        onDismiss()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(52.dp)
                        .testTag("time_wheel_confirm_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Süreyi Kaydet",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ScrollableWheel(
    items: List<Int>,
    initialValue: Int,
    label: String,
    onValueChange: (Int) -> Unit
) {
    // Sabit 50.dp satır yüksekliği
    val itemHeight = 50.dp
    val density = LocalDensity.current
    val itemHeightPx = with(density) { itemHeight.roundToPx() }

    val initialIndex = items.indexOf(initialValue).coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val coroutineScope = rememberCoroutineScope()

    // Calculate currently centered item index with snap accuracy
    val selectedIndex by remember {
        derivedStateOf {
            val first = listState.firstVisibleItemIndex
            val offset = listState.firstVisibleItemScrollOffset
            if (offset > itemHeightPx / 2) {
                (first + 1).coerceIn(0, items.lastIndex)
            } else {
                first.coerceIn(0, items.lastIndex)
            }
        }
    }

    // Notify value change whenever user scrolls to a new center item
    LaunchedEffect(selectedIndex) {
        if (selectedIndex in items.indices) {
            onValueChange(items[selectedIndex])
        }
    }

    // If initial value changed from outside, animate scroll to it
    LaunchedEffect(initialValue) {
        val targetIndex = items.indexOf(initialValue)
        if (targetIndex != -1 && targetIndex != selectedIndex) {
            listState.animateScrollToItem(targetIndex)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        // Center selection highlight box - Tam 50.dp yükseklik
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(itemHeight)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                .border(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
        )

        // Label indication in the background
        Text(
            text = label.uppercase(java.util.Locale.forLanguageTag("tr")),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
            letterSpacing = 1.sp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 4.dp)
        )

        // The Scrollable Wheel Column - 150.dp yükseklik, 50.dp dikey boşluk
        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(vertical = 50.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            items(items.size) { index ->
                val itemVal = items[index]
                val isSelected = index == selectedIndex

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            coroutineScope.launch {
                                listState.animateScrollToItem(index)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = itemVal.toString().padStart(2, '0'),
                        fontSize = if (isSelected) 26.sp else 18.sp,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.alpha(if (isSelected) 1f else 0.6f)
                    )
                }
            }
        }

        // Top and bottom subtle gradient fades for wheel depth
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(MaterialTheme.colorScheme.surfaceContainerLow, Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, MaterialTheme.colorScheme.surfaceContainerLow)
                    )
                )
        )
    }
}
