package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.SoundPlaybackPolicy
import com.example.data.local.AdhanAudioCatalog
import com.example.data.local.entity.AlarmSettingsEntity
import com.example.notification.NotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AudioSettingsAndServiceTest {

    @Test
    fun migrationReplacesLegacyRawUriAndFakeMakamTitlesWithDefaultNotificationSound() {
        val defaultUri = "content://settings/system/notification_sound"
        val legacyRaw = "android.resource://com.aistudio.namazvakti.bafnix/2131689472/ozel_bildirim_sesi"

        val legacy = AlarmSettingsEntity(
            selectedSoundUri = legacyRaw,
            selectedSoundTitle = "Mekke-i Mükerreme Ezanı",
            fajrSoundUri = legacyRaw,
            fajrSoundTitle = "Sabah Ezanı (Saba Makamı)",
            dhuhrSoundUri = null,
            dhuhrSoundTitle = "Öğle Ezanı (Rast Makamı)",
            asrSoundUri = legacyRaw,
            asrSoundTitle = "İkindi Ezanı (Hicaz Makamı)",
            maghribSoundUri = "content://com.android.providers.downloads.documents/document/42",
            maghribSoundTitle = "Kendi_Ezanım.mp3",
            ishaSoundUri = legacyRaw,
            ishaSoundTitle = AdhanAudioCatalog.SHORT_ALERT_TITLE
        )

        val migrated = AdhanAudioCatalog.migrateLegacySoundSettings(
            settings = legacy,
            defaultNotificationUri = defaultUri,
            legacyRawUri = legacyRaw
        )

        assertEquals(defaultUri, migrated.selectedSoundUri)
        assertEquals(AdhanAudioCatalog.DEFAULT_SYSTEM_NOTIFICATION_TITLE, migrated.selectedSoundTitle)
        assertEquals(defaultUri, migrated.fajrSoundUri)
        assertEquals(AdhanAudioCatalog.DEFAULT_SYSTEM_NOTIFICATION_TITLE, migrated.fajrSoundTitle)
        assertEquals(defaultUri, migrated.dhuhrSoundUri)
        assertEquals(AdhanAudioCatalog.DEFAULT_SYSTEM_NOTIFICATION_TITLE, migrated.dhuhrSoundTitle)
        assertEquals(defaultUri, migrated.asrSoundUri)
        assertEquals(AdhanAudioCatalog.DEFAULT_SYSTEM_NOTIFICATION_TITLE, migrated.asrSoundTitle)

        // Kullanıcının telefonundan seçtiği content:// ses dosyası korunmalı
        assertEquals("content://com.android.providers.downloads.documents/document/42", migrated.maghribSoundUri)
        assertEquals("Kendi_Ezanım.mp3", migrated.maghribSoundTitle)

        // Açıkça seçilmiş "Kısa uyarı tonu" korunmalı
        assertEquals(legacyRaw, migrated.ishaSoundUri)
        assertEquals(AdhanAudioCatalog.SHORT_ALERT_TITLE, migrated.ishaSoundTitle)
    }

    @Test
    fun builtInCatalogContainsNoFakeMakamNamesAndSingleShortAlertTone() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val builtIn = AdhanAudioCatalog.getBuiltInOptions(context)
        assertEquals(1, builtIn.size)
        assertEquals(AdhanAudioCatalog.SHORT_ALERT_TITLE, builtIn.first().title)

        val forbidden = listOf("Saba Makamı", "Rast Makamı", "Hicaz Makamı", "Segah Makamı", "Uşşak Makamı", "Mekke", "Medine", "Kudüs", "İstanbul")
        builtIn.forEach { preset ->
            forbidden.forEach { word ->
                assertFalse("Yanıltıcı isim bulundu: ${preset.title}", preset.title.contains(word, ignoreCase = true))
            }
        }
    }

    @Test
    fun channelIdIncludesSoundUriHashAndDiffersByPrayerAndMode() {
        val uriA = "content://media/external/audio/media/1"
        val uriB = "content://media/external/audio/media/2"

        val idA1 = NotificationHelper.getChannelIdForPrayer("İmsak", "SOUND", uriA)
        val idA2 = NotificationHelper.getChannelIdForPrayer("İmsak", "SOUND", uriA)
        val idB = NotificationHelper.getChannelIdForPrayer("İmsak", "SOUND", uriB)
        val idDhuhr = NotificationHelper.getChannelIdForPrayer("Öğle", "SOUND", uriA)
        val idVibrate = NotificationHelper.getChannelIdForPrayer("İmsak", "VIBRATE", uriA)
        val idSilent = NotificationHelper.getChannelIdForPrayer("İmsak", "SILENT", uriA)

        assertEquals(idA1, idA2)
        assertNotEquals("Ses URI değişince kanal ID değişmeli", idA1, idB)
        assertNotEquals("Farklı vakitler farklı kanala sahip olmalı", idA1, idDhuhr)
        assertNotEquals(idA1, idVibrate)
        assertNotEquals(idVibrate, idSilent)
        assertTrue(idA1.startsWith("channel_prayer_fajr_sound_"))
        assertTrue(idA1.endsWith("_v2"))
        assertEquals("channel_prayer_fajr_vibrate_v2", idVibrate)
        assertEquals("channel_prayer_fajr_silent_v2", idSilent)
    }

    @Test
    fun shortAudioLoopRulePlaysMaxThreeTimesAndLongAudioPlaysOnce() {
        // 1.5 saniyelik kısa uyarı tonu: en fazla 3 kez çalmalı
        val shortMs = 1_500L
        assertTrue(SoundPlaybackPolicy.shouldRepeatAfterCompletion(shortMs, completedPlays = 1))
        assertTrue(SoundPlaybackPolicy.shouldRepeatAfterCompletion(shortMs, completedPlays = 2))
        assertFalse(SoundPlaybackPolicy.shouldRepeatAfterCompletion(shortMs, completedPlays = 3))
        assertFalse(SoundPlaybackPolicy.shouldRepeatAfterCompletion(shortMs, completedPlays = 4))

        // 10 saniye ve üzeri (gerçek ezan): döngü yok, 1 kez çalıp durmalı
        assertFalse(SoundPlaybackPolicy.shouldRepeatAfterCompletion(10_000L, completedPlays = 1))
        assertFalse(SoundPlaybackPolicy.shouldRepeatAfterCompletion(180_000L, completedPlays = 1))

        // Bilinmeyen süre: güvenli olarak 1 kez çalıp durmalı
        assertFalse(SoundPlaybackPolicy.shouldRepeatAfterCompletion(0L, completedPlays = 1))
        assertFalse(SoundPlaybackPolicy.shouldRepeatAfterCompletion(-1L, completedPlays = 1))
    }
}
