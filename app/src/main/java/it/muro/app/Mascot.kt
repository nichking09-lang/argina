package it.muro.app

import android.content.Context

enum class Mood { HAPPY, PROUD, SLEEPY, WORRIED, FIRE }

/** Umore generale di Argi in base a serie e ora del giorno. */
object Mascot {
    fun moodNow(c: Context): Mood {
        if (!Gates.armed(c)) return Mood.HAPPY
        val n = Streak.current(c)
        val hr = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        return when {
            n == 0 -> Mood.WORRIED
            n >= 5 -> Mood.FIRE
            hr < 6 || hr >= 23 -> Mood.SLEEPY
            n >= 3 -> Mood.PROUD
            else -> Mood.HAPPY
        }
    }
}
