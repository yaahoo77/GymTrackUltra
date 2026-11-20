package com.gymtrack.ultra.core.panel

import java.net.URI

/**
 * Adres Panelu wpisany przez użytkownika. Przyjmujemy zarówno sam adres
 * (`https://panel.xyz.ts.net`), jak i pełny adres wysyłki skopiowany z Panelu
 * (`…/api/ingest/gymtrack`). Tylko https — token urządzenia nie może iść otwartym tekstem.
 */
object PanelUrl {

    private const val INGEST_PATH = "/api/ingest/gymtrack"

    /** Zwraca znormalizowany adres bazowy (bez końcowego „/”) albo null, gdy adres jest niepoprawny. */
    fun normalize(input: String): String? {
        var text = input.trim()
        if (text.isEmpty() || text.length > 300 || text.any { it.isWhitespace() }) return null
        if (!text.contains("://")) text = "https://$text"
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        val host = uri.host ?: return null
        if (host.isBlank() || uri.rawQuery != null || uri.rawFragment != null || uri.rawUserInfo != null) return null
        var path = (uri.rawPath ?: "").trimEnd('/')
        if (path.endsWith(INGEST_PATH)) path = path.removeSuffix(INGEST_PATH)
        val port = if (uri.port in 1..65535 && uri.port != 443) ":${uri.port}" else ""
        return "https://${host.lowercase()}$port${path.trimEnd('/')}"
    }

    fun ingestUrl(base: String): String = base.trimEnd('/') + INGEST_PATH
}

/** Token urządzenia z Panelu: `pk_gymtrack_…`. Sprawdzamy tylko format, nie zgadujemy. */
object PanelToken {
    private val PATTERN = Regex("^pk_[A-Za-z0-9_\\-]{16,200}$")
    fun normalize(input: String): String? = input.trim().takeIf { PATTERN.matches(it) }
}

/** Wynik jednej wysyłki. */
sealed interface PanelSendResult {
    data object Ok : PanelSendResult

    /** Panel odpowiedział błędem (np. 401 zły token, 422 dane). [retry] = warto spróbować później. */
    data class Rejected(val code: Int, val message: String, val retry: Boolean) : PanelSendResult

    /** Brak połączenia, przekroczony czas itd. — WorkManager spróbuje ponownie. */
    data class Failed(val message: String) : PanelSendResult
}

/** Stan połączenia pokazywany w aplikacji (token nigdy nie jest tu ujawniany). */
data class PanelStatus(
    val baseUrl: String? = null,
    val hasToken: Boolean = false,
    val lastAttemptAt: Long? = null,
    val lastSuccessAt: Long? = null,
    /** "ok" | "rejected" | "failed" */
    val lastResult: String? = null,
    val lastMessage: String? = null,
) {
    val isConfigured: Boolean get() = baseUrl != null && hasToken
}

/** Komunikat dla człowieka po polsku. */
internal fun PanelSendResult.describe(): String = when (this) {
    PanelSendResult.Ok -> "Wysłano"
    is PanelSendResult.Rejected -> when (code) {
        401 -> "Panel nie przyjął tokenu. Połącz urządzenie ponownie w Panelu i wklej nowy token."
        404 -> "Pod tym adresem nie ma Panelu."
        422 -> "Panel odrzucił dane ($message)."
        429 -> "Panel prosi o chwilę przerwy. Spróbujemy później."
        else -> "Panel odpowiedział błędem $code."
    }
    is PanelSendResult.Failed -> "Brak połączenia z Panelem ($message). Spróbujemy ponownie, gdy będzie sieć."
}
