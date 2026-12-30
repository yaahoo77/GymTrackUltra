package com.gymtrack.ultra.features.live

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gymtrack.ultra.core.format.Formatters
import com.gymtrack.ultra.domain.plan.NextSet
import com.gymtrack.ultra.domain.progression.LoadProgression
import com.gymtrack.ultra.ui.components.GhostButton
import com.gymtrack.ultra.ui.components.NeonButton
import com.gymtrack.ultra.ui.components.rememberGtHaptics
import com.gymtrack.ultra.ui.theme.GtColors
import kotlinx.coroutines.delay

/** Czas na zajęcie pozycji po starcie stopera. */
private const val LEAD_IN_MS = 3_000L

/**
 * Pasek na dole treningu: zawsze pokazuje, która seria jest teraz, i zapisuje ją jednym dotknięciem.
 * Ciężar i powtórzenia zmienia się przyciskami − / +, bez klawiatury.
 */
@Composable
internal fun QuickLogBar(
    next: NextSet?,
    hasOther: Boolean,
    onLog: (NextSet, Double?, Int) -> Unit,
    onOther: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
            .background(GtColors.Surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (next == null) {
            Text("Wszystkie serie zrobione", style = MaterialTheme.typography.titleMedium, color = GtColors.TextPrimary)
            NeonButton("ZAKOŃCZ TRENING", onClick = onFinish, modifier = Modifier.fillMaxWidth())
        } else {
            NextSetHeader(next, hasOther, onOther)
            if (next.isTimed) TimedControls(next, onLog) else RepsControls(next, onLog)
        }
    }
}

@Composable
private fun NextSetHeader(next: NextSet, hasOther: Boolean, onOther: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                next.exercise.exercise.namePl,
                style = MaterialTheme.typography.titleSmall,
                color = GtColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                next.exercise.sets.forEach { set ->
                    val current = set.id == next.set.id
                    Box(
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (set.completed) GtColors.Lime else GtColors.Elevated)
                            .border(1.dp, if (current || set.completed) GtColors.Lime else GtColors.OutlineStrong, CircleShape),
                    )
                }
                Text(
                    Formatters.capitalize(next.setLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = GtColors.TextSecondary,
                )
            }
        }
        if (hasOther) {
            Text(
                "Inne ćwiczenie",
                style = MaterialTheme.typography.titleSmall,
                color = GtColors.TextSoft,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(GtColors.Elevated)
                    .clickable(role = Role.Button, onClick = onOther)
                    .padding(horizontal = 12.dp, vertical = 14.dp),
            )
        }
    }
}

@Composable
private fun RepsControls(next: NextSet, onLog: (NextSet, Double?, Int) -> Unit) {
    val haptics = rememberGtHaptics()
    var weight by remember(next.set.id, next.weightKg) { mutableStateOf(next.weightKg) }
    var reps by remember(next.set.id, next.value) { mutableStateOf(next.value) }
    val step = LoadProgression.stepFor(next.exercise.exercise.id)

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stepper(
            value = weight?.let(Formatters::weightNumber) ?: "—",
            unit = "kg",
            description = "ciężar",
            onMinus = {
                haptics.tick()
                weight = weight?.minus(step)?.takeIf { it > 0.0 }
            },
            onPlus = {
                haptics.tick()
                weight = ((weight ?: 0.0) + step).coerceAtMost(999.0)
            },
            modifier = Modifier.weight(1f),
        )
        Stepper(
            value = "$reps",
            unit = "powt.",
            description = "powtórzenia",
            onMinus = {
                haptics.tick()
                reps = (reps - 1).coerceAtLeast(1)
            },
            onPlus = {
                haptics.tick()
                reps = (reps + 1).coerceAtMost(999)
            },
            modifier = Modifier.weight(1f),
        )
    }
    NeonButton(
        text = "ZALICZ SERIĘ",
        onClick = {
            haptics.success()
            onLog(next, weight, reps)
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Ćwiczenie na czas: stoper z 3 sekundami na zajęcie pozycji, sygnał na dolnej i górnej granicy celu. */
@Composable
private fun TimedControls(next: NextSet, onLog: (NextSet, Double?, Int) -> Unit) {
    val haptics = rememberGtHaptics()
    var seconds by remember(next.set.id, next.value) { mutableStateOf(next.value) }
    // Znacznik czasu zamiast licznika: obrót ekranu ani wyjście z aplikacji nie zerują stopera. 0 = nie działa.
    var startsAt by rememberSaveable(next.set.id) { mutableStateOf(0L) }
    val running = startsAt > 0L
    val now by produceState(System.currentTimeMillis(), startsAt) {
        while (startsAt > 0L) {
            value = System.currentTimeMillis()
            delay(100)
        }
    }
    val view = LocalView.current
    DisposableEffect(running) {
        view.keepScreenOn = running
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(startsAt) {
        if (startsAt == 0L) return@LaunchedEffect
        suspend fun at(timeMillis: Long, signal: () -> Unit) {
            val wait = timeMillis - System.currentTimeMillis()
            if (wait > 0) {
                delay(wait)
                signal()
            }
        }
        at(startsAt) { haptics.success() }
        at(startsAt + next.exercise.targetMin * 1000L) { haptics.success() }
        at(startsAt + next.exercise.targetMax * 1000L) { haptics.restDone() }
    }

    if (running) {
        val elapsedMs = now - startsAt
        val target = "${next.exercise.targetMin}–${next.exercise.targetMax} s"
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (elapsedMs < 0) "${(-elapsedMs + 999) / 1000}" else Formatters.clock(elapsedMs / 1000),
                style = MaterialTheme.typography.displayMedium,
                color = if (elapsedMs >= next.exercise.targetMin * 1000L) GtColors.Lime else GtColors.TextPrimary,
            )
            Text(
                if (elapsedMs < 0) "Zajmij pozycję" else "Cel: $target",
                style = MaterialTheme.typography.bodySmall,
                color = GtColors.TextSecondary,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("Anuluj", onClick = { startsAt = 0L }, modifier = Modifier.weight(1f), height = 56.dp)
            NeonButton(
                text = "STOP",
                onClick = {
                    val done = ((System.currentTimeMillis() - startsAt) / 1000).toInt()
                    startsAt = 0L
                    if (done >= 1) {
                        haptics.success()
                        onLog(next, next.weightKg, done.coerceAtMost(999))
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
    } else {
        Stepper(
            value = "$seconds",
            unit = "s",
            description = "czas",
            onMinus = {
                haptics.tick()
                seconds = (seconds - 5).coerceAtLeast(5)
            },
            onPlus = {
                haptics.tick()
                seconds = (seconds + 5).coerceAtMost(995)
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton(
                "Zalicz $seconds s",
                onClick = {
                    haptics.success()
                    onLog(next, next.weightKg, seconds)
                },
                modifier = Modifier.weight(1f),
                height = 56.dp,
            )
            NeonButton(
                text = "STOPER",
                onClick = {
                    haptics.tick()
                    startsAt = System.currentTimeMillis() + LEAD_IN_MS
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun Stepper(
    value: String,
    unit: String,
    description: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(GtColors.Elevated),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepButton("−", "Mniej: $description", onMinus)
        Column(
            Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = GtColors.TextPrimary, maxLines = 1)
            Text(unit, style = MaterialTheme.typography.bodySmall, color = GtColors.TextSecondary)
        }
        StepButton("+", "Więcej: $description", onPlus)
    }
}

@Composable
private fun StepButton(symbol: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(52.dp, 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, style = MaterialTheme.typography.headlineSmall, color = GtColors.Lime, textAlign = TextAlign.Center)
    }
}
