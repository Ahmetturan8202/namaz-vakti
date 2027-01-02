package com.example.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.glance.appwidget.action.actionRunCallback
import androidx.test.core.app.ApplicationProvider
import com.example.R
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Ana ekran kartlarını gerçek telefonlarda görülen boyutlarda çizer ve hiçbir yazının
 * kesilmediğini, kartın dışına taşmadığını doğrular. Çizimler build/kartlar klasörüne yazılır.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h850dp-xxhdpi")
class WidgetFitTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun data(locked: Boolean = false) = WidgetPrayerUiData(
        prayerDay = null,
        locationText = "İstanbul, Bağcılar",
        dateText = "2 Ocak Cumartesi",
        hijriDate = "23 Recep 1448",
        nextName = "İkindi",
        nextTime = "15:32",
        countdown = "01:24 kaldı",
        slots = listOf("İmsak" to "06:50", "Güneş" to "08:22", "Öğle" to "13:13", "İkindi" to "15:32", "Akşam" to "17:54", "Yatsı" to "19:20")
            .map { (a, b) -> WidgetPrayerSlot(a, b, a == "İkindi") },
        isLocationLocked = locked,
        missingBackgroundLocation = false,
        lastQuranPage = 271
    )

    /** Kart seçme bölümündeki görüntü için kendi çizimimiz: gece göğü, hilal ve cami silüeti. */
    private fun nightMosque(w: Int, h: Int): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(0xFF24459C.toInt(), 0xFF6C8BE0.toInt(), 0xFFFFC08A.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null
        p.color = 0xFF22346C.toInt()
        val u = h / 100f
        val cx = w * 0.5f
        fun dome(x: Float, base: Float, r: Float) {
            c.drawArc(RectF(x - r, base - r, x + r, base + r), 180f, 180f, true, p)
            c.drawRect(x - r * 1.05f, base, x + r * 1.05f, h.toFloat(), p)
        }
        dome(cx, 62 * u, 26 * u)
        dome(cx - 34 * u, 76 * u, 14 * u)
        dome(cx + 34 * u, 76 * u, 14 * u)
        for (x in listOf(cx - 58 * u, cx + 58 * u)) {
            c.drawRect(x - 2 * u, 26 * u, x + 2 * u, h.toFloat(), p)
            c.drawRect(x - 3.4f * u, 44 * u, x + 3.4f * u, 47 * u, p)
            c.drawPath(Path().apply { moveTo(x - 2.4f * u, 26 * u); lineTo(x, 10 * u); lineTo(x + 2.4f * u, 26 * u); close() }, p)
        }
        return b
    }

    private fun background(w: Int, h: Int): Bitmap {
        val dims = WidgetMosqueBackground.calculateTargetBitmapDimensions(w.toFloat(), h.toFloat(), 3f)
        return WidgetMosqueBackground.renderProcessedBitmap(
            nightMosque(dims.targetWidthPx, dims.targetHeightPx), dims,
            com.example.data.local.MosquePhotoPeriod.DAY, false
        )
    }

    private fun render(w: Int, h: Int, content: @Composable () -> Unit): View = runBlocking {
        val rv = GlanceRemoteViews().compose(context, DpSize(w.dp, h.dp)) { ExpressiveGlanceTheme(context, content) }.remoteViews
        val themed = ContextThemeWrapper(context, android.R.style.Theme_DeviceDefault)
        val root = FrameLayout(themed)
        val child = rv.apply(themed, root)
        val d = context.resources.displayMetrics.density
        root.addView(child, FrameLayout.LayoutParams(-1, -1))
        root.measure(
            View.MeasureSpec.makeMeasureSpec((w * d).toInt(), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec((h * d).toInt(), View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)
        root
    }

    private fun save(v: View, path: String) {
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        File(path).apply { parentFile?.mkdirs() }.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun problems(root: View): List<String> {
        val out = mutableListOf<String>()
        fun walk(v: View) {
            if (v.visibility != View.VISIBLE) return
            if (v is TextView && v.text.isNotEmpty()) {
                val t = v.text.toString()
                val l = v.layout
                if (l == null) out += "'$t' çizilmemiş"
                else {
                    if (l.getEllipsisCount(0) > 0 || l.getLineWidth(0) > v.width + 1) out += "'$t' enden kesik (${l.getLineWidth(0)} > ${v.width})"
                    val r = Rect(0, 0, v.width, v.height)
                    var p = v
                    while (p !== root) {
                        r.offset(p.left, p.top)
                        val parent = p.parent as View
                        // Yazı çevresindeki boş pay (font padding) 1-2 dp taşabilir; harfler taşamaz
                        if (r.top < -6 || r.left < -1 || r.bottom > parent.height + 6 || r.right > parent.width + 1) {
                            out += "'$t' boydan taşıyor ($r, ${parent.width}x${parent.height})"; break
                        }
                        p = parent
                    }
                    if (v.height + 6 < l.height) out += "'$t' boydan kesik (${v.height} < ${l.height})"
                }
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return out
    }

    private fun check(name: String, sizes: List<Pair<Int, Int>>, content: @Composable (Bitmap?) -> Unit) {
        val bad = mutableListOf<String>()
        for ((w, h) in sizes) for (photo in listOf(true, false)) {
            val bg = if (photo) background(w, h) else null
            val v = render(w, h) { content(bg) }
            if (photo) save(v, "build/kartlar/${name}_${w}x$h.png")
            bad += problems(v).map { "$name ${w}x$h: $it" }
        }
        assertEquals("", bad.joinToString("\n"))
    }

    private val boardSizes = listOf(
        // genişlik x yükseklik: dar/uzun telefonlar, 4x2, 4x1, 5 sütun, 4x3
        320 to 76, 300 to 110, 344 to 132, 320 to 150, 340 to 170, 360 to 190, 372 to 220, 340 to 290, 200 to 100, 240 to 160, 180 to 220
    )

    @Test fun prayerTimesCardFits() = check("vakit", boardSizes) { PrayerBoardCard(data(), it, showHijriBadge = true, showSilenceBar = false) }
    @Test fun comboCardFits() = check("kombo", boardSizes) { PrayerBoardCard(data(), it, showHijriBadge = false, showSilenceBar = true) }
    @Test fun comboLockedCardFits() = check("kombokilit", boardSizes) { PrayerBoardCard(data(true), it, showHijriBadge = false, showSilenceBar = true) }

    private val quickSizes = listOf(320 to 48, 300 to 64, 344 to 76, 360 to 96, 320 to 110, 372 to 150, 150 to 70, 180 to 110, 240 to 64)
    @Test fun quickSilenceCardFits() = check("sessiz", quickSizes) { QuickSilenceCard(false, false, it) }
    @Test fun quickSilenceLockedCardFits() = check("sessizkilit", quickSizes) { QuickSilenceCard(true, true, it) }

    private val squareSizes = listOf(50 to 50, 58 to 62, 66 to 70, 76 to 76, 80 to 96, 110 to 110, 160 to 76)
    @Test fun miniCardFits() = check("mini", squareSizes) { MiniForTest(false, it) }
    @Test fun miniLockedCardFits() = check("minikilit", squareSizes) { MiniForTest(true, it) }
    @Test fun kuranCardFits() = check("kuran", squareSizes) { KuranForTest(it) }

    /** Telefonda yazı boyutu en büyüğe alınmış olsa da kart taşmaz. */
    @Test fun cardsFitWithLargeSystemFont() {
        RuntimeEnvironment.setFontScale(1.45f)
        try {
            check("buyukyazi_vakit", listOf(320 to 130, 340 to 170, 360 to 190)) { PrayerBoardCard(data(), it, showHijriBadge = true, showSilenceBar = false) }
            check("buyukyazi_kombo", listOf(320 to 130, 340 to 170, 360 to 220)) { PrayerBoardCard(data(), it, showHijriBadge = false, showSilenceBar = true) }
            check("buyukyazi_kuran", listOf(58 to 62, 76 to 76)) { KuranForTest(it) }
        } finally {
            RuntimeEnvironment.setFontScale(1f)
        }
    }

    /** Altı vaktin altısı da görünmeli (Yatsı bir dönem sessizce kayboluyordu). */
    @Test fun allSixPrayersAreShown() {
        for (combo in listOf(true, false)) for ((w, h) in listOf(340 to 170, 200 to 130, 360 to 220)) {
            val shown = mutableListOf<String>()
            fun walk(v: View) {
                if (v is TextView) shown += v.text.toString()
                if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(render(w, h) { PrayerBoardCard(data(), null, showHijriBadge = false, showSilenceBar = combo) })
            for (t in listOf("İmsak", "Güneş", "Öğle", "İkindi", "Akşam", "Yatsı", "19:20")) assertTrue("$t yok: $shown", t in shown)
        }
    }

    @Test fun layoutChoosesLessContentForSmallerCards() {
        assertEquals(WidgetLayout.Board.FULL, WidgetLayout.board(190f, false))
        assertEquals(WidgetLayout.Board.MEDIUM, WidgetLayout.board(190f, true))
        assertEquals(WidgetLayout.Board.STRIP, WidgetLayout.board(70f, false))
        assertTrue(WidgetLayout.scaledSp(10f, 2f) * 2f <= 11.01f)
    }

    /** Kart seçme bölümünde görünen görüntüler (res/drawable-nodpi/preview_card_*) buradan üretilir. */
    @Test fun pickerPreviews() {
        fun out(name: String, w: Int, h: Int, content: @Composable (Bitmap) -> Unit) {
            val bg = background(w, h)
            save(render(w, h) { content(bg) }, "build/kartlar/onizleme/preview_card_$name.png")
        }
        out("times", 330, 170) { PrayerBoardCard(data(), it, showHijriBadge = true, showSilenceBar = false) }
        out("combo", 330, 190) { PrayerBoardCard(data(), it, showHijriBadge = false, showSilenceBar = true) }
        out("quick", 330, 76) { QuickSilenceCard(false, false, it) }
        out("mini", 96, 96) { MiniForTest(false, it) }
        out("kuran", 96, 96) { KuranForTest(it) }
    }

    @Composable private fun MiniForTest(locked: Boolean, bg: Bitmap?) = SquareCard(
        icon = if (locked) R.drawable.ic_widget_bell_off else R.drawable.ic_widget_bell, description = "",
        title = if (locked) "Sesi Aç" else "Sessize Al", subtitle = null, shortTitle = if (locked) "Sesi Aç" else "Sessize Al",
        highlighted = locked, action = actionRunCallback<SilenceToggleAction>(), bgBitmap = bg
    )

    @Composable private fun KuranForTest(bg: Bitmap?) = SquareCard(
        icon = R.drawable.ic_widget_kuran, description = "", title = "Kur'an", subtitle = "s. 271", shortTitle = "s. 271",
        highlighted = false, action = actionRunCallback<SilenceToggleAction>(), bgBitmap = bg
    )
}
