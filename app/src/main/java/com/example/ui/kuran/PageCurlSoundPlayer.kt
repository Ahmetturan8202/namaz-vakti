package com.example.ui.kuran

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.example.R

/**
 * İsteğe bağlı hafif kağıt çevirme sesi oynatıcısı (varsayılan kapalı).
 */
class PageCurlSoundPlayer(context: Context) {

    private val soundPool: SoundPool? = try {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(attrs)
            .build()
    } catch (_: Exception) {
        null
    }

    private var soundId: Int = 0
    private var loaded: Boolean = false

    init {
        soundPool?.setOnLoadCompleteListener { _, _, status ->
            if (status == 0) loaded = true
        }
        soundId = try {
            soundPool?.load(context.applicationContext, R.raw.sayfa_cevirme, 1) ?: 0
        } catch (_: Exception) {
            0
        }
    }

    fun play() {
        if (!loaded || soundId == 0) return
        try {
            soundPool?.play(soundId, 0.35f, 0.35f, 1, 0, 1.0f)
        } catch (_: Exception) {
            // Ses hatası okuma deneyimini kesintiye uğratmaz
        }
    }

    fun release() {
        try {
            soundPool?.release()
        } catch (_: Exception) {
        }
    }
}
