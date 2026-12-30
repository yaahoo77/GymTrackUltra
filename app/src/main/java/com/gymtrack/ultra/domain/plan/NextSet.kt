package com.gymtrack.ultra.domain.plan

import com.gymtrack.ultra.domain.model.LiveExercise
import com.gymtrack.ultra.domain.model.LiveSession
import com.gymtrack.ultra.domain.model.LiveSet
import com.gymtrack.ultra.domain.model.TrackingType
import com.gymtrack.ultra.domain.progression.LoadAdvice

/** Seria do zrobienia teraz, z podpowiedzianym ciężarem i liczbą powtórzeń (albo sekund). */
data class NextSet(
    val exercise: LiveExercise,
    val set: LiveSet,
    val weightKg: Double?,
    /** Powtórzenia albo sekundy, zależnie od ćwiczenia. */
    val value: Int,
) {
    val isTimed: Boolean get() = exercise.exercise.trackingType == TrackingType.TIME

    /** "seria 2 z 3" albo "seria dodatkowa". */
    val setLabel: String
        get() = if (set.index < exercise.targetSets) "seria ${set.index + 1} z ${exercise.targetSets}" else "seria dodatkowa"

    val label: String get() = "${exercise.exercise.namePl}, $setLabel"
}

/** Czysta logika szybkiego zapisu serii: co teraz, z czym i jaki ciężar przenieść dalej. */
object NextSetPlanner {

    /**
     * [focusId] = ćwiczenie, przy którym jesteś (ostatnio zapisane albo wybrane ręcznie). Gdy jest skończone:
     * najpierw zaczęte ćwiczenie, potem pierwsze nietknięte z planu.
     */
    fun next(session: LiveSession, focusId: Long? = null): NextSet? {
        val open = open(session)
        val exercise = open.firstOrNull { it.sessionExerciseId == focusId }
            ?: open.firstOrNull { it.completedSets > 0 }
            ?: open.firstOrNull()
            ?: return null
        val set = exercise.sets.first { !it.completed }
        return NextSet(exercise, set, suggestedWeight(exercise, set), set.typedValue(exercise) ?: suggestedValue(exercise, set))
    }

    /** Następne niedokończone ćwiczenie po [currentId] — przycisk "Inne ćwiczenie". null, gdy nie ma innego. */
    fun otherExerciseId(session: LiveSession, currentId: Long): Long? {
        val open = open(session)
        val index = open.indexOfFirst { it.sessionExerciseId == currentId }
        if (open.size < 2 || index < 0) return null
        return open[(index + 1) % open.size].sessionExerciseId
    }

    fun suggestedWeight(exercise: LiveExercise, set: LiveSet): Double? =
        set.weightKg ?: exercise.sets.lastOrNull { it.completed && it.index < set.index }?.weightKg ?: prefill(exercise, set.index)

    /**
     * Podpowiedź powtórzeń/sekund. Po podniesieniu ciężaru zaczynamy od dolnej granicy zakresu,
     * a w kolejnych seriach od tego, co wyszło przed chwilą.
     */
    fun suggestedValue(exercise: LiveExercise, set: LiveSet): Int {
        val previous = exercise.previous.getOrNull(set.index) ?: exercise.previous.lastOrNull()
        if (exercise.exercise.trackingType == TrackingType.TIME) return previous?.durationSeconds ?: exercise.targetMin
        if (exercise.advice is LoadAdvice.Increase) {
            return exercise.sets.lastOrNull { it.completed && it.index < set.index }?.reps ?: exercise.targetMin
        }
        return previous?.reps ?: exercise.targetMax
    }

    /**
     * Zmieniony ciężar przechodzi na dalsze serie, żeby nie wpisywać go trzy razy. Tylko gdy dalsze serie miały
     * jeden wspólny ciężar: piramida (20, 22, 24 kg) zostaje nietknięta.
     */
    fun carryWeight(exercise: LiveExercise, set: LiveSet, weightKg: Double?): Map<Long, Double> {
        if (weightKg == null || weightKg == prefill(exercise, set.index)) return emptyMap()
        val later = exercise.sets.filter { it.index > set.index && !it.completed }
        if (later.isEmpty() || later.map { it.weightKg }.distinct().size > 1) return emptyMap()
        return later.filter { it.weightKg != weightKg }.associate { it.id to weightKg }
    }

    fun withCompleted(session: LiveSession, setId: Long): LiveSession = session.copy(
        exercises = session.exercises.map { ex ->
            if (ex.sets.none { it.id == setId }) ex else ex.copy(sets = ex.sets.map { if (it.id == setId) it.copy(completed = true) else it })
        },
    )

    private fun open(session: LiveSession) = session.exercises.filter { ex -> ex.sets.any { !it.completed } }

    private fun prefill(exercise: LiveExercise, index: Int): Double? {
        val advice = exercise.advice
        if (advice is LoadAdvice.Increase) return advice.toKg
        return (exercise.previous.getOrNull(index) ?: exercise.previous.lastOrNull())?.weightKg
    }

    private fun LiveSet.typedValue(exercise: LiveExercise): Int? =
        if (exercise.exercise.trackingType == TrackingType.TIME) durationSeconds else reps
}
