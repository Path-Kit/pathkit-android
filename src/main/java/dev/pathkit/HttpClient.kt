// Minimal HttpURLConnection-based JSON client. No OkHttp dependency so the
// SDK has zero transitive bloat beyond kotlin-stdlib + coroutines.

package dev.pathkit

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

internal class HttpClient(
    private val apiKey: String,
    private val baseUrl: String
) {
    suspend fun post(path: String, body: Map<String, Any>): JSONObject =
        request("POST", path, body)

    suspend fun get(path: String): JSONObject = request("GET", path, null)

    private suspend fun request(method: String, path: String, body: Map<String, Any>?): JSONObject =
        withContext(Dispatchers.IO) {
            val url = URL(baseUrl.trimEnd('/') + "/" + path.trimStart('/'))
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "pathkit-android/0.1.0")
                connectTimeout = 10_000
                readTimeout = 15_000
                instanceFollowRedirects = false
                if (body != null && method != "GET") {
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                    val payload = toJson(body).toString()
                    setFixedLengthStreamingMode(payload.toByteArray(Charsets.UTF_8).size)
                    OutputStreamWriter(outputStream, Charsets.UTF_8).use { it.write(payload) }
                }
            }
            val status = conn.responseCode
            val stream = if (status in 200..399) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (status >= 400) {
                val errJson = runCatching { JSONObject(text) }.getOrNull()
                val errObj = errJson?.optJSONObject("error")
                throw PathKitException(
                    message = errObj?.optString("message", "HTTP $status") ?: "HTTP $status",
                    status = status,
                    errorCode = errObj?.optString("code")
                )
            }
            if (text.isEmpty()) JSONObject() else JSONObject(text)
        }

    /** Turn a nested Kotlin Map/List into an org.json structure. */
    private fun toJson(value: Any?): Any = when (value) {
        null -> JSONObject.NULL
        is Map<*, *> -> JSONObject().also { obj ->
            for ((k, v) in value) if (k != null) obj.put(k.toString(), toJson(v))
        }
        is Iterable<*> -> JSONArray().also { arr ->
            for (item in value) arr.put(toJson(item))
        }
        is Number, is Boolean, is String -> value
        else -> value.toString()
    }
}
