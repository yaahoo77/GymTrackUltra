package com.gymtrack.ultra.domain.plan

import com.gymtrack.ultra.domain.model.PlanDay
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

/** Kiedy i o czym przypomnieć. Bez Androida, żeby dało się przetestować. */
object ReminderPlanner {
    val HOURS = listOf(7, 12, 17, 19)
    const val DEFAULT_HOUR = 17

    fun delayUntil(now: ZonedDateTime, hour: Int): Duration {
        val today = now.toLocalDate().atTime(hour, 0).atZone(now.zone)
        val next = if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(hour, 0).atZone(now.zone)
        return Duration.between(now, next)
    }

    /** Dzień planu do przypomnienia; null w dzień wolny, po treningu i w trakcie treningu. */
    fun dayToRemind(plan: List<PlanDay>, today: LocalDate, trainedToday: Boolean, active: Boolean): PlanDay? =
        if (trainedToday || active) null else plan.firstOrNull { it.dayOfWeek == today.dayOfWeek }
}
