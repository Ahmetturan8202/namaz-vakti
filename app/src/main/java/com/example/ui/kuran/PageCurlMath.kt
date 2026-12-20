package com.example.ui.kuran

import kotlin.math.abs

/**
 * Sayfa çevirme yönü (Mushaf sağdan sola okunur).
 */
enum class CurlTurnDirection {
    NONE,
    /** Sonraki sayfa (sayfa + 1): SOL kenardan SAĞA sürükleme. */
    NEXT,
    /** Önceki sayfa (sayfa - 1): SAĞ kenardan SOLA sürükleme. */
    PREV
}

/**
 * Saf matematik yardımcısı: sürükleme eşiği, fling kararı, RTL yön tespiti ve
 * katlanma çizgisi (fold crease) geometrisi.
 * Birim testleri ile doğrudan doğrulanabilir.
 */
object PageCurlMath {

    /** Sayfanın tamamlanması için gereken minimum sürükleme oranı (%50). */
    const val COMPLETE_DRAG_THRESHOLD = 0.50f

    /** Hızlı fırlatma (fling) hız eşiği (px/sn). */
    const val FLING_VELOCITY_THRESHOLD_PX = 900f

    /** Kenara dokunma alanı oranı (sol %18 sonraki, sağ %18 önceki). */
    const val EDGE_TAP_ZONE_FRACTION = 0.18f

    /** Köşe kıvrılma eğiminin maksimum yatay sapma oranı. */
    const val MAX_TILT_FRACTION = 0.14f

    /**
     * RTL Mushaf için yatay sürükleme deltasından sayfa yönünü belirler.
     * - Sağa sürükleme (`dx > 0`): SOL kenardan tutulan yaprak sağa çevrilir -> NEXT (`page + 1`).
     * - Sola sürükleme (`dx < 0`): SAĞ kenardan tutulan yaprak sola açılır -> PREV (`page - 1`).
     */
    fun resolveDirectionFromDrag(
        dragDeltaX: Float,
        canGoNext: Boolean,
        canGoPrev: Boolean
    ): CurlTurnDirection {
        return when {
            dragDeltaX > 0f && canGoNext -> CurlTurnDirection.NEXT
            dragDeltaX < 0f && canGoPrev -> CurlTurnDirection.PREV
            else -> CurlTurnDirection.NONE
        }
    }

    /**
     * Dokunulan yatay konuma göre kenar dokunma eylemini belirler.
     */
    fun resolveEdgeTap(
        tapX: Float,
        width: Float,
        canGoNext: Boolean,
        canGoPrev: Boolean
    ): CurlTurnDirection {
        if (width <= 0f) return CurlTurnDirection.NONE
        val normalizedX = tapX / width
        return when {
            normalizedX <= EDGE_TAP_ZONE_FRACTION && canGoNext -> CurlTurnDirection.NEXT
            normalizedX >= (1f - EDGE_TAP_ZONE_FRACTION) && canGoPrev -> CurlTurnDirection.PREV
            else -> CurlTurnDirection.NONE
        }
    }

    /**
     * 0f..1f arası normalize edilmiş ilerleme değeri.
     * NEXT için sağa sürükleme (`+dragX`), PREV için sola sürükleme (`-dragX`) ilerlemeyi artırır.
     */
    fun computeProgress(
        dragDeltaX: Float,
        width: Float,
        direction: CurlTurnDirection
    ): Float {
        if (width <= 0f || direction == CurlTurnDirection.NONE) return 0f
        val effective = when (direction) {
            CurlTurnDirection.NEXT -> dragDeltaX
            CurlTurnDirection.PREV -> -dragDeltaX
            CurlTurnDirection.NONE -> 0f
        }
        return (effective / width).coerceIn(0f, 1f)
    }

    /**
     * Bırakma anında sayfanın tamamlanıp tamamlanmayacağına karar verir.
     * - İlerleme yarıdan (%50) fazlaysa tamamla.
     * - Veya doğru yönde hızlı fling varsa tamamla.
     * - Ters yönde çok güçlü fling varsa iptal et (geri yaylan).
     */
    fun shouldCompleteTurn(
        progress: Float,
        velocityX: Float,
        direction: CurlTurnDirection
    ): Boolean {
        if (direction == CurlTurnDirection.NONE) return false
        val directionalVelocity = when (direction) {
            CurlTurnDirection.NEXT -> velocityX
            CurlTurnDirection.PREV -> -velocityX
            CurlTurnDirection.NONE -> 0f
        }
        if (directionalVelocity >= FLING_VELOCITY_THRESHOLD_PX) return true
        if (directionalVelocity <= -FLING_VELOCITY_THRESHOLD_PX) return false
        return progress >= COMPLETE_DRAG_THRESHOLD
    }

    /**
     * Köşeden sürüklerken katlanma çizgisinin üst ve alt x koordinatlarını hesaplar.
     * Parmağın dikey konumu (0f üst, 0.5f orta, 1f alt) ne kadar köşeye yakınsa çizgi o kadar eğilir.
     */
    data class FoldLine(
        val topX: Float,
        val bottomX: Float,
        val foldCenterX: Float,
        val curlShadowWidth: Float
    )

    fun computeFoldLine(
        progress: Float,
        touchYFraction: Float,
        width: Float,
        direction: CurlTurnDirection
    ): FoldLine {
        val p = progress.coerceIn(0f, 1f)
        val center = when (direction) {
            CurlTurnDirection.NEXT -> width * p
            CurlTurnDirection.PREV -> width * (1f - p)
            CurlTurnDirection.NONE -> 0f
        }

        // Ortada sıfır eğim, üst/alt köşede hafif gerçekçi kıvrılma açısı
        val cornerBias = ((touchYFraction.coerceIn(0f, 1f) - 0.5f) * 2f) // -1..+1
        val curveEnvelope = (1f - abs(p - 0.5f) * 2f).coerceIn(0f, 1f) // ortada en belirgin
        val tiltPx = cornerBias * width * MAX_TILT_FRACTION * curveEnvelope

        val topX = (center + tiltPx).coerceIn(-width * 0.25f, width * 1.25f)
        val bottomX = (center - tiltPx).coerceIn(-width * 0.25f, width * 1.25f)
        val shadowWidth = (width * 0.14f * (0.35f + 0.65f * curveEnvelope)).coerceAtLeast(18f)

        return FoldLine(
            topX = topX,
            bottomX = bottomX,
            foldCenterX = center,
            curlShadowWidth = shadowWidth
        )
    }
}
