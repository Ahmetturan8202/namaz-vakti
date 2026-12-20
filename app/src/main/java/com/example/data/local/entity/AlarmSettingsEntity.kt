package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Namaz Vakitleri Bildirim ve Alarm Ayarları Tablosu
 *
 * Her vakit için bağımsız:
 * 1) Bildirim Modu: "SOUND" (Sesli), "VIBRATE" (Titreşim), "SILENT" (Sessiz)
 * 2) Özel Ezan / Alarm Sesi Seçimi (URI ve Başlık)
 * 3) Vakit içi ve vakit öncesi aktiflik ve hatırlatıcı süreleri
 */
@Entity(tableName = "alarm_settings")
data class AlarmSettingsEntity(
    @PrimaryKey
    val id: Int = 1,

    // Vakit Girdiğinde Bildirim (Tam vaktinde)
    val fajrEnabled: Boolean = true,
    val fajrDays: String = "1,2,3,4,5,6,7",
    val sunriseEnabled: Boolean = false,
    val sunriseDays: String = "1,2,3,4,5,6,7",
    val dhuhrEnabled: Boolean = true,
    val dhuhrDays: String = "1,2,3,4,5,6,7",
    val asrEnabled: Boolean = true,
    val asrDays: String = "1,2,3,4,5,6,7",
    val maghribEnabled: Boolean = true,
    val maghribDays: String = "1,2,3,4,5,6,7",
    val ishaEnabled: Boolean = true,
    val ishaDays: String = "1,2,3,4,5,6,7",

    // Vakit Çıkmadan / Girmeden Önce Bildirim (Erken Hatırlatıcı)
    val fajrEarlyEnabled: Boolean = false,
    val fajrOffsetMinutes: Int = 15,
    val sunriseEarlyEnabled: Boolean = false,
    val sunriseOffsetMinutes: Int = 15,
    val dhuhrEarlyEnabled: Boolean = false,
    val dhuhrOffsetMinutes: Int = 15,
    val asrEarlyEnabled: Boolean = false,
    val asrOffsetMinutes: Int = 15,
    val maghribEarlyEnabled: Boolean = false,
    val maghribOffsetMinutes: Int = 15,
    val ishaEarlyEnabled: Boolean = false,
    val ishaOffsetMinutes: Int = 15,

    // ================= HER VAKİT İÇİN BİLDİRİM MODU =================
    // "SOUND" = Sesli (Ezan/Melodi + Titreşim)
    // "VIBRATE" = Titreşim (Sessiz bildirim + Yalnızca titreşim)
    // "SILENT" = Sessiz (Ses ve titreşim yok, sadece sessiz bildirim)
    val fajrMode: String = "SOUND",
    val sunriseMode: String = "SOUND",
    val dhuhrMode: String = "SOUND",
    val asrMode: String = "SOUND",
    val maghribMode: String = "SOUND",
    val ishaMode: String = "SOUND",

    // ================= HER VAKİT İÇİN ÖZEL EZAN / ALARM SESİ =================
    val fajrSoundUri: String? = null,
    val fajrSoundTitle: String = "Sistem varsayılan bildirim sesi",
    val sunriseSoundUri: String? = null,
    val sunriseSoundTitle: String = "Sistem varsayılan bildirim sesi",
    val dhuhrSoundUri: String? = null,
    val dhuhrSoundTitle: String = "Sistem varsayılan bildirim sesi",
    val asrSoundUri: String? = null,
    val asrSoundTitle: String = "Sistem varsayılan bildirim sesi",
    val maghribSoundUri: String? = null,
    val maghribSoundTitle: String = "Sistem varsayılan bildirim sesi",
    val ishaSoundUri: String? = null,
    val ishaSoundTitle: String = "Sistem varsayılan bildirim sesi",

    val enabledDays: String = "1,2,3,4,5,6,7", // 1=Mon, 2=Tue... 7=Sun (legacy fallback)
    // Agresif Sabah Namazı Alarmı (Güneş doğuşuna kaç dakika kala - Örn: 15, 30, 45, 60, 90)
    val aggressiveFajrAlarmEnabled: Boolean = true,
    val aggressiveFajrMinutesBeforeSunrise: Int = 60,
    // Genel Dinamik Alarm Sesi Seçimi (Global Fallback)
    val selectedSoundUri: String? = null,
    val selectedSoundTitle: String = "Sistem varsayılan bildirim sesi",
    val foregroundServiceEnabled: Boolean = true,
    val vibrateEnabled: Boolean = true,
    // Diyanet İlçe ID & Hesaplama Bilgisi
    val selectedCity: String = "İstanbul",
    val selectedDistrict: String = "Fatih",
    val selectedDiyanetId: String = "9541",
    val calculationMethod: String = "Diyanet İşleri Başkanlığı",
    // Zaman Sınırlı Akıllı Cami Modu (Time-Bound Geofencing)
    val mosqueModeEnabled: Boolean = true,
    val mosqueModeVibrateOnly: Boolean = true, // true: Titreşim, false: Tam Sessiz (Silent)
    val mosqueModeRadiusMeters: Float = 100f,
    val mosqueModePreparationMinutes: Int = 20, // Namazdan 20 dk önce uyanıp çit kurar
    val mosqueModeSafetyTimeoutMinutes: Int = 45 // Namazdan 45 dk sonra zorla sesi açıp çiti siler
) {
    /**
     * Verilen vakit için bildirim modunu ("SOUND", "VIBRATE", "SILENT") döner
     */
    fun getModeForPrayer(prayerName: String): String {
        return when (prayerName.trim()) {
            "İmsak", "Fajr", "Sabah" -> fajrMode
            "Güneş", "Sunrise" -> sunriseMode
            "Öğle", "Dhuhr" -> dhuhrMode
            "İkindi", "Asr" -> asrMode
            "Akşam", "Maghrib" -> maghribMode
            "Yatsı", "Isha" -> ishaMode
            else -> "SOUND"
        }
    }

    /**
     * Verilen vakit için seçili ses URI'sini (veya global fallback sesini) döner
     */
    fun getSoundUriForPrayer(prayerName: String): String? {
        return when (prayerName.trim()) {
            "İmsak", "Fajr", "Sabah" -> fajrSoundUri ?: selectedSoundUri
            "Güneş", "Sunrise" -> sunriseSoundUri ?: selectedSoundUri
            "Öğle", "Dhuhr" -> dhuhrSoundUri ?: selectedSoundUri
            "İkindi", "Asr" -> asrSoundUri ?: selectedSoundUri
            "Akşam", "Maghrib" -> maghribSoundUri ?: selectedSoundUri
            "Yatsı", "Isha" -> ishaSoundUri ?: selectedSoundUri
            else -> selectedSoundUri
        }
    }

    /**
     * Verilen vakit için seçili ses başlığını döner
     */
    fun getSoundTitleForPrayer(prayerName: String): String {
        return when (prayerName.trim()) {
            "İmsak", "Fajr", "Sabah" -> fajrSoundTitle
            "Güneş", "Sunrise" -> sunriseSoundTitle
            "Öğle", "Dhuhr" -> dhuhrSoundTitle
            "İkindi", "Asr" -> asrSoundTitle
            "Akşam", "Maghrib" -> maghribSoundTitle
            "Yatsı", "Isha" -> ishaSoundTitle
            else -> selectedSoundTitle
        }
    }

    /**
     * Vakit için tam vaktinde bildirimin açık olup olmadığını döner
     */
    fun isExactEnabledForPrayer(prayerName: String): Boolean {
        return when (prayerName.trim()) {
            "İmsak", "Fajr", "Sabah" -> fajrEnabled
            "Güneş", "Sunrise" -> sunriseEnabled
            "Öğle", "Dhuhr" -> dhuhrEnabled
            "İkindi", "Asr" -> asrEnabled
            "Akşam", "Maghrib" -> maghribEnabled
            "Yatsı", "Isha" -> ishaEnabled
            else -> true
        }
    }

    /**
     * Vakit için erken hatırlatıcının açık olup olmadığını döner
     */
    fun isEarlyEnabledForPrayer(prayerName: String): Boolean {
        return when (prayerName.trim()) {
            "İmsak", "Fajr", "Sabah" -> fajrEarlyEnabled
            "Güneş", "Sunrise" -> sunriseEarlyEnabled
            "Öğle", "Dhuhr" -> dhuhrEarlyEnabled
            "İkindi", "Asr" -> asrEarlyEnabled
            "Akşam", "Maghrib" -> maghribEarlyEnabled
            "Yatsı", "Isha" -> ishaEarlyEnabled
            else -> false
        }
    }

    /**
     * Vakit için gün ayarlarını döner
     */
    fun getDaysForPrayer(prayerName: String): String {
        return when (prayerName.trim()) {
            "İmsak", "Fajr", "Sabah" -> fajrDays
            "Güneş", "Sunrise" -> sunriseDays
            "Öğle", "Dhuhr" -> dhuhrDays
            "İkindi", "Asr" -> asrDays
            "Akşam", "Maghrib" -> maghribDays
            "Yatsı", "Isha" -> ishaDays
            else -> "1,2,3,4,5,6,7"
        }
    }

    /**
     * Vakit için erken hatırlatma dakika ofsetini döner
     */
    fun getOffsetMinutesForPrayer(prayerName: String): Int {
        return when (prayerName.trim()) {
            "İmsak", "Fajr", "Sabah" -> fajrOffsetMinutes
            "Güneş", "Sunrise" -> sunriseOffsetMinutes
            "Öğle", "Dhuhr" -> dhuhrOffsetMinutes
            "İkindi", "Asr" -> asrOffsetMinutes
            "Akşam", "Maghrib" -> maghribOffsetMinutes
            "Yatsı", "Isha" -> ishaOffsetMinutes
            else -> 15
        }
    }
}
