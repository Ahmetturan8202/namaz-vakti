package com.example.alarm

import kotlin.random.Random

enum class WakeTaskType(val label: String, val description: String) {
    NONE("Yok", "Tek dokunuşla kapat"),
    MATH("Matematik", "İşlem sorusu çöz"),
    SHAKE("Telefonu salla", "Belirli sayıda salla"),
    SEQUENCE("Sayıları sırayla seç", "Küçükten büyüğe dokun");

    companion object {
        fun fromStored(value: String?): WakeTaskType =
            entries.firstOrNull { it.name == value } ?: NONE
    }
}

enum class WakeTaskDifficulty(val label: String) {
    EASY("Kolay"),
    MEDIUM("Orta"),
    HARD("Zor");

    companion object {
        fun fromStored(value: String?): WakeTaskDifficulty =
            entries.firstOrNull { it.name == value } ?: EASY
    }
}

data class WakeTaskConfig(
    val taskType: WakeTaskType = WakeTaskType.NONE,
    val difficulty: WakeTaskDifficulty = WakeTaskDifficulty.EASY,
    val mathQuestionCount: Int = 1, // 1..3
    val shakeTargetCount: Int = 25, // 20..40
    val snoozeMinutes: Int = 5, // 5 / 10 / 15
    val maxSnoozes: Int = 0, // 0..3 (varsayılan kapalı)
    val gradualVolumeEnabled: Boolean = false
)

data class MathQuestion(
    val expression: String,
    val answer: Int
)

data class SequenceChallenge(
    val numbers: List<Int>,
    val expectedOrder: List<Int>
)

object WakeTaskLogic {

    const val FORCE_DISMISS_DELAY_MS = 3 * 60 * 1000L // 3 dakika sonra "Yine de kapat" görünür
    const val GRADUAL_VOLUME_RAMP_MS = 30_000L // 30 saniyede kademeli ses artışı
    const val MIN_SNOOZE_BEFORE_SUNRISE_MS = 5 * 60_000L // Erteleme güneş vaktine en az 5 dk kala bitmeli
    val VALID_SNOOZE_MINUTES = listOf(5, 10, 15)

    fun resolveEffectiveTask(config: WakeTaskConfig, hasAccelerometer: Boolean): WakeTaskType {
        if (config.taskType == WakeTaskType.SHAKE && !hasAccelerometer) {
            return WakeTaskType.MATH
        }
        return config.taskType
    }

    fun shouldShowForceDismiss(elapsedMs: Long): Boolean = elapsedMs >= FORCE_DISMISS_DELAY_MS

    fun canSnooze(usedSnoozes: Int, maxSnoozes: Int): Boolean =
        maxSnoozes > 0 && usedSnoozes < maxSnoozes

    /**
     * Erteleme hedefi güneş vaktini geçemez (güneş - 5 dk sınırı).
     * Güneş verisi yoksa en fazla 1 kez ertelemeye izin verir.
     */
    fun canSnoozeBeforeSunrise(
        usedSnoozes: Int,
        maxSnoozes: Int,
        snoozeMinutes: Int,
        nowMillis: Long,
        sunriseMillis: Long?
    ): Boolean {
        if (!canSnooze(usedSnoozes, maxSnoozes)) return false
        if (sunriseMillis == null) {
            return usedSnoozes < 1
        }
        val targetAt = nowMillis + snoozeMinutes.coerceAtLeast(1) * 60_000L
        return targetAt <= (sunriseMillis - MIN_SNOOZE_BEFORE_SUNRISE_MS)
    }

    fun computeRampVolume(elapsedMs: Long, rampDurationMs: Long = GRADUAL_VOLUME_RAMP_MS): Float {
        if (rampDurationMs <= 0L) return 1f
        val progress = (elapsedMs.toFloat() / rampDurationMs.toFloat()).coerceIn(0f, 1f)
        // Başlangıçta çok kısık (%10), 30 sn sonunda %100
        return 0.10f + 0.90f * progress
    }

    fun generateMathQuestions(
        difficulty: WakeTaskDifficulty,
        count: Int,
        random: Random = Random.Default
    ): List<MathQuestion> {
        val safeCount = count.coerceIn(1, 3)
        return List(safeCount) {
            when (difficulty) {
                WakeTaskDifficulty.EASY -> {
                    val a = random.nextInt(4, 20)
                    val b = random.nextInt(2, 15)
                    MathQuestion("$a + $b = ?", a + b)
                }
                WakeTaskDifficulty.MEDIUM -> {
                    if (random.nextBoolean()) {
                        val a = random.nextInt(15, 60)
                        val b = random.nextInt(12, 40)
                        MathQuestion("$a + $b = ?", a + b)
                    } else {
                        val a = random.nextInt(25, 80)
                        val b = random.nextInt(6, 24)
                        MathQuestion("$a - $b = ?", a - b)
                    }
                }
                WakeTaskDifficulty.HARD -> {
                    val a = random.nextInt(6, 15)
                    val b = random.nextInt(4, 12)
                    val c = random.nextInt(5, 25)
                    MathQuestion("($a × $b) + $c = ?", a * b + c)
                }
            }
        }
    }

    fun verifyMathAnswer(question: MathQuestion, input: String): Boolean {
        val parsed = input.trim().toIntOrNull() ?: return false
        return parsed == question.answer
    }

    fun generateSequenceChallenge(
        difficulty: WakeTaskDifficulty,
        random: Random = Random.Default
    ): SequenceChallenge {
        val size = when (difficulty) {
            WakeTaskDifficulty.EASY -> 4
            WakeTaskDifficulty.MEDIUM -> 6
            WakeTaskDifficulty.HARD -> 8
        }
        val pool = (1..99).shuffled(random).take(size)
        return SequenceChallenge(
            numbers = pool,
            expectedOrder = pool.sorted()
        )
    }

    fun isNextSequenceNumber(challenge: SequenceChallenge, selectedCount: Int, candidate: Int): Boolean {
        val expected = challenge.expectedOrder.getOrNull(selectedCount) ?: return false
        return candidate == expected
    }
}
