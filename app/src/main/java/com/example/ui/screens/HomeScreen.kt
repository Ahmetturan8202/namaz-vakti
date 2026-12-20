package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.AlarmSettingsEntity
import com.example.data.local.entity.PrayerDayEntity
import com.example.ui.components.HeroNextPrayerCard
import com.example.ui.components.HomeBentoGrid
import com.example.ui.components.HomePrayerTimesList
import com.example.ui.components.HomeTopHeader
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.PrayerNotificationSettingsSheet
import com.example.ui.components.buildHomePrayerRows
import com.example.ui.theme.AppDimens
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    today: PrayerDayEntity?,
    nextPrayerName: String,
    nextPrayerTime: String,
    remainingSeconds: Long,
    countdownProgress: Float,
    alarmSettings: AlarmSettingsEntity,
    isLoading: Boolean,
    isOfflineData: Boolean = false,
    bottomContentPadding: Dp = AppDimens.FloatingBottomBarSpace,
    onRefreshLocation: () -> Unit,
    onOpenDistrictPicker: () -> Unit,
    onOpenReligiousDays: () -> Unit = {},
    onOpenKuran: () -> Unit = {},
    onOpenQiblaTab: () -> Unit = {},
    onOpenZikirTab: () -> Unit = {},
    onOpenMosqueTab: () -> Unit = {},
    onToggleNotification: (String) -> Unit = {},
    onUpdatePrayerAlarmSettings: (prayerName: String, exact: Boolean, days: String, early: Boolean, offset: Int) -> Unit = { _, _, _, _, _ -> },
    onUpdatePrayerMode: (prayerName: String, mode: String) -> Unit = { _, _ -> },
    onOpenSoundPickerForPrayer: (prayerName: String) -> Unit = {},
    onOpenAllPrayersPanel: () -> Unit = {}
) {
    val trLocale = remember { Locale.forLanguageTag("tr-TR") }
    val currentDateStr = remember {
        SimpleDateFormat("d MMMM yyyy, EEEE", trLocale).format(Date())
    }
    val hijriStr = today?.hijriDate?.trim().orEmpty()
    val dateLine = if (hijriStr.isNotBlank()) "$currentDateStr · $hijriStr" else currentDateStr

    val cleanNextName = nextPrayerName.substringBefore(" (").trim()
    val nowSeconds = remember(remainingSeconds) {
        val cal = Calendar.getInstance()
        cal.get(Calendar.HOUR_OF_DAY) * 3600 + cal.get(Calendar.MINUTE) * 60 + cal.get(Calendar.SECOND)
    }

    val prayerRows = remember(today, alarmSettings, cleanNextName, nowSeconds, nextPrayerName) {
        buildHomePrayerRows(
            today = today,
            alarmSettings = alarmSettings,
            cleanNextName = cleanNextName,
            nowSeconds = nowSeconds,
            nextPrayerName = nextPrayerName
        )
    }

    var selectedPrayerForSettings by remember { mutableStateOf<String?>(null) }

    val cityText = today?.city?.ifBlank { null } ?: alarmSettings.selectedCity.ifBlank { "İstanbul" }
    val districtText = today?.district?.ifBlank { null } ?: alarmSettings.selectedDistrict.ifBlank { "İstanbul" }
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .widthIn(max = 600.dp)
            .padding(
                PaddingValues(
                    start = AppDimens.ScreenHorizontal,
                    end = AppDimens.ScreenHorizontal,
                    top = AppDimens.SpaceXS,
                    bottom = bottomContentPadding
                )
            )
            .testTag("home_screen_root"),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpaceMD)
    ) {
        OfflineStatusBanner(visible = isOfflineData)

        HomeTopHeader(
            cityText = cityText,
            districtText = districtText,
            dateLine = dateLine,
            isLoading = isLoading,
            onOpenDistrictPicker = onOpenDistrictPicker,
            onRefreshLocation = onRefreshLocation,
            onOpenKuran = onOpenKuran,
            onOpenReligiousDays = onOpenReligiousDays,
            onOpenAllPrayersPanel = onOpenAllPrayersPanel
        )

        HeroNextPrayerCard(
            cleanNextName = cleanNextName,
            nextPrayerTime = nextPrayerTime,
            remainingSeconds = remainingSeconds,
            countdownProgress = countdownProgress
        )

        HomeBentoGrid(
            today = today,
            onOpenKuran = onOpenKuran,
            onOpenReligiousDays = onOpenReligiousDays,
            onOpenQiblaTab = onOpenQiblaTab,
            onOpenZikirTab = onOpenZikirTab,
            onOpenMosqueTab = onOpenMosqueTab
        )

        HomePrayerTimesList(
            prayerRows = prayerRows,
            onRowClick = { row -> selectedPrayerForSettings = row.name },
            onBellClick = { item ->
                val isActive = item.exactEnabled || item.earlyEnabled
                val days = getDaysForPrayer(alarmSettings, item.name)
                val (nextEnabled, nextMode, label) = when {
                    !isActive -> Triple(true, "SOUND", "${item.name}: Sesli")
                    item.mode == "SOUND" -> Triple(true, "VIBRATE", "${item.name}: Titreşim")
                    item.mode == "VIBRATE" -> Triple(true, "SILENT", "${item.name}: Sessiz")
                    else -> Triple(false, item.mode, "${item.name}: Kapalı")
                }
                if (nextEnabled) {
                    onUpdatePrayerAlarmSettings(item.name, true, days, item.earlyEnabled, item.offsetMinutes)
                    onUpdatePrayerMode(item.name, nextMode)
                } else {
                    onUpdatePrayerAlarmSettings(item.name, false, days, false, item.offsetMinutes)
                }
                Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
            }
        )
    }

    selectedPrayerForSettings?.let { prayerName ->
        val prayerTime = when (prayerName) {
            "İmsak" -> today?.fajr ?: "--:--"
            "Güneş" -> today?.sunrise ?: "--:--"
            "Öğle" -> today?.dhuhr ?: "--:--"
            "İkindi" -> today?.asr ?: "--:--"
            "Akşam" -> today?.maghrib ?: "--:--"
            "Yatsı" -> today?.isha ?: "--:--"
            else -> "--:--"
        }

        val exactEnabled = when (prayerName) {
            "İmsak" -> alarmSettings.fajrEnabled
            "Güneş" -> alarmSettings.sunriseEnabled
            "Öğle" -> alarmSettings.dhuhrEnabled
            "İkindi" -> alarmSettings.asrEnabled
            "Akşam" -> alarmSettings.maghribEnabled
            "Yatsı" -> alarmSettings.ishaEnabled
            else -> true
        }

        val earlyEnabled = when (prayerName) {
            "İmsak" -> alarmSettings.fajrEarlyEnabled
            "Güneş" -> alarmSettings.sunriseEarlyEnabled
            "Öğle" -> alarmSettings.dhuhrEarlyEnabled
            "İkindi" -> alarmSettings.asrEarlyEnabled
            "Akşam" -> alarmSettings.maghribEarlyEnabled
            "Yatsı" -> alarmSettings.ishaEarlyEnabled
            else -> false
        }

        val daysStr = getDaysForPrayer(alarmSettings, prayerName)

        val offsetMinutes = when (prayerName) {
            "İmsak" -> alarmSettings.fajrOffsetMinutes
            "Güneş" -> alarmSettings.sunriseOffsetMinutes
            "Öğle" -> alarmSettings.dhuhrOffsetMinutes
            "İkindi" -> alarmSettings.asrOffsetMinutes
            "Akşam" -> alarmSettings.maghribOffsetMinutes
            "Yatsı" -> alarmSettings.ishaOffsetMinutes
            else -> 15
        }

        PrayerNotificationSettingsSheet(
            prayerName = prayerName,
            prayerTime = prayerTime,
            exactEnabled = exactEnabled,
            days = daysStr,
            earlyEnabled = earlyEnabled,
            offsetMinutes = offsetMinutes,
            soundMode = alarmSettings.getModeForPrayer(prayerName),
            soundUri = alarmSettings.getSoundUriForPrayer(prayerName),
            soundTitle = alarmSettings.getSoundTitleForPrayer(prayerName),
            onUpdateSettings = { newExact, newDays, newEarly, newOffset ->
                onUpdatePrayerAlarmSettings(prayerName, newExact, newDays, newEarly, newOffset)
            },
            onUpdateMode = { newMode ->
                onUpdatePrayerMode(prayerName, newMode)
            },
            onOpenSoundPicker = {
                onOpenSoundPickerForPrayer(prayerName)
            },
            onDismiss = { selectedPrayerForSettings = null }
        )
    }
}

private fun getDaysForPrayer(settings: AlarmSettingsEntity, prayerName: String): String = when (prayerName) {
    "İmsak" -> settings.fajrDays
    "Güneş" -> settings.sunriseDays
    "Öğle" -> settings.dhuhrDays
    "İkindi" -> settings.asrDays
    "Akşam" -> settings.maghribDays
    "Yatsı" -> settings.ishaDays
    else -> "1,2,3,4,5,6,7"
}
