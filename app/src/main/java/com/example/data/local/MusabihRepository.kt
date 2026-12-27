package com.example.data.local

import android.content.Context
import android.util.Log
import org.json.JSONObject
import kotlin.math.min

/**
 * Hafızlık görünümü: mushaf sayfasındaki müşabih (birbirine benzeyen) ayet parçalarının
 * sayfa üzerindeki yerleri ve hangi ayetlere benzedikleri.
 *
 * Benzerlik yalnızca aynı cüz içinde aranır. Veri (assets/musabih_renk.json) yalnızca konum ve
 * ayet numarası içerir; renkli yazı hafizlik.pdf'in kendisindedir (bkz. QuranPdfRepository).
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
}
