package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.icu.util.Calendar as IcuCalendar
import android.icu.util.IslamicCalendar
import android.icu.util.TimeZone as IcuTimeZone
import android.provider.CalendarContract
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.data.model.ReligiousCategory
import com.example.data.model.ReligiousDay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val TR_LOCALE: Locale = Locale.forLanguageTag("tr-TR")
private val MONTH_YEAR_FORMATTER_TR: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", TR_LOCALE)
private val DAY_MONTH_FORMATTER_TR: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", TR_LOCALE)

val HIJRI_MONTH_NAMES_TR: List<String> = listOf(
    "Muharrem",
    "Safer",
    "Rebiülevvel",
    "Rebiülahir",
    "Cemaziyelevvel",
    "Cemaziyelahir",
    "Receb",
    "Şaban",
    "Ramazan",
    "Şevval",
    "Zilkade",
    "Zilhicce"
)

@Immutable
data class ReligiousCategoryPalette(
    val gradientStart: Color,
    val gradientEnd: Color,
    val accentColor: Color,
    val onHeroPrimary: Color,
    val onHeroSecondary: Color,
    val heroPillContainer: Color,
    val heroPillContent: Color,
    val timelineDotLight: Color,
    val timelineDotDark: Color,
    val timelineBadgeBgLight: Color,
    val timelineBadgeFgLight: Color,
    val timelineBadgeBgDark: Color,
    val timelineBadgeFgDark: Color,
    val shortLabel: String,
    val icon: ImageVector
)

fun categoryPaletteFor(category: ReligiousCategory): ReligiousCategoryPalette = when (category) {
    ReligiousCategory.KANDIL -> ReligiousCategoryPalette(
        gradientStart = Color(0xFF0E1830),
        gradientEnd = Color(0xFF283459),
        accentColor = Color(0xFFE8B24A),
        onHeroPrimary = Color(0xFFFCF9F0),
        onHeroSecondary = Color(0xFFE5DCC8),
        heroPillContainer = Color(0x38E8B24A),
        heroPillContent = Color(0xFFFBD98B),
        timelineDotLight = Color(0xFF7A5C24),
        timelineDotDark = Color(0xFFE8B24A),
        timelineBadgeBgLight = Color(0xFFF4EAD2),
        timelineBadgeFgLight = Color(0xFF2B1E06),
        timelineBadgeBgDark = Color(0xFF33260F),
        timelineBadgeFgDark = Color(0xFFFBD98B),
        shortLabel = "Kandil",
        icon = Icons.Outlined.NightsStay
    )

    ReligiousCategory.BAYRAM -> ReligiousCategoryPalette(
        gradientStart = Color(0xFF0B4635),
        gradientEnd = Color(0xFF176951),
        accentColor = Color(0xFFF4EAD2),
        onHeroPrimary = Color(0xFFFAF8F2),
        onHeroSecondary = Color(0xFFD6F1E4),
        heroPillContainer = Color(0x33F4EAD2),
        heroPillContent = Color(0xFFF4EAD2),
        timelineDotLight = Color(0xFF0D6B4E),
        timelineDotDark = Color(0xFF6CD6B2),
        timelineBadgeBgLight = Color(0xFFDDF3EA),
        timelineBadgeFgLight = Color(0xFF074733),
        timelineBadgeBgDark = Color(0xFF133B2E),
        timelineBadgeFgDark = Color(0xFFC5F4E0),
        shortLabel = "Bayram",
        icon = Icons.Outlined.Celebration
    )

    ReligiousCategory.MUBARAK_MONTH -> ReligiousCategoryPalette(
        gradientStart = Color(0xFF0F1A2E),
        gradientEnd = Color(0xFF223659),
        accentColor = Color(0xFFA8B7CC),
        onHeroPrimary = Color(0xFFF1F5F9),
        onHeroSecondary = Color(0xFFD9E4F5),
        heroPillContainer = Color(0x33A8B7CC),
        heroPillContent = Color(0xFFE2E8F2),
        timelineDotLight = Color(0xFF3B4D6B),
        timelineDotDark = Color(0xFFA8B7CC),
        timelineBadgeBgLight = Color(0xFFE2E8F2),
        timelineBadgeFgLight = Color(0xFF182438),
        timelineBadgeBgDark = Color(0xFF1E2C45),
        timelineBadgeFgDark = Color(0xFFD9E4F5),
        shortLabel = "Mübarek Ay",
        icon = Icons.Outlined.AutoAwesome
    )

    ReligiousCategory.SPECIAL_DAY,
    ReligiousCategory.ALL -> ReligiousCategoryPalette(
        gradientStart = Color(0xFF5A3B00),
        gradientEnd = Color(0xFF946200),
        accentColor = Color(0xFFFBD98B),
        onHeroPrimary = Color(0xFFFFFBF2),
        onHeroSecondary = Color(0xFFF5E6C8),
        heroPillContainer = Color(0x38FBD98B),
        heroPillContent = Color(0xFFFDECC8),
        timelineDotLight = Color(0xFF946200),
        timelineDotDark = Color(0xFFE8B24A),
        timelineBadgeBgLight = Color(0xFFFDECC8),
        timelineBadgeFgLight = Color(0xFF2E1D00),
        timelineBadgeBgDark = Color(0xFF3B280A),
        timelineBadgeFgDark = Color(0xFFFBD98B),
        shortLabel = "Özel Gün",
        icon = Icons.Outlined.CalendarMonth
    )
}

/**
 * Hero kartlarının sağ/alt köşesine metin okunabilirliğini bozmadan
 * düşük opaklıkta hilal, yıldız ve cami kubbe silueti çizer.
 */
@Composable
fun ReligiousHeroArtwork(
    tintColor: Color,
    modifier: Modifier = Modifier,
    alpha: Float = 0.12f
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val artColor = tintColor.copy(alpha = alpha)

        // Alt sağ cami kubbe + ince minare silueti
        val domePath = Path().apply {
            val baseBottom = h + 4f
            val domeCenterX = w * 0.80f
            val domeRadius = (w * 0.18f).coerceAtLeast(h * 0.30f)
            val domeTopY = h - domeRadius * 0.92f
            moveTo(domeCenterX - domeRadius * 1.35f, baseBottom)
            lineTo(domeCenterX - domeRadius * 1.35f, h - domeRadius * 0.30f)
            lineTo(domeCenterX - domeRadius * 0.95f, h - domeRadius * 0.35f)
            cubicTo(
                domeCenterX - domeRadius * 0.85f, domeTopY + domeRadius * 0.10f,
                domeCenterX - domeRadius * 0.28f, domeTopY,
                domeCenterX, domeTopY - domeRadius * 0.12f
            )
            cubicTo(
                domeCenterX + domeRadius * 0.28f, domeTopY,
                domeCenterX + domeRadius * 0.85f, domeTopY + domeRadius * 0.10f,
                domeCenterX + domeRadius * 0.95f, h - domeRadius * 0.35f
            )
            lineTo(domeCenterX + domeRadius * 1.45f, h - domeRadius * 0.30f)
            lineTo(domeCenterX + domeRadius * 1.45f, baseBottom)
            close()
        }
        drawPath(path = domePath, color = artColor, style = Fill)

        // İnce minare silueti (sağ kenara yakın)
        val minaretX = w * 0.93f
        val minaretWidth = (w * 0.028f).coerceAtLeast(8f)
        val minaretTop = h * 0.24f
        drawRect(
            color = artColor,
            topLeft = Offset(minaretX - minaretWidth / 2f, minaretTop + minaretWidth * 1.2f),
            size = Size(minaretWidth, h - minaretTop)
        )
        val spirePath = Path().apply {
            moveTo(minaretX, minaretTop)
            lineTo(minaretX - minaretWidth * 0.72f, minaretTop + minaretWidth * 1.35f)
            lineTo(minaretX + minaretWidth * 0.72f, minaretTop + minaretWidth * 1.35f)
            close()
        }
        drawPath(path = spirePath, color = artColor, style = Fill)

        // Üst sağ hilal (PathOperation.Difference ile keskin hilal)
        val moonRadius = (h * 0.22f).coerceIn(18f, 44f)
        val moonCenter = Offset(w * 0.84f, h * 0.26f)
        val outerCircle = Path().apply {
            addOval(
                androidx.compose.ui.geometry.Rect(
                    left = moonCenter.x - moonRadius,
                    top = moonCenter.y - moonRadius,
                    right = moonCenter.x + moonRadius,
                    bottom = moonCenter.y + moonRadius
                )
            )
        }
        val innerCut = Path().apply {
            val offset = Offset(moonRadius * 0.38f, -moonRadius * 0.14f)
            val cutRadius = moonRadius * 0.84f
            addOval(
                androidx.compose.ui.geometry.Rect(
                    left = moonCenter.x + offset.x - cutRadius,
                    top = moonCenter.y + offset.y - cutRadius,
                    right = moonCenter.x + offset.x + cutRadius,
                    bottom = moonCenter.y + offset.y + cutRadius
                )
            )
        }
        val crescent = Path.combine(PathOperation.Difference, outerCircle, innerCut)
        drawPath(path = crescent, color = artColor.copy(alpha = (alpha + 0.04f).coerceAtMost(0.22f)))

        // 8 köşeli zarif yıldız
        val starCenter = Offset(moonCenter.x - moonRadius * 0.95f, moonCenter.y - moonRadius * 0.15f)
        val starOuter = moonRadius * 0.34f
        val starInner = starOuter * 0.42f
        val starPath = Path().apply {
            val points = 8
            for (i in 0 until points * 2) {
                val r = if (i % 2 == 0) starOuter else starInner
                val angle = (i * PI / points) - PI / 2.0
                val x = starCenter.x + (r * cos(angle)).toFloat()
                val y = starCenter.y + (r * sin(angle)).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        drawPath(path = starPath, color = artColor.copy(alpha = (alpha + 0.04f).coerceAtMost(0.22f)))
    }
}

enum class TimelineFilter(val label: String) {
    ALL("Tümü"),
    KANDIL("Kandiller"),
    BAYRAM("Bayramlar"),
    MUBARAK_MONTH("Üç Aylar"),
    PAST("Geçmiş")
}

@Immutable
data class HijriMonthYear(
    val year: Int,
    val monthIndex: Int, // 0..11
    val monthName: String
) {
    val key: String get() = "${monthName.lowercase(TR_LOCALE)}_$year"
}

@Immutable
data class HijriMonthTab(
    val monthYear: HijriMonthYear,
    val hasEvents: Boolean,
    val indicatorCategory: ReligiousCategory?,
    val showYearInPill: Boolean
)

sealed interface ReligiousTimelineEntry {
    val key: String
    val startDate: LocalDate
    val endDate: LocalDate
    val category: ReligiousCategory
    val title: String
    val hijriDisplay: String
    val isEstimated: Boolean
    val primaryDay: ReligiousDay

    data class Single(val day: ReligiousDay) : ReligiousTimelineEntry {
        override val key: String = day.id
        override val startDate: LocalDate = day.localDate
        override val endDate: LocalDate = day.localDate
        override val category: ReligiousCategory = day.category
        override val title: String = day.name
        override val hijriDisplay: String = day.hijriDate
        override val isEstimated: Boolean = day.isEstimated
        override val primaryDay: ReligiousDay = day
    }

    data class BayramGroup(
        val groupKey: String,
        val baseName: String,
        val days: List<ReligiousDay>
    ) : ReligiousTimelineEntry {
        override val key: String = groupKey
        override val startDate: LocalDate = days.first().localDate
        override val endDate: LocalDate = days.last().localDate
        override val category: ReligiousCategory = ReligiousCategory.BAYRAM
        override val title: String = "$baseName · ${days.size} gün"
        override val hijriDisplay: String = run {
            val firstParsed = parseHijriMonthYear(days.first().hijriDate)
            val startDayNum = days.first().hijriDate.substringBefore(" ")
            val endDayNum = days.last().hijriDate.substringBefore(" ")
            if (firstParsed != null && startDayNum.toIntOrNull() != null && endDayNum.toIntOrNull() != null) {
                "$startDayNum–$endDayNum ${firstParsed.monthName} ${firstParsed.year}"
            } else {
                days.first().hijriDate
            }
        }
        override val isEstimated: Boolean = days.any { it.isEstimated }
        override val primaryDay: ReligiousDay = days.first()
    }
}

@Immutable
data class ReligiousTimelineSection(
    val key: String,
    val headerTitle: String,
    val hijriMonthKeys: Set<String>,
    val entries: List<ReligiousTimelineEntry>
)

fun currentHijriMonthYear(referenceDate: LocalDate = LocalDate.now()): HijriMonthYear {
    val cal = IslamicCalendar(IcuTimeZone.getTimeZone("GMT")).apply {
        calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
        val gCal = GregorianCalendar(TimeZone.getTimeZone("GMT")).apply {
            clear()
            set(referenceDate.year, referenceDate.monthValue - 1, referenceDate.dayOfMonth, 12, 0, 0)
        }
        timeInMillis = gCal.timeInMillis
    }
    val year = cal.get(IcuCalendar.YEAR)
    val monthIdx = cal.get(IcuCalendar.MONTH).coerceIn(0, 11)
    return HijriMonthYear(
        year = year,
        monthIndex = monthIdx,
        monthName = HIJRI_MONTH_NAMES_TR[monthIdx]
    )
}

fun parseHijriMonthYear(hijriDate: String): HijriMonthYear? {
    val clean = hijriDate.trim()
    val yearMatch = Regex("(\\d{4})").find(clean)?.value?.toIntOrNull() ?: return null
    val normalized = clean.lowercase(TR_LOCALE)
    val matchedIdx = HIJRI_MONTH_NAMES_TR.indexOfFirst { monthName ->
        normalized.contains(monthName.lowercase(TR_LOCALE))
    }
    if (matchedIdx < 0) return null
    return HijriMonthYear(
        year = yearMatch,
        monthIndex = matchedIdx,
        monthName = HIJRI_MONTH_NAMES_TR[matchedIdx]
    )
}

fun buildNext12HijriMonths(
    referenceDate: LocalDate = LocalDate.now(),
    catalogDays: List<ReligiousDay>
): List<HijriMonthTab> {
    val start = currentHijriMonthYear(referenceDate)
    val eventsByHijriKey = mutableMapOf<String, MutableList<ReligiousDay>>()
    catalogDays.forEach { day ->
        val parsed = parseHijriMonthYear(day.hijriDate) ?: return@forEach
        eventsByHijriKey.getOrPut(parsed.key) { mutableListOf() }.add(day)
    }

    return List(12) { offset ->
        val totalMonths = start.monthIndex + offset
        val yearOffset = totalMonths / 12
        val monthIdx = totalMonths % 12
        val year = start.year + yearOffset
        val monthYear = HijriMonthYear(
            year = year,
            monthIndex = monthIdx,
            monthName = HIJRI_MONTH_NAMES_TR[monthIdx]
        )
        val matchingDays = eventsByHijriKey[monthYear.key].orEmpty()
        val indicatorCategory = matchingDays
            .sortedWith(
                compareBy<ReligiousDay> {
                    when (it.category) {
                        ReligiousCategory.BAYRAM -> 0
                        ReligiousCategory.KANDIL -> 1
                        ReligiousCategory.MUBARAK_MONTH -> 2
                        else -> 3
                    }
                }
            )
            .firstOrNull()
            ?.category

        HijriMonthTab(
            monthYear = monthYear,
            hasEvents = matchingDays.isNotEmpty(),
            indicatorCategory = indicatorCategory,
            showYearInPill = offset == 0 || monthIdx == 0
        )
    }
}

fun groupBayramEntries(days: List<ReligiousDay>): List<ReligiousTimelineEntry> {
    val sorted = days.sortedBy { it.dateIso }
    val ramazanGroups = mutableMapOf<Int, MutableList<ReligiousDay>>()
    val kurbanGroups = mutableMapOf<Int, MutableList<ReligiousDay>>()

    sorted.forEach { day ->
        when {
            day.name.startsWith("Ramazan Bayramı (") -> {
                ramazanGroups.getOrPut(day.year) { mutableListOf() }.add(day)
            }
            day.name.startsWith("Kurban Bayramı (") -> {
                kurbanGroups.getOrPut(day.year) { mutableListOf() }.add(day)
            }
        }
    }

    val result = mutableListOf<ReligiousTimelineEntry>()
    val emittedKeys = mutableSetOf<String>()

    sorted.forEach { day ->
        when {
            day.name.startsWith("Ramazan Bayramı (") -> {
                val group = ramazanGroups[day.year].orEmpty().sortedBy { it.dateIso }
                val key = "ramazan_bayrami_group_${day.year}"
                if (group.size > 1) {
                    if (emittedKeys.add(key)) {
                        result += ReligiousTimelineEntry.BayramGroup(
                            groupKey = key,
                            baseName = "Ramazan Bayramı",
                            days = group
                        )
                    }
                } else {
                    result += ReligiousTimelineEntry.Single(day)
                }
            }
            day.name.startsWith("Kurban Bayramı (") -> {
                val group = kurbanGroups[day.year].orEmpty().sortedBy { it.dateIso }
                val key = "kurban_bayrami_group_${day.year}"
                if (group.size > 1) {
                    if (emittedKeys.add(key)) {
                        result += ReligiousTimelineEntry.BayramGroup(
                            groupKey = key,
                            baseName = "Kurban Bayramı",
                            days = group
                        )
                    }
                } else {
                    result += ReligiousTimelineEntry.Single(day)
                }
            }
            else -> result += ReligiousTimelineEntry.Single(day)
        }
    }
    return result
}

fun buildTimelineSections(
    entries: List<ReligiousTimelineEntry>,
    descending: Boolean = false
): List<ReligiousTimelineSection> {
    if (entries.isEmpty()) return emptyList()
    val ordered = if (descending) {
        entries.sortedByDescending { it.startDate }
    } else {
        entries.sortedBy { it.startDate }
    }
    val grouped = ordered.groupBy { it.startDate.withDayOfMonth(1) }
    val monthKeys = if (descending) grouped.keys.sortedDescending() else grouped.keys.sorted()

    return monthKeys.map { monthDate ->
        val items = grouped[monthDate].orEmpty()
        val gregorianLabel = monthDate.format(MONTH_YEAR_FORMATTER_TR)
            .replaceFirstChar { ch -> ch.titlecase(TR_LOCALE) }
        val hijriMonthYears = items.mapNotNull { parseHijriMonthYear(it.primaryDay.hijriDate) }.distinct()
        val hijriLabel = when {
            hijriMonthYears.isEmpty() -> {
                val fallback = currentHijriMonthYear(monthDate)
                "${fallback.monthName} ${fallback.year}"
            }
            hijriMonthYears.size == 1 -> {
                val only = hijriMonthYears.first()
                "${only.monthName} ${only.year}"
            }
            hijriMonthYears.first().year == hijriMonthYears.last().year -> {
                "${hijriMonthYears.first().monthName}–${hijriMonthYears.last().monthName} ${hijriMonthYears.first().year}"
            }
            else -> {
                val first = hijriMonthYears.first()
                val last = hijriMonthYears.last()
                "${first.monthName} ${first.year}–${last.monthName} ${last.year}"
            }
        }
        val hijriKeys = items.flatMap { entry ->
            when (entry) {
                is ReligiousTimelineEntry.Single -> listOfNotNull(parseHijriMonthYear(entry.day.hijriDate)?.key)
                is ReligiousTimelineEntry.BayramGroup -> entry.days.mapNotNull { parseHijriMonthYear(it.hijriDate)?.key }
            }
        }.toSet()

        ReligiousTimelineSection(
            key = "section_${monthDate.year}_${monthDate.monthValue}",
            headerTitle = "$gregorianLabel · $hijriLabel",
            hijriMonthKeys = hijriKeys,
            entries = items
        )
    }
}

fun formatEntryDateRangeLabel(entry: ReligiousTimelineEntry): String {
    return when (entry) {
        is ReligiousTimelineEntry.Single -> "${entry.day.getFormattedDate()} ${entry.day.dayOfWeek}"
        is ReligiousTimelineEntry.BayramGroup -> {
            val first = entry.startDate
            val last = entry.endDate
            if (first.month == last.month && first.year == last.year) {
                val monthName = entry.days.first().getMonthName()
                "${first.dayOfMonth}–${last.dayOfMonth} $monthName ${first.year}"
            } else {
                "${first.format(DAY_MONTH_FORMATTER_TR)} – ${last.format(DAY_MONTH_FORMATTER_TR)} ${last.year}"
            }
        }
    }
}

fun formatEntryBadgeText(
    entry: ReligiousTimelineEntry,
    today: LocalDate,
    nowDateTime: LocalDateTime,
    maghribByDate: Map<String, String>
): String {
    val startDiff = entry.primaryDay.getDaysDifference(today)
    return when (entry) {
        is ReligiousTimelineEntry.Single -> {
            if (startDiff == 0L && entry.day.isEveningStart) {
                val countdown = entry.day.getEveningCountdownText(nowDateTime, maghribByDate[entry.day.dateIso])
                if (countdown != null && countdown.startsWith("Bu gece")) "Bu gece" else "Bu akşam"
            } else {
                when {
                    startDiff == 0L -> "Bugün"
                    startDiff == 1L -> if (entry.day.isEveningStart) "Yarın akşam" else "Yarın"
                    startDiff > 1L -> "$startDiff gün"
                    startDiff == -1L -> "Dün"
                    else -> "${-startDiff} gün önce"
                }
            }
        }
        is ReligiousTimelineEntry.BayramGroup -> {
            val activeTodayIdx = entry.days.indexOfFirst { it.isToday(today) }
            when {
                activeTodayIdx >= 0 -> "Bugün (${activeTodayIdx + 1}. Gün)"
                startDiff == 1L -> "Yarın"
                startDiff > 1L -> "$startDiff gün"
                else -> {
                    val endDiff = entry.days.last().getDaysDifference(today)
                    if (endDiff == -1L) "Dün" else "${-endDiff} gün önce"
                }
            }
        }
    }
}

fun parseWorshipBullets(recommendedWorship: String): List<String> {
    val trimmed = recommendedWorship.trim()
    if (trimmed.isEmpty()) return emptyList()
    val parts = trimmed
        .split(Regex("[,;\\n]+"))
        .map { it.trim().removePrefix("•").removePrefix("-").trim() }
        .filter { it.isNotEmpty() }
    return if (parts.size > 1) {
        parts.map { item ->
            item.replaceFirstChar { ch -> ch.titlecase(TR_LOCALE) }
        }
    } else {
        listOf(trimmed)
    }
}

fun buildAddToCalendarIntent(entry: ReligiousTimelineEntry): Intent {
    val zoneId = ZoneId.systemDefault()
    val startMillis = entry.startDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
    val endMillis = entry.endDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
    val description = buildString {
        appendLine("${entry.title} (${entry.hijriDisplay})")
        appendLine()
        appendLine(entry.primaryDay.description)
        appendLine()
        append("Tavsiye: ${entry.primaryDay.recommendedWorship}")
    }
    return Intent(Intent.ACTION_INSERT).apply {
        data = CalendarContract.Events.CONTENT_URI
        putExtra(CalendarContract.Events.TITLE, entry.title)
        putExtra(CalendarContract.Events.DESCRIPTION, description)
        putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
        putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
    }
}

fun openAddToCalendar(context: Context, entry: ReligiousTimelineEntry) {
    val intent = buildAddToCalendarIntent(entry)
    runCatching {
        context.startActivity(intent)
    }
}

fun shareReligiousEntry(context: Context, entry: ReligiousTimelineEntry) {
    val shareText = buildString {
        appendLine("${entry.title} (${entry.hijriDisplay}${if (entry.isEstimated) " · Tahmini" else ""})")
        appendLine("Miladi Tarih: ${formatEntryDateRangeLabel(entry)}")
        entry.primaryDay.getEveningStartLabel()?.let { appendLine("Başlangıç: $it") }
        appendLine()
        appendLine("Anlam ve Önemi:")
        appendLine(entry.primaryDay.spiritualSignificance)
        appendLine()
        appendLine("Tavsiye Edilen İbadetler:")
        appendLine(entry.primaryDay.recommendedWorship)
        appendLine()
        appendLine("Namaz Vakti & Diyanet Takvimi ile paylaşıldı.")
    }

    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, entry.title)
        putExtra(Intent.EXTRA_TEXT, shareText)
    }
    context.startActivity(Intent.createChooser(intent, "${entry.title} Paylaş"))
}

data class CountdownBreakdown(
    val days: Long,
    val hours: Long,
    val minutes: Long,
    val hasStarted: Boolean,
    val eveningTimeLabel: String
)

fun computeHeroCountdownBreakdown(
    day: ReligiousDay,
    nowDateTime: LocalDateTime,
    maghribTime: String?
): CountdownBreakdown {
    val maghrib = ReligiousDay.parseTimeOrDefault(maghribTime)
    val timeLabel = maghrib.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))
    val targetDateTime = if (day.isEveningStart) {
        LocalDateTime.of(day.localDate, maghrib)
    } else {
        LocalDateTime.of(day.localDate, LocalTime.MIDNIGHT)
    }
    val totalMinutes = java.time.Duration.between(nowDateTime, targetDateTime).toMinutes()
    if (totalMinutes <= 0L) {
        return CountdownBreakdown(
            days = 0L,
            hours = 0L,
            minutes = 0L,
            hasStarted = true,
            eveningTimeLabel = timeLabel
        )
    }
    val days = totalMinutes / (24L * 60L)
    val hours = (totalMinutes % (24L * 60L)) / 60L
    val mins = totalMinutes % 60L
    return CountdownBreakdown(
        days = days,
        hours = hours,
        minutes = mins,
        hasStarted = false,
        eveningTimeLabel = timeLabel
    )
}
