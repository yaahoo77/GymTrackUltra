package com.gymtrack.ultra.core.panel

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gymtrack.ultra.core.time.TimeProvider
import com.gymtrack.ultra.domain.repository.NutritionRepository
import com.gymtrack.ultra.domain.repository.PlanRepository
import com.gymtrack.ultra.domain.repository.ProgressRepository
import com.gymtrack.ultra.domain.repository.SettingsRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Dostęp do repozytoriów z workera (tworzy go WorkManager, nie Hilt). */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface PanelSyncEntryPoint {
    fun plan(): PlanRepository
    fun progress(): ProgressRepository
    fun settings(): SettingsRepository
    fun nutrition(): NutritionRepository
    fun time(): TimeProvider
    fun panelStore(): PanelStore
    fun panelClient(): PanelClient
}

/**
 * Wysyła podsumowanie do Panelu. Działa tylko z siecią (ograniczenie WorkManagera), ponawia z odstępem
 * przy braku połączenia; zły token albo odrzucone dane kończą próby (bez sensu ponawiać).
 */
class PanelSyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val entry = EntryPointAccessors.fromApplication(applicationContext, PanelSyncEntryPoint::class.java)
        val store = entry.panelStore()
        val (baseUrl, token) = store.credentials() ?: return Result.success() // niepołączony: nic do roboty

        val time = entry.time()
        val summary = PanelSummaryBuilder.build(
            plan = entry.plan().observePlan().first(),
            progress = entry.progress().observeProgress().first(),
            settings = entry.settings().settings.first(),
            foodToday = entry.nutrition().observeEntries(1).first(),
            loggedSets = entry.progress().observeLoggedSets().first(),
            now = time.now(),
            zone = time.zone(),
        )
        val result = entry.panelClient().send(baseUrl, token, PanelJson.encode(summary))
        store.record(result, System.currentTimeMillis())
        return when (result) {
            PanelSendResult.Ok -> Result.success()
            is PanelSendResult.Rejected -> if (result.retry && runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
            is PanelSendResult.Failed -> if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 8
    }
}

/** Kiedy wysłać: zaraz po treningu, chwilę po zmianie w dzienniku białka, albo na żądanie. */
@Singleton
class PanelSyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: PanelStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Po zakończonym treningu. Bez połączenia z Panelem nic się nie dzieje — aplikacja działa offline. */
    fun afterWorkout() = schedule(delaySeconds = 0)

    /** Po wpisie białka: z opóźnieniem, kolejne wpisy przesuwają wysyłkę (jedna zamiast wielu). */
    fun afterMeal() = schedule(delaySeconds = 120)

    fun sendNow() = schedule(delaySeconds = 0, checkConfigured = false)

    fun cancel() {
        runCatching { WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME) }
    }

    /** Stan zadania dla ekranu połączenia: czeka na sieć / wysyła / nic. */
    fun observeState(): Flow<WorkInfo.State?> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(WORK_NAME).map { infos -> infos.lastOrNull()?.state }

    private fun schedule(delaySeconds: Long, checkConfigured: Boolean = true) {
        scope.launch {
            runCatching {
                if (checkConfigured && !store.isConfigured()) return@runCatching
                val request = OneTimeWorkRequestBuilder<PanelSyncWorker>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
            }
        }
    }

    private companion object {
        const val WORK_NAME = "panel-sync"
    }
}
