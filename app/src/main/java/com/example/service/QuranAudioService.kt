package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.example.MainActivity
import com.example.R
import com.example.data.local.QuranAudioCache
import com.example.data.local.QuranAudioCatalog
import com.example.data.local.QuranAudioPosition
import com.example.data.local.QuranCatalog
import com.example.data.local.QuranReciter
import com.example.data.local.QuranRepeatMode
import com.example.data.local.QuranSleepTimerOption
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Kur'an Ses servisi için saf ve test edilebilir playlist / tekrar / medya kimliği kuralları.
 */
object QuranAudioPlaybackLogic {

    private const val BASMALA_PREFIX = "basmala:"

    fun encodeMediaId(position: QuranAudioPosition): String {
        return if (position.isBasmala) {
            "$BASMALA_PREFIX${position.surahNumber}"
        } else {
            "${position.surahNumber}:${position.ayahNumber}"
        }
    }

    fun parseMediaId(mediaId: String?): QuranAudioPosition? {
        if (mediaId.isNullOrBlank()) return null
        if (mediaId.startsWith(BASMALA_PREFIX)) {
            val surah = mediaId.removePrefix(BASMALA_PREFIX).toIntOrNull()?.takeIf { it in 1..114 } ?: return null
            return QuranAudioPosition(surahNumber = surah, ayahNumber = 0, isBasmala = true)
        }
        val parts = mediaId.split(':')
        if (parts.size != 2) return null
        val surah = parts[0].toIntOrNull()?.takeIf { it in 1..114 } ?: return null
        val ayah = parts[1].toIntOrNull()?.takeIf { it >= 1 } ?: return null
        return QuranAudioPosition(surahNumber = surah, ayahNumber = ayah, isBasmala = false)
    }

    fun resolvePlaylistStartIndex(
        queue: List<QuranAudioPosition>,
        surahNumber: Int,
        ayahNumber: Int
    ): Int {
        if (queue.isEmpty()) return 0
        if (ayahNumber == 1 && queue.first().isBasmala && QuranAudioCatalog.shouldPlayBasmala(surahNumber)) {
            return 0
        }
        return queue.indexOfFirst { !it.isBasmala && it.ayahNumber == ayahNumber }.coerceAtLeast(0)
    }

    fun mapRepeatModeToExo(repeatMode: QuranRepeatMode): Int {
        return when (repeatMode) {
            QuranRepeatMode.OFF -> Player.REPEAT_MODE_OFF
            QuranRepeatMode.AYAH -> Player.REPEAT_MODE_ONE
            QuranRepeatMode.SURAH -> Player.REPEAT_MODE_ALL
        }
    }

    /**
     * Besmele çalınırken "Ayet tekrarı" (REPEAT_MODE_ONE) etkinse besmelenin sonsuza kadar
     * tekrarlanmasını önlemek için besmele parçasında tekrar kapatılır; ilk ayete geçince tekrar açılır.
     */
    fun resolveExoRepeatMode(repeatMode: QuranRepeatMode, isBasmala: Boolean): Int {
        if (isBasmala && repeatMode == QuranRepeatMode.AYAH) {
            return Player.REPEAT_MODE_OFF
        }
        return mapRepeatModeToExo(repeatMode)
    }

    /**
     * "Sure sonu" uyku zamanlayıcısı açıkken çok parçalı listede (REPEAT_MODE_ALL / SURAH tekrarı)
     * son ayetten başa otomatik dönüş (REASON_AUTO veya REASON_REPEAT) gerçekleştiğinde durdurur.
     * Kullanıcının elle ileri/geri geçişleri durdurma sayılmaz.
     */
    fun shouldStopAtEndOfSurahTransition(
        sleepTimerOption: QuranSleepTimerOption,
        previousSurah: Int,
        previousAyah: Int,
        wasBasmala: Boolean,
        newPosition: QuranAudioPosition?,
        reason: Int,
        isManualSeek: Boolean
    ): Boolean {
        if (isManualSeek) return false
        if (!QuranAudioCatalog.shouldStopAtEndOfSurah(sleepTimerOption)) return false
        if (wasBasmala) return false
        val lastAyah = QuranAudioCatalog.ayahCountForSurah(previousSurah)
        if (lastAyah <= 0 || previousAyah < lastAyah) return false
        if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
            reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
        ) {
            return false
        }
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) return true
        return newPosition != null &&
            newPosition.surahNumber == previousSurah &&
            (newPosition.isBasmala || newPosition.ayahNumber == 1)
    }
}

/**
 * Kur'an ayet-ayet sesli tilavet MediaSessionService:
 * - Tek bildirim kaynağı: Media3 `DefaultMediaNotificationProvider` (`quran_audio_playback_v1`, ID `3001`, `ic_stat_prayer`)
 * - Sure bazlı tam ExoPlayer oynatma listesi (besmele + ayetler gapless geçiş)
 * - Kilit ekranı / bildirim / kulaklık kontrolleri için ForwardingPlayer ile sureler arası sınır geçişi
 * - Duraklatılmışken ileri/geri basıldığında otomatik oynatma BAŞLATMAZ
 * - İlerleme sayacı yalnızca oynatırken çalışır; uyku zamanlayıcısı ayrı gecikme ile yönetilir
 */
@OptIn(UnstableApi::class)
class QuranAudioService : MediaSessionService() {

    companion object {
        private const val TAG = "QuranAudioService"
        const val CHANNEL_ID = "quran_audio_playback_v1"
        const val NOTIFICATION_ID = 3001
    }

    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var alarmObserverJob: Job? = null

    private var currentReciter: QuranReciter = QuranAudioCatalog.defaultReciter
    private var currentSurah: Int = 1
    private var currentAyah: Int = 1
    private var isPlayingBasmala: Boolean = false
    private var repeatMode: QuranRepeatMode = QuranRepeatMode.OFF
    private var playbackSpeed: Float = 1.0f
    private var sleepTimerOption: QuranSleepTimerOption = QuranSleepTimerOption.OFF
    private var sleepTimerTargetMillis: Long? = null
    private var isPendingManualSeek: Boolean = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .setChannelName(R.string.quran_audio_notification_channel_name)
            .setNotificationId(NOTIFICATION_ID)
            .build().apply {
                setSmallIcon(R.drawable.ic_stat_prayer)
            }
        setMediaNotificationProvider(notificationProvider)

        val last = QuranAudioCache.readLastPosition(this)
        currentReciter = QuranAudioCatalog.findReciter(last.reciterId)
        currentSurah = last.surahNumber
        currentAyah = last.ayahNumber

        val exo = buildPlayer()
        player = exo

        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_QURAN_AUDIO, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val forwardingPlayer = QuranForwardingPlayer(exo)
        mediaSession = MediaSession.Builder(this, forwardingPlayer)
            .setSessionActivity(sessionActivityIntent)
            .setCallback(sessionCallback)
            .build()

        observeAlarmService()
    }

    private fun buildPlayer(): ExoPlayer {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(20_000)
            .setAllowCrossProtocolRedirects(true)
        val upstreamFactory = DefaultDataSource.Factory(this, httpFactory)
        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(QuranAudioCache.getSimpleCache(this))
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .build()

        return ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(cacheDataSourceFactory))
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build().apply {
                addListener(playerListener)
            }
    }

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val baseResult = super.onConnect(session, controller)
            val sessionCommands = baseResult.availableSessionCommands
                .buildUpon()
                .add(SessionCommand(QuranAudioController.CMD_PLAY_SURAH_AYAH, Bundle.EMPTY))
                .add(SessionCommand(QuranAudioController.CMD_SET_RECITER, Bundle.EMPTY))
                .add(SessionCommand(QuranAudioController.CMD_SET_REPEAT, Bundle.EMPTY))
                .add(SessionCommand(QuranAudioController.CMD_SET_SLEEP_TIMER, Bundle.EMPTY))
                .add(SessionCommand(QuranAudioController.CMD_RETRY, Bundle.EMPTY))
                .add(SessionCommand(QuranAudioController.CMD_STOP_SESSION, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setAvailablePlayerCommands(baseResult.availablePlayerCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                QuranAudioController.CMD_PLAY_SURAH_AYAH -> {
                    val surah = args.getInt(QuranAudioController.EXTRA_SURAH, currentSurah).coerceIn(1, 114)
                    val maxAyah = QuranAudioCatalog.ayahCountForSurah(surah).coerceAtLeast(1)
                    val ayah = args.getInt(QuranAudioController.EXTRA_AYAH, 1).coerceIn(1, maxAyah)
                    val reciterId = args.getString(QuranAudioController.EXTRA_RECITER_ID)
                    val autoPlay = args.getBoolean(QuranAudioController.EXTRA_AUTO_PLAY, true)
                    args.getString(QuranAudioController.EXTRA_REPEAT_MODE)?.let { name ->
                        repeatMode = QuranRepeatMode.entries.firstOrNull { it.name == name } ?: repeatMode
                    }
                    if (args.containsKey(QuranAudioController.EXTRA_PLAYBACK_SPEED)) {
                        playbackSpeed = args.getFloat(QuranAudioController.EXTRA_PLAYBACK_SPEED, playbackSpeed)
                            .coerceIn(0.5f, 2.0f)
                    }
                    args.getString(QuranAudioController.EXTRA_SLEEP_TIMER)?.let { name ->
                        sleepTimerOption = QuranSleepTimerOption.entries.firstOrNull { it.name == name }
                            ?: sleepTimerOption
                    }
                    sleepTimerTargetMillis = QuranAudioCatalog.computeSleepTimerTargetMillis(
                        option = sleepTimerOption,
                        nowMillis = System.currentTimeMillis()
                    )
                    rescheduleSleepTimerJob()
                    currentReciter = QuranAudioCatalog.findReciter(reciterId ?: currentReciter.id)
                    loadSurahPlaylist(surahNumber = surah, startAyah = ayah, autoPlay = autoPlay)
                }

                QuranAudioController.CMD_SET_RECITER -> {
                    val reciterId = args.getString(QuranAudioController.EXTRA_RECITER_ID)
                    currentReciter = QuranAudioCatalog.findReciter(reciterId)
                    if (QuranAudioController.state.value.hasActiveSession) {
                        val wasPlaying = player?.playWhenReady == true
                        loadSurahPlaylist(
                            surahNumber = currentSurah,
                            startAyah = currentAyah,
                            autoPlay = wasPlaying
                        )
                    } else {
                        pushStateToController()
                    }
                }

                QuranAudioController.CMD_SET_REPEAT -> {
                    val name = args.getString(QuranAudioController.EXTRA_REPEAT_MODE)
                    repeatMode = QuranRepeatMode.entries.firstOrNull { it.name == name } ?: QuranRepeatMode.OFF
                    player?.repeatMode = QuranAudioPlaybackLogic.resolveExoRepeatMode(repeatMode, isPlayingBasmala)
                    pushStateToController()
                }

                QuranAudioController.CMD_SET_SLEEP_TIMER -> {
                    val name = args.getString(QuranAudioController.EXTRA_SLEEP_TIMER)
                    sleepTimerOption = QuranSleepTimerOption.entries.firstOrNull { it.name == name }
                        ?: QuranSleepTimerOption.OFF
                    sleepTimerTargetMillis = QuranAudioCatalog.computeSleepTimerTargetMillis(
                        option = sleepTimerOption,
                        nowMillis = System.currentTimeMillis()
                    )
                    rescheduleSleepTimerJob()
                    pushStateToController()
                }

                QuranAudioController.CMD_RETRY -> {
                    loadSurahPlaylist(
                        surahNumber = currentSurah,
                        startAyah = currentAyah,
                        autoPlay = true
                    )
                }

                QuranAudioController.CMD_STOP_SESSION -> {
                    stopAndCloseSession()
                }
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    /**
     * Kilit ekranı, bildirim, kulaklık ve MediaController ileri/geri komutlarının sure sınırlarını
     * aşabilmesini ve duraklatılmışken asla otomatik oynatma başlatmamasını sağlar.
     */
    private inner class QuranForwardingPlayer(private val exo: ExoPlayer) : ForwardingPlayer(exo) {

        override fun getAvailableCommands(): Player.Commands {
            val builder = super.getAvailableCommands().buildUpon()
            if (canStepNext()) {
                builder.add(Player.COMMAND_SEEK_TO_NEXT)
                builder.add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            }
            if (canStepPrevious()) {
                builder.add(Player.COMMAND_SEEK_TO_PREVIOUS)
                builder.add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            }
            return builder.build()
        }

        override fun isCommandAvailable(command: Int): Boolean {
            return when (command) {
                Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> canStepNext()
                Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> canStepPrevious()
                else -> super.isCommandAvailable(command)
            }
        }

        override fun play() {
            if (exo.playerError != null || exo.playbackState == Player.STATE_IDLE || exo.mediaItemCount == 0) {
                loadSurahPlaylist(currentSurah, currentAyah, autoPlay = true)
            } else {
                super.play()
            }
        }

        override fun seekToNext() {
            stepToNextAyah()
        }

        override fun seekToNextMediaItem() {
            stepToNextAyah()
        }

        override fun seekToPrevious() {
            stepToPreviousAyah()
        }

        override fun seekToPreviousMediaItem() {
            stepToPreviousAyah()
        }

        override fun stop() {
            stopAndCloseSession()
        }

        private fun canStepNext(): Boolean {
            if (exo.hasNextMediaItem()) return true
            return this@QuranAudioService.repeatMode == QuranRepeatMode.SURAH || currentSurah < 114
        }

        private fun canStepPrevious(): Boolean {
            if (exo.hasPreviousMediaItem() || exo.currentPosition > 3_500L) return true
            return currentSurah > 1
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            pushStateToController(isPlayingOverride = isPlaying)
            if (isPlaying) {
                startProgressTicker()
            } else {
                stopProgressTicker()
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            val safeSpeed = playbackParameters.speed.coerceIn(0.5f, 2.0f)
            if (playbackSpeed != safeSpeed) {
                playbackSpeed = safeSpeed
                pushStateToController()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val previousSurah = currentSurah
            val previousAyah = currentAyah
            val wasBasmala = isPlayingBasmala
            val manualSeek = isPendingManualSeek
            isPendingManualSeek = false
            val parsed = QuranAudioPlaybackLogic.parseMediaId(mediaItem?.mediaId)

            if (QuranAudioPlaybackLogic.shouldStopAtEndOfSurahTransition(
                    sleepTimerOption = sleepTimerOption,
                    previousSurah = previousSurah,
                    previousAyah = previousAyah,
                    wasBasmala = wasBasmala,
                    newPosition = parsed,
                    reason = reason,
                    isManualSeek = manualSeek
                )
            ) {
                sleepTimerOption = QuranSleepTimerOption.OFF
                sleepTimerTargetMillis = null
                stopAndCloseSession()
                return
            }

            if (parsed == null) return
            currentSurah = parsed.surahNumber
            isPlayingBasmala = parsed.isBasmala
            currentAyah = if (parsed.isBasmala) 1 else parsed.ayahNumber

            player?.repeatMode = QuranAudioPlaybackLogic.resolveExoRepeatMode(repeatMode, isPlayingBasmala)

            QuranAudioCache.saveLastPosition(this@QuranAudioService, currentReciter.id, currentSurah, currentAyah)
            QuranAudioController.updateState {
                it.copy(
                    hasActiveSession = true,
                    reciter = currentReciter,
                    surahNumber = currentSurah,
                    ayahNumber = currentAyah,
                    isBasmala = isPlayingBasmala,
                    positionMs = 0L,
                    durationMs = player?.duration?.coerceAtLeast(0L) ?: 0L,
                    errorMessage = null
                )
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    QuranAudioController.updateState { it.copy(isBuffering = true) }
                }

                Player.STATE_READY -> {
                    QuranAudioController.updateState {
                        it.copy(
                            isBuffering = false,
                            errorMessage = null,
                            durationMs = player?.duration?.coerceAtLeast(0L) ?: 0L,
                            positionMs = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
                        )
                    }
                }

                Player.STATE_ENDED -> {
                    handlePlaylistEnded()
                }

                Player.STATE_IDLE -> {
                    QuranAudioController.updateState { it.copy(isBuffering = false) }
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.w(TAG, "Playback error at $currentSurah:$currentAyah", error)
            stopProgressTicker()
            val msg = "Ses dosyası yüklenemedi. İnternet bağlantınızı kontrol edip tekrar deneyin."
            QuranAudioController.updateState {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = msg
                )
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    private fun buildSurahMediaItems(surahNumber: Int, reciter: QuranReciter): List<MediaItem> {
        val queue = QuranAudioCatalog.buildSurahQueue(surahNumber, includeBasmalaIfEligible = true)
        val surahName = QuranCatalog.surahs.firstOrNull { it.number == surahNumber }?.nameTr ?: "$surahNumber. Sure"
        return queue.map { pos ->
            val localFile = QuranAudioCache.getLocalAudioFileIfAvailable(
                context = this,
                reciterId = reciter.id,
                surahNumber = pos.surahNumber,
                ayahNumber = pos.ayahNumber.coerceAtLeast(1),
                isBasmala = pos.isBasmala
            )
            val uri = if (localFile != null) {
                Uri.fromFile(localFile)
            } else {
                val url = if (pos.isBasmala) {
                    QuranAudioCatalog.buildBasmalaUrl(reciter.folder)
                } else {
                    QuranAudioCatalog.buildAyahAudioUrl(reciter.folder, pos.surahNumber, pos.ayahNumber)
                }
                Uri.parse(url)
            }
            val subtitle = if (pos.isBasmala) "Besmele" else "${pos.ayahNumber}. Ayet"
            val metadata = MediaMetadata.Builder()
                .setTitle("$surahName • $subtitle")
                .setArtist(reciter.displayName)
                .build()
            MediaItem.Builder()
                .setMediaId(QuranAudioPlaybackLogic.encodeMediaId(pos))
                .setUri(uri)
                .setMediaMetadata(metadata)
                .build()
        }
    }

    private fun loadSurahPlaylist(
        surahNumber: Int,
        startAyah: Int,
        autoPlay: Boolean
    ) {
        val exo = player ?: return
        val safeSurah = surahNumber.coerceIn(1, 114)
        val queue = QuranAudioCatalog.buildSurahQueue(safeSurah, includeBasmalaIfEligible = true)
        if (queue.isEmpty()) return

        val startIndex = QuranAudioPlaybackLogic.resolvePlaylistStartIndex(queue, safeSurah, startAyah)
        val startPos = queue[startIndex]

        isPendingManualSeek = false
        currentSurah = safeSurah
        isPlayingBasmala = startPos.isBasmala
        currentAyah = if (startPos.isBasmala) 1 else startPos.ayahNumber

        val mediaItems = buildSurahMediaItems(safeSurah, currentReciter)
        QuranAudioCache.saveLastPosition(this, currentReciter.id, currentSurah, currentAyah)

        exo.repeatMode = QuranAudioPlaybackLogic.resolveExoRepeatMode(repeatMode, isPlayingBasmala)
        exo.setPlaybackSpeed(playbackSpeed)
        exo.setMediaItems(mediaItems, startIndex, 0L)
        exo.playWhenReady = autoPlay
        exo.prepare()

        QuranAudioController.updateState {
            it.copy(
                hasActiveSession = true,
                isPlaying = autoPlay && exo.isPlaying,
                isBuffering = autoPlay,
                reciter = currentReciter,
                surahNumber = currentSurah,
                ayahNumber = currentAyah,
                isBasmala = isPlayingBasmala,
                positionMs = 0L,
                durationMs = 0L,
                repeatMode = repeatMode,
                playbackSpeed = playbackSpeed,
                sleepTimerOption = sleepTimerOption,
                sleepTimerTargetMillis = sleepTimerTargetMillis,
                errorMessage = null
            )
        }
    }

    private fun handlePlaylistEnded() {
        if (QuranAudioCatalog.shouldStopAtEndOfSurah(sleepTimerOption)) {
            sleepTimerOption = QuranSleepTimerOption.OFF
            sleepTimerTargetMillis = null
            stopAndCloseSession()
            return
        }
        // REPEAT_MODE_ONE ve REPEAT_MODE_ALL durumlarında ExoPlayer kendisi döner;
        // bu dal yalnızca REPEAT_MODE_OFF iken sure sonuna ulaşıldığında çalışır.
        if (currentSurah < 114) {
            loadSurahPlaylist(surahNumber = currentSurah + 1, startAyah = 1, autoPlay = true)
        } else {
            stopAndCloseSession()
        }
    }

    private fun stepToNextAyah() {
        val exo = player ?: return
        val keepPlaying = exo.playWhenReady
        if (exo.hasNextMediaItem()) {
            isPendingManualSeek = true
            exo.seekToNextMediaItem()
            return
        }
        if (repeatMode == QuranRepeatMode.SURAH) {
            isPendingManualSeek = true
            exo.seekTo(0, 0L)
            return
        }
        if (currentSurah < 114) {
            loadSurahPlaylist(surahNumber = currentSurah + 1, startAyah = 1, autoPlay = keepPlaying)
        }
    }

    private fun stepToPreviousAyah() {
        val exo = player ?: return
        val keepPlaying = exo.playWhenReady
        if (exo.currentPosition > 3_500L) {
            exo.seekTo(0L)
            return
        }
        if (exo.hasPreviousMediaItem()) {
            isPendingManualSeek = true
            exo.seekToPreviousMediaItem()
            return
        }
        if (currentSurah > 1) {
            val prevSurah = currentSurah - 1
            val prevLastAyah = QuranAudioCatalog.ayahCountForSurah(prevSurah).coerceAtLeast(1)
            loadSurahPlaylist(surahNumber = prevSurah, startAyah = prevLastAyah, autoPlay = keepPlaying)
        } else {
            exo.seekTo(0L)
        }
    }

    private fun observeAlarmService() {
        alarmObserverJob = serviceScope.launch {
            AlarmService.isAlarmActive.collect { active ->
                if (active) {
                    val exo = player
                    if (exo != null && (exo.isPlaying || exo.playWhenReady)) {
                        // Alarm başlayınca anında duraklat; alarm bitince otomatik devam ETMEZ
                        exo.pause()
                        pushStateToController(isPlayingOverride = false)
                    }
                }
            }
        }
    }

    private fun startProgressTicker() {
        if (progressJob?.isActive == true) return
        progressJob = serviceScope.launch {
            while (isActive) {
                val exo = player ?: break
                if (!exo.isPlaying) break
                QuranAudioController.updateState {
                    it.copy(
                        positionMs = exo.currentPosition.coerceAtLeast(0L),
                        durationMs = exo.duration.coerceAtLeast(0L),
                        isPlaying = true
                    )
                }
                delay(500L)
            }
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun rescheduleSleepTimerJob() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        val target = sleepTimerTargetMillis ?: return
        if (sleepTimerOption == QuranSleepTimerOption.OFF || sleepTimerOption == QuranSleepTimerOption.END_OF_SURAH) {
            return
        }
        val remaining = target - System.currentTimeMillis()
        if (remaining <= 0L) {
            sleepTimerOption = QuranSleepTimerOption.OFF
            sleepTimerTargetMillis = null
            stopAndCloseSession()
            return
        }
        sleepTimerJob = serviceScope.launch {
            delay(remaining)
            sleepTimerOption = QuranSleepTimerOption.OFF
            sleepTimerTargetMillis = null
            stopAndCloseSession()
        }
    }

    private fun pushStateToController(isPlayingOverride: Boolean? = null) {
        val exo = player
        QuranAudioController.updateState {
            it.copy(
                isPlaying = isPlayingOverride ?: (exo?.isPlaying == true),
                reciter = currentReciter,
                surahNumber = currentSurah,
                ayahNumber = currentAyah,
                isBasmala = isPlayingBasmala,
                repeatMode = repeatMode,
                playbackSpeed = playbackSpeed,
                sleepTimerOption = sleepTimerOption,
                sleepTimerTargetMillis = sleepTimerTargetMillis
            )
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.quran_audio_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Sesli Kur'an tilaveti oynatma kontrolleri"
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun stopAndCloseSession() {
        stopProgressTicker()
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        player?.stop()
        player?.clearMediaItems()
        QuranAudioController.updateState {
            it.copy(
                hasActiveSession = false,
                isPlaying = false,
                isBuffering = false,
                positionMs = 0L,
                durationMs = 0L,
                isBasmala = false,
                errorMessage = null,
                sleepTimerOption = QuranSleepTimerOption.OFF,
                sleepTimerTargetMillis = null
            )
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val keepAlive = player?.isPlaying == true || player?.playWhenReady == true
        if (!keepAlive) {
            stopAndCloseSession()
        }
    }

    override fun onDestroy() {
        alarmObserverJob?.cancel()
        stopProgressTicker()
        sleepTimerJob?.cancel()
        serviceScope.cancel()
        QuranAudioController.releaseController()
        mediaSession?.release()
        mediaSession = null
        player?.removeListener(playerListener)
        player?.release()
        player = null
        super.onDestroy()
    }
}
