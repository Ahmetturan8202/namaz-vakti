package com.example.ui.kuran

import kotlin.math.hypot
import kotlin.math.min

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

/** Yaprağın tutulduğu yer: üst köşe, kenarın ortası veya alt köşe. */
enum class CurlGrip { TOP, MIDDLE, BOTTOM }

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

    /** Yaprağın kenarı bu kadar yol alınca (genişliğin 2 katı) sayfa tamamen çevrilmiş olur. */
    const val FULL_TURN = 2f

    /** Köşeden çevirirken köşenin içeri doğru kalkma oranı: başlangıç, en az, en çok. */
    const val CORNER_LIFT = 0.35f
    const val CORNER_LIFT_MIN = 0.18f
    const val CORNER_LIFT_MAX = 0.70f

    /** Ortadan çevirirken kat çizgisi düz kalır; parmak kayarsa en çok bu kadar eğilir. */
    const val MIDDLE_LIFT_MAX = 0.12f

    /** Sayfanın ortasından başlanan sürüklemede kenarın parmağa yetişme mesafesi. */
    private const val CATCH_UP_FRACTION = 0.22f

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

    /** Ekranda kâğıdın kapladığı alan; kıvrım ekranın değil kâğıdın köşesinden başlar. */
    data class Paper(val left: Float, val top: Float, val width: Float, val height: Float)

    fun paperRect(viewWidth: Float, viewHeight: Float, bitmapWidth: Int, bitmapHeight: Int): Paper {
        if (bitmapWidth <= 0 || bitmapHeight <= 0) return Paper(0f, 0f, viewWidth, viewHeight)
        val scale = min(viewWidth / bitmapWidth, viewHeight / bitmapHeight)
        val w = bitmapWidth * scale
        val h = bitmapHeight * scale
        return Paper((viewWidth - w) / 2f, (viewHeight - h) / 2f, w, h)
    }

    /** Kenardan "geri" hareketinin kapatılacağı bölgeler: kâğıdın üst köşesi, ortası, alt köşesi (üst, yükseklik). */
    fun backGuardZones(paper: Paper, topPx: Float, middlePx: Float, bottomPx: Float): List<Pair<Float, Float>> = listOf(
        paper.top to topPx,
        paper.top + (paper.height - middlePx) / 2f to middlePx,
        paper.top + paper.height - bottomPx to bottomPx
    )

    /** Parmağın ilk değdiği yüksekliğe göre tutuş yeri: üst üçte bir, orta, alt üçte bir. */
    fun resolveGrip(downY: Float, height: Float): CurlGrip {
        if (height <= 0f) return CurlGrip.MIDDLE
        val f = downY / height
        return when {
            f < 1f / 3f -> CurlGrip.TOP
            f > 2f / 3f -> CurlGrip.BOTTOM
            else -> CurlGrip.MIDDLE
        }
    }

    /** Dokunma ve düğmeyle çevirmede kullanılan eğim (+ aşağı, - yukarı). */
    fun defaultLift(grip: CurlGrip): Float = when (grip) {
        CurlGrip.TOP -> CORNER_LIFT
        CurlGrip.MIDDLE -> 0f
        CurlGrip.BOTTOM -> -CORNER_LIFT
    }

    /** Sürüklerken eğim: parmak içeri doğru gittikçe köşe daha çok kıvrılır. */
    fun liftForDrag(grip: CurlGrip, dragDeltaY: Float, width: Float): Float {
        if (width <= 0f) return defaultLift(grip)
        val move = dragDeltaY / width
        return when (grip) {
            CurlGrip.TOP -> (CORNER_LIFT + move * 0.6f).coerceIn(CORNER_LIFT_MIN, CORNER_LIFT_MAX)
            CurlGrip.MIDDLE -> (move * 0.35f).coerceIn(-MIDDLE_LIFT_MAX, MIDDLE_LIFT_MAX)
            CurlGrip.BOTTOM -> (-CORNER_LIFT + move * 0.6f).coerceIn(-CORNER_LIFT_MAX, -CORNER_LIFT_MIN)
        }
    }

    /**
     * Yaprak kenarının aldığı yol (0..1 = sayfa genişliği). Kenar parmağın altına gelir ve onu izler.
     */
    fun edgeTravel(fingerX: Float, dragDeltaX: Float, width: Float, direction: CurlTurnDirection): Float {
        val dragged = computeProgress(dragDeltaX, width, direction)
        if (dragged <= 0f) return 0f
        val fingerFromEdge = if (direction == CurlTurnDirection.NEXT) fingerX / width else 1f - fingerX / width
        val t = (dragged / CATCH_UP_FRACTION).coerceIn(0f, 1f)
        return (fingerFromEdge * t * t * (3f - 2f * t)).coerceIn(0f, 1f)
    }

    /**
     * Kâğıt kıvrımı. Tutulan nokta (gripX, gripY) kâğıtla birlikte (heldX, heldY) noktasına gelir;
     * kat çizgisi ikisinin tam ortasından ve aralarındaki doğruya dik geçer.
     * Çokgenler x,y,x,y... sırasındadır.
     */
    class PageFold(
        val gripX: Float, val gripY: Float,
        val heldX: Float, val heldY: Float,
        val midX: Float, val midY: Float,
        /** Kat çizgisine dik birim vektör; tutulan noktadan sayfanın içine bakar. */
        val nx: Float, val ny: Float,
        /** Kat çizgisinden kıvrılan ucun en uzak noktasına mesafe. */
        val depth: Float,
        /** Altından yeni sayfanın göründüğü, kalkmış bölge. */
        val turned: FloatArray,
        /** Sayfanın hâlâ düz duran bölgesi. */
        val flat: FloatArray,
        /** Kıvrılıp sayfanın üstüne gelen arka yüz. */
        val flap: FloatArray
    ) {
        /** Noktanın kat çizgisine göre ayna görüntüsü. */
        fun reflectX(x: Float, y: Float) = x - 2f * ((x - midX) * nx + (y - midY) * ny) * nx
        fun reflectY(x: Float, y: Float) = y - 2f * ((x - midX) * nx + (y - midY) * ny) * ny

        /** Kat çizgisinin verilen yükseklikteki x konumu. */
        fun creaseXAt(y: Float) = midX - (y - midY) * ny / nx
    }

    /**
     * @param travel kenarın aldığı yol, 0..[FULL_TURN] (sayfa genişliği cinsinden)
     * @param lift eğim; eğim çarpanı travel ile sıfırdan başlayıp sıfırda bittiği için cilt kenarı hiç kopmaz
     */
    fun computeFold(
        travel: Float,
        lift: Float,
        grip: CurlGrip,
        gripYFraction: Float,
        width: Float,
        height: Float,
        direction: CurlTurnDirection,
        left: Float = 0f,
        top: Float = 0f
    ): PageFold? {
        if (width <= 0f || height <= 0f || direction == CurlTurnDirection.NONE) return null
        val q = travel.coerceIn(0f, FULL_TURN)
        if (q <= 0.002f) return null
        val side = if (direction == CurlTurnDirection.NEXT) 1f else -1f
        val gx = left + if (direction == CurlTurnDirection.NEXT) 0f else width
        val gy = top + when (grip) {
            CurlGrip.TOP -> 0f
            CurlGrip.MIDDLE -> height * gripYFraction.coerceIn(0f, 1f)
            CurlGrip.BOTTOM -> height
        }
        val dx = side * q * width
        val dy = lift * q * width * (1f - q / FULL_TURN)
        val len = hypot(dx, dy)
        val nx = dx / len
        val ny = dy / len
        val mx = gx + dx / 2f
        val my = gy + dy / 2f

        val page = floatArrayOf(left, top, left + width, top, left + width, top + height, left, top + height)
        val turned = clipHalfPlane(page, mx, my, -nx, -ny)
        val flat = clipHalfPlane(page, mx, my, nx, ny)
        val flap = FloatArray(turned.size)
        for (k in turned.indices step 2) {
            val d = (turned[k] - mx) * nx + (turned[k + 1] - my) * ny
            flap[k] = turned[k] - 2f * d * nx
            flap[k + 1] = turned[k + 1] - 2f * d * ny
        }
        return PageFold(gx, gy, gx + dx, gy + dy, mx, my, nx, ny, len / 2f, turned, flat, flap)
    }

    /** Dışbükey çokgenin (p - m)·n >= 0 tarafında kalan parçası. */
    private fun clipHalfPlane(poly: FloatArray, mx: Float, my: Float, nx: Float, ny: Float): FloatArray {
        val out = ArrayList<Float>(12)
        val n = poly.size / 2
        for (k in 0 until n) {
            val ax = poly[k * 2]; val ay = poly[k * 2 + 1]
            val bx = poly[(k + 1) % n * 2]; val by = poly[(k + 1) % n * 2 + 1]
            val da = (ax - mx) * nx + (ay - my) * ny
            val db = (bx - mx) * nx + (by - my) * ny
            if (da >= 0f) { out.add(ax); out.add(ay) }
            if ((da > 0f && db < 0f) || (da < 0f && db > 0f)) {
                val t = da / (da - db)
                out.add(ax + (bx - ax) * t); out.add(ay + (by - ay) * t)
            }
        }
        return out.toFloatArray()
    }
}
