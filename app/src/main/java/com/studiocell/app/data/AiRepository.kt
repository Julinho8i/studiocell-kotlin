package com.studiocell.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** Erro de IA com mensagem pronta para mostrar ao usuário (PT-BR). */
class AiException(message: String) : Exception(message)

/**
 * Chat com provedores de IA sobre OkHttp, sem Retrofit/serialização.
 *
 * Provedores ("provider", minúsculo):
 * - "gemini"     -> generativelanguage.googleapis.com (header x-goog-api-key)
 * - "anthropic"  -> api.anthropic.com/v1/messages (x-api-key + anthropic-version)
 * - "openai"     -> https://api.openai.com/v1/chat/completions
 * - "openrouter" -> https://openrouter.ai/api/v1/chat/completions (+ HTTP-Referer/X-Title)
 * - "custom"     -> {baseUrl}/chat/completions (baseUrl obrigatória)
 *
 * [baseUrl] vazia usa o padrão do provedor (exceto "custom", que exige a URL).
 * Em não-2xx lança [AiException] com a mensagem de erro extraída do corpo.
 */
object AiRepository {

    private val JSON = "application/json".toMediaType()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    /** Envia system+user ao provedor e devolve só o texto da resposta. */
    suspend fun chat(
        provider: String,
        baseUrl: String,
        model: String,
        apiKey: String,
        system: String,
        user: String
    ): String {
        if (apiKey.isBlank()) throw AiException("Cole sua chave de IA nas configurações")
        if (model.isBlank()) throw AiException("Informe o modelo de IA nas configurações")
        val p = provider.trim().lowercase()
        return when (p) {
            "gemini" -> chatGemini(model.trim(), apiKey.trim(), system, user)
            "anthropic" -> chatAnthropic(model.trim(), apiKey.trim(), system, user)
            "openai", "openrouter", "custom" ->
                chatOpenAiCompatible(p, baseUrl.trim(), model.trim(), apiKey.trim(), system, user)
            else -> throw AiException("Provedor de IA desconhecido: ${provider.ifBlank { "(vazio)" }}")
        }
    }

    /** Teste rápido de conexão/chave: system e user mínimos, espera "OK". */
    suspend fun test(provider: String, baseUrl: String, model: String, apiKey: String): String =
        chat(provider, baseUrl, model, apiKey, system = "Responda apenas OK", user = "OK")

    // ------------------------------------------------------------------ Gemini

    private suspend fun chatGemini(model: String, apiKey: String, system: String, user: String): String {
        val modelEnc = URLEncoder.encode(model, "UTF-8").replace("+", "%20").replace("%2F", "/")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelEnc:generateContent"
        val body = JSONObject()
            .put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system)))
            )
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", user)))
                )
            )
            .put("generationConfig", JSONObject().put("temperature", 0.2))
        val json = postJson(url, mapOf("x-goog-api-key" to apiKey), body)
        val candidates = json.optJSONArray("candidates")
        val parts = candidates?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
        val text = StringBuilder()
        if (parts != null) {
            for (i in 0 until parts.length()) {
                val t = parts.optJSONObject(i)?.optString("text") ?: ""
                if (t.isNotEmpty()) text.append(t)
            }
        }
        return text.toString().ifBlank { throw AiException("A IA respondeu vazia. Tente de novo.") }
    }

    // ---------------------------------------------------------------- Anthropic

    private suspend fun chatAnthropic(model: String, apiKey: String, system: String, user: String): String {
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", 1500)
            .put("system", system)
            .put(
                "messages",
                JSONArray().put(JSONObject().put("role", "user").put("content", user))
            )
        val json = postJson(
            "https://api.anthropic.com/v1/messages",
            mapOf(
                "x-api-key" to apiKey,
                "anthropic-version" to "2023-06-01"
            ),
            body
        )
        val content = json.optJSONArray("content")
        val text = StringBuilder()
        if (content != null) {
            for (i in 0 until content.length()) {
                val t = content.optJSONObject(i)?.optString("text") ?: ""
                if (t.isNotEmpty()) text.append(t)
            }
        }
        return text.toString().ifBlank { throw AiException("A IA respondeu vazia. Tente de novo.") }
    }

    // ------------------------------------------------- OpenAI/OpenRouter/custom

    private suspend fun chatOpenAiCompatible(
        provider: String,
        baseUrl: String,
        model: String,
        apiKey: String,
        system: String,
        user: String
    ): String {
        val base = when {
            baseUrl.isNotBlank() -> baseUrl.trimEnd('/')
            provider == "openai" -> "https://api.openai.com/v1"
            provider == "openrouter" -> "https://openrouter.ai/api/v1"
            else -> throw AiException("Informe a URL base do provedor personalizado nas configurações")
        }
        val body = JSONObject()
            .put("model", model)
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", system))
                    .put(JSONObject().put("role", "user").put("content", user))
            )
            .put("temperature", 0.2)
        val headers = mutableMapOf("Authorization" to "Bearer $apiKey")
        if (provider == "openrouter") {
            headers["HTTP-Referer"] = "https://studiocell.app"
            headers["X-Title"] = "StudioCell"
        }
        val json = postJson("$base/chat/completions", headers, body)
        val message = json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
        return extractContent(message?.opt("content"))
            ?: throw AiException("A IA respondeu vazia. Tente de novo.")
    }

    /** content pode ser String ou array de partes {text}. */
    private fun extractContent(content: Any?): String? {
        return when (content) {
            is String -> content.ifBlank { null }
            is JSONArray -> {
                val sb = StringBuilder()
                for (i in 0 until content.length()) {
                    val part = content.optJSONObject(i)
                    val t = part?.optString("text") ?: part?.optString("content") ?: ""
                    if (t.isNotEmpty()) sb.append(t)
                }
                sb.toString().ifBlank { null }
            }
            else -> null
        }
    }

    // ------------------------------------------------------------------- HTTP

    private suspend fun postJson(url: String, headers: Map<String, String>, body: JSONObject): JSONObject =
        withContext(Dispatchers.IO) {
            val builder = Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
            headers.forEach { (k, v) -> builder.header(k, v) }
            builder.post(body.toString().toRequestBody(JSON))
            val response = try {
                client.newCall(builder.build()).execute()
            } catch (e: IOException) {
                throw AiException("Falha de rede ao chamar a IA: ${e.message ?: "sem conexão"}")
            }
            response.use {
                val text = it.body?.string() ?: ""
                if (it.code() !in 200..299) {
                    throw AiException("Erro da IA (${it.code()}): ${errorMessage(text)}")
                }
                try {
                    JSONObject(text)
                } catch (e: Exception) {
                    throw AiException("Resposta inválida da IA: ${text.trim().take(200)}")
                }
            }
        }

    /**
     * Formas de erro conhecidas:
     * `{error:{message}}`, `{error:{error:{message}}}`, `{message}`, `{error:"..."}`.
     */
    private fun errorMessage(body: String): String {
        val parsed = try {
            JSONObject(body)
        } catch (e: Exception) {
            return body.trim().take(300).ifBlank { "sem detalhes do provedor" }
        }
        val fromTop = parsed.optString("message").ifBlank { null }
        if (fromTop != null) return fromTop
        val error = parsed.opt("error")
        return when (error) {
            is String -> error.ifBlank { body.trim().take(300) }
            is JSONObject -> {
                val direct = error.optString("message").ifBlank { null }
                val nested = error.optJSONObject("error")?.optString("message")?.ifBlank { null }
                direct ?: nested ?: body.trim().take(300)
            }
            else -> body.trim().take(300).ifBlank { "sem detalhes do provedor" }
        }
    }
}
