package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.example.R

/** Kartları uygulamanın içinden, telefonun kendi onay penceresiyle ana ekrana ekler. */
object HomeCardPinner {
    data class Card(val provider: Class<*>, @StringRes val name: Int, @DrawableRes val preview: Int)

    val cards = listOf(
        Card(ComboPrayerWidgetProvider::class.java, R.string.widget_combo_name, R.drawable.preview_card_combo),
        Card(PrayerTimesWidgetProvider::class.java, R.string.widget_prayer_times_name, R.drawable.preview_card_times),
        Card(QuickSilenceWidgetProvider::class.java, R.string.widget_quick_silence_name, R.drawable.preview_card_quick),
        Card(MiniSilenceWidgetProvider::class.java, R.string.widget_mini_silence_name, R.drawable.preview_card_mini),
        Card(KuranWidgetProvider::class.java, R.string.widget_kuran_name, R.drawable.preview_card_kuran)
    )

    fun isSupported(context: Context): Boolean =
        runCatching { AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported }.getOrDefault(false)

    fun pin(context: Context, card: Card): Boolean = runCatching {
        AppWidgetManager.getInstance(context)
            .requestPinAppWidget(ComponentName(context, card.provider), null, null)
    }.getOrDefault(false)
}
