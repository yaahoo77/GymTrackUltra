package com.gymtrack.ultra.core.panel

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject

/** Wysyła podsumowanie do Panelu: POST {adres}/api/ingest/gymtrack z tokenem urządzenia. */
interface PanelClient {
    suspend fun send(baseUrl: String, token: String, json: String): PanelSendResult
}

class HttpPanelClient @Inject constructor() : PanelClient {

    override suspend fun send(baseUrl: String, token: String, json: String): PanelSendResult = withContext(Dispatchers.IO) {
        val connection = try {
            URL(PanelUrl.ingestUrl(baseUrl)).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            return@withContext PanelSendResult.Failed(e.javaClass.simpleName)
        }
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.instanceFollowRedirects = false // token nie może polecieć pod inny adres
            connection.useCaches = false
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Authorization", "Bearer $token")
            val body = json.toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }
            val code = connection.responseCode
            if (code in 200..299) {
                PanelSendResult.Ok
            } else {
                val text = runCatching {
                    connection.errorStream?.use { it.readNBytesCompat(4096) }?.toString(Charsets.UTF_8)
                }.getOrNull()
                PanelSendResult.Rejected(code, errorMessage(text), retry = code == 429 || code >= 500)
            }
        } catch (e: IOException) {
            PanelSendResult.Failed(e.javaClass.simpleName)
        } finally {
            connection.disconnect()
        }
    }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (out.size() < limit) {
            val n = read(buf, 0, minOf(buf.size, limit - out.size()))
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private companion object {
        const val TIMEOUT_MS = 15_000
    }
}

/** Panel odpowiada {"error": "…"}; bierzemy sam komunikat, krótko. */
internal fun errorMessage(body: String?): String {
    if (body.isNullOrBlank()) return "brak opisu"
    val parsed = runCatching { Json.parseToJsonElement(body).jsonObject["error"]?.jsonPrimitive?.content }.getOrNull()
    return (parsed ?: body).trim().take(160)
}
