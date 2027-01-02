package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.Add
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.example.widget.HomeCardPinner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.local.CoachMarkStep
import com.example.data.local.FeatureTourCatalog
import com.example.data.local.FeatureTourEntry
import com.example.data.local.FeatureTourTargetScreen
import com.example.ui.theme.AppDimens
import com.example.ui.theme.LiquidGlassSheetHeader
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.performExpressiveTick
import kotlin.math.roundToInt

/**
 * Etkileşimli ipuçları (coach marks) için hedef bileşenlerin kök koordinatlarını tutar.
 * Kaydırma tamamlandıktan sonra [refresh] çağrılarak güncel koordinatlar yeniden ölçülür.
 */
@Stable
class CoachMarkAnchorState {
    private val boundsMap = mutableStateMapOf<String, Rect>()
    private val coordinatesMap = mutableMapOf<String, LayoutCoordinates>()

    var isScrollingTarget by mutableStateOf(false)

    fun update(key: String, coordinates: LayoutCoordinates) {
        if (!coordinates.isAttached) return
        coordinatesMap[key] = coordinates
        val rect = coordinates.boundsInRoot()
        if (rect.width > 0f && rect.height > 0f) {
            boundsMap[key] = rect
        }
    }

    fun update(key: String, rect: Rect) {
        if (rect.width > 0f && rect.height > 0f) {
            boundsMap[key] = rect
        }
    }

    /**
     * Kaydırma bittikten sonra hedefin ekrandaki güncel koordinatlarını yeniden ölçer.
     */
    fun refresh(key: String): Rect? {
        val coords = coordinatesMap[key] ?: return boundsMap[key]
        if (!coords.isAttached) return boundsMap[key]
        val rect = coords.boundsInRoot()
        if (rect.width > 0f && rect.height > 0f) {
            boundsMap[key] = rect
        }
        return boundsMap[key]
    }

    fun get(key: String): Rect? = boundsMap[key]
}

val LocalCoachMarkAnchors = staticCompositionLocalOf<CoachMarkAnchorState?> { null }

@Composable
fun Modifier.coachMarkTarget(key: String): Modifier {
    val anchors = LocalCoachMarkAnchors.current ?: return this
    return this.onGloballyPositioned { coordinates ->
        anchors.update(key, coordinates)
    }
}

@Composable
fun CoachMarkSpotlightOverlay(
    step: CoachMarkStep,
    stepIndex: Int,
    totalSteps: Int,
    targetBounds: Rect?,
    onNext: () -> Unit,
    onDismissAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val reducedMotion = LocalReducedMotion.current
    val primaryColor = MaterialTheme.colorScheme.primary

    BackHandler(onBack = onDismissAll)

    val pulseAlpha = if (reducedMotion) {
        0.95f
    } else {
        val transition = rememberInfiniteTransition(label = "coach_spotlight_pulse")
        val value by transition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900),
                repeatMode = RepeatMode.Reverse
            ),
            label = "coach_pulse_alpha"
        )
        value
    }

    val isLastStep = stepIndex >= totalSteps - 1
    val padPx = with(density) { 8.dp.toPx() }
    val cornerPx = with(density) { 24.dp.toPx() }
    val arrowSizePx = with(density) { 12.dp.toPx() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {} // Arka plan tıklamalarını yut
            )
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = "${step.title}. ${step.message}"
            }
            .testTag("coach_mark_overlay")
    ) {
        val rootWidthPx = with(density) { maxWidth.toPx() }
        val rootHeightPx = with(density) { maxHeight.toPx() }
        val isScrolling = LocalCoachMarkAnchors.current?.isScrollingTarget == true

        val validRect = if (isScrolling) {
            null
        } else {
            targetBounds?.let { raw ->
                val isFullyInsideViewport =
                    raw.width > 8f &&
                        raw.height > 8f &&
                        raw.top >= -padPx &&
                        raw.bottom <= rootHeightPx + padPx &&
                        raw.left >= -padPx &&
                        raw.right <= rootWidthPx + padPx
                if (isFullyInsideViewport) {
                    val left = (raw.left - padPx).coerceIn(0f, rootWidthPx)
                    val top = (raw.top - padPx).coerceIn(0f, rootHeightPx)
                    val right = (raw.right + padPx).coerceIn(0f, rootWidthPx)
                    val bottom = (raw.bottom + padPx).coerceIn(0f, rootHeightPx)
                    if (right - left > 16f && bottom - top > 16f) {
                        Rect(left, top, right, bottom)
                    } else {
                        null
                    }
                } else {
                    null
                }
            }
        }

        val showBelow = validRect != null && validRect.center.y < rootHeightPx * 0.56f

        // Yarı saydam karartma + spot ışığı kesiti
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        ) {
            drawRect(color = Color.Black.copy(alpha = 0.70f))
            if (validRect != null) {
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = Offset(validRect.left, validRect.top),
                    size = Size(validRect.width, validRect.height),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    blendMode = BlendMode.Clear
                )
                drawRoundRect(
                    color = primaryColor.copy(alpha = pulseAlpha),
                    topLeft = Offset(validRect.left, validRect.top),
                    size = Size(validRect.width, validRect.height),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    style = Stroke(width = 3.dp.toPx())
                )
            }
        }

        // Yön oku (hedef görünürse)
        if (validRect != null) {
            val arrowColor = MaterialTheme.colorScheme.surfaceContainerHigh
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = validRect.center.x.coerceIn(
                    with(density) { 40.dp.toPx() },
                    size.width - with(density) { 40.dp.toPx() }
                )
                val path = Path()
                if (showBelow) {
                    val tipY = validRect.bottom + 4.dp.toPx()
                    path.moveTo(centerX, tipY)
                    path.lineTo(centerX - arrowSizePx, tipY + arrowSizePx)
                    path.lineTo(centerX + arrowSizePx, tipY + arrowSizePx)
                } else {
                    val tipY = validRect.top - 4.dp.toPx()
                    path.moveTo(centerX, tipY)
                    path.lineTo(centerX - arrowSizePx, tipY - arrowSizePx)
                    path.lineTo(centerX + arrowSizePx, tipY - arrowSizePx)
                }
                path.close()
                drawPath(path = path, color = arrowColor)
            }
        }

        val horizontalMarginPx = with(density) { 16.dp.toPx() }
        val cardAlignmentModifier = if (validRect == null) {
            Modifier.align(Alignment.Center)
        } else if (showBelow) {
            val topY = (validRect.bottom + arrowSizePx + with(density) { 4.dp.toPx() })
                .coerceIn(horizontalMarginPx, (rootHeightPx - with(density) { 210.dp.toPx() }).coerceAtLeast(horizontalMarginPx))
            Modifier
                .align(Alignment.TopCenter)
                .offset { IntOffset(0, topY.roundToInt()) }
        } else {
            val bottomOffset = (rootHeightPx - validRect.top + arrowSizePx + with(density) { 4.dp.toPx() })
                .coerceIn(horizontalMarginPx, (rootHeightPx - with(density) { 210.dp.toPx() }).coerceAtLeast(horizontalMarginPx))
            Modifier
                .align(Alignment.BottomCenter)
                .offset { IntOffset(0, -bottomOffset.roundToInt()) }
        }

        Surface(
            shape = RoundedCornerShape(AppDimens.CardRadius),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
            shadowElevation = 10.dp,
            modifier = cardAlignmentModifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpaceMD)
                .testTag("coach_mark_card")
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
                    Text(
                        text = step.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { heading() }
                    )
                    if (totalSteps > 1) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "${stepIndex + 1} / $totalSteps",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Text(
                    text = step.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isLastStep) {
                        TextButton(
                            onClick = {
                                view.performExpressiveTick()
                                onDismissAll()
                            },
                            modifier = Modifier
                                .heightIn(min = AppDimens.MinTouchTarget)
                                .testTag("coach_mark_skip_button")
                        ) {
                            Text("Kapat")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Button(
                        onClick = {
                            view.performExpressiveTick()
                            onNext()
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                        modifier = Modifier
                            .heightIn(min = AppDimens.MinTouchTarget)
                            .testTag("coach_mark_next_button")
                    ) {
                        Text(if (isLastStep) "Anladım" else "Sonraki")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewBottomSheet(
    entries: List<FeatureTourEntry>,
    subtitle: String = "Yeni eklenen özellikleri keşfedin",
    onTryFeature: (FeatureTourEntry) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val view = LocalView.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.testTag("whats_new_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
        ) {
            LiquidGlassSheetHeader {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Yenilikler",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceXS),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
            ) {
                items(entries, key = { it.id }) { entry ->
                    WhatsNewFeatureCard(
                        entry = entry,
                        onTryClick = {
                            view.performExpressiveTick()
                            onTryFeature(entry)
                        }
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceSM)
            ) {
                Button(
                    onClick = {
                        view.performExpressiveTick()
                        onDismiss()
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .testTag("whats_new_done_button")
                ) {
                    Text("Tamam")
                }
            }
        }
    }
}

@Composable
private fun WhatsNewFeatureCard(
    entry: FeatureTourEntry,
    onTryClick: () -> Unit
) {
    val icon = when (entry.id) {
        "prayer_tracking_card" -> Icons.Outlined.CheckCircle
        "daily_verse_card" -> Icons.Outlined.AutoAwesome
        "live_qibla_card" -> Icons.Outlined.Explore
        "tap_zikir_card" -> Icons.Outlined.TouchApp
        "edit_home_cards" -> Icons.Outlined.DashboardCustomize
        "widget_quick_silence" -> Icons.Outlined.Widgets
        "religious_days_redesign" -> Icons.Outlined.CalendarMonth
        else -> when (entry.targetScreen) {
            FeatureTourTargetScreen.QIBLA -> Icons.Outlined.Explore
            FeatureTourTargetScreen.ZIKIR -> Icons.Outlined.TouchApp
            FeatureTourTargetScreen.WIDGET_GUIDE -> Icons.Outlined.Widgets
            FeatureTourTargetScreen.RELIGIOUS_DAYS -> Icons.Outlined.CalendarMonth
            else -> Icons.Outlined.AutoAwesome
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whats_new_card_${entry.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppDimens.SpaceMD),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "v${entry.versionCode}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = entry.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(
                    onClick = onTryClick,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .testTag("whats_new_try_${entry.id}")
                ) {
                    Text("Nasıl kullanılır?")
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun WidgetQuickSilenceGuideDialog(
    onShowMosqueCard: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(AppDimens.CardRadius),
        icon = {
            Icon(
                imageVector = Icons.Outlined.Widgets,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Ana Ekran Kartları") },
        text = {
            val context = LocalContext.current
            val canPin = remember { HomeCardPinner.isSupported(context) }
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
            ) {
                Text(
                    text = if (canPin) {
                        "Eklemek istediğiniz karta dokunun. Boyutunu değiştirmek için ana ekranda karta uzun basıp kenarından çekin."
                    } else {
                        "Ana ekranda boş bir yere uzun basın, widget bölümünden Namaz Vakti'ni bulup kartı ekrana sürükleyin."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                HomeCardPinner.cards.forEach { card ->
                    Surface(
                        onClick = {
                            if (!HomeCardPinner.pin(context, card)) {
                                Toast.makeText(
                                    context,
                                    "Telefonunuz buradan eklemeye izin vermiyor. Ana ekrana uzun basıp widget bölümünden ekleyin.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        enabled = canPin,
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth().testTag("pin_card_${card.provider.simpleName}")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Image(
                                painter = painterResource(card.preview),
                                contentDescription = null,
                                modifier = Modifier.width(84.dp).height(44.dp)
                            )
                            Text(
                                text = stringResource(card.name),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            if (canPin) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = "Ana ekrana ekle",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onShowMosqueCard,
                modifier = Modifier.testTag("widget_guide_show_card_button")
            ) {
                Text("Cami Kartını Göster")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Kapat")
            }
        }
    )
}

/**
 * Tek bir [FeatureTourEntry] öğesini [CoachMarkStep] olarak dönüştürür.
 */
fun FeatureTourEntry.toCoachMarkStep(): CoachMarkStep = CoachMarkStep(
    id = "feature_try_$id",
    targetKey = targetKey.ifBlank { FeatureTourCatalog.ANCHOR_MORE_MENU },
    title = coachMarkTitle,
    message = coachMarkMessage,
    targetScreen = targetScreen
)
