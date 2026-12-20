package com.example.ui.screens

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.theme.AppDimens
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressivePolygons
import com.example.ui.theme.LiquidGlassSheetHeader
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorphPolygonShape
import com.example.ui.theme.PrayerTimeTextStyle
import com.example.ui.theme.performExpressiveConfirm
import com.example.ui.theme.performExpressiveTick
import com.example.ui.theme.rememberMorph
import com.example.viewmodel.DhikrHapticFeedback
import com.example.viewmodel.ZikirmatikViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.util.concurrent.CancellationException

enum class ZikirMode {
    ZIKIRMATIK,
    TESBIHAT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZikirmatikScreen(
    onNavigateBack: () -> Unit,
    bottomContentPadding: Dp = AppDimens.FloatingBottomBarSpace,
    viewModel: ZikirmatikViewModel = viewModel(),
    activeMode: ZikirMode = ZikirMode.ZIKIRMATIK,
    onModeChange: ((ZikirMode) -> Unit)? = null
) {
    PredictiveBackHandler { progress ->
        try {
            progress.collect { }
            onNavigateBack()
        } catch (_: CancellationException) {
        }
    }

    val context = LocalContext.current
    val view = LocalView.current
    val reducedMotion = LocalReducedMotion.current
    val dhikrState by viewModel.dhikrState.collectAsState()
    val customDhikrs by viewModel.customDhikrs.collectAsState()
    val isSoundEnabled by viewModel.isSoundEnabled.collectAsState()
    val isVibrationEnabled by viewModel.isVibrationEnabled.collectAsState()

    var showResetDialog by remember { mutableStateOf(false) }
    var showPresetSheet by remember { mutableStateOf(false) }
    var showCustomTargetDialog by remember { mutableStateOf(false) }
    var isPressed by remember { mutableStateOf(false) }
    var localMode by remember { mutableStateOf(activeMode) }
    LaunchedEffect(activeMode) {
        if (onModeChange != null) localMode = activeMode
    }
    val selectedMode = if (onModeChange != null) activeMode else localMode
    val setMode: (ZikirMode) -> Unit = { mode ->
        if (onModeChange != null) {
            onModeChange(mode)
        } else {
            localMode = mode
        }
    }

    val vibrator = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun triggerHardwareVibrate(isMilestone: Boolean) {
        if (!isVibrationEnabled) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (isMilestone) {
                    VibrationEffect.createWaveform(longArrayOf(0, 150, 80, 250), -1)
                } else {
                    VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE)
                }
                vibrator?.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                if (isMilestone) {
                    vibrator?.vibrate(longArrayOf(0, 150, 80, 250), -1)
                } else {
                    vibrator?.vibrate(35)
                }
            }
        } catch (_: Exception) {
        }
    }

    LaunchedEffect(isVibrationEnabled) {
        viewModel.hapticEvent.collectLatest { event ->
            if (!isVibrationEnabled) return@collectLatest
            when (event) {
                is DhikrHapticFeedback.Light -> triggerHardwareVibrate(false)
                is DhikrHapticFeedback.MediumCheckpoint,
                is DhikrHapticFeedback.LongMilestone -> triggerHardwareVibrate(true)
            }
        }
    }

    var tapBurst by remember { mutableStateOf(false) }
    LaunchedEffect(dhikrState.count) {
        if (!reducedMotion && dhikrState.count > 0) {
            tapBurst = true
            delay(170L)
            tapBurst = false
        }
    }

    val scaleAnim by animateFloatAsState(
        targetValue = if (tapBurst && !reducedMotion) 0.96f else 1f,
        animationSpec = ExpressiveMotion.bouncySpring(reducedMotion),
        label = "button_scale"
    )

    val progress = if (dhikrState.target > 0) {
        (dhikrState.count.toFloat() / dhikrState.target.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val isTargetReached = dhikrState.target > 0 && dhikrState.count >= dhikrState.target
    val interactionSource = remember { MutableInteractionSource() }

    val dialMorph = rememberMorph(ExpressivePolygons.Circle, ExpressivePolygons.Scallop)
    val dialMorphProgress by animateFloatAsState(
        targetValue = when {
            isTargetReached -> 1f
            tapBurst && !reducedMotion -> 0.55f
            else -> 0f
        },
        animationSpec = ExpressiveMotion.bouncySpring(reducedMotion),
        label = "zikir_dial_morph"
    )
    val dialShape = remember(dialMorph, dialMorphProgress) {
        MorphPolygonShape(dialMorph, dialMorphProgress)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("zikirmatik_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .padding(horizontal = AppDimens.ScreenHorizontal)
                .padding(top = AppDimens.SpaceXS, bottom = bottomContentPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
        ) {
            // Top segmented switch: Zikirmatik / Tesbihat
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("zikir_mode_segmented_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ZikirModeSegmentPill(
                        label = "Zikirmatik",
                        selected = selectedMode == ZikirMode.ZIKIRMATIK,
                        onClick = {
                            view.performExpressiveTick()
                            setMode(ZikirMode.ZIKIRMATIK)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("zikir_mode_tab_zikirmatik")
                    )
                    ZikirModeSegmentPill(
                        label = "Tesbihat",
                        selected = selectedMode == ZikirMode.TESBIHAT,
                        onClick = {
                            view.performExpressiveTick()
                            setMode(ZikirMode.TESBIHAT)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("zikir_mode_tab_tesbihat")
                    )
                }
            }

            if (selectedMode == ZikirMode.TESBIHAT) {
                TesbihatContent(
                    onTriggerVibrate = { milestone -> triggerHardwareVibrate(milestone) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)
            ) {
                IconButton(
                    onClick = { viewModel.toggleSound() },
                    modifier = Modifier.testTag("zikirmatik_sound_toggle_button")
                ) {
                    Icon(
                        imageVector = if (isSoundEnabled) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
                        contentDescription = if (isSoundEnabled) "Sesi kapat" else "Sesi aç",
                        tint = if (isSoundEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    onClick = { showPresetSheet = true },
                    shape = RoundedCornerShape(AppDimens.ControlRadius),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .testTag("zikirmatik_preset_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceXS),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = dhikrState.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = "Zikir değiştir",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(
                    onClick = { viewModel.toggleVibration() },
                    modifier = Modifier.testTag("zikirmatik_vibration_toggle_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Vibration,
                        contentDescription = if (isVibrationEnabled) "Titreşimi kapat" else "Titreşimi aç",
                        tint = if (isVibrationEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = { showResetDialog = true },
                    modifier = Modifier.testTag("zikirmatik_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Sayacı sıfırla",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (dhikrState.arabicText.isNotBlank()) {
                Text(
                    text = dhikrState.arabicText,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Target selector chips
            val targets = listOf(33, 66, 99, 100)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS),
                verticalAlignment = Alignment.CenterVertically,
                contentPadding = PaddingValues(horizontal = AppDimens.SpaceXXS)
            ) {
                items(targets) { targetValue ->
                    val isSelected = dhikrState.target == targetValue
                    FilterChip(
                        selected = isSelected,
                        onClick = { viewModel.setTarget(targetValue) },
                        label = {
                            Text(
                                text = "$targetValue",
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier
                            .heightIn(min = AppDimens.MinTouchTarget)
                            .testTag("target_chip_$targetValue")
                    )
                }

                item {
                    val isCustom = dhikrState.target !in targets && dhikrState.target > 0
                    FilterChip(
                        selected = isCustom,
                        onClick = { showCustomTargetDialog = true },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = if (isCustom) "${dhikrState.target}" else "Özel",
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier
                            .heightIn(min = AppDimens.MinTouchTarget)
                            .testTag("target_chip_custom")
                    )
                }
            }

            // Main morphing counter dial (Circle -> Scallop on tap/target)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(AppDimens.CardRadius))
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = true),
                        role = Role.Button,
                        onClick = {
                            if (dhikrState.target > 0 && dhikrState.count + 1 == dhikrState.target) {
                                view.performExpressiveConfirm()
                            } else {
                                view.performExpressiveTick()
                            }
                            viewModel.incrementCount()
                        }
                    )
                    .semantics {
                        contentDescription = "Zikir sayacı: ${dhikrState.count}, hedef ${dhikrState.target}. Artırmak için dokunun."
                    }
                    .testTag("zikirmatik_touch_area"),
                contentAlignment = Alignment.Center
            ) {
                val dialSize = minOf(maxWidth - 24.dp, maxHeight - 16.dp, 280.dp).coerceAtLeast(200.dp)
                val ringSize = dialSize - 30.dp

                Box(
                    modifier = Modifier
                        .size(dialSize)
                        .scale(scaleAnim)
                        .clip(dialShape)
                        .background(
                            if (isTargetReached) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            }
                        )
                        .border(
                            width = if (isTargetReached) 2.dp else 1.5.dp,
                            color = if (isTargetReached) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                            shape = dialShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.size(ringSize),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        strokeWidth = 8.dp,
                        strokeCap = StrokeCap.Round
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "${dhikrState.count}",
                            fontFamily = DisplayFontFamily,
                            fontSize = 72.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isTargetReached) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.testTag("zikir_count_display")
                        )

                        Text(
                            text = when {
                                isTargetReached -> "Hedef tamamlandı"
                                dhikrState.target > 0 -> "${dhikrState.count} / ${dhikrState.target}"
                                else -> "Sınırsız"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Spacer(modifier = Modifier.height(AppDimens.SpaceXXS))

                        Text(
                            text = "Saymak için dokun",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Bottom summary card
            Surface(
                shape = RoundedCornerShape(AppDimens.CardRadius),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceSM),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Toplam çekilen",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${dhikrState.totalCount} zikir",
                            style = PrayerTimeTextStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Geri bildirim",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = when {
                                isSoundEnabled && isVibrationEnabled -> "Ses · Titreşim"
                                isSoundEnabled -> "Sesli"
                                isVibrationEnabled -> "Titreşim"
                                else -> "Sessiz"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            } // end ZikirMode.ZIKIRMATIK branch
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(AppDimens.CardRadius),
            title = { Text("Sayacı sıfırla") },
            text = {
                Text(
                    text = "Mevcut zikir sayacını sıfırlamak istiyor musunuz? Toplam zikir kaydınız korunur.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.resetCount()
                        showResetDialog = false
                    },
                    modifier = Modifier.testTag("confirm_reset_button")
                ) {
                    Text("Sıfırla")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("İptal")
                }
            }
        )
    }

    if (showCustomTargetDialog) {
        var inputTargetText by remember { mutableStateOf("${dhikrState.target}") }
        AlertDialog(
            onDismissRequest = { showCustomTargetDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(AppDimens.CardRadius),
            title = { Text("Özel hedef sayısı") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceXS)) {
                    Text(
                        text = "Çekmek istediğiniz zikir hedefini girin.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = inputTargetText,
                        onValueChange = { inputTargetText = it.filter { char -> char.isDigit() } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_target_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = inputTargetText.toIntOrNull()
                        if (parsed != null && parsed > 0) viewModel.setTarget(parsed)
                        showCustomTargetDialog = false
                    },
                    modifier = Modifier.testTag("confirm_custom_target_button")
                ) {
                    Text("Kaydet")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomTargetDialog = false }) {
                    Text("İptal")
                }
            }
        )
    }

    if (showPresetSheet) {
        var newDhikrTitle by remember { mutableStateOf("") }
        var newDhikrTarget by remember { mutableStateOf("100") }
        var isAddingCustom by remember { mutableStateOf(false) }

        ModalBottomSheet(
            onDismissRequest = { showPresetSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            dragHandle = {
                LiquidGlassSheetHeader {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Zikir seçimi",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        TextButton(
                            onClick = { isAddingCustom = !isAddingCustom },
                            modifier = Modifier.testTag("toggle_add_custom_dhikr_button")
                        ) {
                            Icon(
                                imageVector = if (isAddingCustom) Icons.Default.Check else Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isAddingCustom) "Kapat" else "Yeni ekle")
                        }
                    }
                }
            },
            modifier = Modifier.testTag("zikir_selection_sheet")
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.SpaceLG)
                    .padding(top = AppDimens.SpaceXS, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
            ) {

                if (isAddingCustom) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(AppDimens.CardRadius),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(AppDimens.SpaceMD),
                                verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                            ) {
                                Text(
                                    text = "Yeni özel zikir",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                OutlinedTextField(
                                    value = newDhikrTitle,
                                    onValueChange = { newDhikrTitle = it },
                                    label = { Text("Zikir adı") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("new_dhikr_title_input")
                                )
                                OutlinedTextField(
                                    value = newDhikrTarget,
                                    onValueChange = { newDhikrTarget = it.filter { c -> c.isDigit() } },
                                    label = { Text("Hedef sayı") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("new_dhikr_target_input")
                                )
                                Button(
                                    onClick = {
                                        if (newDhikrTitle.isNotBlank()) {
                                            viewModel.addCustomDhikr(newDhikrTitle, newDhikrTarget.toIntOrNull() ?: 100)
                                            showPresetSheet = false
                                        }
                                    },
                                    shape = RoundedCornerShape(AppDimens.ControlRadius),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = AppDimens.MinTouchTarget)
                                        .testTag("save_custom_dhikr_button")
                                ) {
                                    Text("Kaydet ve başla")
                                }
                            }
                        }
                    }
                }

                if (customDhikrs.isNotEmpty()) {
                    item {
                        Text(
                            text = "Özel zikirleriniz",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    items(customDhikrs) { custom ->
                        val isSelected = dhikrState.title == custom.title
                        Surface(
                            onClick = {
                                viewModel.selectCustomDhikr(custom)
                                showPresetSheet = false
                            },
                            shape = RoundedCornerShape(AppDimens.CardRadius),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = AppDimens.SpaceMD, end = AppDimens.SpaceXXS, top = AppDimens.SpaceSM, bottom = AppDimens.SpaceSM),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = custom.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Hedef: ${custom.target}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { viewModel.deleteCustomDhikr(custom) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = "Zikri sil",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "Hazır zikirler",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                items(viewModel.availablePresets) { preset ->
                    val isSelected = dhikrState.title == preset.title
                    Surface(
                        onClick = {
                            viewModel.selectPreset(preset)
                            showPresetSheet = false
                        },
                        shape = RoundedCornerShape(AppDimens.CardRadius),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppDimens.SpaceMD),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = preset.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = preset.meaning,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(AppDimens.SpaceSM))
                            Text(
                                text = preset.arabic,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZikirModeSegmentPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.heightIn(min = AppDimens.MinTouchTarget)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

