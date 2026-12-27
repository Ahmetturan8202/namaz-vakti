package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.data.local.HomeCardId
import com.example.data.local.HomeCardsConfig
import com.example.ui.theme.AppDimens
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.LiquidGlassSheetHeader
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.expressivePressScale
import com.example.ui.theme.performExpressiveConfirm
import com.example.ui.theme.performExpressiveTick
import kotlin.math.roundToInt

/**
 * Tüm Bento kartları için ortak kapsayıcı:
 * - 28dp M3 Expressive köşe yarıçapı
 * - 16dp tutarlı iç boşluk
 * - Basılınca 0.96 ölçek + dokunsal geri bildirim
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BentoCardShell(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    borderWidth: Dp = 1.dp,
    tonalElevation: Dp = 0.dp,
    contentDescriptionText: String? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    contentPadding: Dp = AppDimens.SpaceMD,
    content: @Composable ColumnScope.() -> Unit
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val hasInteraction = onClick != null || onLongClick != null

    val clickableModifier = when {
        onClick != null && onLongClick != null -> Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            role = Role.Button,
            onClick = {
                view.performExpressiveTick()
                onClick()
            },
            onLongClick = {
                view.performExpressiveConfirm()
                onLongClick()
            }
        )
        onClick != null -> Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            role = Role.Button,
            onClick = {
                view.performExpressiveTick()
                onClick()
            }
        )
        onLongClick != null -> Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            role = Role.Button,
            onClick = {},
            onLongClick = {
                view.performExpressiveConfirm()
                onLongClick()
            }
        )
        else -> Modifier
    }

    val semanticModifier = if (contentDescriptionText != null) {
        Modifier.semantics { contentDescription = contentDescriptionText }
    } else {
        Modifier
    }

    Surface(
        shape = RoundedCornerShape(AppDimens.CardRadius),
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor),
        tonalElevation = tonalElevation,
        modifier = modifier
            .then(if (hasInteraction) Modifier.expressivePressScale(interactionSource, pressedScale = 0.96f) else Modifier)
            .clip(RoundedCornerShape(AppDimens.CardRadius))
            .then(clickableModifier)
            .then(semanticModifier)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM),
            content = content
        )
    }
}

/**
 * Tüm Bento kartlarında tutarlı üst başlık satırı (ikon + küçük başlık + sağda opsiyonel aksiyon/rozet).
 */
@Composable
fun BentoCardHeaderRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    iconTint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    iconContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    titleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(iconContainerColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(6.dp))
            trailing()
        }
    }
}

/**
 * Yükleniyor durumu için animasyonlu shimmer kutusu (Reduced Motion destekli).
 */
@Composable
fun BentoShimmerBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp
) {
    val reducedMotion = LocalReducedMotion.current
    val baseColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val highlightColor = MaterialTheme.colorScheme.surfaceContainerLow

    val brush = if (reducedMotion) {
        Brush.linearGradient(listOf(baseColor, baseColor))
    } else {
        val transition = rememberInfiniteTransition(label = "bento_shimmer")
        val shift by transition.animateFloat(
            initialValue = -200f,
            targetValue = 700f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1250, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmer_shift"
        )
        Brush.linearGradient(
            colors = listOf(baseColor, highlightColor, baseColor),
            start = Offset(shift, 0f),
            end = Offset(shift + 240f, 120f)
        )
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(brush)
    )
}

@Composable
fun HomeCardId.icon(): ImageVector = when (this) {
    HomeCardId.NEXT_PRAYER -> Icons.Outlined.Schedule
    HomeCardId.TODAY_SUMMARY -> Icons.Outlined.DonutLarge
    HomeCardId.PRAYER_TRACKING -> Icons.Outlined.CheckCircle
    HomeCardId.QURAN -> Icons.AutoMirrored.Outlined.MenuBook
    HomeCardId.RELIGIOUS_DAYS -> Icons.Outlined.CalendarMonth
    HomeCardId.QIBLA -> Icons.Outlined.Explore
    HomeCardId.ZIKIR -> Icons.Outlined.TouchApp
    HomeCardId.DAILY_VERSE -> Icons.Outlined.AutoAwesome
    HomeCardId.ESMAUL_HUSNA -> Icons.Outlined.AutoAwesome
    HomeCardId.DAY_TIMELINE -> Icons.Outlined.WbTwilight
    HomeCardId.MOSQUE_MODE -> Icons.Outlined.Mosque
}

/**
 * Ana ekrandaki kartları gizle/göster ve sürükle-bırak ile sırala BottomSheet'i.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeCardsEditorSheet(
    config: HomeCardsConfig,
    onUpdateOrder: (List<HomeCardId>) -> Unit,
    onToggleVisibility: (HomeCardId, Boolean) -> Unit,
    onResetDefault: () -> Unit,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    val reducedMotion = LocalReducedMotion.current
    var editableOrder by remember(config.order) { mutableStateOf(config.order) }
    var draggingId by remember { mutableStateOf<HomeCardId?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var rowHeightPx by remember { mutableIntStateOf(160) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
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
                            text = "Kartları düzenle",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Basılı tutup sürükleyerek sıralayın",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = {
                            view.performExpressiveTick()
                            onResetDefault()
                        },
                        modifier = Modifier
                            .heightIn(min = AppDimens.MinTouchTarget)
                            .testTag("reset_cards_order_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sıfırla")
                    }
                }
            }
        },
        modifier = Modifier.testTag("home_cards_editor_sheet")
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.ScreenHorizontal)
                .padding(top = AppDimens.SpaceXS, bottom = AppDimens.SpaceXL),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
        ) {
            itemsIndexed(editableOrder, key = { _, item -> item.key }) { index, cardId ->
                val isVisible = config.isVisible(cardId)
                val isDragging = draggingId == cardId
                val currentIndex by rememberUpdatedState(index)
                val currentOrder by rememberUpdatedState(editableOrder)

                val dragScale by animateFloatAsState(
                    targetValue = if (isDragging && !reducedMotion) 1.03f else 1f,
                    animationSpec = ExpressiveMotion.snappySpring(reducedMotion),
                    label = "drag_scale_${cardId.key}"
                )

                Surface(
                    shape = RoundedCornerShape(AppDimens.ControlRadius),
                    color = if (isDragging) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = BorderStroke(
                        width = if (isDragging) 1.5.dp else 1.dp,
                        color = if (isDragging) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (isDragging) 1f else 0f)
                        .onSizeChanged { size ->
                            if (size.height > 0) rowHeightPx = size.height
                        }
                        .graphicsLayer {
                            translationY = if (isDragging) dragOffsetY else 0f
                            scaleX = dragScale
                            scaleY = dragScale
                        }
                        .pointerInput(cardId) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    view.performExpressiveConfirm()
                                    draggingId = cardId
                                    dragOffsetY = 0f
                                },
                                onDragCancel = {
                                    draggingId = null
                                    dragOffsetY = 0f
                                },
                                onDragEnd = {
                                    draggingId = null
                                    dragOffsetY = 0f
                                    onUpdateOrder(currentOrder)
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetY += dragAmount.y
                                    val stepPx = (rowHeightPx + 8f).coerceAtLeast(80f)
                                    val moveSteps = (dragOffsetY / stepPx).roundToInt()
                                    if (moveSteps != 0) {
                                        val targetIdx = (currentIndex + moveSteps)
                                            .coerceIn(0, currentOrder.lastIndex)
                                        if (targetIdx != currentIndex) {
                                            val mutable = currentOrder.toMutableList()
                                            val moved = mutable.removeAt(currentIndex)
                                            mutable.add(targetIdx, moved)
                                            editableOrder = mutable
                                            dragOffsetY -= (targetIdx - currentIndex) * stepPx
                                            view.performExpressiveTick()
                                        }
                                    }
                                }
                            )
                        }
                        .testTag("card_editor_row_${cardId.key}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .padding(horizontal = AppDimens.SpaceSM, vertical = AppDimens.SpaceXS),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(AppDimens.MinTouchTarget)
                                .pointerInput(cardId) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            view.performExpressiveTick()
                                            draggingId = cardId
                                            dragOffsetY = 0f
                                        },
                                        onDragCancel = {
                                            draggingId = null
                                            dragOffsetY = 0f
                                        },
                                        onDragEnd = {
                                            draggingId = null
                                            dragOffsetY = 0f
                                            onUpdateOrder(currentOrder)
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            dragOffsetY += dragAmount
                                            val stepPx = (rowHeightPx + 8f).coerceAtLeast(80f)
                                            val moveSteps = (dragOffsetY / stepPx).roundToInt()
                                            if (moveSteps != 0) {
                                                val targetIdx = (currentIndex + moveSteps)
                                                    .coerceIn(0, currentOrder.lastIndex)
                                                if (targetIdx != currentIndex) {
                                                    val mutable = currentOrder.toMutableList()
                                                    val moved = mutable.removeAt(currentIndex)
                                                    mutable.add(targetIdx, moved)
                                                    editableOrder = mutable
                                                    dragOffsetY -= (targetIdx - currentIndex) * stepPx
                                                    view.performExpressiveTick()
                                                }
                                            }
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.DragHandle,
                                contentDescription = "${cardId.title} kartını sürükleyip sırala",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Icon(
                            imageVector = cardId.icon(),
                            contentDescription = null,
                            tint = if (isVisible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(20.dp)
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cardId.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isVisible) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isVisible) "Ana ekranda görünür" else "Gizli",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Switch(
                            checked = isVisible,
                            onCheckedChange = { checked ->
                                view.performExpressiveTick()
                                onToggleVisibility(cardId, checked)
                            },
                            modifier = Modifier
                                .semantics {
                                    contentDescription = "${cardId.title} kartını ${if (isVisible) "gizle" else "göster"}"
                                }
                                .testTag("card_editor_switch_${cardId.key}")
                        )
                    }
                }
            }
        }
    }
}
