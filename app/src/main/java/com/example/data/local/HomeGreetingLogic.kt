package com.example.data.local

import java.time.LocalTime

object HomeGreetingLogic {

    fun greetingForTime(time: LocalTime): String = greetingForHour(time.hour)

    fun greetingForHour(hour: Int): String {
        val safeHour = ((hour % 24) + 24) % 24
        return when (safeHour) {
            in 5..10 -> "Hayırlı sabahlar"
            in 11..16 -> "Hayırlı günler"
            in 17..20 -> "Hayırlı akşamlar"
            else -> "Hayırlı geceler"
        }
    }
}
