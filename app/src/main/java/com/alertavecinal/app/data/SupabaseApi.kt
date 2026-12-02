package com.alertavecinal.app.data

import com.alertavecinal.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class ApiException(val status: Int, message: String) : IOException(message)

class SupabaseApi {
    companion object {
        val isConfigured: Boolean
            get() = Regex("https://[a-z0-9]+\\.supabase\\.co/?").matches(BuildConfig.SUPABASE_URL) &&
                BuildConfig.SUPABASE_KEY.startsWith("sb_publishable_")
    }
    private val base = BuildConfig.SUPABASE_URL.trimEnd('/')

    suspend fun request(
        method: String, path: String, token: String? = null,
        body: ByteArray? = null, contentType: String = "application/json",
        headers: Map<String, String> = emptyMap()
    ): ByteArray = withContext(Dispatchers.IO) {
        check(isConfigured) { "Falta configurar Supabase" }
        require(path.startsWith("/") && !path.startsWith("//"))
        val conn = URL(base + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15000
            conn.readTimeout = 25000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("apikey", BuildConfig.SUPABASE_KEY)
            if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")
            headers.forEach { (key, value) -> conn.setRequestProperty(key, value) }
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", contentType)
                conn.setFixedLengthStreamingMode(body.size)
                conn.outputStream.use { it.write(body) }
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                val response = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val reason = runCatching {
                    val j = JSONObject(response)
                    listOf("message", "msg", "error_description", "error").firstNotNullOfOrNull {
                        j.optString(it).takeIf { value -> value.isNotBlank() }
                    }
                }.getOrNull()
                throw ApiException(code, "Supabase ($code): ${reason?.take(250) ?: "Solicitud rechazada"}")
            }
            conn.inputStream.use { it.readBytes() }
        } finally { conn.disconnect() }
    }
    suspend fun json(method: String, path: String, token: String? = null,
                     body: JSONObject? = null, headers: Map<String,String> = emptyMap()): String =
        request(method, path, token, body?.toString()?.toByteArray(Charsets.UTF_8), headers = headers)
            .toString(Charsets.UTF_8)
}
