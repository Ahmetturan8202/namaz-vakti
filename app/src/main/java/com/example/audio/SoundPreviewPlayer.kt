package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * SoundPickerSheet, PrayerNotificationPanelSheet ve PrayerNotificationSettingsSheet
 * arasında paylaşılan tek önizleme oynatıcısı.
 *
 * - Her seferinde tek bir ses çalar; yeni ses başlatılınca önceki durdurulup release edilir.
 * - prepareAsync() ve AudioFocus kullanır.
 * - SecurityException (content:// izin kaybı) veya MediaPlayer hatalarında çökmeden durur.
 * - Önizleme en fazla 10 saniye sürer.
 */
class SoundPreviewPlayer(private val context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var mediaPlayer: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null
    private var currentKey: String? = null
    private var onStoppedCallback: (() -> Unit)? = null

    private val stopTimeoutRunnable = Runnable {
        stop()
    }

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
            focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
        ) {
            stop()
        }
    }

    fun play(
        uri: Uri,
        key: String = uri.toString(),
        usage: Int = AudioAttributes.USAGE_NOTIFICATION,
        onError: ((Throwable) -> Unit)? = null,
        onStopped: (() -> Unit)? = null
    ) {
        // Önceki çalmayı her durumda temizle
        stopInternal(notifyCallback = true)
        currentKey = key
        onStoppedCallback = onStopped

        try {
            requestAudioFocus(usage)

            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(usage)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                isLooping = false
                setDataSource(appContext, uri)
                setOnPreparedListener { mp ->
                    if (mediaPlayer === mp) {
                        mp.start()
                        mainHandler.removeCallbacks(stopTimeoutRunnable)
                        mainHandler.postDelayed(
                            stopTimeoutRunnable,
                            SoundPlaybackPolicy.MAX_PREVIEW_DURATION_MS
                        )
                    } else {
                        runCatching { mp.release() }
                    }
                }
                setOnCompletionListener {
                    stop()
                }
                setOnErrorListener { _, what, extra ->
                    Log.w(TAG, "Preview playback error: what=$what extra=$extra uri=$uri")
                    stop()
                    onError?.invoke(IllegalStateException("MediaPlayer error ($what, $extra)"))
                    true
                }
            }
            mediaPlayer = player
            player.prepareAsync()
        } catch (e: SecurityException) {
            Log.e(TAG, "No permission to read preview URI: $uri", e)
            stop()
            onError?.invoke(e)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to preview URI: $uri", e)
            stop()
            onError?.invoke(e)
        }
    }

    fun isPlayingKey(key: String?): Boolean = key != null && currentKey == key

    fun stop() {
        stopInternal(notifyCallback = true)
    }

    fun release() {
        stopInternal(notifyCallback = false)
    }

    private fun stopInternal(notifyCallback: Boolean) {
        mainHandler.removeCallbacks(stopTimeoutRunnable)

        val player = mediaPlayer
        mediaPlayer = null
        if (player != null) {
            runCatching {
                player.setOnPreparedListener(null)
                player.setOnCompletionListener(null)
                player.setOnErrorListener(null)
            }
            runCatching {
                if (player.isPlaying) {
                    player.stop()
                }
            }
            runCatching { player.release() }
        }

        abandonAudioFocus()

        val callback = onStoppedCallback
        onStoppedCallback = null
        currentKey = null
        if (notifyCallback) {
            mainHandler.post { callback?.invoke() }
        }
    }

    private fun requestAudioFocus(usage: Int) {
        val manager = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(usage)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setOnAudioFocusChangeListener(audioFocusChangeListener)
                    .build()
                focusRequest = request
                manager.requestAudioFocus(request)
            } else {
                @Suppress("DEPRECATION")
                manager.requestAudioFocus(
                    audioFocusChangeListener,
                    if (usage == AudioAttributes.USAGE_ALARM) AudioManager.STREAM_ALARM else AudioManager.STREAM_NOTIFICATION,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to request preview audio focus", e)
        }
    }

    private fun abandonAudioFocus() {
        val manager = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { manager.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                @Suppress("DEPRECATION")
                manager.abandonAudioFocus(audioFocusChangeListener)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to abandon preview audio focus", e)
        }
    }

    companion object {
        private const val TAG = "SoundPreviewPlayer"
    }
}
