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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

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
 *
 * Tutuş yeri: alttan tutulursa alt köşe, üstten tutulursa üst köşe, ortadan tutulursa kenar düz çevrilir.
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
    val latestBitmap by rememberUpdatedState(currentBitmap)
    fun paperIn(viewW: Float, viewH: Float): PageCurlMath.Paper =
        PageCurlMath.paperRect(viewW, viewH, latestBitmap?.width ?: 0, latestBitmap?.height ?: 0)

    // Yakınlaştırma / kaydırma (1x - 3x)
    var zoomScale by remember(currentPage) { mutableFloatStateOf(1f) }
    var panOffset by remember(currentPage) { mutableStateOf(Offset.Zero) }
    val latestZoomScale by rememberUpdatedState(zoomScale)

    // Kıvrılma animasyon durumu
    // Yaprak kenarının aldığı yol: 0 = düz, PageCurlMath.FULL_TURN = tamamen çevrildi
    val curlTravel = remember { Animatable(0f) }
    var activeDirection by remember { mutableStateOf(CurlTurnDirection.NONE) }
    var grip by remember { mutableStateOf(CurlGrip.BOTTOM) }
    var gripYFraction by remember { mutableFloatStateOf(1f) }
    var curlLift by remember { mutableFloatStateOf(0f) }
    var isAnimating by remember { mutableStateOf(false) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    val paperBgColor = if (nightMode) Color(0xFF141210) else Color(0xFFF3ECE1)
    val pageFillInt = if (nightMode) 0xFF141210.toInt() else 0xFFFCF8F2.toInt()
    val backPaperTintInt = if (nightMode) 0xE6221D18.toInt() else 0xEEF3E9D8.toInt()
    val spineShadowColor = if (nightMode) 0x66000000 else 0x26000000

    fun launchCurlAnimation(direction: CurlTurnDirection, fromTravel: Float, complete: Boolean) {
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
                    curlTravel.snapTo(fromTravel.coerceIn(0f, 1f))
                    curlTravel.animateTo(
                        targetValue = PageCurlMath.FULL_TURN,
                        animationSpec = tween(
                            durationMillis = (480 - 200 * fromTravel.coerceIn(0f, 1f)).toInt(),
                            easing = FastOutSlowInEasing
                        )
                    )
                    val targetPage = if (direction == CurlTurnDirection.NEXT) {
                        (latestCurrentPage + 1).coerceAtMost(totalPages)
                    } else {
                        (latestCurrentPage - 1).coerceAtLeast(0)
                    }
                    latestOnPageChanged(targetPage)
                    curlTravel.snapTo(0f)
                    activeDirection = CurlTurnDirection.NONE
                } else {
                    curlTravel.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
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
            // Düğmeler altta olduğu için yaprak alt köşeden çevrilir
            grip = CurlGrip.BOTTOM
            curlLift = PageCurlMath.defaultLift(CurlGrip.BOTTOM)
            launchCurlAnimation(dir, fromTravel = 0f, complete = true)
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
    val flapShadowPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            color = 0x07000000
        }
    }
    val clipPath = remember { Path() }
    val flapPath = remember { Path() }
    val reflectMatrix = remember { Matrix() }
    val reflectValues = remember { FloatArray(9) }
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
                                    if (!isAnimating) {
                                        val paper = paperIn(size.width.toFloat(), size.height.toFloat())
                                        grip = PageCurlMath.resolveGrip(tapOffset.y - paper.top, paper.height)
                                        gripYFraction = (tapOffset.y - paper.top) / paper.height.coerceAtLeast(1f)
                                        curlLift = PageCurlMath.defaultLift(grip)
                                        launchCurlAnimation(edgeDir, fromTravel = 0f, complete = true)
                                    }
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
                    val paper = paperIn(size.width.toFloat(), size.height.toFloat())
                    val widthF = paper.width.coerceAtLeast(1f)
                    val heightF = paper.height.coerceAtLeast(1f)

                    val downY = firstDown.position.y
                    var travelNow = 0f

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedChanges = event.changes.filter { it.pressed }
                        if (pressedChanges.isEmpty()) break

                        // Çoklu parmak (pinch-to-zoom)
                        if (pressedChanges.size >= 2) {
                            isDraggingCurl = false
                            if (activeDirection != CurlTurnDirection.NONE && !isAnimating) {
                                scope.launch {
                                    curlTravel.snapTo(0f)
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
                                grip = PageCurlMath.resolveGrip(downY - paper.top, heightF)
                                gripYFraction = (downY - paper.top) / heightF
                                activeDirection = dragDirection
                            }
                        }

                        if (isDraggingCurl && dragDirection != CurlTurnDirection.NONE) {
                            curlLift = PageCurlMath.liftForDrag(grip, change.position.y - downY, widthF)
                            val travel = PageCurlMath.edgeTravel(change.position.x - paper.left, dragAccumX, widthF, dragDirection)
                            travelNow = travel
                            scope.launch { curlTravel.snapTo(travel) }
                            change.consume()
                        }
                    }

                    if (isDraggingCurl && dragDirection != CurlTurnDirection.NONE) {
                        val velocityX = velocityTracker.calculateVelocity().x
                        val complete = PageCurlMath.shouldCompleteTurn(
                            progress = travelNow,
                            velocityX = velocityX,
                            direction = dragDirection
                        )
                        launchCurlAnimation(
                            direction = dragDirection,
                            fromTravel = travelNow,
                            complete = complete
                        )
                    }
                }
            }
            .testTag("mushaf_page_curl_canvas")
    ) {
        // Android sistem kenar-geri (edge back) hareketini kâğıdın üst köşesinde, ortasında ve alt köşesinde
        // devre dışı bırak (Android her kenarda toplam en çok 200dp'ye izin verir)
        if (containerSize != IntSize.Zero) {
            val density = LocalDensity.current
            val paper = paperIn(containerSize.width.toFloat(), containerSize.height.toFloat())
            val zones = with(density) {
                PageCurlMath.backGuardZones(paper, 66.dp.toPx(), 50.dp.toPx(), 82.dp.toPx())
            }
            for (side in listOf(Alignment.TopStart, Alignment.TopEnd)) {
                for ((zoneTop, zoneHeight) in zones) {
                    Box(
                        modifier = Modifier
                            .align(side)
                            .offset { IntOffset(0, zoneTop.roundToInt()) }
                            .width(48.dp)
                            .height(with(density) { zoneHeight.toDp() })
                            .systemGestureExclusion()
                    )
                }
            }
        }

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

            val travel = curlTravel.value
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
                val paper = paperIn(w, h)
                val fold = PageCurlMath.computeFold(
                    travel = travel,
                    lift = curlLift,
                    grip = grip,
                    gripYFraction = gripYFraction,
                    width = paper.width,
                    height = paper.height,
                    direction = dir,
                    left = paper.left,
                    top = paper.top
                )
                if (fold == null) {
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

                fun Path.setPolygon(points: FloatArray) {
                    reset()
                    if (points.size < 6) return
                    moveTo(points[0], points[1])
                    for (k in 2 until points.size step 2) lineTo(points[k], points[k + 1])
                    close()
                }

                val mx = fold.midX
                val my = fold.midY
                val nx = fold.nx
                val ny = fold.ny
                // Yaprak yükseldikçe gölge genişler, kapanırken daralır
                val shadowWidth = w * (0.05f + 0.10f * (1f - abs(travel - 1f)).coerceIn(0f, 1f))

                // Kâğıdın dışında kalan zemin
                fillPaint.color = pageFillInt
                fillPaint.shader = null
                nc.drawRect(0f, 0f, w, h, fillPaint)

                nc.save()
                nc.clipRect(paper.left, 0f, paper.left + paper.width, h)

                // (a) Kalkan yaprağın altından görünen sayfa
                clipPath.setPolygon(fold.turned)
                nc.save()
                nc.clipPath(clipPath)
                drawFittedPage(if (dir == CurlTurnDirection.NEXT) nextBitmap else prevBitmap, bitmapPaint)
                shadowPaint.shader = LinearGradient(
                    mx, my, mx - nx * shadowWidth, my - ny * shadowWidth,
                    intArrayOf(0x55000000, 0x1F000000, 0x00000000),
                    floatArrayOf(0f, 0.35f, 1f),
                    Shader.TileMode.CLAMP
                )
                nc.drawRect(0f, 0f, w, h, shadowPaint)
                nc.restore()

                // (b) Sayfanın düz duran kısmı ve kıvrılan ucun üstüne düşen gölgesi
                clipPath.setPolygon(fold.flat)
                flapPath.setPolygon(fold.flap)
                nc.save()
                nc.clipPath(clipPath)
                drawFittedPage(currentBitmap, bitmapPaint)
                for (k in 1..12) {
                    flapShadowPaint.strokeWidth = shadowWidth * 0.11f * k
                    nc.drawPath(flapPath, flapShadowPaint)
                }
                nc.restore()

                // (c) Kıvrılan kısmın arka yüzü
                nc.save()
                nc.clipPath(flapPath)
                fillPaint.color = backPaperTintInt or 0xFF000000.toInt()
                fillPaint.shader = null
                nc.drawRect(0f, 0f, w, h, fillPaint)

                // İnce kâğıdın arkasından hafifçe görünen yazı: kat çizgisine göre ayna görüntüsü
                if (currentBitmap != null && !currentBitmap.isRecycled) {
                    val c = 2f * (mx * nx + my * ny)
                    reflectValues[0] = 1f - 2f * nx * nx
                    reflectValues[1] = -2f * nx * ny
                    reflectValues[2] = c * nx
                    reflectValues[3] = -2f * nx * ny
                    reflectValues[4] = 1f - 2f * ny * ny
                    reflectValues[5] = c * ny
                    reflectValues[6] = 0f
                    reflectValues[7] = 0f
                    reflectValues[8] = 1f
                    reflectMatrix.setValues(reflectValues)
                    val bw = currentBitmap.width.toFloat().coerceAtLeast(1f)
                    val bh = currentBitmap.height.toFloat().coerceAtLeast(1f)
                    val scale = min(w / bw, h / bh)
                    val left = (w - bw * scale) / 2f
                    val top = (h - bh * scale) / 2f
                    dstRect.set(left, top, left + bw * scale, top + bh * scale)
                    nc.save()
                    nc.concat(reflectMatrix)
                    nc.drawBitmap(currentBitmap, null, dstRect, mirroredBitmapPaint)
                    nc.restore()
                }

                // Silindirik kıvrım ışığı ve gölgesi (kat çizgisi boyunca)
                val gradLen = fold.depth.coerceAtLeast(32f)
                shadowPaint.shader = LinearGradient(
                    mx, my, mx + nx * gradLen, my + ny * gradLen,
                    intArrayOf(0x52000000, 0x14000000, 0x38FFFFFF, 0x08FFFFFF, 0x26000000),
                    floatArrayOf(0f, 0.14f, 0.34f, 0.72f, 1f),
                    Shader.TileMode.CLAMP
                )
                nc.drawRect(0f, 0f, w, h, shadowPaint)
                nc.restore()

                nc.restore()
            }
        }
    }
}
