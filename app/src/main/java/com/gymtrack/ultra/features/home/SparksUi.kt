package com.gymtrack.ultra.features.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gymtrack.ultra.core.format.Formatters
import com.gymtrack.ultra.domain.progression.IskraSkin
import com.gymtrack.ultra.domain.progression.SparkState
import com.gymtrack.ultra.ui.components.ChestArt
import com.gymtrack.ultra.ui.components.GradientProgressBar
import com.gymtrack.ultra.ui.components.GtCard
import com.gymtrack.ultra.ui.components.Iskra
import com.gymtrack.ultra.ui.components.IskraMood
import com.gymtrack.ultra.ui.components.LocalIskraSkin
import com.gymtrack.ultra.ui.theme.GtColors

/** Karta na Starcie: skrzynka za następny trening i postęp do nowej Iskry. */
@Composable
internal fun SparksCard(state: HomeUiState, onClick: () -> Unit) {
    val sparks = state.sparks
    val trained = state.streak.trainedToday
    GtCard(onClick = onClick, onClickLabel = "Otwórz kolekcję Iskier", verticalSpacing = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            ChestArt(size = 52.dp, open = if (trained) 1f else 0f)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (trained) "Dzisiejsza skrzynka odebrana" else "Skrzynka za trening",
                    style = MaterialTheme.typography.titleMedium,
                    color = GtColors.TextPrimary,
                )
                Text(
                    sparks.next?.let {
                        "${it.label} Iskra za ${Formatters.countLabel(sparks.missing, "iskierkę", "iskierki", "iskierek")}"
                    } ?: "Masz wszystkie Iskry",
                    style = MaterialTheme.typography.bodySmall,
                    color = GtColors.TextSecondary,
                )
            }
        }
        GradientProgressBar(progress = sparks.fraction, height = 6.dp)
    }
}

/** Kolekcja: odblokowane Iskry zakłada się dotknięciem, zablokowane pokazują, ile brakuje. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SparksSheet(sparks: SparkState, onEquip: (IskraSkin) -> Unit, onDismiss: () -> Unit) {
    val selected = LocalIskraSkin.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = GtColors.Surface,
        contentColor = GtColors.TextPrimary,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Twoje Iskry", style = MaterialTheme.typography.headlineSmall, color = GtColors.TextPrimary)
            Text(
                "Masz ${Formatters.countLabel(sparks.total, "iskierkę", "iskierki", "iskierek")}. " +
                    "Po każdym treningu dostajesz skrzynkę (jedną dziennie), a w niej 2, 4, 7 albo 15.",
                style = MaterialTheme.typography.bodyMedium,
                color = GtColors.TextSecondary,
            )
            IskraSkin.entries.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { skin ->
                        SkinTile(
                            skin = skin,
                            unlocked = sparks.isUnlocked(skin),
                            selected = skin == selected,
                            missing = skin.sparks - sparks.total,
                            onClick = { onEquip(skin) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun SkinTile(
    skin: IskraSkin,
    unlocked: Boolean,
    selected: Boolean,
    missing: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier
            .clip(shape)
            .background(if (selected) GtColors.LimeDim else GtColors.Elevated)
            .border(1.dp, if (selected) GtColors.Lime else GtColors.Outline, shape)
            .clickable(enabled = unlocked, role = Role.RadioButton, onClickLabel = "Załóż: ${skin.label}", onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Iskra(
            mood = if (unlocked) IskraMood.HAPPY else IskraMood.SLEEPY,
            size = 56.dp,
            skin = skin,
            modifier = Modifier.graphicsLayer { alpha = if (unlocked) 1f else 0.3f },
        )
        Text(skin.label, style = MaterialTheme.typography.titleSmall, color = GtColors.TextPrimary, maxLines = 1)
        Text(
            when {
                selected -> "założona"
                unlocked -> "załóż"
                else -> "brakuje $missing"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) GtColors.Lime else GtColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
    }
}
