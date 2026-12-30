package com.gymtrack.ultra.features.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymtrack.ultra.domain.repository.PlanRepository
import com.gymtrack.ultra.domain.model.Exercise
import com.gymtrack.ultra.core.format.Formatters
import com.gymtrack.ultra.core.service.WorkoutServiceController
import com.gymtrack.ultra.domain.model.LiveExercise
import com.gymtrack.ultra.domain.model.LiveSession
import com.gymtrack.ultra.domain.model.LiveSet
import com.gymtrack.ultra.domain.model.RestTimer
import com.gymtrack.ultra.domain.model.TrackingType
import com.gymtrack.ultra.domain.plan.NextSet
import com.gymtrack.ultra.domain.plan.NextSetPlanner
import com.gymtrack.ultra.domain.plan.SetLogging
import com.gymtrack.ultra.domain.repository.RestTimerRepository
import com.gymtrack.ultra.domain.repository.WorkoutRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

data class LiveUiState(
    val isLoading: Boolean = true,
    val session: LiveSession? = null,
    val timer: RestTimer? = null,
    /** Zmienia się, gdy wartości serii zmieniły się "z zewnątrz" (np. Lżej −10%) — pola wczytują je na nowo. */
    val inputRevision: Int = 0,
    val isFinishing: Boolean = false,
    /** Seria do zrobienia teraz; null, gdy wszystko zaliczone. */
    val next: NextSet? = null,
)

sealed interface LiveEvent {
    data class Finished(val sessionId: Long) : LiveEvent
    data object Discarded : LiveEvent
    data class SetCompleted(val setId: Long, val label: String) : LiveEvent
    data class Message(val text: String) : LiveEvent
}

@HiltViewModel
class LiveWorkoutViewModel @Inject constructor(
    private val workout: WorkoutRepository,
    private val rest: RestTimerRepository,
    plan: PlanRepository,
    private val service: WorkoutServiceController,
    private val logging: SetLogging,
) : ViewModel() {

    private val revision = MutableStateFlow(0)
    private val finishing = MutableStateFlow(false)

    val uiState: StateFlow<LiveUiState> = combine(
        workout.observeActiveSession(),
        rest.timer,
        revision,
        finishing,
        logging.focus,
    ) { session, timer, rev, isFinishing, focus ->
        LiveUiState(
            isLoading = false,
            session = session,
            timer = timer,
            inputRevision = rev,
            isFinishing = isFinishing,
            next = session?.let { NextSetPlanner.next(it, focus) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LiveUiState())

    /** Biblioteka ćwiczeń do zamiany. */
    val library: StateFlow<List<Exercise>> = plan.observeLibrary()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _events = Channel<LiveEvent>(Channel.BUFFERED)
    val events: Flow<LiveEvent> = _events.receiveAsFlow()

    init {
        // Seria zapisana z paska albo powiadomienia zmienia też ciężar dalszych serii: pola muszą go wczytać.
        viewModelScope.launch {
            workout.observeActiveSession()
                .map { it?.completedSetsTotal }
                .distinctUntilChanged()
                .drop(1)
                .collect { reloadInputs() }
        }
    }

    /**
     * Każe polom wczytać wartości z bazy, ale dopiero gdy ekran ma już nowe dane. Wcześniej pole potrafiło
     * odświeżyć się za szybko i zostawało ze starym ciężarem.
     */
    private suspend fun reloadInputs() {
        val fresh = workout.observeActiveSession().first()
        withTimeoutOrNull(1_000) { uiState.first { it.session == fresh } }
        revision.value += 1
    }

    fun onScreenShown() = service.ensureRunning()

    /** Zapis na bieżąco — przerwany trening niczego nie gubi. */
    fun onValuesChanged(exercise: LiveExercise, set: LiveSet, weightText: String, valueText: String) {
        val weight = Formatters.parseWeight(weightText)
        val value = Formatters.parseCount(valueText)
        launchSafely {
            if (exercise.exercise.trackingType == TrackingType.TIME) {
                workout.updateSetValues(set.id, weight, null, value)
            } else {
                workout.updateSetValues(set.id, weight, value, null)
            }
        }
    }

    fun onToggleSet(exercise: LiveExercise, set: LiveSet, weightText: String, valueText: String) {
        launchSafely {
            if (set.completed) {
                workout.setCompleted(set.id, false)
                return@launchSafely
            }
            val weight = Formatters.parseWeight(weightText) ?: set.weightKg
            val value = Formatters.parseCount(valueText) ?: NextSetPlanner.suggestedValue(exercise, set)
            logSet(exercise, set, weight, value)
        }
    }

    /** Zapis z paska na dole: jedno dotknięcie. */
    fun onQuickLog(next: NextSet, weightKg: Double?, value: Int) {
        launchSafely {
            // Dwa szybkie dotknięcia trafiają w tę samą serię: druga próba nic nie robi.
            val current = workout.observeActiveSession().first()?.exercises
                ?.flatMap { it.sets }?.firstOrNull { it.id == next.set.id }
            if (current == null || current.completed) return@launchSafely
            logSet(next.exercise, next.set, weightKg, value)
        }
    }

    /** Maszyna zajęta: pasek przechodzi do kolejnego niedokończonego ćwiczenia. */
    fun onOtherExercise() {
        val state = uiState.value
        val session = state.session ?: return
        val current = state.next?.exercise?.sessionExerciseId ?: return
        NextSetPlanner.otherExerciseId(session, current)?.let(logging::focusOn)
    }

    private suspend fun logSet(exercise: LiveExercise, set: LiveSet, weightKg: Double?, value: Int) {
        val session = uiState.value.session ?: return
        logging.log(session, exercise, set, weightKg, value)
        val left = NextSetPlanner.withCompleted(session, set.id).let { it.plannedSets - it.completedPlannedSets }
        val tail = if (left > 0) "Zostało ${Formatters.countLabel(left, "seria", "serie", "serii")}." else "To była ostatnia."
        _events.send(LiveEvent.SetCompleted(set.id, "Seria ${set.index + 1} zaliczona. $tail"))
    }

    fun onUndo(setId: Long) {
        launchSafely {
            workout.setCompleted(setId, false)
            rest.clear()
        }
    }

    fun onAddSet(exercise: LiveExercise) = launchSafely { workout.addSet(exercise.sessionExerciseId) }

    fun onWarmupChanged(done: Boolean) {
        val id = uiState.value.session?.id ?: return
        launchSafely { workout.setWarmupDone(id, done) }
    }

    fun onNoteSaved(exercise: LiveExercise, note: String) =
        launchSafely { workout.setNote(exercise.sessionExerciseId, note) }

    fun onLighter(exercise: LiveExercise) {
        launchSafely {
            workout.applyLighterLoad(exercise.sessionExerciseId)
            reloadInputs()
            _events.send(LiveEvent.Message("Ciężar zmniejszony o 10%."))
        }
    }

    fun onSwap(exercise: LiveExercise, newExerciseId: String, alsoInPlan: Boolean) {
        launchSafely {
            workout.swapExercise(exercise.sessionExerciseId, newExerciseId, alsoInPlan)
            reloadInputs()
            _events.send(
                LiveEvent.Message(if (alsoInPlan) "Zamienione, także w planie." else "Zamienione na dziś. Plan bez zmian."),
            )
        }
    }

    fun onRestAdjust(deltaSeconds: Int) = launchSafely { rest.adjust(deltaSeconds) }

    fun onRestSkip() = launchSafely { rest.clear() }

    /** Wywoływane przez UI, gdy odliczanie dobiegło końca. Czyści tylko "tę samą" przerwę. */
    fun onRestFinished(endsAtMillis: Long) {
        launchSafely {
            if (uiState.value.timer?.endsAtMillis == endsAtMillis) rest.clear()
        }
    }

    fun onFinish() {
        val session = uiState.value.session ?: return
        if (finishing.value) return
        finishing.value = true
        viewModelScope.launch {
            try {
                val id = workout.finish(session.id)
                rest.clear()
                logging.focusOn(null)
                _events.send(LiveEvent.Finished(id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                finishing.value = false
                _events.send(LiveEvent.Message("Nie udało się zakończyć treningu. Serie są zapisane, spróbuj ponownie."))
            }
        }
    }

    fun onDiscard() {
        val session = uiState.value.session ?: return
        finishing.value = true
        viewModelScope.launch {
            try {
                rest.clear()
                workout.discard(session.id)
                logging.focusOn(null)
                _events.send(LiveEvent.Discarded)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                finishing.value = false
                _events.send(LiveEvent.Message("Nie udało się odrzucić treningu."))
            }
        }
    }

    private fun launchSafely(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(LiveEvent.Message("Nie udało się zapisać. Spróbuj jeszcze raz."))
            }
        }
    }
}
