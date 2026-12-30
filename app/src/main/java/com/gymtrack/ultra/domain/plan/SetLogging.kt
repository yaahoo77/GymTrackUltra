package com.gymtrack.ultra.domain.plan

import com.gymtrack.ultra.domain.model.LiveExercise
import com.gymtrack.ultra.domain.model.LiveSession
import com.gymtrack.ultra.domain.model.LiveSet
import com.gymtrack.ultra.domain.model.TrackingType
import com.gymtrack.ultra.domain.repository.RestTimerRepository
import com.gymtrack.ultra.domain.repository.WorkoutRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Jedno miejsce zapisu serii — z listy, z paska na dole i z powiadomienia. Dzięki temu wszędzie tak samo
 * działa przerwa, przenoszenie ciężaru i wybór następnej serii.
 */
@Singleton
class SetLogging @Inject constructor(
    private val workout: WorkoutRepository,
    private val rest: RestTimerRepository,
) {
    private val _focus = MutableStateFlow<Long?>(null)

    /** Ćwiczenie, przy którym jesteś (sessionExerciseId). */
    val focus: StateFlow<Long?> = _focus.asStateFlow()

    fun focusOn(sessionExerciseId: Long?) {
        _focus.value = sessionExerciseId
    }

    suspend fun log(session: LiveSession, exercise: LiveExercise, set: LiveSet, weightKg: Double?, value: Int) {
        val timed = exercise.exercise.trackingType == TrackingType.TIME
        workout.completeSet(
            setId = set.id,
            weightKg = weightKg,
            reps = if (timed) null else value,
            durationSeconds = if (timed) value else null,
            carryWeight = NextSetPlanner.carryWeight(exercise, set, weightKg),
        )
        _focus.value = exercise.sessionExerciseId
        val next = NextSetPlanner.next(NextSetPlanner.withCompleted(session, set.id), exercise.sessionExerciseId)
        if (next != null && exercise.restSeconds > 0) rest.start(exercise.restSeconds, next.label) else rest.clear()
    }
}
