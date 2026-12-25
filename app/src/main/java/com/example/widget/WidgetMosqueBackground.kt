package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.util.Log
import android.util.SizeF
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.os.BundleCompat
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import coil.size.Size
import com.example.data.local.AppDatabase
import com.example.data.local.MosqueBackgroundCatalog
import com.example.data.local.MosqueBackgroundPreferences
import com.example.data.local.MosqueBackgroundRepository
import com.example.data.local.MosqueImageLoader
import com.example.data.local.MosquePhotoPeriod
import com.example.data.local.ResolvedMosqueBackground
import com.example.data.local.entity.PrayerDayEntity
import com.example.data.repository.PrayerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal data class WidgetBitmapDimensions(
    val targetWidthPx: Int,
    val targetHeightPx: Int,
    val cornerRadiusPx: Float
)

internal data class CropRectFloat(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

internal object WidgetMosqueBackground {

    private const val TAG = "WidgetMosqueBg"
    private const val CACHE_DIR_NAME = "widget_mosque_bitmap_cache"
    private const val MAX_DISK_CACHE_FILES = 16
    private const val KEY_RENDER_VERSION = "v1"

    const val MAX_WIDGET_BITMAP_WIDTH_PX = 720
    const val MAX_WIDGET_BITMAP_HEIGHT_PX = 720
    const val MAX_WIDGET_BITMAP_PIXELS = 380_000
    const val WIDGET_CORNER_RADIUS_DP = 28f

    fun dpSizeKey(size: DpSize): Pair<Int, Int> =
        size.width.value.roundToInt().coerceAtLeast(1) to size.height.value.roundToInt().coerceAtLeast(1)

    fun calculateTargetBitmapDimensions(
        widthDp: Float,
        heightDp: Float,
        density: Float,
        cornerRadiusDp: Float = WIDGET_CORNER_RADIUS_DP,
        maxWidthPx: Int = MAX_WIDGET_BITMAP_WIDTH_PX,
        maxHeightPx: Int = MAX_WIDGET_BITMAP_HEIGHT_PX,
        maxPixels: Int = MAX_WIDGET_BITMAP_PIXELS
    ): WidgetBitmapDimensions {
        val safeDensity = density.takeIf { it > 0f } ?: 1f
        val safeWidthDp = widthDp.takeIf { it > 0f } ?: 160f
        val safeHeightDp = heightDp.takeIf { it > 0f } ?: 120f

        val rawWidthPx = (safeWidthDp * safeDensity).coerceAtLeast(1f)
        val rawHeightPx = (safeHeightDp * safeDensity).coerceAtLeast(1f)

        val scaleW = if (rawWidthPx > maxWidthPx) maxWidthPx / rawWidthPx else 1f
        val scaleH = if (rawHeightPx > maxHeightPx) maxHeightPx / rawHeightPx else 1f
        var scale = min(scaleW, scaleH)

        val scaledPixels = (rawWidthPx * scale) * (rawHeightPx * scale)
        if (scaledPixels > maxPixels && maxPixels > 0) {
            val pixelScale = kotlin.math.sqrt(maxPixels / scaledPixels)
            scale *= pixelScale
        }

        val targetW = kotlin.math.floor((rawWidthPx * scale).toDouble()).toInt().coerceIn(1, maxWidthPx)
        val targetH = kotlin.math.floor((rawHeightPx * scale).toDouble()).toInt().coerceIn(1, maxHeightPx)
        val rawCornerPx = cornerRadiusDp.coerceAtLeast(0f) * safeDensity * scale
        val clampedCornerPx = rawCornerPx.coerceAtMost(min(targetW, targetH) / 2f)

        return WidgetBitmapDimensions(
            targetWidthPx = targetW,
            targetHeightPx = targetH,
            cornerRadiusPx = clampedCornerPx
        )
    }

    fun calculateCenterCropRect(
        srcWidth: Int,
        srcHeight: Int,
        targetWidth: Int,
        targetHeight: Int
    ): CropRectFloat {
        val safeSrcW = srcWidth.coerceAtLeast(1).toFloat()
        val safeSrcH = srcHeight.coerceAtLeast(1).toFloat()
        val safeTargetW = targetWidth.coerceAtLeast(1).toFloat()
        val safeTargetH = targetHeight.coerceAtLeast(1).toFloat()

        val srcRatio = safeSrcW / safeSrcH
        val targetRatio = safeTargetW / safeTargetH

        return if (srcRatio > targetRatio) {
            // Source is wider than target -> crop left & right evenly
            val cropW = safeSrcH * targetRatio
            val left = ((safeSrcW - cropW) / 2f).coerceAtLeast(0f)
            CropRectFloat(
                left = left,
                top = 0f,
                right = (left + cropW).coerceAtMost(safeSrcW),
                bottom = safeSrcH
            )
        } else {
            // Source is taller than or equal to target -> crop top & bottom evenly
            val cropH = safeSrcW / targetRatio
            val top = ((safeSrcH - cropH) / 2f).coerceAtLeast(0f)
            CropRectFloat(
                left = 0f,
                top = top,
                right = safeSrcW,
                bottom = (top + cropH).coerceAtMost(safeSrcH)
            )
        }
    }

    fun buildProcessedBitmapCacheKey(
        imageUrl: String,
        targetWidthPx: Int,
        targetHeightPx: Int,
        requestedPeriod: MosquePhotoPeriod,
        usedFallbackPeriod: Boolean,
        cornerRadiusPx: Int
    ): String {
        return "$KEY_RENDER_VERSION|$imageUrl|${targetWidthPx}x${targetHeightPx}|" +
            "${requestedPeriod.key}|fb=$usedFallbackPeriod|r=$cornerRadiusPx"
    }

    fun cacheFileNameForKey(cacheKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(cacheKey.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "$digest.png"
    }

    fun renderProcessedBitmap(
        source: Bitmap,
        dimensions: WidgetBitmapDimensions,
        requestedPeriod: MosquePhotoPeriod,
        usedFallbackPeriod: Boolean
    ): Bitmap {
        val targetW = dimensions.targetWidthPx.coerceAtLeast(1)
        val targetH = dimensions.targetHeightPx.coerceAtLeast(1)

        val contentBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        try {
            val contentCanvas = Canvas(contentBitmap)
            val crop = calculateCenterCropRect(
                srcWidth = max(1, source.width),
                srcHeight = max(1, source.height),
                targetWidth = targetW,
                targetHeight = targetH
            )
            val srcRect = Rect(
                crop.left.roundToInt().coerceIn(0, max(0, source.width - 1)),
                crop.top.roundToInt().coerceIn(0, max(0, source.height - 1)),
                crop.right.roundToInt().coerceIn(1, max(1, source.width)),
                crop.bottom.roundToInt().coerceIn(1, max(1, source.height))
            )
            val dstRect = RectF(0f, 0f, targetW.toFloat(), targetH.toFloat())
            val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            contentCanvas.drawBitmap(source, srcRect, dstRect, photoPaint)

            // Yedek dönem kullanıldıysa uygulama içiyle birebir aynı renk tonlaması
            if (usedFallbackPeriod) {
                val tintColor = when (requestedPeriod) {
                    MosquePhotoPeriod.DAWN -> Color.argb(107, 0x2B, 0x2A, 0x6E) // 0.42f
                    MosquePhotoPeriod.SUNSET -> Color.argb(87, 0xC2, 0x58, 0x19) // 0.34f
                    MosquePhotoPeriod.NIGHT -> Color.argb(143, 0x09, 0x0F, 0x22) // 0.56f
                    MosquePhotoPeriod.DAY -> Color.TRANSPARENT
                }
                if (tintColor != Color.TRANSPARENT) {
                    val tintPaint = Paint().apply { color = tintColor }
                    contentCanvas.drawRect(dstRect, tintPaint)
                }
            }

            // Uygulama içindeki hero kartla birebir aynı koyu gradyan perde
            val scrimShader = LinearGradient(
                0f,
                0f,
                0f,
                targetH.toFloat(),
                intArrayOf(
                    Color.argb(148, 0, 0, 0), // 0.58f
                    Color.argb(97, 0, 0, 0),  // 0.38f
                    Color.argb(153, 0, 0, 0), // 0.60f
                    Color.argb(199, 0, 0, 0)  // 0.78f
                ),
                floatArrayOf(0.0f, 0.45f, 0.78f, 1.0f),
                Shader.TileMode.CLAMP
            )
            val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = scrimShader }
            contentCanvas.drawRect(dstRect, scrimPaint)

            // 28dp köşe yarıçapını bitmap'e uygula (Android 12 altı RemoteViews uyumluluğu)
            val outputBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            val outCanvas = Canvas(outputBitmap)
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
            outCanvas.drawRoundRect(dstRect, dimensions.cornerRadiusPx, dimensions.cornerRadiusPx, maskPaint)

            val srcInPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            }
            outCanvas.drawBitmap(contentBitmap, 0f, 0f, srcInPaint)
            return outputBitmap
        } finally {
            if (!contentBitmap.isRecycled) {
                contentBitmap.recycle()
            }
        }
    }

    fun resolveCandidateWidgetDpSizes(
        context: Context,
        glanceId: GlanceId,
        defaultSize: DpSize
    ): List<DpSize> {
        val appContext = context.applicationContext
        val collected = linkedMapOf<Pair<Int, Int>, DpSize>()

        runCatching {
            val appWidgetId = GlanceAppWidgetManager(appContext).getAppWidgetId(glanceId)
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val appWidgetManager = AppWidgetManager.getInstance(appContext)
                val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val exactSizes = BundleCompat.getParcelableArrayList(
                        options,
                        AppWidgetManager.OPTION_APPWIDGET_SIZES,
                        SizeF::class.java
                    )
                    exactSizes?.forEach { sizeF ->
                        if (sizeF.width > 0f && sizeF.height > 0f) {
                            val dpSize = DpSize(sizeF.width.dp, sizeF.height.dp)
                            collected[dpSizeKey(dpSize)] = dpSize
                        }
                    }
                }
                if (collected.isEmpty()) {
                    val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
                    val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
                    val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
                    val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
                    if (minW > 0 && maxH > 0) {
                        val portrait = DpSize(minW.dp, maxH.dp)
                        collected[dpSizeKey(portrait)] = portrait
                    }
                    if (maxW > 0 && minH > 0) {
                        val landscape = DpSize(maxW.dp, minH.dp)
                        collected[dpSizeKey(landscape)] = landscape
                    }
                }
            }
        }

        if (collected.isEmpty()) {
            collected[dpSizeKey(defaultSize)] = defaultSize
        }
        return collected.values.toList()
    }

    suspend fun loadWidgetMosqueBitmaps(
        context: Context,
        candidateSizes: List<DpSize>,
        today: PrayerDayEntity? = null
    ): Map<Pair<Int, Int>, Bitmap> = withContext(Dispatchers.IO) {
        if (candidateSizes.isEmpty()) return@withContext emptyMap()

        runCatching {
            val appContext = context.applicationContext
            MosqueBackgroundPreferences.ensureInitialized(appContext)
            val prefs = MosqueBackgroundPreferences.settings.value
            if (!prefs.enabled || !prefs.showOnWidgets) {
                return@withContext emptyMap()
            }

            val resolved = resolveWidgetMosqueBackground(appContext, today)
                ?: return@withContext emptyMap()

            val density = appContext.resources.displayMetrics.density.takeIf { it > 0f } ?: 1f
            val cacheDir = File(appContext.cacheDir, CACHE_DIR_NAME).apply {
                if (!exists()) mkdirs()
            }

            val resultMap = linkedMapOf<Pair<Int, Int>, Bitmap>()
            val missingEntries = mutableListOf<Triple<Pair<Int, Int>, WidgetBitmapDimensions, File>>()

            for (dpSize in candidateSizes) {
                val keyPair = dpSizeKey(dpSize)
                if (resultMap.containsKey(keyPair)) continue

                val dims = calculateTargetBitmapDimensions(
                    widthDp = dpSize.width.value,
                    heightDp = dpSize.height.value,
                    density = density
                )
                val cacheKey = buildProcessedBitmapCacheKey(
                    imageUrl = resolved.imageUrl,
                    targetWidthPx = dims.targetWidthPx,
                    targetHeightPx = dims.targetHeightPx,
                    requestedPeriod = resolved.requestedPeriod,
                    usedFallbackPeriod = resolved.usedFallbackPeriod,
                    cornerRadiusPx = dims.cornerRadiusPx.roundToInt()
                )
                val cacheFile = File(cacheDir, cacheFileNameForKey(cacheKey))
                val cachedBitmap = if (cacheFile.exists() && cacheFile.length() > 0L) {
                    runCatching { BitmapFactory.decodeFile(cacheFile.absolutePath) }.getOrNull()
                } else {
                    null
                }

                if (cachedBitmap != null) {
                    resultMap[keyPair] = cachedBitmap
                } else {
                    missingEntries.add(Triple(keyPair, dims, cacheFile))
                }
            }

            if (missingEntries.isEmpty()) {
                return@withContext resultMap
            }

            val sourceBitmap = fetchSourceBitmapWithPolicy(
                context = appContext,
                imageUrl = resolved.imageUrl,
                wifiOnly = prefs.wifiOnly
            ) ?: return@withContext resultMap

            for ((keyPair, dims, cacheFile) in missingEntries) {
                runCatching {
                    val processed = renderProcessedBitmap(
                        source = sourceBitmap,
                        dimensions = dims,
                        requestedPeriod = resolved.requestedPeriod,
                        usedFallbackPeriod = resolved.usedFallbackPeriod
                    )
                    writeBitmapAtomically(processed, cacheFile)
                    resultMap[keyPair] = processed
                }.onFailure {
                    Log.w(TAG, "Failed rendering widget mosque bitmap for $keyPair", it)
                }
            }

            pruneOldCacheFiles(cacheDir)
            resultMap
        }.getOrElse { error ->
            Log.w(TAG, "Unable to prepare widget mosque bitmap", error)
            emptyMap()
        }
    }

    fun selectWidgetBitmapForSize(
        bitmaps: Map<Pair<Int, Int>, Bitmap>,
        size: DpSize
    ): Bitmap? {
        if (bitmaps.isEmpty()) return null
        val exactKey = dpSizeKey(size)
        bitmaps[exactKey]?.let { return it }

        val targetRatio = (size.width.value.coerceAtLeast(1f) / size.height.value.coerceAtLeast(1f))
        return bitmaps.minByOrNull { (dims, _) ->
            val candidateRatio = dims.first.toFloat() / dims.second.coerceAtLeast(1).toFloat()
            abs(candidateRatio - targetRatio)
        }?.value
    }

    private suspend fun resolveWidgetMosqueBackground(
        appContext: Context,
        today: PrayerDayEntity?
    ): ResolvedMosqueBackground? {
        val catalog = MosqueBackgroundRepository.ensureLoaded(appContext)
        val todayIso = LocalDate.now().toString()
        val effectiveToday = today ?: runCatching {
            val prayerDao = AppDatabase.getInstance(appContext).prayerDao()
            prayerDao.getDay(todayIso) ?: prayerDao.getLatestDay()
        }.getOrNull()

        val selectedCity = effectiveToday?.city?.ifBlank { null }
            ?: runCatching {
                AppDatabase.getInstance(appContext).alarmSettingsDao().getSettings()?.selectedCity
            }.getOrNull()?.ifBlank { null }
            ?: PrayerRepository.DEFAULT_CITY

        val requestedPeriod = MosqueBackgroundCatalog.resolvePeriod(LocalTime.now(), effectiveToday)
        return MosqueBackgroundCatalog.resolveBackground(
            catalog = catalog,
            selectedCityName = selectedCity,
            requestedPeriod = requestedPeriod,
            date = LocalDate.now()
        )
    }

    private suspend fun fetchSourceBitmapWithPolicy(
        context: Context,
        imageUrl: String,
        wifiOnly: Boolean
    ): Bitmap? {
        val isMetered = MosqueImageLoader.isActiveNetworkMetered(context)
        val networkPolicy = MosqueImageLoader.networkCachePolicyFor(
            wifiOnly = wifiOnly,
            isNetworkMetered = isMetered
        )
        val imageLoader = MosqueImageLoader.get(context)
        val request = ImageRequest.Builder(context)
            .data(imageUrl)
            .networkCachePolicy(networkPolicy)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .allowHardware(false)
            .size(Size.ORIGINAL)
            .scale(Scale.FILL)
            .build()

        val outcome = imageLoader.execute(request)
        return if (outcome is SuccessResult) {
            (outcome.drawable as? BitmapDrawable)?.bitmap
                ?: runCatching { outcome.drawable.toBitmap(config = Bitmap.Config.ARGB_8888) }.getOrNull()
        } else {
            null
        }
    }

    private fun writeBitmapAtomically(bitmap: Bitmap, targetFile: File) {
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        runCatching {
            FileOutputStream(tempFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.flush()
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
        }.onFailure {
            if (tempFile.exists()) tempFile.delete()
        }
    }

    private fun pruneOldCacheFiles(cacheDir: File) {
        runCatching {
            val files = cacheDir.listFiles()?.filter { it.isFile && it.name.endsWith(".png") } ?: return
            if (files.size <= MAX_DISK_CACHE_FILES) return
            files.sortedByDescending { it.lastModified() }
                .drop(MAX_DISK_CACHE_FILES)
                .forEach { it.delete() }
        }
    }
}
