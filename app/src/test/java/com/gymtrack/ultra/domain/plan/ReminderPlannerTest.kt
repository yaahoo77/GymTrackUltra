package com.gymtrack.ultra.domain.plan

import com.gymtrack.ultra.domain.model.PlanDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderPlannerTest {

    private val zone = ZoneId.of("Europe/Warsaw")
    private val plan = listOf(PlanDay(1, "A", "TRENING A", DayOfWeek.MONDAY, 0, emptyList()))
    private val monday = LocalDate.of(2026, 11, 2)

    @Test
    fun `next reminder is today or tomorrow at the chosen hour`() {
        assertEquals(2 * 60, ReminderPlanner.delayUntil(ZonedDateTime.of(2026, 11, 2, 15, 0, 0, 0, zone), 17).toMinutes())
        assertEquals(24 * 60, ReminderPlanner.delayUntil(ZonedDateTime.of(2026, 11, 2, 17, 0, 0, 0, zone), 17).toMinutes())
    }

    @Test
    fun `reminds only on a training day that is still open`() {
        assertEquals("TRENING A", ReminderPlanner.dayToRemind(plan, monday, trainedToday = false, active = false)?.title)
        assertNull(ReminderPlanner.dayToRemind(plan, monday, trainedToday = true, active = false))
        assertNull(ReminderPlanner.dayToRemind(plan, monday, trainedToday = false, active = true))
        assertNull(ReminderPlanner.dayToRemind(plan, monday.plusDays(1), trainedToday = false, active = false))
    }
}
