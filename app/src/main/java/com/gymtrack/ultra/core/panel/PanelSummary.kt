package com.gymtrack.ultra.core.panel

import com.gymtrack.ultra.domain.model.LoggedSet
import com.gymtrack.ultra.domain.model.PlanDay
import com.gymtrack.ultra.domain.model.ProgressSnapshot
import com.gymtrack.ultra.domain.model.UserSettings
import com.gymtrack.ultra.domain.nutrition.FoodEntry
import com.gymtrack.ultra.features.home.HomeStateFactory
import com.gymtrack.ultra.features.nutrition.ProteinStateFactory
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import com.gymtrack.ultra.core.format.Formatters
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/**
 * Krótkie podsumowanie dla Panelu właściciela (osobisty dashboard, `fitness.summary`).
 * Kształt i limity dokładnie jak w Panelu (`server/src/sources.ts` → `fitnessSummary`):
 * nieznane pola Panel odrzuca, więc wysyłamy tylko te poniżej.
 */
data class PanelSummary(
    val streak: Int,
    val workoutsThisWeek: Int,
    /** 1–14 albo brak. */
    val weeklyTarget: Int?,
    val level: Int,
    /** 0–1. */
    val levelProgress: Double?,
    /** Do 40 znaków. */
    val rank: String?,
    val lastWorkout: PanelLastWorkout?,
    /** Do 80 znaków. */
    val nextWorkout: String?,
    val protein: PanelProtein?,
    val updatedAt: Instant,
)

data class PanelLastWorkout(val name: String, val at: Instant, val durationMin: Int?, val volumeKg: Double?)

data class PanelProtein(val eatenG: Int, val goalG: Int)

/** Czysta funkcja: te same dane i ta sama logika co ekran Start i widżet → podsumowanie. */
internal object PanelSummaryBuilder {

    fun build(
        plan: List<PlanDay>,
        progress: ProgressSnapshot,
        settings: UserSettings,
        foodToday: List<FoodEntry>,
        loggedSets: List<LoggedSet>,
        now: Instant,
        zone: ZoneId,
    ): PanelSummary {
        val home = HomeStateFactory.build(plan, progress, settings, now, zone)
        val today = now.atZone(zone).toLocalDate()

        val last = progress.completedSessions.firstOrNull()
        val lastWorkout = last?.let { s ->
            val name = s.title.trim().ifBlank { "Trening" }
            val minutes = (s.durationMillis / 60_000L).toInt().takeIf { s.endedAt != null && it > 0 }
            val volume = loggedSets.filter { it.sessionId == s.id }.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }
            PanelLastWorkout(
                name = name.take(MAX_NAME),
                at = (s.endedAt ?: s.startedAt).truncatedTo(ChronoUnit.SECONDS),
                durationMin = minutes?.coerceIn(0, 1440),
                volumeKg = volume.takeIf { it > 0.0 }?.let { (it * 10).roundToInt() / 10.0 }?.coerceIn(0.0, 1_000_000.0),
            )
        }

        val next = home.today?.let { card ->
            when {
                // Dzisiejszy zrobiony — pokazujemy najbliższy kolejny dzień planu.
                card.isToday && card.doneToday -> nextAfterToday(plan, today)
                card.isToday -> "${card.title} (dziś)"
                else -> "${card.title}, ${card.whenText.replaceFirstChar { it.lowercase() }}"
            }
        }?.trim()?.take(MAX_NAME)?.ifBlank { null }

        val proteinCard = ProteinStateFactory.card(settings, foodToday, today)
        val protein = proteinCard?.target?.takeIf { it >= 1 }?.let { goal ->
            PanelProtein(eatenG = proteinCard.eaten.coerceIn(0, 2000), goalG = goal.coerceIn(1, 2000))
        }

        val level = progress.level
        return PanelSummary(
            streak = home.streak.current.coerceIn(0, 100_000),
            workoutsThisWeek = home.weeklyDone.coerceIn(0, 100),
            weeklyTarget = home.weeklyTarget.takeIf { it in 1..14 },
            level = level.level.coerceIn(0, 100_000),
            levelProgress = level.fraction.toDouble().coerceIn(0.0, 1.0).let { (it * 1000).roundToInt() / 1000.0 },
            rank = level.rank.label.trim().take(MAX_RANK).ifBlank { null },
            lastWorkout = lastWorkout,
            nextWorkout = next,
            protein = protein,
            updatedAt = now.truncatedTo(ChronoUnit.SECONDS),
        )
    }

    private fun nextAfterToday(plan: List<PlanDay>, today: LocalDate): String? {
        for (offset in 1..7) {
            val date = today.plusDays(offset.toLong())
            val day = plan.firstOrNull { it.dayOfWeek == date.dayOfWeek } ?: continue
            val whenText = if (offset == 1) "jutro" else Formatters.onDay(date.dayOfWeek)
            return "${day.title}, $whenText"
        }
        return null
    }

    private const val MAX_NAME = 80
    private const val MAX_RANK = 40
}

/** JSON dokładnie w kształcie `fitness.summary`; pola puste pomijamy. */
internal object PanelJson {

    fun toJson(s: PanelSummary): JsonObject = buildJsonObject {
        put("streak", s.streak)
        put("workoutsThisWeek", s.workoutsThisWeek)
        s.weeklyTarget?.let { put("weeklyTarget", it) }
        put("level", s.level)
        s.levelProgress?.let { put("levelProgress", it) }
        s.rank?.let { put("rank", it) }
        s.lastWorkout?.let { w ->
            putJsonObject("lastWorkout") {
                put("name", w.name)
                put("at", w.at.toString())
                w.durationMin?.let { put("durationMin", it) }
                w.volumeKg?.let { put("volumeKg", it) }
            }
        }
        s.nextWorkout?.let { put("nextWorkout", it) }
        s.protein?.let { p ->
            putJsonObject("protein") {
                put("eatenG", p.eatenG)
                put("goalG", p.goalG)
            }
        }
        put("updatedAt", s.updatedAt.toString())
    }

    fun encode(s: PanelSummary): String = toJson(s).toString()
}
