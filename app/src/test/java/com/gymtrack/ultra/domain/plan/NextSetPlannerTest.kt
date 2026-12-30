package com.gymtrack.ultra.domain.plan

import com.gymtrack.ultra.domain.model.Exercise
import com.gymtrack.ultra.domain.model.LiveExercise
import com.gymtrack.ultra.domain.model.LiveSession
import com.gymtrack.ultra.domain.model.LiveSet
import com.gymtrack.ultra.domain.model.PreviousSet
import com.gymtrack.ultra.domain.model.TrackingType
import com.gymtrack.ultra.domain.progression.LoadProgression
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class NextSetPlannerTest {

    private fun exercise(
        id: Long,
        done: Int = 0,
        weights: List<Double?> = listOf(20.0, 20.0, 20.0),
        previous: List<PreviousSet> = List(3) { PreviousSet(20.0, 10, null) },
        tracking: TrackingType = TrackingType.REPS,
        reps: Int? = 9,
    ) = LiveExercise(
        sessionExerciseId = id,
        exercise = Exercise("db_bench_press", "Ćwiczenie $id", "", "Klatka", tracking, null, emptyList(), emptyList()),
        position = id.toInt(), targetSets = 3, targetMin = 8, targetMax = 12, restSeconds = 90, note = null,
        sets = weights.mapIndexed { i, kg -> LiveSet(id * 10 + i, i, kg, if (i < done) reps else null, null, i < done) },
        previous = previous,
        advice = LoadProgression.advise("db_bench_press", tracking, previous, 3, 12),
    )

    private fun session(vararg e: LiveExercise) = LiveSession(1, 1, "TRENING A", Instant.EPOCH, false, e.toList())

    @Test
    fun `starts with the first exercise and last time's numbers`() {
        val next = NextSetPlanner.next(session(exercise(1), exercise(2)))!!
        assertEquals("Ćwiczenie 1, seria 1 z 3", next.label)
        assertEquals(20.0, next.weightKg)
        assertEquals(10, next.value)
    }

    @Test
    fun `an exercise already started goes before untouched ones`() {
        assertEquals(2L, NextSetPlanner.next(session(exercise(1), exercise(2, done = 1)))!!.exercise.sessionExerciseId)
    }

    @Test
    fun `focus wins until that exercise is finished`() {
        val s = session(exercise(1, done = 1), exercise(2))
        assertEquals(2L, NextSetPlanner.next(s, focusId = 2)!!.exercise.sessionExerciseId)
        assertEquals(1L, NextSetPlanner.next(session(exercise(1, done = 1), exercise(2, done = 3)), focusId = 2)!!.exercise.sessionExerciseId)
    }

    @Test
    fun `nothing left means null`() {
        assertNull(NextSetPlanner.next(session(exercise(1, done = 3))))
    }

    @Test
    fun `other exercise cycles through unfinished ones`() {
        val s = session(exercise(1), exercise(2, done = 3), exercise(3))
        assertEquals(3L, NextSetPlanner.otherExerciseId(s, 1))
        assertEquals(1L, NextSetPlanner.otherExerciseId(s, 3))
        assertNull(NextSetPlanner.otherExerciseId(session(exercise(1)), 1))
    }

    @Test
    fun `after a weight increase reps start from the bottom of the range`() {
        val top = List(3) { PreviousSet(20.0, 12, null) }
        val fresh = exercise(1, weights = listOf(22.0, 22.0, 22.0), previous = top)
        assertEquals(8, NextSetPlanner.next(session(fresh))!!.value)
        val oneDone = exercise(1, done = 1, weights = listOf(22.0, 22.0, 22.0), previous = top, reps = 10)
        assertEquals(10, NextSetPlanner.next(session(oneDone))!!.value)
    }

    @Test
    fun `changed weight carries over to later sets`() {
        val e = exercise(1, weights = listOf(24.0, 20.0, 20.0))
        assertEquals(mapOf(11L to 24.0, 12L to 24.0), NextSetPlanner.carryWeight(e, e.sets[0], 24.0))
    }

    @Test
    fun `first time with an exercise the weight fills empty sets`() {
        val e = exercise(1, weights = listOf(null, null, null), previous = emptyList())
        assertEquals(mapOf(11L to 15.0, 12L to 15.0), NextSetPlanner.carryWeight(e, e.sets[0], 15.0))
    }

    @Test
    fun `unchanged weight and pyramids are left alone`() {
        val same = exercise(1)
        assertTrue(NextSetPlanner.carryWeight(same, same.sets[0], 20.0).isEmpty())
        val pyramid = exercise(1, weights = listOf(20.0, 22.0, 24.0), previous = listOf(20.0, 22.0, 24.0).map { PreviousSet(it, 10, null) })
        assertTrue(NextSetPlanner.carryWeight(pyramid, pyramid.sets[0], 21.0).isEmpty())
    }

    @Test
    fun `completing a set moves to the next one`() {
        val s = session(exercise(1))
        assertEquals(1, NextSetPlanner.next(NextSetPlanner.withCompleted(s, 10))!!.set.index)
    }
}
