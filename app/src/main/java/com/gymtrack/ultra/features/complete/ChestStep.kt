package com.gymtrack.ultra.features.complete

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gymtrack.ultra.core.format.Formatters
import com.gymtrack.ultra.domain.progression.ChestTier
import com.gymtrack.ultra.domain.progression.IskraSkin
import com.gymtrack.ultra.domain.progression.SparkReward
import com.gymtrack.ultra.domain.progression.SparkState
import com.gymtrack.ultra.ui.components.ChestArt
import com.gymtrack.ultra.ui.components.ConfettiBurst
import com.gymtrack.ultra.ui.components.GhostButton
import com.gymtrack.ultra.ui.components.GradientProgressBar
import com.gymtrack.ultra.ui.components.Iskra
import com.gymtrack.ultra.ui.components.IskraMood
import com.gymtrack.ultra.ui.components.LocalIskraSkin
import com.gymtrack.ultra.ui.components.NeonButton
import com.gymtrack.ultra.ui.components.rememberGtHaptics
import com.gymtrack.ultra.ui.theme.GtColors
import com.gymtrack.ultra.ui.theme.LocalGtMotion
import kotlinx.coroutines.delay

private fun ChestTier.color(): Color = when (this) {
    ChestTier.COMMON -> GtColors.TextSoft
    ChestTier.GOOD -> GtColors.Lime
    ChestTier.RARE -> GtColors.Shield
    ChestTier.JACKPOT -> Color(0xFFFFD452)
}

/** Skrzynka po treningu: dotknięcie otwiera, w środku losowa liczba iskierek i czasem nowa Iskra. */
@Composable
internal fun ChestStep(reward: SparkReward, onEquip: (IskraSkin) -> Unit, onNext: () -> Unit) {
    val reduced = LocalGtMotion.current.reduced
    val haptics = rememberGtHaptics()
    var opened by rememberSaveable { mutableStateOf(false) }
    val lid = remember { Animatable(if (opened) 1f else 0f) }
    val shake = remember { Animatable(0f) }
    val color = reward.tier.color()
    val newSkin = reward.newSkins.lastOrNull()
    val state = SparkState(reward.after)

    LaunchedEffect(opened) {
        if (opened) {
            shake.snapTo(0f)
            if (reduced) lid.snapTo(1f) else lid.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow))
        } else if (!reduced) {
            while (true) {
                delay(1100)
                shake.animateTo(5f, tween(60))
                shake.animateTo(-5f, tween(90))
                shake.animateTo(3f, tween(80))
                shake.animateTo(0f, tween(80))
            }
        }
    }
    fun openChest() {
        if (opened) return
        opened = true
        haptics.celebrate()
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            if (opened && newSkin != null) {
                Iskra(mood = IskraMood.CHEER, size = 160.dp, skin = newSkin)
            } else {
                ChestArt(
                    size = 190.dp,
                    open = lid.value.coerceIn(0f, 1.15f),
                    glow = color,
                    modifier = Modifier
                        .graphicsLayer { rotationZ = shake.value }
                        .clickable(enabled = !opened, role = Role.Button, onClickLabel = "Otwórz skrzynkę", onClick = ::openChest),
                )
            }
            if (!opened) {
                Text("Skrzynka za trening", style = MaterialTheme.typography.headlineMedium, color = GtColors.TextPrimary)
            } else {
                Text(reward.tier.label, style = MaterialTheme.typography.titleMedium, color = color)
                Text(
                    "+${Formatters.countLabel(reward.amount, "iskierka", "iskierki", "iskierek")}",
                    style = MaterialTheme.typography.displaySmall,
                    color = GtColors.TextPrimary,
                    textAlign = TextAlign.Center,
                )
                if (newSkin != null) {
                    Text("Nowa Iskra: ${newSkin.label}", style = MaterialTheme.typography.titleLarge, color = GtColors.Lime)
                    if (LocalIskraSkin.current != newSkin) {
                        GhostButton("Załóż", onClick = { onEquip(newSkin) }, accent = true, modifier = Modifier.fillMaxWidth())
                    }
                }
                state.next?.let { next ->
                    GradientProgressBar(progress = state.fraction, modifier = Modifier.fillMaxWidth())
                    Text(
                        "${next.label} Iskra za ${Formatters.countLabel(state.missing, "iskierkę", "iskierki", "iskierek")}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = GtColors.TextSecondary,
                    )
                }
            }
            NeonButton(
                text = if (opened) "DALEJ" else "OTWÓRZ",
                onClick = { if (opened) onNext() else openChest() },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (opened && (newSkin != null || reward.tier.ordinal >= ChestTier.RARE.ordinal)) {
            ConfettiBurst(Modifier.fillMaxSize(), seed = reward.after)
        }
    }
}
