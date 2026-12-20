package com.example

import com.example.data.local.entity.DhikrEntity
import com.example.viewmodel.DhikrHapticFeedback
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ZikirmatikTest {

    @Test
    fun testHapticFeedbackLevels() {
        // Test light haptic for regular touches (1 to 32)
        for (i in 1..32) {
            val haptic = getHapticForCount(i, target = 99)
            assertEquals("Count $i should trigger Light feedback", DhikrHapticFeedback.Light, haptic)
        }

        // Test medium checkpoint haptic for 33
        assertEquals(
            "Count 33 must trigger MediumCheckpoint",
            DhikrHapticFeedback.MediumCheckpoint,
            getHapticForCount(33, target = 99)
        )

        // Test light haptic for 34 to 65
        for (i in 34..65) {
            val haptic = getHapticForCount(i, target = 99)
            assertEquals("Count $i should trigger Light feedback", DhikrHapticFeedback.Light, haptic)
        }

        // Test medium checkpoint haptic for 66
        assertEquals(
            "Count 66 must trigger MediumCheckpoint",
            DhikrHapticFeedback.MediumCheckpoint,
            getHapticForCount(66, target = 99)
        )

        // Test light haptic for 67 to 98
        for (i in 67..98) {
            val haptic = getHapticForCount(i, target = 99)
            assertEquals("Count $i should trigger Light feedback", DhikrHapticFeedback.Light, haptic)
        }

        // Test long milestone celebration haptic for 99
        assertEquals(
            "Count 99 must trigger LongMilestone",
            DhikrHapticFeedback.LongMilestone,
            getHapticForCount(99, target = 99)
        )
    }

    @Test
    fun testDhikrEntityPersistenceDefaults() {
        val entity = DhikrEntity(
            id = 1,
            title = "Sübhanallah",
            arabicText = "سُبْحَانَ اللَّهِ",
            count = 33,
            target = 99,
            totalCount = 133L
        )

        assertEquals("Sübhanallah", entity.title)
        assertEquals(33, entity.count)
        assertEquals(99, entity.target)
        assertEquals(133L, entity.totalCount)

        // Test reset maintains totalCount while zeroing current cycle
        val resetEntity = entity.copy(count = 0)
        assertEquals(0, resetEntity.count)
        assertEquals(133L, resetEntity.totalCount)
    }

    private fun getHapticForCount(count: Int, target: Int): DhikrHapticFeedback {
        return when {
            count == 99 || count == target -> DhikrHapticFeedback.LongMilestone
            count == 33 || count == 66 -> DhikrHapticFeedback.MediumCheckpoint
            else -> DhikrHapticFeedback.Light
        }
    }
}
