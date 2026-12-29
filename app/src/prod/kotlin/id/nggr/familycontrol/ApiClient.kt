package id.nggr.familycontrol

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** The server refused a request. [code] is one of the fixed names in `service.js`. */
class ApiException(val code: String) : IOException(code)

/** `runCatching` that does not swallow cancellation. */
suspend fun <T> attempt(action: suspend () -> T): Result<T> = try {
    Result.success(action())
} catch (error: CancellationException) {
    throw error
} catch (error: Exception) {
    Result.failure(error)
}

/** Calls the enrollment Worker. Never logs, because bodies contain codes and tokens. */
class ApiClient(private val baseUrl: String) {
    suspend fun post(path: String, body: JSONObject, idToken: String? = null): JSONObject =
        withContext(Dispatchers.IO) {
            val connection = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                // A redirect could carry the token to another host.
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                idToken?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
                val status = connection.responseCode
                val stream = if (status == 200) connection.inputStream else connection.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val json = try {
                    JSONObject(text)
                } catch (_: JSONException) {
                    throw ApiException("HTTP_$status")
                }
                if (status != 200) throw ApiException(json.optString("error", "HTTP_$status"))
                json
            } finally {
                connection.disconnect()
            }
        }

    private companion object {
        const val TIMEOUT_MS = 15_000
    }
}
