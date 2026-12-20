package com.example.audio

/**
 * AlarmService ve ses önizleme için ortak çalma kuralları.
 * - 10 saniyeden kısa sesler sonsuz döngüye alınmaz; en fazla 3 kez çalar ve durur.
 * - 10 saniye ve üzeri sesler (gerçek ezan) tek sefer çalar, bitince durur.
 * - Süresi bilinmeyen (<= 0) sesler tek sefer çalar.
 */
object SoundPlaybackPolicy {
    const val SHORT_AUDIO_THRESHOLD_MS = 10_000L
    const val MAX_SHORT_AUDIO_PLAYS = 3
    const val MAX_PREVIEW_DURATION_MS = 10_000L

    fun shouldRepeatAfterCompletion(durationMs: Long, completedPlays: Int): Boolean {
        if (durationMs <= 0L) return false
        return durationMs < SHORT_AUDIO_THRESHOLD_MS && completedPlays < MAX_SHORT_AUDIO_PLAYS
    }
}
