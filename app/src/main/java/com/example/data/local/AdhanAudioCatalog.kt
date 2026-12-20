package com.example.data.local

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import android.util.Log
import com.example.data.local.entity.AlarmSettingsEntity

data class AdhanPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val uriString: String? = null
)

data class SystemAudioOption(
    val title: String,
    val uri: Uri,
    val isDefault: Boolean = false
)

object AdhanAudioCatalog {

    private const val TAG = "AdhanAudioCatalog"

    const val SHORT_ALERT_TITLE = "Kısa uyarı tonu"
    const val DEFAULT_SYSTEM_NOTIFICATION_TITLE = "Sistem varsayılan bildirim sesi"
    const val DEFAULT_SYSTEM_ALARM_TITLE = "Sistem varsayılan alarm sesi"

    const val CATEGORY_BUILTIN = "Uygulama İçi"
    const val CATEGORY_SYSTEM_NOTIFICATION = "Sistem Bildirim Sesleri"
    const val CATEGORY_SYSTEM_ALARM = "Sistem Alarm Sesleri"

    private val LEGACY_FAKE_TITLE_MARKERS = listOf(
        "saba makamı",
        "rast makamı",
        "hicaz makamı",
        "segah makamı",
        "uşşak makamı",
        "mekke-i mükerreme ezanı",
        "medine-i münevvere ezanı",
        "mescid-i aksâ (kudüs) ezanı",
        "i̇stanbul selatin camileri ezanı",
        "istanbul selatin camileri ezanı",
        "gömülü özel bildirim sesi",
        "özel bildirim sesi",
        "kısa vakit uyarısı (haydin namaza)",
        "güneş hatırlatıcı / zil sesi"
    )

    fun getLegacyRawUriString(context: Context): String? {
        return try {
            "android.resource://${context.packageName}/${com.example.R.raw.ozel_bildirim_sesi}"
        } catch (_: Throwable) {
            null
        }
    }

    fun getDefaultNotificationUri(context: Context): Uri? {
        return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
    }

    fun getDefaultAlarmUri(context: Context): Uri? {
        return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    }

    /** Eski gömülü raw dosyayı (ozel_bildirim_sesi.mp3) işaret eden URI'yi tespit eder. */
    fun isLegacyRawSoundUri(uriString: String?, legacyRawUri: String? = null): Boolean {
        if (uriString.isNullOrBlank()) return false
        val normalized = uriString.trim()
        if (legacyRawUri != null && normalized == legacyRawUri) return true
        return normalized.contains("ozel_bildirim_sesi", ignoreCase = true)
    }

    /** Eski yanıltıcı sahte makam / kutsal mekan adlarını tespit eder. */
    fun isLegacyFakeAdhanTitle(title: String?): Boolean {
        if (title.isNullOrBlank()) return false
        val lower = title.trim().lowercase(java.util.Locale.ROOT)
        return LEGACY_FAKE_TITLE_MARKERS.any { lower.contains(it) }
    }

    /**
     * Kayıtlı ayarlardaki eski raw URI veya yanıltıcı makam/ezan adlarını
     * sistem varsayılan bildirim sesine göç ettirir.
     * Kullanıcının kendi seçtiği content:// ses dosyalarına ve açıkça seçilen
     * "Kısa uyarı tonu" seçeneğine dokunulmaz.
     */
    fun migrateLegacySoundSettings(
        settings: AlarmSettingsEntity,
        defaultNotificationUri: String?,
        defaultTitle: String = DEFAULT_SYSTEM_NOTIFICATION_TITLE,
        legacyRawUri: String? = null
    ): AlarmSettingsEntity {
        fun migratePair(uri: String?, title: String): Pair<String?, String> {
            // Kullanıcı telefonundan bir audio/* dosyası seçmişse koru
            if (!uri.isNullOrBlank() && uri.startsWith("content://") && !isLegacyFakeAdhanTitle(title)) {
                return uri to title
            }
            // Kullanıcı açıkça "Kısa uyarı tonu" seçtiyse koru
            if (title.trim() == SHORT_ALERT_TITLE && !uri.isNullOrBlank()) {
                return uri to title
            }
            val needsMigration = isLegacyRawSoundUri(uri, legacyRawUri) ||
                isLegacyFakeAdhanTitle(title) ||
                (uri.isNullOrBlank() && title.isBlank())
            return if (needsMigration) {
                defaultNotificationUri to defaultTitle
            } else {
                uri to title
            }
        }

        val (globalUri, globalTitle) = migratePair(settings.selectedSoundUri, settings.selectedSoundTitle)
        val (fajrUri, fajrTitle) = migratePair(settings.fajrSoundUri, settings.fajrSoundTitle)
        val (sunriseUri, sunriseTitle) = migratePair(settings.sunriseSoundUri, settings.sunriseSoundTitle)
        val (dhuhrUri, dhuhrTitle) = migratePair(settings.dhuhrSoundUri, settings.dhuhrSoundTitle)
        val (asrUri, asrTitle) = migratePair(settings.asrSoundUri, settings.asrSoundTitle)
        val (maghribUri, maghribTitle) = migratePair(settings.maghribSoundUri, settings.maghribSoundTitle)
        val (ishaUri, ishaTitle) = migratePair(settings.ishaSoundUri, settings.ishaSoundTitle)

        return settings.copy(
            selectedSoundUri = globalUri,
            selectedSoundTitle = globalTitle,
            fajrSoundUri = fajrUri,
            fajrSoundTitle = fajrTitle,
            sunriseSoundUri = sunriseUri,
            sunriseSoundTitle = sunriseTitle,
            dhuhrSoundUri = dhuhrUri,
            dhuhrSoundTitle = dhuhrTitle,
            asrSoundUri = asrUri,
            asrSoundTitle = asrTitle,
            maghribSoundUri = maghribUri,
            maghribSoundTitle = maghribTitle,
            ishaSoundUri = ishaUri,
            ishaSoundTitle = ishaTitle
        )
    }

    /**
     * Gerçek ses dosyası olmayan sahte makam/kutsal mekan ezanları kaldırıldı.
     * Gömülü kısa MP3 yalnızca dürüst biçimde "Kısa uyarı tonu" olarak tek seçenek halinde sunulur.
     */
    fun getBuiltInOptions(context: Context): List<AdhanPreset> {
        val rawUri = getLegacyRawUriString(context) ?: return emptyList()
        return listOf(
            AdhanPreset(
                id = "sound_short_alert_tone",
                title = SHORT_ALERT_TITLE,
                subtitle = "Uygulama içi kısa uyarı sesi (~1,5 sn, ezan değildir)",
                category = CATEGORY_BUILTIN,
                uriString = rawUri
            )
        )
    }

    /** Gerçek sistem bildirim veya alarm seslerini RingtoneManager ile gerçek adlarıyla listeler. */
    fun querySystemSounds(context: Context, ringtoneType: Int): List<SystemAudioOption> {
        val result = mutableListOf<SystemAudioOption>()
        val defaultUri = RingtoneManager.getDefaultUri(ringtoneType)
        val fallbackLabel = if (ringtoneType == RingtoneManager.TYPE_ALARM) {
            DEFAULT_SYSTEM_ALARM_TITLE
        } else {
            DEFAULT_SYSTEM_NOTIFICATION_TITLE
        }

        if (defaultUri != null) {
            result.add(
                SystemAudioOption(
                    title = fallbackLabel,
                    uri = defaultUri,
                    isDefault = true
                )
            )
        }

        try {
            val ringtoneManager = RingtoneManager(context).apply {
                setType(ringtoneType)
            }
            ringtoneManager.cursor?.use { cursor ->
                while (cursor.moveToNext()) {
                    val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX)?.trim()
                    val uri = ringtoneManager.getRingtoneUri(cursor.position)
                    if (uri != null && !title.isNullOrBlank()) {
                        // Varsayılan URI ile birebir aynıysa yine de gerçek adını göster ama çiftleme yapma
                        if (result.none { it.uri == uri }) {
                            result.add(
                                SystemAudioOption(
                                    title = title,
                                    uri = uri,
                                    isDefault = false
                                )
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error querying system ringtones for type $ringtoneType", e)
        }

        return result
    }

    fun getDefaultTitleForPrayer(@Suppress("UNUSED_PARAMETER") prayerName: String): String {
        return DEFAULT_SYSTEM_NOTIFICATION_TITLE
    }
}
