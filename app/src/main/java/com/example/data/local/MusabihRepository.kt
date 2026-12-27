package com.example.data.local

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.util.Log
import org.json.JSONObject
import kotlin.math.min

/**
 * Hafızlık görünümü: mushaf sayfasındaki müşabih (birbirine benzeyen) ayet parçalarının
 * sayfa üzerindeki yerleri ve hangi ayetlere benzedikleri.
 *
 * Veri (assets/musabih_renk.json) yalnızca konum ve ayet numarası içerir; sayfanın yazısı ve
 * baskısı gömülü kuran.pdf'ten olduğu gibi çizilir.
 * Benzerlik kaynakları (CC0): ahmadjz/quran-mutashabihat, Waqar144/Quran_Mutashabihat_Data.
 */
object MusabihRepository {

    const val ASSET_NAME = "musabih_renk.json"

    /** Konumların verildiği PDF sayfa ölçüsü (punto). */
    const val PAGE_WIDTH = 581f
    const val PAGE_HEIGHT = 841f

    private const val TAG = "MusabihRepository"

    data class AyahRef(val surah: Int, val ayah: Int, val mushafPage: Int)

    data class Region(
        val colorIndex: Int,
        val group: Int,
        val surah: Int,
        val ayah: Int,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    )

    data class Data(
        val groups: List<List<AyahRef>>,
        val regionsByPage: Map<Int, List<Region>>
    )

    // Açık zemin: mürekkebi koruyan "çarpma" renkleri
    private val LIGHT_COLORS = intArrayOf(
        0xFFFFD666.toInt(), 0xFF96D6FF.toInt(), 0xFFAAE8A0.toInt(),
        0xFFFFB2BE.toInt(), 0xFFD4BEFF.toInt(), 0xFFFFBE8C.toInt()
    )

    // Gece zemini: açık yazıyı koruyan koyu tonlar
    private val NIGHT_COLORS = intArrayOf(
        0xFF5E4600.toInt(), 0xFF00426A.toInt(), 0xFF16501A.toInt(),
        0xFF6A1F2E.toInt(), 0xFF452E78.toInt(), 0xFF6C3506.toInt()
    )

    @Volatile
    private var cached: Data? = null

    fun load(context: Context): Data {
        cached?.let { return it }
        return synchronized(this) {
            cached ?: try {
                val text = context.applicationContext.assets.open(ASSET_NAME)
                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
                parse(text).also { cached = it }
            } catch (e: Exception) {
                Log.e(TAG, "Müşabih verisi okunamadı", e)
                Data(emptyList(), emptyMap())
            }
        }
    }

    fun parse(json: String): Data {
        val root = JSONObject(json)
        val groupArray = root.getJSONArray("g")
        val groups = List(groupArray.length()) { g ->
            val members = groupArray.getJSONArray(g)
            List(members.length()) { m ->
                val item = members.getJSONArray(m)
                val (surah, ayah) = parseKey(item.getString(0))
                AyahRef(surah, ayah, QuranPdfPageMapper.pdfIndexToMushafPage(item.getInt(1)))
            }
        }
        val pages = root.getJSONObject("p")
        val regions = HashMap<Int, List<Region>>()
        for (key in pages.keys()) {
            val rows = pages.getJSONArray(key)
            regions[QuranPdfPageMapper.pdfIndexToMushafPage(key.toInt())] = List(rows.length()) { i ->
                val row = rows.getJSONArray(i)
                val (surah, ayah) = parseKey(row.getString(2))
                Region(
                    colorIndex = row.getInt(0),
                    group = row.getInt(1),
                    surah = surah,
                    ayah = ayah,
                    left = row.getInt(3).toFloat(),
                    top = row.getInt(4).toFloat(),
                    right = row.getInt(5).toFloat(),
                    bottom = row.getInt(6).toFloat()
                )
            }
        }
        return Data(groups, regions)
    }

    private fun parseKey(key: String): Pair<Int, Int> {
        val separator = key.indexOf(':')
        return key.substring(0, separator).toInt() to key.substring(separator + 1).toInt()
    }

    /** Sayfa üzerindeki (PDF puntosu) noktada bulunan renkli parçalar. */
    fun regionsAt(data: Data, mushafPage: Int, x: Float, y: Float): List<Region> =
        data.regionsByPage[mushafPage].orEmpty().filter {
            x >= it.left && x <= it.right && y >= it.top && y <= it.bottom
        }

    /**
     * Dokunulan parçaların benzerleri. Dokunulan ayet ilk sırada, diğerleri mushaf sırasında döner.
     */
    fun similarAyahs(data: Data, tapped: List<Region>): List<AyahRef> {
        val first = tapped.firstOrNull() ?: return emptyList()
        return tapped.map { it.group }.distinct()
            .flatMap { data.groups.getOrNull(it).orEmpty() }
            .distinct()
            .sortedWith(
                compareByDescending<AyahRef> { it.surah == first.surah && it.ayah == first.ayah }
                    .thenBy { it.surah }
                    .thenBy { it.ayah }
            )
    }

    /** Bir ayetin sayfadaki renkli satırlarının dikey aralığı (en çok [maxLines] satır). */
    fun verticalRange(data: Data, ref: AyahRef, groups: Set<Int>, maxLines: Int = 3): Pair<Float, Float>? {
        val ofAyah = data.regionsByPage[ref.mushafPage].orEmpty()
            .filter { it.surah == ref.surah && it.ayah == ref.ayah }
        val rows = ofAyah.filter { it.group in groups }.ifEmpty { ofAyah }
        if (rows.isEmpty()) return null
        val top = rows.minOf { it.top }
        val lineHeight = rows.first().let { it.bottom - it.top }
        val limit = top + lineHeight * maxLines + 12f
        return top to rows.maxOf { it.bottom }.coerceAtMost(limit)
    }

    /**
     * Ekrandaki dokunuşu PDF puntosuna çevirir. Sayfa ekrana oranı korunarak ortalanmış,
     * ardından merkezden [zoom] kadar büyütülüp [panX]/[panY] kadar kaydırılmıştır.
     */
    fun screenToPage(
        tapX: Float,
        tapY: Float,
        viewWidth: Float,
        viewHeight: Float,
        zoom: Float,
        panX: Float,
        panY: Float
    ): Pair<Float, Float>? {
        if (viewWidth <= 0f || viewHeight <= 0f || zoom <= 0f) return null
        val cx = viewWidth / 2f
        val cy = viewHeight / 2f
        val x = (tapX - cx - panX) / zoom + cx
        val y = (tapY - cy - panY) / zoom + cy
        val scale = min(viewWidth / PAGE_WIDTH, viewHeight / PAGE_HEIGHT)
        val left = (viewWidth - PAGE_WIDTH * scale) / 2f
        val top = (viewHeight - PAGE_HEIGHT * scale) / 2f
        val px = (x - left) / scale
        val py = (y - top) / scale
        return if (px in 0f..PAGE_WIDTH && py in 0f..PAGE_HEIGHT) px to py else null
    }

    /** Renkleri sayfanın üstüne, yazıyı bozmadan sürer. */
    fun drawHighlights(
        canvas: Canvas,
        regions: List<Region>,
        bitmapWidth: Int,
        bitmapHeight: Int,
        nightMode: Boolean
    ) {
        if (regions.isEmpty()) return
        val sx = bitmapWidth / PAGE_WIDTH
        val sy = bitmapHeight / PAGE_HEIGHT
        val radius = 5f * sx
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(
                if (nightMode) PorterDuff.Mode.SCREEN else PorterDuff.Mode.MULTIPLY
            )
        }
        val palette = if (nightMode) NIGHT_COLORS else LIGHT_COLORS
        val rect = RectF()
        for (region in regions) {
            // Başka bir benzerlikle örtüşen parça: yalnızca dokunulabilir, ayrıca boyanmaz
            if (region.colorIndex < 0) continue
            paint.color = palette[region.colorIndex % palette.size]
            rect.set(region.left * sx, region.top * sy, region.right * sx, region.bottom * sy)
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
    }
}