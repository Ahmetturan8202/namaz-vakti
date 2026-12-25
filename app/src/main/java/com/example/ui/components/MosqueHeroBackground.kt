package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.MosqueBackgroundCatalog
import com.example.data.local.MosqueBackgroundPreferences
import com.example.data.local.MosqueBackgroundRepository
import com.example.data.local.MosqueImageLoader
import com.example.data.local.MosquePhotoPeriod
import com.example.data.local.ResolvedMosqueBackground
import com.example.data.local.entity.PrayerDayEntity
import com.example.ui.theme.AppDimens
import com.example.ui.theme.LiquidGlassSheetHeader
import com.example.ui.theme.performExpressiveTick
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun rememberResolvedMosqueBackground(
    today: PrayerDayEntity?,
    cityName: String
): ResolvedMosqueBackground? {
    val context = LocalContext.current
    LaunchedEffect(context) {
        MosqueBackgroundPreferences.ensureInitialized(context)
        MosqueBackgroundRepository.ensureLoaded(context)
    }
    val prefs by MosqueBackgroundPreferences.settings.collectAsStateWithLifecycle()
    val catalogState by MosqueBackgroundRepository.catalog.collectAsStateWithLifecycle()
    val catalog = catalogState

    var isResumed by remember { mutableStateOf(false) }
    var nowDate by remember { mutableStateOf(LocalDate.now()) }
    var nowTime by remember { mutableStateOf(LocalTime.now()) }

    LifecycleResumeEffect(Unit) {
        isResumed = true
        nowDate = LocalDate.now()
        nowTime = LocalTime.now()
        onPauseOrDispose { isResumed = false }
    }

    // Dakikalık vakit-dönem kontrolü (yalnızca ekran görünürken)
    LaunchedEffect(isResumed) {
        if (!isResumed) return@LaunchedEffect
        while (isActive) {
            delay(60_000L)
            nowDate = LocalDate.now()
            nowTime = LocalTime.now()
        }
    }

    if (!prefs.enabled || catalog == null) return null

    val effectiveCity = cityName.ifBlank { today?.city.orEmpty() }
    val requestedPeriod = remember(nowTime, today?.fajr, today?.sunrise, today?.dhuhr, today?.asr, today?.maghrib, today?.isha) {
        MosqueBackgroundCatalog.resolvePeriod(nowTime, today)
    }

    return remember(catalog, effectiveCity, requestedPeriod, nowDate) {
        MosqueBackgroundCatalog.resolveBackground(
            catalog = catalog,
            selectedCityName = effectiveCity,
            requestedPeriod = requestedPeriod,
            date = nowDate
        )
    }
}

@Composable
fun rememberIsNetworkMetered(): Boolean {
    val context = LocalContext.current
    var isMetered by remember(context) {
        mutableStateOf(MosqueImageLoader.isActiveNetworkMetered(context))
    }

    LifecycleResumeEffect(context) {
        isMetered = MosqueImageLoader.isActiveNetworkMetered(context)
        onPauseOrDispose { }
    }

    DisposableEffect(context) {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return@DisposableEffect onDispose { }
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                isMetered = MosqueImageLoader.isActiveNetworkMetered(context)
            }

            override fun onLost(network: Network) {
                isMetered = MosqueImageLoader.isActiveNetworkMetered(context)
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                isMetered = MosqueImageLoader.isActiveNetworkMetered(context)
            }
        }
        val registered = runCatching {
            cm.registerDefaultNetworkCallback(callback)
        }.isSuccess
        onDispose {
            if (registered) {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }

    return isMetered
}

@Composable
fun MosquePhotoBackdropLayer(
    background: ResolvedMosqueBackground,
    isPhotoLoaded: Boolean,
    wifiOnly: Boolean,
    onPhotoLoadedChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { MosqueImageLoader.get(context) }
    val latestBackground by rememberUpdatedState(background)
    val latestOnPhotoLoadedChanged by rememberUpdatedState(onPhotoLoadedChanged)
    val isMetered = rememberIsNetworkMetered()
    val networkPolicy = MosqueImageLoader.networkCachePolicyFor(
        wifiOnly = wifiOnly,
        isNetworkMetered = isMetered
    )

    Box(modifier = modifier) {
        AnimatedContent(
            targetState = background,
            transitionSpec = {
                fadeIn(animationSpec = tween(durationMillis = 800)) togetherWith
                    fadeOut(animationSpec = tween(durationMillis = 800))
            },
            label = "mosque_bg_crossfade",
            modifier = Modifier.fillMaxSize()
        ) { target ->
            var targetLoaded by remember(target.imageUrl) { mutableStateOf(false) }
            val request = remember(context, target.imageUrl, networkPolicy) {
                ImageRequest.Builder(context)
                    .data(target.imageUrl)
                    .networkCachePolicy(networkPolicy)
                    .crossfade(800)
                    .build()
            }

            Box(modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                    model = request,
                    imageLoader = imageLoader,
                    contentDescription = "${target.mosqueName} fotoğrafı",
                    contentScale = ContentScale.Crop,
                    onSuccess = {
                        targetLoaded = true
                        if (target.imageUrl == latestBackground.imageUrl) {
                            latestOnPhotoLoadedChanged(true)
                        }
                    },
                    onError = {
                        targetLoaded = false
                        if (target.imageUrl == latestBackground.imageUrl) {
                            latestOnPhotoLoadedChanged(false)
                        }
                    },
                    onLoading = { /* Keep previous loaded state until new result arrives */ },
                    modifier = Modifier.fillMaxSize()
                )

                // Yedek dönem kullanıldıysa uygun renk tonlaması (yalnızca fotoğraf yüklendiğinde)
                if (targetLoaded && target.usedFallbackPeriod) {
                    val tintOverlay = when (target.requestedPeriod) {
                        MosquePhotoPeriod.DAWN -> Color(0xFF2B2A6E).copy(alpha = 0.42f)
                        MosquePhotoPeriod.SUNSET -> Color(0xFFC25819).copy(alpha = 0.34f)
                        MosquePhotoPeriod.NIGHT -> Color(0xFF090F22).copy(alpha = 0.56f)
                        MosquePhotoPeriod.DAY -> Color.Transparent
                    }
                    if (tintOverlay != Color.Transparent) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(tintOverlay)
                        )
                    }
                }
            }
        }

        // Üstte ve altta koyu gradyan perde (yalnızca fotoğraf başarıyla yüklendiğinde)
        if (isPhotoLoaded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.58f),
                            0.45f to Color.Black.copy(alpha = 0.38f),
                            0.78f to Color.Black.copy(alpha = 0.60f),
                            1.0f to Color.Black.copy(alpha = 0.78f)
                        )
                    )
            )
        }
    }
}

@Composable
fun MosqueAttributionChip(
    background: ResolvedMosqueBackground,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(
                role = Role.Button,
                onClick = {
                    view.performExpressiveTick()
                    onClick()
                }
            )
            .semantics {
                contentDescription = "Cami fotoğrafı bilgisi: ${background.attributionLabel}. Detay ve kaynak sayfası için dokunun."
            }
            .testTag("mosque_attribution_chip"),
        contentAlignment = Alignment.CenterStart
    ) {
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.52f),
            border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.25f))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.PhotoCamera,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.94f),
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = background.attributionLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = Color.White.copy(alpha = 0.94f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MosqueAttributionBottomSheet(
    background: ResolvedMosqueBackground,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current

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
                            text = background.mosqueName,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = background.cityName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = background.requestedPeriod.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        },
        modifier = Modifier.testTag("mosque_attribution_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.ScreenHorizontal)
                .padding(top = AppDimens.SpaceSM, bottom = AppDimens.SpaceXL),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
        ) {
            Surface(
                shape = RoundedCornerShape(AppDimens.CardRadius),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppDimens.SpaceMD),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceSM)
                ) {
                    AttributionDetailRow(
                        icon = Icons.Outlined.Mosque,
                        label = "Cami",
                        value = "${background.mosqueName} (${background.cityName})"
                    )
                    AttributionDetailRow(
                        icon = Icons.Outlined.Person,
                        label = "Fotoğrafçı",
                        value = background.displayAuthor
                    )
                    AttributionDetailRow(
                        icon = Icons.Outlined.Balance,
                        label = "Lisans",
                        value = background.license
                    )
                    AttributionDetailRow(
                        icon = if (background.usedFallbackPeriod) Icons.Outlined.WbTwilight else Icons.Outlined.CameraAlt,
                        label = "Çekim dönemi",
                        value = if (background.usedFallbackPeriod) {
                            "${background.actualPeriod.label} (yedek · ${background.requestedPeriod.label} tonlamalı)"
                        } else {
                            background.actualPeriod.label
                        }
                    )
                }
            }

            Button(
                onClick = {
                    view.performExpressiveTick()
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(background.commonsUrl)).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        context.startActivity(intent)
                    }.onFailure {
                        Toast.makeText(context, "Tarayıcı açılamadı.", Toast.LENGTH_SHORT).show()
                    }
                },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = AppDimens.MinTouchTarget)
                    .testTag("mosque_open_commons_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Wikimedia Commons'ta gör",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun AttributionDetailRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
