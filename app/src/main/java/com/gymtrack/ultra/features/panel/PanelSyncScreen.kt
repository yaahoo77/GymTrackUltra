package com.gymtrack.ultra.features.panel

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import com.gymtrack.ultra.core.panel.PanelStatus
import com.gymtrack.ultra.ui.components.FieldKind
import com.gymtrack.ultra.ui.components.GhostButton
import com.gymtrack.ultra.ui.components.GtCard
import com.gymtrack.ultra.ui.components.GtIcons
import com.gymtrack.ultra.ui.components.GtTextField
import com.gymtrack.ultra.ui.components.IconSquareButton
import com.gymtrack.ultra.ui.components.NeonButton
import com.gymtrack.ultra.ui.components.SectionLabel
import com.gymtrack.ultra.ui.theme.GtColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** „Połącz z Panelem”: adres serwera + token urządzenia, „Wyślij teraz”, stan ostatniej wysyłki. */
@Composable
fun PanelSyncScreen(
    onBack: () -> Unit,
    viewModel: PanelSyncViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var url by rememberSaveable { mutableStateOf("") }
    var token by rememberSaveable { mutableStateOf("") }
    var prefilled by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.isLoading) {
        if (!state.isLoading && !prefilled) {
            url = state.status.baseUrl.orEmpty()
            prefilled = true
        }
    }
    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            if (message.startsWith("Zapisano") || message.startsWith("Odłączono")) token = ""
            if (message.startsWith("Odłączono")) url = ""
            snackbar.showSnackbar(message)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IconSquareButton(icon = GtIcons.ChevronLeft, contentDescription = "Wróć", onClick = onBack)
                    Column {
                        Text("Połącz z Panelem", style = MaterialTheme.typography.headlineSmall, color = GtColors.TextPrimary)
                        Text(
                            "Podsumowanie treningów na Twoim osobistym dashboardzie.",
                            style = MaterialTheme.typography.bodySmall,
                            color = GtColors.TextSecondary,
                        )
                    }
                }
            }
            item(key = "status") { StatusCard(state) }
            item(key = "form") {
                GtCard(verticalSpacing = 10.dp) {
                    SectionLabel("Połączenie")
                    Text(
                        "W Panelu: Centrum integracji → GymTrackUltra → Połącz. Skopiuj adres i token urządzenia. " +
                            "Telefon musi być w Twojej sieci Tailscale.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GtColors.TextSecondary,
                    )
                    GtTextField(
                        value = url,
                        onValueChange = { url = it },
                        placeholder = "https://panel.twoja-siec.ts.net",
                        label = "Adres Panelu",
                        kind = FieldKind.URL,
                        maxLength = 300,
                        imeAction = ImeAction.Next,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    GtTextField(
                        value = token,
                        onValueChange = { token = it },
                        placeholder = if (state.status.hasToken) "Token zapisany (zostaw puste)" else "Token urządzenia (pk_…)",
                        label = "Token urządzenia",
                        kind = FieldKind.SECRET,
                        maxLength = 300,
                        onDone = { viewModel.save(url, token) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    NeonButton(
                        text = if (state.status.isConfigured) "ZAPISZ I WYŚLIJ" else "POŁĄCZ",
                        onClick = { viewModel.save(url, token) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (state.status.isConfigured) {
                        GhostButton(
                            text = "Wyślij teraz",
                            onClick = viewModel::sendNow,
                            leadingIcon = GtIcons.ArrowUp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            "Odłącz",
                            style = MaterialTheme.typography.labelLarge,
                            color = GtColors.Error,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button, onClick = viewModel::disconnect)
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                        )
                    }
                }
            }
            item(key = "what") {
                GtCard(verticalSpacing = 6.dp) {
                    SectionLabel("Co trafia do Panelu")
                    Text(
                        "Seria, treningi w tym tygodniu, poziom i ranga, ostatni trening (nazwa, czas, objętość), następny trening i białko dziś. " +
                            "Historii serii, wagi ani dziennika białka Panel nie dostaje.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = GtColors.TextSoft,
                    )
                    Text(
                        "Wysyłka idzie sama po każdym treningu (i chwilę po wpisie białka), tylko gdy jest sieć. " +
                            "Bez połączenia aplikacja działa jak zawsze. Token jest zaszyfrowany kluczem z Android Keystore " +
                            "i nie trafia do kopii zapasowej.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GtColors.TextSecondary,
                    )
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
}

@Composable
private fun StatusCard(state: PanelSyncUiState) {
    val s = state.status
    val (title, detail, ok) = statusText(s, state.work)
    GtCard(modifier = Modifier.fillMaxWidth(), highlighted = ok == true, verticalSpacing = 4.dp) {
        SectionLabel("Stan", color = if (ok == false) GtColors.Error else GtColors.TextSecondary)
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = when (ok) {
                true -> GtColors.Lime
                false -> GtColors.Error
                null -> GtColors.TextPrimary
            },
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = GtColors.TextSecondary)
    }
}

private val TIME = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.forLanguageTag("pl-PL"))

private fun fmt(millis: Long): String = TIME.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

/** (tytuł, szczegóły, true = dobrze / false = problem / null = neutralnie) */
internal fun statusText(s: PanelStatus, work: WorkInfo.State?): Triple<String, String?, Boolean?> {
    if (!s.isConfigured) return Triple("Niepołączony", "Aplikacja działa w pełni offline. Połączenie jest opcjonalne.", null)
    val host = s.baseUrl?.removePrefix("https://")
    return when {
        work == WorkInfo.State.RUNNING -> Triple("Wysyłanie…", host, null)
        work == WorkInfo.State.ENQUEUED && s.lastResult != "ok" -> Triple("Czeka na sieć", "Wyślemy, gdy telefon będzie online.", null)
        s.lastResult == "ok" -> Triple("Połączony", "Ostatnio wysłano ${s.lastSuccessAt?.let(::fmt) ?: "—"} · $host", true)
        s.lastResult == "rejected" || s.lastResult == "failed" ->
            Triple("Nie udało się wysłać", listOfNotNull(s.lastMessage, s.lastAttemptAt?.let { "Próba: ${fmt(it)}" }).joinToString("\n"), false)
        else -> Triple("Połączony", "Jeszcze nic nie wysłano · $host", null)
    }
}
