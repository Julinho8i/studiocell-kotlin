package com.studiocell.app.data

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** Erro do GitHub com o status HTTP, para a UI decidir (ex.: 404, 401, 422). */
class GitHubException(val status: Int, message: String) : Exception(message)

/**
 * Cliente mínimo da API do GitHub (REST v2022-11-28) sobre OkHttp, sem Retrofit.
 * Todas as funções são `suspend`, rodam em [Dispatchers.IO] e lançam
 * [GitHubException] com a mensagem `error.message` da API em respostas não-2xx
 * (exceto onde documentado o contrário, como [getSha] em 404).
 */
object GitHubRepository {

    private val JSON = "application/json".toMediaType()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    /**
     * Executa uma requisição e devolve `status to corpo` (lê o error stream em >= 400).
     * Não lança em erro HTTP — quem chama interpreta o status. Lança só em falha de rede.
     */
    suspend fun request(
        method: String,
        url: String,
        token: String,
        body: JSONObject? = null
    ): Pair<Int, String> = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
        if (token.isNotBlank()) {
            builder.header("Authorization", "Bearer ${token.trim()}")
        }
        val requestBody = body?.toString()?.toRequestBody(JSON)
        builder.method(method.uppercase(), requestBody)
        client.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string() ?: ""
            response.code() to text
        }
    }

    /** GET /user — valida o token e devolve o perfil. Lança [GitHubException] em não-2xx. */
    suspend fun testUser(token: String): JSONObject {
        val (status, text) = request("GET", "https://api.github.com/user", token)
        if (status !in 200..299) throw GitHubException(status, errorMessage(status, text))
        return JSONObject(text)
    }

    /**
     * POST /user/repos (ou /orgs/{owner}/repos se [owner] não for vazio).
     * Devolve o JSON do repositório criado. Lança [GitHubException] em erro.
     */
    suspend fun createRepo(
        token: String,
        name: String,
        private: Boolean = true,
        owner: String = ""
    ): JSONObject {
        val url = if (owner.isBlank()) {
            "https://api.github.com/user/repos"
        } else {
            "https://api.github.com/orgs/${enc(owner)}/repos"
        }
        val body = JSONObject()
            .put("name", name)
            .put("private", private)
            .put("auto_init", false)
        val (status, text) = request("POST", url, token, body)
        if (status !in 200..299) throw GitHubException(status, errorMessage(status, text))
        return JSONObject(text)
    }

    /** GET do conteúdo em [path]; devolve o `sha` do arquivo ou null se não existir (404). */
    suspend fun getSha(owner: String, repo: String, path: String, token: String): String? {
        val url = "https://api.github.com/repos/${enc(owner)}/${enc(repo)}/contents/${encPath(path)}"
        val (status, text) = request("GET", url, token)
        if (status == 404) return null
        if (status !in 200..299) throw GitHubException(status, errorMessage(status, text))
        val sha = JSONObject(text).optString("sha")
        return sha.ifBlank { null }
    }

    /**
     * PUT contents: cria ou atualiza [path] com [content] (texto, codificado em
     * base64 UTF-8), incluindo o `sha` atual quando o arquivo já existe.
     */
    suspend fun putFile(
        owner: String,
        repo: String,
        path: String,
        content: String,
        token: String,
        message: String = "Update $path"
    ) {
        val sha = getSha(owner, repo, path, token)
        val encoded = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val body = JSONObject()
            .put("message", message)
            .put("content", encoded)
        if (!sha.isNullOrBlank()) body.put("sha", sha)
        val url = "https://api.github.com/repos/${enc(owner)}/${enc(repo)}/contents/${encPath(path)}"
        val (status, text) = request("PUT", url, token, body)
        if (status !in 200..299) throw GitHubException(status, errorMessage(status, text))
    }

    /** POST .../workflows/build-apk.yml/dispatches com `{ref:"main"}`; espera 204. */
    suspend fun dispatch(owner: String, repo: String, token: String) {
        val url = "https://api.github.com/repos/${enc(owner)}/${enc(repo)}/actions/workflows/build-apk.yml/dispatches"
        val (status, text) = request("POST", url, token, JSONObject().put("ref", "main"))
        if (status != 204) throw GitHubException(status, errorMessage(status, text))
    }

    /** Última execução do workflow (padrão build-apk.yml), ou null se nunca rodou. */
    suspend fun latestRun(
        owner: String,
        repo: String,
        token: String,
        workflow: String = "build-apk.yml"
    ): JSONObject? {
        val url = "https://api.github.com/repos/${enc(owner)}/${enc(repo)}" +
            "/actions/workflows/$workflow/runs?per_page=1"
        val (status, text) = request("GET", url, token)
        if (status !in 200..299) throw GitHubException(status, errorMessage(status, text))
        val runs = JSONObject(text).optJSONArray("workflow_runs") ?: return null
        if (runs.length() == 0) return null
        return runs.optJSONObject(0)
    }

    /** GET de uma execução específica do Actions. */
    suspend fun runStatus(owner: String, repo: String, runId: Long, token: String): JSONObject {
        val url = "https://api.github.com/repos/${enc(owner)}/${enc(repo)}/actions/runs/$runId"
        val (status, text) = request("GET", url, token)
        if (status !in 200..299) throw GitHubException(status, errorMessage(status, text))
        return JSONObject(text)
    }

    /** POST .../actions/runs/{id}/cancel. Lança [GitHubException] em não-2xx. */
    suspend fun cancelRun(owner: String, repo: String, runId: Long, token: String) {
        val url = "https://api.github.com/repos/${enc(owner)}/${enc(repo)}/actions/runs/$runId/cancel"
        val (status, text) = request("POST", url, token, JSONObject())
        if (status !in 200..299) throw GitHubException(status, errorMessage(status, text))
    }

    /**
     * Logs em texto puro do primeiro job da execução:
     * GET actions/runs/{id}/jobs -> primeiro `jobs[0].id` -> GET actions/jobs/{jobId}/logs.
     * O endpoint de logs redireciona para uma URL assinada; o OkHttp segue o redirect.
     */
    suspend fun jobLogs(owner: String, repo: String, runId: Long, token: String): String {
        val jobsUrl = "https://api.github.com/repos/${enc(owner)}/${enc(repo)}/actions/runs/$runId/jobs"
        val (jobsStatus, jobsText) = request("GET", jobsUrl, token)
        if (jobsStatus !in 200..299) throw GitHubException(jobsStatus, errorMessage(jobsStatus, jobsText))
        val jobs = JSONObject(jobsText).optJSONArray("jobs")
        val jobId = jobs?.optJSONObject(0)?.optLong("id", 0L) ?: 0L
        if (jobId == 0L) return ""
        val logsUrl = "https://api.github.com/repos/${enc(owner)}/${enc(repo)}/actions/jobs/$jobId/logs"
        val (status, text) = request("GET", logsUrl, token)
        if (status !in 200..299) throw GitHubException(status, errorMessage(status, text))
        return text
    }

    /**
     * Primeiro artefato da execução cujo nome começa com "app" -> campo `download_url`.
     * Devolve null se nenhum artefato casar.
     */
    suspend fun artifactDownloadUrl(owner: String, repo: String, runId: Long, token: String): String? {
        val url = "https://api.github.com/repos/${enc(owner)}/${enc(repo)}/actions/runs/$runId/artifacts"
        val (status, text) = request("GET", url, token)
        if (status !in 200..299) throw GitHubException(status, errorMessage(status, text))
        val artifacts = JSONObject(text).optJSONArray("artifacts") ?: return null
        for (i in 0 until artifacts.length()) {
            val artifact = artifacts.optJSONObject(i) ?: continue
            if (artifact.optString("name").startsWith("app")) {
                val downloadUrl = artifact.optString("download_url")
                if (downloadUrl.isNotBlank()) return downloadUrl
            }
        }
        return null
    }

    /**
     * Baixa o ZIP do artefato ([url] é o `download_url`) para
     * `cacheDir/artifacts/artifact.zip` (sobrescreve o anterior) e devolve o [File].
     * A URL final é assinada/redirecionada pelo GitHub; o header de auth vai na
     * requisição inicial. Lança [GitHubException] em não-2xx.
     */
    suspend fun downloadArtifact(context: Context, url: String, token: String): File =
        withContext(Dispatchers.IO) {
            val builder = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
            if (token.isNotBlank()) {
                builder.header("Authorization", "Bearer ${token.trim()}")
            }
            val dir = File(context.cacheDir, "artifacts")
            if (!dir.exists()) dir.mkdirs()
            val out = File(dir, "artifact.zip")
            client.newCall(builder.build()).execute().use { response ->
                if (response.code() !in 200..299) {
                    val text = response.body?.string() ?: ""
                    throw GitHubException(response.code(), errorMessage(response.code(), text))
                }
                val bytes = response.body?.bytes()
                    ?: throw GitHubException(response.code(), "Resposta vazia do GitHub ao baixar o artefato")
                out.writeBytes(bytes)
            }
            out
        }

    /** Extrai `error.message` (ou `message`) do corpo de erro; cai para o texto cru truncado. */
    private fun errorMessage(status: Int, body: String): String {
        val parsed = try {
            JSONObject(body)
        } catch (e: Exception) {
            null
        }
        val message = parsed?.optString("message")
            ?: parsed?.optJSONObject("error")?.optString("message")
        return when {
            !message.isNullOrBlank() -> "GitHub $status: $message"
            body.isNotBlank() -> "GitHub $status: ${body.trim().take(300)}"
            else -> "GitHub $status"
        }
    }

    private fun enc(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    /** Codifica cada segmento do caminho (mantém as `/`). */
    private fun encPath(path: String): String =
        path.trim('/').split('/').filter { it.isNotEmpty() }.joinToString("/") { enc(it) }
}
