package com.example.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.MainActivity
import com.example.R

/**
 * Kartların yerleşimi. Her kart, ana ekranda kendisine verilen gerçek boyuta göre yerleşim seçer;
 * sığmayan satır kesilmek yerine hiç gösterilmez.
 */
internal object WidgetLayout {

    enum class Board { FULL, MEDIUM, COMPACT, STRIP }
    enum class Square { LARGE, MEDIUM, SMALL }

    /** @param heightDp kartın yüksekliği. Sınırlar her yerleşimin gerçek ihtiyacına göredir. */
    fun board(heightDp: Float, withSilenceBar: Boolean): Board = if (withSilenceBar) {
        when {
            heightDp >= 218f -> Board.FULL
            heightDp >= 160f -> Board.MEDIUM
            heightDp >= 120f -> Board.COMPACT
            else -> Board.STRIP
        }
    } else {
        when {
            heightDp >= 168f -> Board.FULL
            heightDp >= 122f -> Board.MEDIUM
            heightDp >= 82f -> Board.COMPACT
            else -> Board.STRIP
        }
    }

    /** Tek şerit kaldığında bile sessize alma düğmeleri için yer var mı? */
    fun stripKeepsSilenceBar(heightDp: Float): Boolean = heightDp >= 74f

    fun square(widthDp: Float, heightDp: Float): Square {
        val side = minOf(widthDp, heightDp)
        return when {
            side >= 92f -> Square.LARGE
            side >= 64f -> Square.MEDIUM
            else -> Square.SMALL
        }
    }

    fun quickHasHeader(heightDp: Float): Boolean = heightDp >= 98f

    /** Telefonun büyük yazı ayarı kartı taşırmasın: yazı en çok %10 büyür. */
    fun scaledSp(size: Float, fontScale: Float): Float {
        val scale = if (fontScale > 0f) fontScale else 1f
        return size * minOf(scale, 1.1f) / scale
    }
}

@Composable
private fun ts(size: Float): TextUnit =
    WidgetLayout.scaledSp(size, LocalContext.current.resources.configuration.fontScale).sp

private val white = ColorProvider(Color.White)
private val gold = ColorProvider(Color(0xFFF2BC4B))
private val onGold = ColorProvider(Color(0xFF1C1503))
private val softWhite = ColorProvider(Color.White.copy(alpha = 0.82f))

private fun openAppIntent(context: Context) = Intent(context, MainActivity::class.java).apply {
    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
}

/** Fotoğraf varken yarı saydam cam, yokken tema rengi zemin. */
private fun GlanceModifier.panel(
    photo: Boolean,
    @DrawableRes photoRes: Int,
    plain: ColorProvider,
    radius: Dp
): GlanceModifier =
    when {
        photo -> background(ImageProvider(photoRes))
        radius >= 100.dp -> background(ImageProvider(R.drawable.widget_pill_shape), colorFilter = ColorFilter.tint(plain))
        else -> background(plain)
    }.cornerRadius(radius)

/** Vurgu rengi: fotoğrafın üstünde her temada aynı canlı altın, düz zeminde tema rengi. */
@Composable
private fun accent(photo: Boolean): ColorProvider = if (photo) gold else GlanceTheme.colors.primary

@Composable
private fun onAccent(photo: Boolean): ColorProvider = if (photo) onGold else GlanceTheme.colors.onPrimary

@Composable
private fun CardFrame(
    bgBitmap: Bitmap?,
    plain: ColorProvider,
    content: @Composable () -> Unit
) {
    val base = GlanceModifier.fillMaxSize().cornerRadius(28.dp)
    Box(modifier = if (bgBitmap == null) base.background(plain) else base) {
        if (bgBitmap != null) {
            Image(
                provider = ImageProvider(bgBitmap),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = GlanceModifier.fillMaxSize().cornerRadius(28.dp)
            )
        }
        content()
    }
}

// ---------------------------------------------------------------- Namaz vakitleri kartı

@Composable
internal fun PrayerBoardCard(
    data: WidgetPrayerUiData,
    bgBitmap: Bitmap?,
    showHijriBadge: Boolean,
    showSilenceBar: Boolean
) {
    val context = LocalContext.current
    val size = LocalSize.current
    val photo = bgBitmap != null
    val narrow = size.width < 260.dp
    val board = WidgetLayout.board(size.height.value, showSilenceBar)
    val silenceBar = showSilenceBar &&
        (board != WidgetLayout.Board.STRIP || WidgetLayout.stripKeepsSilenceBar(size.height.value))
    val gap = when (board) {
        WidgetLayout.Board.FULL -> 7.dp
        WidgetLayout.Board.MEDIUM -> 5.dp
        else -> 4.dp
    }

    CardFrame(bgBitmap, GlanceTheme.colors.surface) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .clickable(actionStartActivity(openAppIntent(context)))
                .padding(
                    horizontal = if (narrow) 9.dp else 12.dp,
                    vertical = when (board) {
                        WidgetLayout.Board.FULL -> 10.dp
                        WidgetLayout.Board.MEDIUM -> 8.dp
                        else -> 6.dp
                    }
                )
        ) {
            if (board == WidgetLayout.Board.FULL || board == WidgetLayout.Board.MEDIUM) {
                BoardHeader(data, photo, showHijriBadge, twoLines = board == WidgetLayout.Board.FULL, narrow = narrow)
                Spacer(modifier = GlanceModifier.height(gap))
            }
            BoardHero(
                data = data,
                photo = photo,
                narrow = narrow,
                withCaption = board == WidgetLayout.Board.FULL,
                modifier = GlanceModifier.defaultWeight()
            )
            if (board != WidgetLayout.Board.STRIP) {
                Spacer(modifier = GlanceModifier.height(gap))
                BoardSlots(data, photo, narrow, GlanceModifier.defaultWeight())
            }
            if (silenceBar) {
                Spacer(modifier = GlanceModifier.height(gap))
                SilenceButtons(
                    locked = data.isLocationLocked,
                    photo = photo,
                    lockLabel = when {
                        !data.isLocationLocked -> "Sessize Al"
                        narrow -> "Sessizde"
                        data.missingBackgroundLocation -> "Sessizde (Manuel Aç)"
                        else -> "Sessizde (Konum Kilitli)"
                    },
                    iconOnlyUnmute = size.width < 190.dp,
                    modifier = GlanceModifier.fillMaxWidth().height(
                        when (board) {
                            WidgetLayout.Board.FULL -> 42.dp
                            WidgetLayout.Board.MEDIUM -> 34.dp
                            else -> 30.dp
                        }
                    )
                )
            }
        }
    }
}

@Composable
private fun BoardHeader(
    data: WidgetPrayerUiData,
    photo: Boolean,
    showHijriBadge: Boolean,
    twoLines: Boolean,
    narrow: Boolean
) {
    val strong = if (photo) white else GlanceTheme.colors.onSurface
    val soft = if (photo) softWhite else GlanceTheme.colors.onSurfaceVariant
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (twoLines) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = data.locationText,
                    style = TextStyle(color = strong, fontSize = ts(13f), fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
                Text(
                    text = if (showHijriBadge && data.hijriDate.isNotBlank() && !narrow) {
                        "${data.dateText} • ${data.hijriDate}"
                    } else {
                        data.dateText
                    },
                    style = TextStyle(color = soft, fontSize = ts(11f)),
                    maxLines = 1
                )
            }
        } else {
            Text(
                text = data.locationText,
                style = TextStyle(color = strong, fontSize = ts(12f), fontWeight = FontWeight.Bold),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight()
            )
            if (!narrow) {
                Text(
                    text = data.dateText,
                    style = TextStyle(color = soft, fontSize = ts(11f)),
                    maxLines = 1
                )
            }
        }
        Spacer(modifier = GlanceModifier.width(8.dp))
        val side = if (twoLines) 30.dp else 22.dp
        Box(
            modifier = GlanceModifier
                .size(side)
                .clickable(actionRunCallback<PrayerRefreshActionCallback>())
                .panel(photo, R.drawable.bg_widget_photo_pill, GlanceTheme.colors.secondaryContainer, 100.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_refresh),
                contentDescription = "Vakitleri yenile",
                modifier = GlanceModifier.size(if (twoLines) 15.dp else 12.dp),
                colorFilter = ColorFilter.tint(if (photo) white else GlanceTheme.colors.onSecondaryContainer)
            )
        }
    }
}

@Composable
private fun BoardHero(
    data: WidgetPrayerUiData,
    photo: Boolean,
    narrow: Boolean,
    withCaption: Boolean,
    modifier: GlanceModifier
) {
    val strong = if (photo) white else GlanceTheme.colors.onPrimaryContainer
    val nameSize = if (narrow) 14f else 17f
    Row(
        modifier = modifier
            .fillMaxWidth()
            .panel(photo, R.drawable.bg_widget_photo_card_20, GlanceTheme.colors.primaryContainer, 20.dp)
            .padding(horizontal = if (narrow) 9.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            if (withCaption) {
                Text(
                    text = "Sıradaki vakit",
                    style = TextStyle(
                        color = if (photo) softWhite else GlanceTheme.colors.onPrimaryContainer,
                        fontSize = ts(10f),
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
            }
            Text(
                text = "${data.nextName}  ${data.nextTime}",
                style = TextStyle(color = strong, fontSize = ts(nameSize), fontWeight = FontWeight.Bold),
                maxLines = 1
            )
        }
        Spacer(modifier = GlanceModifier.width(6.dp))
        CountdownPill(data, photo, narrow)
    }
}

@Composable
private fun CountdownPill(data: WidgetPrayerUiData, photo: Boolean, narrow: Boolean) {
    val context = LocalContext.current
    Box(
        modifier = GlanceModifier
            .panel(false, R.drawable.bg_widget_photo_pill, accent(photo), 100.dp)
            .padding(horizontal = if (narrow) 7.dp else 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        val textSize = ts(11f)
        val now = System.currentTimeMillis()
        if (data.nextTriggerAtMillis > now) {
            val base = SystemClock.elapsedRealtime() + (data.nextTriggerAtMillis - now)
            val textColor = onAccent(photo).getColor(context).toArgb()
            AndroidRemoteViews(
                remoteViews = RemoteViews(context.packageName, R.layout.widget_countdown_chronometer).apply {
                    setChronometer(R.id.widget_chronometer, base, if (narrow) "%s" else "%s kaldı", true)
                    setChronometerCountDown(R.id.widget_chronometer, true)
                    setTextColor(R.id.widget_chronometer, textColor)
                    setTextViewTextSize(R.id.widget_chronometer, TypedValue.COMPLEX_UNIT_SP, textSize.value)
                }
            )
        } else {
            Text(
                text = if (narrow) data.countdown.removeSuffix(" kaldı") else data.countdown,
                style = TextStyle(
                    color = onAccent(photo),
                    fontSize = textSize,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun BoardSlots(
    data: WidgetPrayerUiData,
    photo: Boolean,
    narrow: Boolean,
    modifier: GlanceModifier
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // Glance bir satırda en çok 10 parça gösterir. Araya boşluk parçası koyunca 11 olup Yatsı kayboluyordu;
        // bu yüzden aralık, vakitlerin kendi kenar boşluğuyla veriliyor.
        data.slots.forEachIndexed { index, slot ->
            val labelColor = when {
                photo -> if (slot.isNext) white else softWhite
                slot.isNext -> GlanceTheme.colors.onPrimaryContainer
                else -> GlanceTheme.colors.onSurfaceVariant
            }
            val timeColor = when {
                photo -> white
                slot.isNext -> GlanceTheme.colors.primary
                else -> GlanceTheme.colors.onSurface
            }
            val tiny = LocalSize.current.width < 200.dp
            val half = if (narrow) 1.dp else 2.dp
            Box(
                modifier = GlanceModifier.defaultWeight().fillMaxHeight().padding(
                    start = if (index == 0) 0.dp else half,
                    end = if (index == data.slots.lastIndex) 0.dp else half
                )
            ) {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .panel(
                            photo,
                            if (slot.isNext) R.drawable.bg_widget_photo_slot_next_14 else R.drawable.bg_widget_photo_slot_14,
                            if (slot.isNext) GlanceTheme.colors.primaryContainer else GlanceTheme.colors.surfaceVariant,
                            14.dp
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = slot.label,
                        style = TextStyle(
                            color = labelColor,
                            fontSize = ts(if (tiny) 7.5f else if (narrow) 8.5f else 10f),
                            fontWeight = if (slot.isNext) FontWeight.Bold else FontWeight.Medium,
                            textAlign = TextAlign.Center
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = slot.time,
                        style = TextStyle(
                            color = timeColor,
                            fontSize = ts(if (tiny) 8.5f else if (narrow) 9.5f else 11.5f),
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Sessize alma düğmeleri

@Composable
private fun SilenceButtons(
    locked: Boolean,
    photo: Boolean,
    lockLabel: String,
    iconOnlyUnmute: Boolean,
    modifier: GlanceModifier
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        PillButton(
            icon = R.drawable.ic_widget_bell_off,
            label = lockLabel,
            description = "Buradan ayrılana kadar sessize al",
            action = actionRunCallback<SilenceUntilExitAction>(),
            photo = photo && !locked,
            plain = if (locked) accent(photo) else GlanceTheme.colors.secondaryContainer,
            content = when {
                locked -> onAccent(photo)
                photo -> white
                else -> GlanceTheme.colors.onSecondaryContainer
            },
            modifier = GlanceModifier.defaultWeight().fillMaxHeight()
        )
        Spacer(modifier = GlanceModifier.width(6.dp))
        PillButton(
            icon = R.drawable.ic_widget_bell,
            label = if (iconOnlyUnmute) null else "Sesi Aç",
            description = "Sesi aç",
            action = actionRunCallback<UnmuteAction>(),
            photo = photo,
            plain = GlanceTheme.colors.surfaceVariant,
            content = if (photo) white else GlanceTheme.colors.onSurface,
            modifier = GlanceModifier.fillMaxHeight().padding(horizontal = 13.dp)
        )
    }
}

@Composable
private fun PillButton(
    @DrawableRes icon: Int,
    label: String?,
    description: String,
    action: Action,
    photo: Boolean,
    plain: ColorProvider,
    content: ColorProvider,
    modifier: GlanceModifier
) {
    Box(
        modifier = modifier
            .clickable(action)
            .panel(photo, R.drawable.bg_widget_photo_pill, plain, 100.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                provider = ImageProvider(icon),
                contentDescription = description,
                modifier = GlanceModifier.size(14.dp),
                colorFilter = ColorFilter.tint(content)
            )
            if (label != null) {
                Spacer(modifier = GlanceModifier.width(5.dp))
                Text(
                    text = label,
                    style = TextStyle(color = content, fontSize = ts(11.5f), fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun QuickSilenceCard(locked: Boolean, missingBgLocation: Boolean, bgBitmap: Bitmap?) {
    val context = LocalContext.current
    val size = LocalSize.current
    val photo = bgBitmap != null
    val narrow = size.width < 250.dp
    val header = WidgetLayout.quickHasHeader(size.height.value)

    CardFrame(bgBitmap, GlanceTheme.colors.surface) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = if (size.height < 60.dp) 6.dp else 9.dp)
        ) {
            if (header) {
                Column(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .clickable(actionStartActivity(openAppIntent(context)))
                        .padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = when {
                            locked -> "Telefon sessizde"
                            narrow -> "Sessize alma"
                            else -> "Bulunduğunuz yerde sessize alın"
                        },
                        style = TextStyle(
                            color = if (photo) white else GlanceTheme.colors.onSurface,
                            fontSize = ts(12.5f),
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = when {
                            locked && missingBgLocation -> "Sesi siz açın (konum izni yok)"
                            locked -> "Ayrılınca ses kendiliğinden açılır"
                            else -> "Ayrılınca ses geri gelir"
                        },
                        style = TextStyle(
                            color = if (photo) softWhite else GlanceTheme.colors.onSurfaceVariant,
                            fontSize = ts(10.5f)
                        ),
                        maxLines = 1
                    )
                }
                Spacer(modifier = GlanceModifier.height(6.dp))
            }
            SilenceButtons(
                locked = locked,
                photo = photo,
                lockLabel = when {
                    locked -> "Sessizde"
                    narrow -> "Sessize Al"
                    else -> "Ayrılana Kadar Sessize Al"
                },
                iconOnlyUnmute = size.width < 190.dp,
                modifier = GlanceModifier.fillMaxWidth().defaultWeight()
            )
        }
    }
}

// ---------------------------------------------------------------- Kare (1x1) kartlar

@Composable
internal fun SquareCard(
    @DrawableRes icon: Int,
    description: String,
    title: String,
    subtitle: String?,
    /** En küçük boyutta tek satır sığar; o satırda ne yazsın? */
    shortTitle: String,
    highlighted: Boolean,
    action: Action,
    bgBitmap: Bitmap?
) {
    val size = LocalSize.current
    val photo = bgBitmap != null
    val square = WidgetLayout.square(size.width.value, size.height.value)
    val circle = when (square) {
        WidgetLayout.Square.LARGE -> 38.dp
        WidgetLayout.Square.MEDIUM -> 28.dp
        WidgetLayout.Square.SMALL -> 22.dp
    }
    val titleSize = when (square) {
        WidgetLayout.Square.LARGE -> 12.5f
        WidgetLayout.Square.MEDIUM -> 10.5f
        WidgetLayout.Square.SMALL -> 9f
    }
    CardFrame(bgBitmap, if (highlighted) GlanceTheme.colors.primaryContainer else GlanceTheme.colors.surface) {
        Column(
            modifier = GlanceModifier.fillMaxSize().clickable(action).padding(3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = GlanceModifier.size(circle).panel(
                    photo && !highlighted,
                    R.drawable.bg_widget_photo_pill,
                    if (highlighted) accent(photo) else GlanceTheme.colors.secondaryContainer,
                    100.dp
                ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(icon),
                    contentDescription = description,
                    modifier = GlanceModifier.size(circle * 0.54f),
                    colorFilter = ColorFilter.tint(
                        when {
                            highlighted -> onAccent(photo)
                            photo -> white
                            else -> GlanceTheme.colors.onSecondaryContainer
                        }
                    )
                )
            }
            Spacer(modifier = GlanceModifier.height(if (square == WidgetLayout.Square.LARGE) 4.dp else 1.dp))
            Text(
                text = if (square == WidgetLayout.Square.SMALL) shortTitle else title,
                style = TextStyle(
                    color = when {
                        photo -> white
                        highlighted -> GlanceTheme.colors.onPrimaryContainer
                        else -> GlanceTheme.colors.onSurface
                    },
                    fontSize = ts(titleSize),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                ),
                maxLines = 1
            )
            if (subtitle != null && square != WidgetLayout.Square.SMALL) {
                Text(
                    text = subtitle,
                    style = TextStyle(
                        color = if (photo) softWhite else GlanceTheme.colors.primary,
                        fontSize = ts(titleSize - 1.5f),
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    ),
                    maxLines = 1
                )
            }
        }
    }
}
