package com.sinura.personaltrainer.domain

/**
 * Names a weekday-owned routine. Plan day add and leftover week cards
 * still use these labels after the custom week builder is gone.
 */
object WeekdayRoutineCopy {
    fun routineName(day: Weekday): String =
        day.name.lowercase().replaceFirstChar { it.titlecase() }

    fun extraRoutineName(day: Weekday): String = "${routineName(day)} extra"
}
