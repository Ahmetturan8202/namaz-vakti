package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Gömülü vektörel kuran.pdf dosyasını tamamen çevrimdışı olarak açan,
 * PdfRenderer'a tek iş parçacığından erişen ve LruCache (maxMemory / 8)
 * ile önceki/sonraki 2 sayfayı önceden hazırlayan repository.
 */
class QuranPdfRepository(context: Context) : Closeable {

    private val appContext = context.applicationContext

    // PdfRenderer thread-safe değildir; tüm açma/kapama/render işlemleri bu tek thread'de yürür.
    private val pdfExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "QuranPdfRendererThread").apply {
            priority = Thread.NORM_PRIORITY
            isDaemon = true
        }
    }
    private val pdfDispatcher: CoroutineDispatcher = pdfExecutor.asCoroutineDispatcher()
    private val prefetchScope = CoroutineScope(SupervisorJob() + pdfDispatcher)

    private var fileDescriptor: ParcelFileDescriptor? = null
    private var pdfRenderer: PdfRenderer? = null
    private var hifzDescriptor: ParcelFileDescriptor? = null
    private var hifzRenderer: PdfRenderer? = null
    private var cachedWidthPx: Int = 0
    private var cachedNightMode: Boolean = false

    /** Hafızlık görünümü: sayfalar, müşabih ayetleri renkli mürekkeple dizilmiş hafizlik.pdf'ten çizilir. */
    @Volatile
    var hifzColorsEnabled: Boolean = false

    // Bellek sınırı: JVM maxMemory'nin 1/8'i (byte cinsinden)
    private val maxCacheBytes: Int = run {
        val maxMem = Runtime.getRuntime().maxMemory().coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        (maxMem / 8).coerceAtLeast(8 * 1024 * 1024)
    }

    private val bitmapCache = object : LruCache<String, Bitmap>(maxCacheBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return value.byteCount
        }
        // Önemli: Compose'un çizmekte olabileceği bitmap'leri çökmemek için manuel recycle etmiyoruz;
        // bellek baskısında GC güvenli şekilde temizler.
    }

    private val pdfFile: File
        get() = File(appContext.filesDir, PDF_FILE_NAME)

    companion object {
        private const val TAG = "QuranPdfRepository"
        const val ASSET_PDF_NAME = "kuran.pdf"
        const val PDF_FILE_NAME = "kuran.pdf"

        /** Hafızlık düzeni; sayfa sırası mushaf sayfa numarasıyla aynıdır (0..604). */
        const val HIFZ_PDF_NAME = "hafizlik.pdf"

        /** Süslü ilk iki sayfa (Fâtiha ve Bakara başı) her iki görünümde de asıl baskıdan çizilir. */
        const val FIRST_HIFZ_PAGE = 2

        fun usesHifzPrint(mushafPage: Int, hifzColors: Boolean): Boolean =
            hifzColors && mushafPage >= FIRST_HIFZ_PAGE

        /** 2x ekran genişliği hedefi (OOM önlemek için makul üst sınırla). */
        const val MAX_RENDER_WIDTH_PX = 2160
        const val MIN_RENDER_WIDTH_PX = 720

        // Geleneksel sıcak krem-beyaz mushaf kağıdı
        private const val LIGHT_PAPER_COLOR = 0xFFFCF8F2.toInt()
        // Gece modu için koyu yumuşak zemin
        private const val NIGHT_PAPER_COLOR = 0xFF141210.toInt()

        private val NIGHT_MATRIX = floatArrayOf(
            -0.90f, 0f, 0f, 0f, 240f,
            0f, -0.88f, 0f, 0f, 232f,
            0f, 0f, -0.82f, 0f, 214f,
            0f, 0f, 0f, 1f, 0f
        )

        /** Açık-koyu tersine döner, renklerin kendisi (pembe, mor, mavi…) aynı kalır. */
        internal val HIFZ_NIGHT_MATRIX = floatArrayOf(
            0.529f, -1.316f, -0.133f, 0f, 246f,
            -0.391f, -0.396f, -0.133f, 0f, 240f,
            -0.391f, -1.316f, 0.787f, 0f, 232f,
            0f, 0f, 0f, 1f, 0f
        )

        @Volatile
        private var INSTANCE: QuranPdfRepository? = null

        fun getInstance(context: Context): QuranPdfRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: QuranPdfRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private fun cacheKey(mushafPage: Int, widthPx: Int, nightMode: Boolean, hifzColors: Boolean): String {
        return "${mushafPage}_${widthPx}_${if (nightMode) "n" else "l"}${if (hifzColors) "h" else ""}"
    }

    /**
     * Önbellekte hazır olan bitmap'i senkron ve kilitlenmeden döner.
     * Sayfa kıvrılma sürüklemesi sırasında 60fps için yeniden render yapmadan kullanılır.
     */
    fun getCachedPage(
        mushafPage: Int,
        targetWidthPx: Int,
        nightMode: Boolean = false,
        hifzColors: Boolean = hifzColorsEnabled
    ): Bitmap? {
        val clampedWidth = normalizeWidth(targetWidthPx)
        val key = cacheKey(mushafPage, clampedWidth, nightMode, hifzColors)
        val bmp = bitmapCache.get(key)
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    /**
     * PDF'i assets'ten filesDir'e (yoksa veya boyutu uyuşmuyorsa) atomik olarak kopyalar
     * ve PdfRenderer'ı açar.
     */
    suspend fun ensureInitialized(): Result<Int> = withContext(pdfDispatcher) {
        try {
            val existingRenderer = pdfRenderer
            if (existingRenderer != null) {
                return@withContext Result.success(existingRenderer.pageCount)
            }
            copyAssetIfNeeded(ASSET_PDF_NAME, pdfFile)
            val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            fileDescriptor = pfd
            pdfRenderer = renderer
            Result.success(renderer.pageCount)
        } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.e(TAG, "PDF açılamadı", e)
            Result.failure(e)
        }
    }

    private fun copyAssetIfNeeded(assetName: String, target: File) {
        val expectedLength = try {
            appContext.assets.openFd(assetName).use { it.length }
        } catch (_: Exception) {
            -1L
        }

        if (target.exists() && target.length() > 1_000_000L) {
            if (expectedLength <= 0L || target.length() == expectedLength) {
                return
            }
        }

        val tmpFile = File(appContext.filesDir, "${target.name}.tmp")
        try {
            appContext.assets.open(assetName).use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var bytesRead: Int
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                    }
                    output.flush()
                }
            }
            if (target.exists()) target.delete()
            if (!tmpFile.renameTo(target)) {
                tmpFile.copyTo(target, overwrite = true)
                tmpFile.delete()
            }
        } catch (e: Exception) {
            tmpFile.delete()
            throw e
        }
    }

    /**
     * İstenen mushaf sayfasını (1..605) ekran genişliğinin 2 katı çözünürlükte render eder.
     * Önce LruCache'e bakar; yoksa tek PDF thread'inde çizer.
     */
    suspend fun renderPage(
        mushafPage: Int,
        targetWidthPx: Int,
        nightMode: Boolean = false
    ): Bitmap? {
        val safePage = mushafPage.coerceIn(QuranPdfPageMapper.MIN_MUSHAF_PAGE, QuranPdfPageMapper.TOTAL_MUSHAF_PAGES)
        val clampedWidth = normalizeWidth(targetWidthPx)
        val hifzColors = hifzColorsEnabled

        // Hızlı bellek kontrolü
        getCachedPage(safePage, clampedWidth, nightMode, hifzColors)?.let { return it }

        return withContext(pdfDispatcher) {
            // Başka bir coroutine biz beklerken çizmiş olabilir
            getCachedPage(safePage, clampedWidth, nightMode, hifzColors)?.let { return@withContext it }

            val existingRenderer = pdfRenderer
            val initResult = if (existingRenderer == null) ensureInitializedOnPdfThread() else Result.success(existingRenderer.pageCount)
            if (initResult.isFailure) return@withContext null

            val hifzPrint = usesHifzPrint(safePage, hifzColors)
            val renderer = (if (hifzPrint) hifzRendererOnPdfThread() else pdfRenderer) ?: return@withContext null
            val pdfIndex = if (hifzPrint) safePage else QuranPdfPageMapper.mushafPageToPdfIndex(safePage)
            if (pdfIndex !in 0 until renderer.pageCount) return@withContext null

            cachedWidthPx = clampedWidth
            cachedNightMode = nightMode

            try {
                renderer.openPage(pdfIndex).use { page ->
                    val aspect = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                    val renderW = clampedWidth
                    val renderH = (renderW * aspect).roundToInt().coerceAtLeast(1)

                    val bitmap = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(Color.WHITE)

                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                    val finalBitmap = finishPage(bitmap, safePage, nightMode, hifzColors)

                    bitmapCache.put(cacheKey(safePage, clampedWidth, nightMode, hifzColors), finalBitmap)
                    finalBitmap
                }
            } catch (e: OutOfMemoryError) {
                Log.e(TAG, "OOM during PDF render for page $safePage", e)
                bitmapCache.evictAll()
                null
            } catch (e: Exception) {
                Log.e(TAG, "PDF render error for page $safePage", e)
                null
            }
        }
    }

    /**
     * Mevcut sayfanın önceki 2 ve sonraki 2 sayfasını arka planda önceden hazırlar.
     */
    fun prefetchAround(mushafPage: Int, targetWidthPx: Int, nightMode: Boolean = false) {
        val clampedWidth = normalizeWidth(targetWidthPx)
        val candidates = listOf(
            mushafPage + 1,
            mushafPage - 1,
            mushafPage + 2,
            mushafPage - 2
        ).filter { it in QuranPdfPageMapper.MIN_MUSHAF_PAGE..QuranPdfPageMapper.TOTAL_MUSHAF_PAGES }

        val hifzColors = hifzColorsEnabled

        prefetchScope.launch {
            for (page in candidates) {
                if (getCachedPage(page, clampedWidth, nightMode, hifzColors) == null) {
                    renderPageInternalOnPdfThread(page, clampedWidth, nightMode, hifzColors)
                }
            }
        }
    }

    private fun ensureInitializedOnPdfThread(): Result<Int> {
        return try {
            val existingRenderer = pdfRenderer
            if (existingRenderer != null) return Result.success(existingRenderer.pageCount)
            copyAssetIfNeeded(ASSET_PDF_NAME, pdfFile)
            val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            fileDescriptor = pfd
            pdfRenderer = renderer
            Result.success(renderer.pageCount)
        } catch (e: Exception) {
            Log.e(TAG, "PDF açılamadı", e)
            Result.failure(e)
        }
    }

    /** Hafızlık PDF'ini ilk ihtiyaçta açar. */
    private fun hifzRendererOnPdfThread(): PdfRenderer? {
        hifzRenderer?.let { return it }
        return try {
            val file = File(appContext.filesDir, HIFZ_PDF_NAME)
            copyAssetIfNeeded(HIFZ_PDF_NAME, file)
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            PdfRenderer(pfd).also {
                hifzDescriptor = pfd
                hifzRenderer = it
            }
        } catch (e: Exception) {
            Log.e(TAG, "Hafızlık PDF'i açılamadı", e)
            null
        }
    }

    private fun renderPageInternalOnPdfThread(
        mushafPage: Int,
        clampedWidth: Int,
        nightMode: Boolean,
        hifzColors: Boolean
    ): Bitmap? {
        getCachedPage(mushafPage, clampedWidth, nightMode, hifzColors)?.let { return it }
        if (pdfRenderer == null) {
            if (ensureInitializedOnPdfThread().isFailure) return null
        }
        val hifzPrint = usesHifzPrint(mushafPage, hifzColors)
        val renderer = (if (hifzPrint) hifzRendererOnPdfThread() else pdfRenderer) ?: return null
        val pdfIndex = if (hifzPrint) mushafPage else QuranPdfPageMapper.mushafPageToPdfIndex(mushafPage)
        if (pdfIndex !in 0 until renderer.pageCount) return null

        return try {
            renderer.openPage(pdfIndex).use { page ->
                val aspect = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                val renderW = clampedWidth
                val renderH = (renderW * aspect).roundToInt().coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
                Canvas(bitmap).drawColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                val finalBitmap = finishPage(bitmap, mushafPage, nightMode, hifzColors)
                bitmapCache.put(cacheKey(mushafPage, clampedWidth, nightMode, hifzColors), finalBitmap)
                finalBitmap
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Prefetch render failed for page $mushafPage", e)
            null
        }
    }

    /** Kağıt tonunu / gece modunu uygular. Hafızlık sayfasının kağıdı kendinden krem renklidir. */
    private fun finishPage(
        rendered: Bitmap,
        mushafPage: Int,
        nightMode: Boolean,
        hifzColors: Boolean
    ): Bitmap {
        val hifzPrint = usesHifzPrint(mushafPage, hifzColors)
        return when {
            nightMode -> applyNightModeInvert(rendered, if (hifzPrint) HIFZ_NIGHT_MATRIX else NIGHT_MATRIX)
            hifzPrint -> rendered
            else -> tintPaperWarmCream(rendered)
        }
    }

    /**
     * Saf beyaz zemine sıcak krem/fildişi mushaf kağıt tonu verir (Multiply).
     */
    private fun tintPaperWarmCream(bitmap: Bitmap): Bitmap {
        val canvas = Canvas(bitmap)
        val paint = android.graphics.Paint().apply {
            color = LIGHT_PAPER_COLOR
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.MULTIPLY)
        }
        canvas.drawRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), paint)
        return bitmap
    }

    /**
     * Gece modu: PDF vektör çizimini yumuşak koyu zemin + sıcak fildişi metin kontrastına çevirir.
     */
    private fun applyNightModeInvert(source: Bitmap, values: FloatArray): Bitmap {
        val paint = android.graphics.Paint().apply {
            val matrix = android.graphics.ColorMatrix(values)
            colorFilter = android.graphics.ColorMatrixColorFilter(matrix)
        }
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(NIGHT_PAPER_COLOR)
        canvas.drawBitmap(source, 0f, 0f, paint)
        source.recycle()
        return out
    }

    fun normalizeWidth(requestedWidthPx: Int): Int {
        // Küçük ekran/boyut değişimlerinde cache hit oranını korumak için 120px'e yuvarla
        val rounded = ((requestedWidthPx + 60) / 120) * 120
        return rounded.coerceIn(MIN_RENDER_WIDTH_PX, MAX_RENDER_WIDTH_PX)
    }

    fun clearMemoryCache() {
        bitmapCache.evictAll()
    }

    override fun close() {
        prefetchScope.cancel()
        bitmapCache.evictAll()
        pdfExecutor.execute {
            try {
                pdfRenderer?.close()
            } catch (_: Exception) {
            }
            try {
                fileDescriptor?.close()
            } catch (_: Exception) {
            }
            try {
                hifzRenderer?.close()
            } catch (_: Exception) {
            }
            try {
                hifzDescriptor?.close()
            } catch (_: Exception) {
            }
            pdfRenderer = null
            fileDescriptor = null
            hifzRenderer = null
            hifzDescriptor = null
        }
        pdfExecutor.shutdown()
    }
}
