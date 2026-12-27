package com.example.service

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.example.data.local.QuranAudioCache
import com.example.data.local.QuranAudioCatalog
import com.example.data.local.QuranCatalog
import com.example.data.local.QuranReciter
import com.example.data.local.QuranRepeatMode
import com.example.data.local.QuranSleepTimerOption
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class QuranAudioUiState(
    val hasActiveSession: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val reciter: QuranReciter = QuranAudioCatalog.defaultReciter,
    val surahNumber: Int = 1,
    val ayahNumber: Int = 1,
    val isBasmala: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val repeatMode: QuranRepeatMode = QuranRepeatMode.OFF,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerOption: QuranSleepTimerOption = QuranSleepTimerOption.OFF,
    val sleepTimerTargetMillis: Long? = null,
    val errorMessage: String? = null
) {
    val surahNameTr: String
        get() = QuranCatalog.surahs.firstOrNull { it.number == surahNumber }?.nameTr ?: "$surahNumber. Sure"

    val totalAyahsInSurah: Int
        get() = QuranAudioCatalog.ayahCountForSurah(surahNumber)
}

/**
 * Kur'an Dinle arayüzü, mini oynatıcı ve QuranAudioService arasındaki merkezi durum ve MediaController köprüsü.
 * Servis komutlarını startForegroundService yerine Media3 MediaController / SessionCommand üzerinden iletir.
 */
@OptIn(UnstableApi::class)
object QuranAudioController {

    const val CMD_PLAY_SURAH_AYAH = "com.example.audio.CMD_PLAY_SURAH_AYAH"
    const val CMD_SET_RECITER = "com.example.audio.CMD_SET_RECITER"
    const val CMD_SET_REPEAT = "com.example.audio.CMD_SET_REPEAT"
    const val CMD_SET_SLEEP_TIMER = "com.example.audio.CMD_SET_SLEEP_TIMER"
    const val CMD_RETRY = "com.example.audio.CMD_RETRY"
    const val CMD_STOP_SESSION = "com.example.audio.CMD_STOP_SESSION"

    const val EXTRA_SURAH = "extra_surah"
    const val EXTRA_AYAH = "extra_ayah"
    const val EXTRA_RECITER_ID = "extra_reciter_id"
    const val EXTRA_AUTO_PLAY = "extra_auto_play"
    const val EXTRA_REPEAT_MODE = "extra_repeat_mode"
    const val EXTRA_PLAYBACK_SPEED = "extra_playback_speed"
    const val EXTRA_SLEEP_TIMER = "extra_sleep_timer"

    private val _state = MutableStateFlow(QuranAudioUiState())
    val state: StateFlow<QuranAudioUiState> = _state.asStateFlow()

    private val controllerLock = Any()
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

    internal fun updateState(transform: (QuranAudioUiState) -> QuranAudioUiState) {
        _state.value = transform(_state.value)
    }

    fun restoreLastPositionIfIdle(context: Context) {
        if (_state.value.hasActiveSession) return
        val last = QuranAudioCache.readLastPosition(context)
        val reciter = QuranAudioCatalog.findReciter(last.reciterId)
        _state.value = _state.value.copy(
            reciter = reciter,
            surahNumber = last.surahNumber,
            ayahNumber = last.ayahNumber
        )
    }

    internal fun buildPlayCommandArgs(
        surahNumber: Int,
        ayahNumber: Int,
        reciterId: String?,
        autoPlay: Boolean,
        uiState: QuranAudioUiState
    ): Bundle {
        val safeSurah = surahNumber.coerceIn(1, 114)
        val maxAyah = QuranAudioCatalog.ayahCountForSurah(safeSurah).coerceAtLeast(1)
        val safeAyah = ayahNumber.coerceIn(1, maxAyah)
        val resolvedReciterId = reciterId ?: uiState.reciter.id
        return Bundle().apply {
            putInt(EXTRA_SURAH, safeSurah)
            putInt(EXTRA_AYAH, safeAyah)
            putString(EXTRA_RECITER_ID, resolvedReciterId)
            putBoolean(EXTRA_AUTO_PLAY, autoPlay)
            putString(EXTRA_REPEAT_MODE, uiState.repeatMode.name)
            putFloat(EXTRA_PLAYBACK_SPEED, uiState.playbackSpeed)
            putString(EXTRA_SLEEP_TIMER, uiState.sleepTimerOption.name)
        }
    }

    fun playSurahAyah(
        context: Context,
        surahNumber: Int,
        ayahNumber: Int = 1,
        reciterId: String? = null,
        autoPlay: Boolean = true
    ) {
        val currentState = _state.value
        val updatedTarget = QuranAudioCatalog.computeSleepTimerTargetMillis(
            option = currentState.sleepTimerOption,
            nowMillis = System.currentTimeMillis()
        )
        if (updatedTarget != currentState.sleepTimerTargetMillis) {
            _state.value = currentState.copy(sleepTimerTargetMillis = updatedTarget)
        }
        val args = buildPlayCommandArgs(
            surahNumber = surahNumber,
            ayahNumber = ayahNumber,
            reciterId = reciterId,
            autoPlay = autoPlay,
            uiState = _state.value
        )
        withMediaController(context) { controller ->
            controller.sendCustomCommand(SessionCommand(CMD_PLAY_SURAH_AYAH, Bundle.EMPTY), args)
        }
    }

    fun togglePlayPause(context: Context) {
        if (!_state.value.hasActiveSession) {
            val s = _state.value
            playSurahAyah(context, s.surahNumber, s.ayahNumber, s.reciter.id, autoPlay = true)
            return
        }
        withMediaController(context) { controller ->
            if (controller.isPlaying) {
                controller.pause()
            } else {
                controller.play()
            }
        }
    }

    fun nextAyah(context: Context) {
        if (!_state.value.hasActiveSession) {
            val s = _state.value
            val next = QuranAudioCatalog.nextAyah(s.surahNumber, s.ayahNumber) ?: return
            QuranAudioCache.saveLastPosition(context, s.reciter.id, next.surahNumber, next.ayahNumber)
            _state.value = s.copy(
                surahNumber = next.surahNumber,
                ayahNumber = next.ayahNumber,
                isBasmala = false
            )
            return
        }
        withMediaController(context) { controller ->
            controller.seekToNext()
        }
    }

    fun previousAyah(context: Context) {
        if (!_state.value.hasActiveSession) {
            val s = _state.value
            val prev = QuranAudioCatalog.previousAyah(s.surahNumber, s.ayahNumber) ?: return
            QuranAudioCache.saveLastPosition(context, s.reciter.id, prev.surahNumber, prev.ayahNumber)
            _state.value = s.copy(
                surahNumber = prev.surahNumber,
                ayahNumber = prev.ayahNumber,
                isBasmala = false
            )
            return
        }
        withMediaController(context) { controller ->
            controller.seekToPrevious()
        }
    }

    fun setReciter(context: Context, reciter: QuranReciter) {
        QuranAudioCache.saveLastPosition(
            context = context,
            reciterId = reciter.id,
            surahNumber = _state.value.surahNumber,
            ayahNumber = _state.value.ayahNumber
        )
        _state.value = _state.value.copy(reciter = reciter)
        if (_state.value.hasActiveSession) {
            val args = Bundle().apply {
                putString(EXTRA_RECITER_ID, reciter.id)
            }
            withMediaController(context) { controller ->
                controller.sendCustomCommand(SessionCommand(CMD_SET_RECITER, Bundle.EMPTY), args)
            }
        }
    }

    fun setRepeatMode(context: Context, mode: QuranRepeatMode) {
        _state.value = _state.value.copy(repeatMode = mode)
        if (_state.value.hasActiveSession) {
            val args = Bundle().apply {
                putString(EXTRA_REPEAT_MODE, mode.name)
            }
            withMediaController(context) { controller ->
                controller.sendCustomCommand(SessionCommand(CMD_SET_REPEAT, Bundle.EMPTY), args)
            }
        }
    }

    fun setPlaybackSpeed(context: Context, speed: Float) {
        val safe = speed.coerceIn(0.5f, 2.0f)
        _state.value = _state.value.copy(playbackSpeed = safe)
        if (_state.value.hasActiveSession) {
            withMediaController(context) { controller ->
                controller.setPlaybackSpeed(safe)
            }
        }
    }

    fun setSleepTimer(context: Context, option: QuranSleepTimerOption) {
        val target = QuranAudioCatalog.computeSleepTimerTargetMillis(option, System.currentTimeMillis())
        _state.value = _state.value.copy(
            sleepTimerOption = option,
            sleepTimerTargetMillis = target
        )
        if (_state.value.hasActiveSession) {
            val args = Bundle().apply {
                putString(EXTRA_SLEEP_TIMER, option.name)
            }
            withMediaController(context) { controller ->
                controller.sendCustomCommand(SessionCommand(CMD_SET_SLEEP_TIMER, Bundle.EMPTY), args)
            }
        }
    }

    fun retry(context: Context) {
        if (!_state.value.hasActiveSession) {
            val s = _state.value
            playSurahAyah(context, s.surahNumber, s.ayahNumber, s.reciter.id, autoPlay = true)
            return
        }
        withMediaController(context) { controller ->
            controller.sendCustomCommand(SessionCommand(CMD_RETRY, Bundle.EMPTY), Bundle.EMPTY)
        }
    }

    fun stopSession(context: Context) {
        if (!_state.value.hasActiveSession) return
        val executor = ContextCompat.getMainExecutor(context.applicationContext)
        withMediaController(context) { controller ->
            val resultFuture = controller.sendCustomCommand(
                SessionCommand(CMD_STOP_SESSION, Bundle.EMPTY),
                Bundle.EMPTY
            )
            resultFuture.addListener({ releaseController() }, executor)
        }
    }

    internal fun releaseController() {
        synchronized(controllerLock) {
            runCatching { mediaController?.release() }
            mediaController = null
            controllerFuture = null
        }
    }

    private fun withMediaController(
        context: Context,
        retryOnDisconnect: Boolean = true,
        action: (MediaController) -> Unit
    ) {
        val appContext = context.applicationContext
        val executor = ContextCompat.getMainExecutor(appContext)
        val future: ListenableFuture<MediaController>
        val existing: MediaController?
        synchronized(controllerLock) {
            val current = mediaController
            if (current != null && current.isConnected) {
                existing = current
                future = controllerFuture!!
            } else {
                if (current != null && !current.isConnected) {
                    runCatching { current.release() }
                    mediaController = null
                }
                existing = null
                val currentFuture = controllerFuture
                if (currentFuture != null && !currentFuture.isDone && !currentFuture.isCancelled) {
                    future = currentFuture
                } else {
                    val token = SessionToken(appContext, ComponentName(appContext, QuranAudioService::class.java))
                    future = MediaController.Builder(appContext, token).buildAsync()
                    controllerFuture = future
                }
            }
        }

        if (existing != null) {
            executor.execute {
                if (existing.isConnected) {
                    action(existing)
                } else if (retryOnDisconnect) {
                    releaseController()
                    withMediaController(appContext, retryOnDisconnect = false, action = action)
                }
            }
            return
        }

        future.addListener(
            {
                val controller = runCatching { future.get() }.getOrNull()
                if (controller == null || !controller.isConnected) {
                    synchronized(controllerLock) {
                        if (controllerFuture === future) {
                            controllerFuture = null
                        }
                        if (mediaController === controller) {
                            mediaController = null
                        }
                    }
                    runCatching { controller?.release() }
                    if (retryOnDisconnect) {
                        withMediaController(appContext, retryOnDisconnect = false, action = action)
                    }
                    return@addListener
                }
                synchronized(controllerLock) {
                    mediaController = controller
                }
                action(controller)
            },
            executor
        )
    }
}
