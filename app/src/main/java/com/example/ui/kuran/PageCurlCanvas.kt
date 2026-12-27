package com.example.ui.kuran

import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

/**
 * Alt bar butonlarından veya kenar dokunuşlarından gerçek kıvrılma animasyonu tetiklemek için.
 */
@Stable
class PageCurlController {
    internal var onAnimateRequest: ((CurlTurnDirection) -> Unit)? = null

    fun turnNext() {
        onAnimateRequest?.invoke(CurlTurnDirection.NEXT)
    }

    fun turnPrev() {
        onAnimateRequest?.invoke(CurlTurnDirection.PREV)
    }
}

/**
 * Mushaf PDF sayfaları için 60fps gerçek sayfa kıvrılma (page curl) + yakınlaştırma (1x-3x)
 * bileşeni. Sürükleme sırasında yeniden PDF render yapılmaz; önceden hazırlanmış Bitmap'ler
 * doğrudan Android Canvas üzerinde katlanır, arka yüzü yansıtılır ve gölgelendirilir.
 *
 * RTL Mushaf kuralı:
 * - Sonraki sayfa (`page + 1`): SOL kenardan SAĞA sürükle.
 * - Önceki sayfa (`page - 1`): SAĞ kenardan SOLA sürükle.
 */
@Composable
fun MushafPageCurlView(
    currentPage: Int,
    totalPages: Int,
    currentBitmap: Bitmap?,
    nextBitmap: Bitmap?,
    prevBitmap: Bitmap?,
    nightMode: Boolean,
    controller: PageCurlController,
    onPageChanged: (Int) -> Unit,
    onToggleControls: () -> Unit,
    onPlayTurnSound: () -> Unit,
    modifier: Modifier = Modifier,
    onPageTap: (tap: Offset, viewSize: IntSize, zoom: Float, pan: Offset) -> Boolean = { _, _, _, _ -> false }
) {
    val scope = rememberCoroutineScope()
    val viewConfig = LocalViewConfiguration.current

    val canGoNext = currentPage < totalPages
    val canGoPrev = currentPage > 0

    val latestCanGoNext by rememberUpdatedState(canGoNext)
    val latestCanGoPrev by rememberUpdatedState(canGoPrev)
    val latestCurrentPage by rememberUpdatedState(currentPage)
    val latestOnPageChanged by rememberUpdatedState(onPageChanged)
    val latestOnPlaySound by rememberUpdatedState(onPlayTurnSound)
    val latestOnPageTap by rememberUpdatedState(onPageTap)

    // Yakınlaştırma / kaydırma (1x - 3x)
    var zoomScale by remember(currentPage) { mutableFloatStateOf(1f) }
    var panOffset by remember(currentPage) { mutableStateOf(Offset.Zero) }
    val latestZoomScale by rememberUpdatedState(zoomScale)

    // Kıvrılma animasyon durumu
    val curlProgress = remember { Animatable(0f) }
    var activeDirection by remember { mutableStateOf(CurlTurnDirection.NONE) }
    var touchYFraction by remember { mutableFloatStateOf(0.55f) }
    var isAnimating by remember { mutableStateOf(false) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    val paperBgColor = if (nightMode) Color(0xFF141210) else Color(0xFFF3ECE1)
    val pageFillInt = if (nightMode) 0xFF141210.toInt() else 0xFFFCF8F2.toInt()
    val backPaperTintInt = if (nightMode) 0xE6221D18.toInt() else 0xEEF3E9D8.toInt()
    val spineShadowColor = if (nightMode) 0x66000000 else 0x26000000

    fun launchCurlAnimation(direction: CurlTurnDirection, fromProgress: Float, complete: Boolean) {
        if (direction == CurlTurnDirection.NONE || isAnimating) return
        if (direction == CurlTurnDirection.NEXT && !latestCanGoNext) return
        if (direction == CurlTurnDirection.PREV && !latestCanGoPrev) return

        isAnimating = true
        activeDirection = direction
        if (complete) {
            latestOnPlaySound()
        }
        scope.launch {
            try {
                if (complete) {
                    curlProgress.snapTo(fromProgress.coerceIn(0f, 1f))
                    curlProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 270, easing = FastOutSlowInEasing)
                    )
                    val targetPage = if (direction == CurlTurnDirection.NEXT) {
                        (latestCurrentPage + 1).coerceAtMost(totalPages)
                    } else {
                        (latestCurrentPage - 1).coerceAtLeast(0)
                    }
                    latestOnPageChanged(targetPage)
                    curlProgress.snapTo(0f)
                    activeDirection = CurlTurnDirection.NONE
                } else {
                    curlProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                    activeDirection = CurlTurnDirection.NONE
                }
            } finally {
                isAnimating = false
            }
        }
    }

    // Dış kontrol (alt bar butonları) bağlantısı
    controller.onAnimateRequest = { dir ->
        if (!isAnimating && zoomScale <= 1.05f) {
            touchYFraction = 0.62f
            launchCurlAnimation(dir, fromProgress = 0.02f, complete = true)
        }
    }

    // Tekrarlanan Paint / Path / Matrix nesneleri (sürükleme sırasında allocation yok -> 60fps)
    val bitmapPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    val mirroredBitmapPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = 52 // ~%20 arka yüz mürekkep geçirgenliği
        }
    }
    val fillPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val shadowPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val clipPath = remember { Path() }
    val flapPath = remember { Path() }
    val reflectMatrix = remember { Matrix() }
    val dstRect = remember { RectF() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(paperBgColor)
            .onSizeChanged { containerSize = it }
            .pointerInput(currentPage, totalPages) {
                detectTapGestures(
                    onDoubleTap = { tapOffset ->
                        if (zoomScale > 1.2f) {
                            zoomScale = 1f
                            panOffset = Offset.Zero
                        } else {
                            zoomScale = 2.2f
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            panOffset = Offset(
                                x = ((cx - tapOffset.x) * 0.9f).coerceIn(-cx, cx),
                                y = ((cy - tapOffset.y) * 0.9f).coerceIn(-cy, cy)
                            )
                        }
                    },
                    onTap = { tapOffset ->
                        if (zoomScale > 1.05f) {
                            if (!latestOnPageTap(tapOffset, size, zoomScale, panOffset)) onToggleControls()
                        } else {
                            val edgeDir = PageCurlMath.resolveEdgeTap(
                                tapX = tapOffset.x,
                                width = size.width.toFloat(),
                                canGoNext = latestCanGoNext,
                                canGoPrev = latestCanGoPrev
                            )
                            when (edgeDir) {
                                CurlTurnDirection.NONE -> {
                                    if (!latestOnPageTap(tapOffset, size, zoomScale, panOffset)) onToggleControls()
                                }
                                else -> {
                                    touchYFraction = (tapOffset.y / size.height.coerceAtLeast(1)).coerceIn(0.15f, 0.85f)
                                    launchCurlAnimation(edgeDir, fromProgress = 0.02f, complete = true)
                                }
                            }
                        }
                    }
                )
            }
            .pointerInput(currentPage, totalPages) {
                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(firstDown.uptimeMillis, firstDown.position)

                    var dragAccumX = 0f
                    var isDraggingCurl = false
                    var dragDirection = CurlTurnDirection.NONE
                    val touchSlop = viewConfig.touchSlop
                    val widthF = size.width.toFloat().coerceAtLeast(1f)
                    val heightF = size.height.toFloat().coerceAtLeast(1f)

                    touchYFraction = (firstDown.position.y / heightF).coerceIn(0.1f, 0.9f)

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedChanges = event.changes.filter { it.pressed }
                        if (pressedChanges.isEmpty()) break

                        // Çoklu parmak (pinch-to-zoom)
                        if (pressedChanges.size >= 2) {
                            isDraggingCurl = false
                            if (activeDirection != CurlTurnDirection.NONE && !isAnimating) {
                                scope.launch {
                                    curlProgress.snapTo(0f)
                                    activeDirection = CurlTurnDirection.NONE
                                }
                            }
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val newScale = (zoomScale * zoomChange).coerceIn(1f, 3f)
                            zoomScale = newScale
                            if (newScale > 1.02f) {
                                val maxX = (size.width * (newScale - 1f)) / 2f
                                val maxY = (size.height * (newScale - 1f)) / 2f
                                panOffset = Offset(
                                    x = (panOffset.x + panChange.x).coerceIn(-maxX, maxX),
                                    y = (panOffset.y + panChange.y).coerceIn(-maxY, maxY)
                                )
                            } else {
                                panOffset = Offset.Zero
                            }
                            event.changes.forEach { it.consume() }
                            continue
                        }

                        val change = pressedChanges.first()
                        val delta = change.positionChange()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)

                        // Yakınlaştırılmışken tek parmak sayfayı kaydırır (pan)
                        if (latestZoomScale > 1.05f) {
                            val maxX = (size.width * (latestZoomScale - 1f)) / 2f
                            val maxY = (size.height * (latestZoomScale - 1f)) / 2f
                            panOffset = Offset(
                                x = (panOffset.x + delta.x).coerceIn(-maxX, maxX),
                                y = (panOffset.y + delta.y).coerceIn(-maxY, maxY)
                            )
                            change.consume()
                            continue
                        }

                        if (isAnimating) continue

                        dragAccumX += delta.x
                        if (!isDraggingCurl && abs(dragAccumX) > touchSlop) {
                            dragDirection = PageCurlMath.resolveDirectionFromDrag(
                                dragDeltaX = dragAccumX,
                                canGoNext = latestCanGoNext,
                                canGoPrev = latestCanGoPrev
                            )
                            if (dragDirection != CurlTurnDirection.NONE) {
                                isDraggingCurl = true
                                activeDirection = dragDirection
                            }
                        }

                        if (isDraggingCurl && dragDirection != CurlTurnDirection.NONE) {
                            touchYFraction = (change.position.y / heightF).coerceIn(0.1f, 0.9f)
                            val p = PageCurlMath.computeProgress(dragAccumX, widthF, dragDirection)
                            scope.launch { curlProgress.snapTo(p) }
                            change.consume()
                        }
                    }

                    if (isDraggingCurl && dragDirection != CurlTurnDirection.NONE) {
                        val velocityX = velocityTracker.calculateVelocity().x
                        val progressNow = PageCurlMath.computeProgress(dragAccumX, widthF, dragDirection)
                        val complete = PageCurlMath.shouldCompleteTurn(
                            progress = progressNow,
                            velocityX = velocityX,
                            direction = dragDirection
                        )
                        launchCurlAnimation(
                            direction = dragDirection,
                            fromProgress = progressNow,
                            complete = complete
                        )
                    }
                }
            }
            .testTag("mushaf_page_curl_canvas")
    ) {
        // Android sistem kenar-geri (edge back) hareketini sayfa kıvrılma bölgesinde devre dışı bırak (her kenar maks 200dp)
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(56.dp)
                .height(200.dp)
                .systemGestureExclusion()
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(56.dp)
                .height(200.dp)
                .systemGestureExclusion()
        )

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                    translationX = panOffset.x
                    translationY = panOffset.y
                    transformOrigin = TransformOrigin.Center
                }
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val progress = curlProgress.value
            val dir = activeDirection

            drawIntoCanvas { composeCanvas ->
                val nc = composeCanvas.nativeCanvas

                // Yardımcı: Bitmap'i aspect-ratio koruyarak sayfaya oturt
                fun drawFittedPage(bitmap: Bitmap?, paint: Paint) {
                    fillPaint.color = pageFillInt
                    fillPaint.shader = null
                    nc.drawRect(0f, 0f, w, h, fillPaint)
                    if (bitmap != null && !bitmap.isRecycled) {
                        val bw = bitmap.width.toFloat().coerceAtLeast(1f)
                        val bh = bitmap.height.toFloat().coerceAtLeast(1f)
                        val scale = min(w / bw, h / bh)
                        val drawW = bw * scale
                        val drawH = bh * scale
                        val left = (w - drawW) / 2f
                        val top = (h - drawH) / 2f
                        dstRect.set(left, top, left + drawW, top + drawH)
                        nc.drawBitmap(bitmap, null, dstRect, paint)
                    }
                }

                // 1. Durgun hal (sürükleme yok): tek net çizim
                if (dir == CurlTurnDirection.NONE || progress <= 0.001f) {
                    drawFittedPage(currentBitmap, bitmapPaint)
                    // Sağ cilt kenarı (omurga) hafif derinlik gölgesi
                    shadowPaint.shader = LinearGradient(
                        w, 0f, w - w * 0.04f, 0f,
                        intArrayOf(spineShadowColor, 0x00000000),
                        null,
                        Shader.TileMode.CLAMP
                    )
                    nc.drawRect(w - w * 0.04f, 0f, w, h, shadowPaint)
                    return@drawIntoCanvas
                }

                val fold = PageCurlMath.computeFoldLine(
                    progress = progress,
                    touchYFraction = touchYFraction,
                    width = w,
                    direction = dir
                )

                val topX = fold.topX
                val bottomX = fold.bottomX
                val dx = bottomX - topX
                val dy = h
                val lineLen = hypot(dx, dy).coerceAtLeast(1f)
                val nx = dy / lineLen   // fold doğrusuna dik birim vektör (sağa bakar)
                val ny = -dx / lineLen
                val foldAngleDeg = Math.toDegrees(atan2(dx.toDouble(), dy.toDouble())).toFloat()

                if (dir == CurlTurnDirection.NEXT) {
                    // --- SONRAKİ SAYFA (SOL -> SAĞA ÇEVRİLME) ---

                    // (a) Altta açığa çıkan SONRAKİ sayfa (sol bölge)
                    clipPath.reset()
                    clipPath.moveTo(0f, 0f)
                    clipPath.lineTo(topX, 0f)
                    clipPath.lineTo(bottomX, h)
                    clipPath.lineTo(0f, h)
                    clipPath.close()

                    nc.save()
                    nc.clipPath(clipPath)
                    drawFittedPage(nextBitmap, bitmapPaint)
                    // Kıvrılan yaprağın alttaki sonraki sayfaya düşürdüğü yumuşak gölge
                    shadowPaint.shader = LinearGradient(
                        fold.foldCenterX, 0f,
                        fold.foldCenterX - fold.curlShadowWidth * 1.15f, 0f,
                        intArrayOf(0x55000000, 0x1F000000, 0x00000000),
                        floatArrayOf(0f, 0.35f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    nc.drawRect(0f, 0f, w, h, shadowPaint)
                    nc.restore()

                    // (b) Mevcut sayfanın henüz katlanmamış düz kısmı (sağ bölge)
                    clipPath.reset()
                    clipPath.moveTo(topX, 0f)
                    clipPath.lineTo(w, 0f)
                    clipPath.lineTo(w, h)
                    clipPath.lineTo(bottomX, h)
                    clipPath.close()

                    nc.save()
                    nc.clipPath(clipPath)
                    drawFittedPage(currentBitmap, bitmapPaint)
                    // Katlanan arka yüzün düz sayfaya düşürdüğü hafif gölge
                    val castWidth = fold.curlShadowWidth * 1.45f
                    shadowPaint.shader = LinearGradient(
                        fold.foldCenterX + (w * progress * 0.42f).coerceAtMost(w * 0.34f), 0f,
                        fold.foldCenterX + (w * progress * 0.42f).coerceAtMost(w * 0.34f) + castWidth, 0f,
                        intArrayOf(0x42000000, 0x14000000, 0x00000000),
                        floatArrayOf(0f, 0.45f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    nc.drawRect(0f, 0f, w, h, shadowPaint)
                    nc.restore()

                    // (c) Katlanan kısmın arka yüzü (sol parçanın kat çizgisine göre ayna yansıması)
                    val flapDepth = (w * progress).coerceAtMost(w * 0.85f)
                    flapPath.reset()
                    flapPath.moveTo(topX, 0f)
                    flapPath.lineTo(topX + flapDepth, 0f)
                    flapPath.lineTo(bottomX + flapDepth, h)
                    flapPath.lineTo(bottomX, h)
                    flapPath.close()

                    nc.save()
                    nc.clipPath(flapPath)
                    // Soluk sıcak kağıt arka yüzü
                    fillPaint.color = backPaperTintInt
                    fillPaint.shader = null
                    nc.drawRect(0f, 0f, w, h, fillPaint)

                    // Mevcut sayfanın ayna görüntüsü (ince kağıt arkasından hafif görünüm)
                    reflectMatrix.reset()
                    reflectMatrix.postTranslate(-topX, 0f)
                    reflectMatrix.postRotate(foldAngleDeg)
                    reflectMatrix.postScale(-1f, 1f)
                    reflectMatrix.postRotate(-foldAngleDeg)
                    reflectMatrix.postTranslate(topX, 0f)
                    nc.save()
                    nc.concat(reflectMatrix)
                    if (currentBitmap != null && !currentBitmap.isRecycled) {
                        val bw = currentBitmap.width.toFloat().coerceAtLeast(1f)
                        val bh = currentBitmap.height.toFloat().coerceAtLeast(1f)
                        val scale = min(w / bw, h / bh)
                        val drawW = bw * scale
                        val drawH = bh * scale
                        val left = (w - drawW) / 2f
                        val top = (h - drawH) / 2f
                        dstRect.set(left, top, left + drawW, top + drawH)
                        nc.drawBitmap(currentBitmap, null, dstRect, mirroredBitmapPaint)
                    }
                    nc.restore()

                    // Silindirik kıvrılma ışık-gölge gradyanı (kat çizgisi boyunca)
                    val gradLen = flapDepth.coerceAtLeast(32f)
                    shadowPaint.shader = LinearGradient(
                        fold.foldCenterX, fold.foldCenterX * 0f,
                        fold.foldCenterX + nx * gradLen, ny * gradLen,
                        intArrayOf(
                            0x52000000,
                            0x14000000,
                            0x38FFFFFF,
                            0x08FFFFFF,
                            0x26000000
                        ),
                        floatArrayOf(0f, 0.14f, 0.34f, 0.72f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    nc.drawRect(0f, 0f, w, h, shadowPaint)
                    nc.restore()
                } else {
                    // --- ÖNCEKİ SAYFA (SAĞ -> SOLA ÇEVRİLME) ---

                    // (a) Altta açığa çıkan ÖNCEKİ sayfa (sağ bölge)
                    clipPath.reset()
                    clipPath.moveTo(topX, 0f)
                    clipPath.lineTo(w, 0f)
                    clipPath.lineTo(w, h)
                    clipPath.lineTo(bottomX, h)
                    clipPath.close()

                    nc.save()
                    nc.clipPath(clipPath)
                    drawFittedPage(prevBitmap, bitmapPaint)
                    shadowPaint.shader = LinearGradient(
                        fold.foldCenterX, 0f,
                        fold.foldCenterX + fold.curlShadowWidth * 1.15f, 0f,
                        intArrayOf(0x55000000, 0x1F000000, 0x00000000),
                        floatArrayOf(0f, 0.35f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    nc.drawRect(0f, 0f, w, h, shadowPaint)
                    nc.restore()

                    // (b) Mevcut sayfanın sol düz kısmı
                    clipPath.reset()
                    clipPath.moveTo(0f, 0f)
                    clipPath.lineTo(topX, 0f)
                    clipPath.lineTo(bottomX, h)
                    clipPath.lineTo(0f, h)
                    clipPath.close()

                    nc.save()
                    nc.clipPath(clipPath)
                    drawFittedPage(currentBitmap, bitmapPaint)
                    val castWidth = fold.curlShadowWidth * 1.45f
                    shadowPaint.shader = LinearGradient(
                        fold.foldCenterX - (w * progress * 0.42f).coerceAtMost(w * 0.34f), 0f,
                        fold.foldCenterX - (w * progress * 0.42f).coerceAtMost(w * 0.34f) - castWidth, 0f,
                        intArrayOf(0x42000000, 0x14000000, 0x00000000),
                        floatArrayOf(0f, 0.45f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    nc.drawRect(0f, 0f, w, h, shadowPaint)
                    nc.restore()

                    // (c) Katlanan arka yüz (sola doğru kıvrılan sağ kenar)
                    val flapDepth = (w * progress).coerceAtMost(w * 0.85f)
                    flapPath.reset()
                    flapPath.moveTo(topX - flapDepth, 0f)
                    flapPath.lineTo(topX, 0f)
                    flapPath.lineTo(bottomX, h)
                    flapPath.lineTo(bottomX - flapDepth, h)
                    flapPath.close()

                    nc.save()
                    nc.clipPath(flapPath)
                    fillPaint.color = backPaperTintInt
                    fillPaint.shader = null
                    nc.drawRect(0f, 0f, w, h, fillPaint)

                    reflectMatrix.reset()
                    reflectMatrix.postTranslate(-topX, 0f)
                    reflectMatrix.postRotate(foldAngleDeg)
                    reflectMatrix.postScale(-1f, 1f)
                    reflectMatrix.postRotate(-foldAngleDeg)
                    reflectMatrix.postTranslate(topX, 0f)
                    nc.save()
                    nc.concat(reflectMatrix)
                    if (currentBitmap != null && !currentBitmap.isRecycled) {
                        val bw = currentBitmap.width.toFloat().coerceAtLeast(1f)
                        val bh = currentBitmap.height.toFloat().coerceAtLeast(1f)
                        val scale = min(w / bw, h / bh)
                        val drawW = bw * scale
                        val drawH = bh * scale
                        val left = (w - drawW) / 2f
                        val top = (h - drawH) / 2f
                        dstRect.set(left, top, left + drawW, top + drawH)
                        nc.drawBitmap(currentBitmap, null, dstRect, mirroredBitmapPaint)
                    }
                    nc.restore()

                    val gradLen = flapDepth.coerceAtLeast(32f)
                    shadowPaint.shader = LinearGradient(
                        fold.foldCenterX, 0f,
                        fold.foldCenterX - nx * gradLen, -ny * gradLen,
                        intArrayOf(
                            0x52000000,
                            0x14000000,
                            0x38FFFFFF,
                            0x08FFFFFF,
                            0x26000000
                        ),
                        floatArrayOf(0f, 0.14f, 0.34f, 0.72f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    nc.drawRect(0f, 0f, w, h, shadowPaint)
                    nc.restore()
                }
            }
        }
    }
}
