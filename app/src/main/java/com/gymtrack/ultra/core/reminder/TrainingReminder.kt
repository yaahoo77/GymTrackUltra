package com.gymtrack.ultra.core.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gymtrack.ultra.core.service.WorkoutNotifications
import com.gymtrack.ultra.core.time.TimeProvider
import com.gymtrack.ultra.core.time.WeekMath
import com.gymtrack.ultra.domain.plan.ReminderPlanner
import com.gymtrack.ultra.domain.repository.PlanRepository
import com.gymtrack.ultra.domain.repository.ProgressRepository
import com.gymtrack.ultra.domain.repository.SettingsRepository
import com.gymtrack.ultra.domain.repository.WorkoutRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@EntryPoint
@InstallIn(SingletonComponent::class)
interface TrainingReminderEntryPoint {
    fun plan(): PlanRepository
    fun progress(): ProgressRepository
    fun settings(): SettingsRepository
    fun workout(): WorkoutRepository
    fun time(): TimeProvider
}

/** Raz dziennie o wybranej godzinie: jedno powiadomienie, tylko gdy dziś jest trening i jeszcze go nie było. */
class TrainingReminderWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val entry = EntryPointAccessors.fromApplication(applicationContext, TrainingReminderEntryPoint::class.java)
        val settings = entry.settings().settings.first()
        if (!settings.trainingReminder) return Result.success()

        val time = entry.time()
        val now = time.now().atZone(time.zone())
        // System potrafi opóźnić zadanie (telefon wyłączony, oszczędzanie baterii). Późno w nocy już nie budzimy.
        if (now.hour !in settings.reminderHour..(settings.reminderHour + MAX_DELAY_HOURS)) return Result.success()

        val today = now.toLocalDate()
        val trained = entry.progress().observeProgress().first().completedSessions
            .any { WeekMath.localDate(it.startedAt, time.zone()) == today }
        val active = entry.workout().observeActiveSession().first() != null
        ReminderPlanner.dayToRemind(entry.plan().observePlan().first(), today, trained, active)?.let { day ->
            WorkoutNotifications.postReminder(applicationContext, day.title, day.estimatedMinutes)
        }
        return Result.success()
    }

    private companion object {
        const val MAX_DELAY_HOURS = 3
    }
}

@Singleton
class TrainingReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val time: TimeProvider,
) {
    /** Wołane po zmianie ustawień i przy starcie aplikacji (wyrównuje godzinę po zmianie czasu lub strefy). */
    fun apply(enabled: Boolean, hour: Int) {
        runCatching {
            val manager = WorkManager.getInstance(context)
            if (!enabled) {
                manager.cancelUniqueWork(WORK_NAME)
                return
            }
            val delay = ReminderPlanner.delayUntil(time.now().atZone(time.zone()), hour)
            val request = PeriodicWorkRequestBuilder<TrainingReminderWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
                .build()
            manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
        }
    }

    private companion object {
        const val WORK_NAME = "training-reminder"
    }
}
