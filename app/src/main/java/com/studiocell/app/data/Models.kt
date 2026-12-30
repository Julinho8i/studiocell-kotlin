package com.studiocell.app.data

import org.json.JSONArray
import org.json.JSONObject

/** Metadata de um projeto do usuário. Arquivos ficam em filesDir/projects/{id}/files. */
data class ProjectMeta(
    val id: String,
    val name: String,
    val packageName: String,
    val template: String, // "views" | "compose"
    val repoOwner: String = "",
    val repoName: String = "",
    val lastSynced: Map<String, String> = emptyMap(),
    val lastRunId: Long = 0,
    val lastConclusion: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id); o.put("name", name); o.put("packageName", packageName)
        o.put("template", template); o.put("repoOwner", repoOwner); o.put("repoName", repoName)
        val sync = JSONObject()
        lastSynced.forEach { (k, v) -> sync.put(k, v) }
        o.put("lastSynced", sync)
        o.put("lastRunId", lastRunId); o.put("lastConclusion", lastConclusion)
        o.put("createdAt", createdAt)
        return o
    }

    companion object {
        fun fromJson(o: JSONObject): ProjectMeta {
            val sync = mutableMapOf<String, String>()
            val s = o.optJSONObject("lastSynced")
            if (s != null) {
                val keys = s.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    sync[k] = s.optString(k)
                }
            }
            return ProjectMeta(
                id = o.optString("id"),
                name = o.optString("name"),
                packageName = o.optString("packageName"),
                template = o.optString("template", "views"),
                repoOwner = o.optString("repoOwner"),
                repoName = o.optString("repoName"),
                lastSynced = sync,
                lastRunId = o.optLong("lastRunId"),
                lastConclusion = o.optString("lastConclusion"),
                createdAt = o.optLong("createdAt")
            )
        }
    }
}

object SecretsKeys {
    const val GITHUB_TOKEN = "github_token"
    fun aiKey(provider: String) = "ai_key_$provider"
}

/** Slug seguro para nome de pacote/projeto: minúsculas, [a-z0-9_], sem começar com dígito. */
fun slugify(raw: String): String {
    val lowered = raw.lowercase()
    val mapped = StringBuilder()
    for (ch in lowered) {
        mapped.append(
            when {
                ch in 'a'..'z' || ch in '0'..'9' -> ch
                ch == ' ' || ch == '-' || ch == '.' -> '_'
                else -> '_'
            }
        )
    }
    var s = mapped.toString().replace(Regex("_+"), "_").trim('_')
    while (s.firstOrNull()?.isDigit() == true) s = s.drop(1).trimStart('_')
    return s.ifEmpty { "app" }
}

fun guessPackageFromFiles(files: Map<String, String>): String? {
    val main = files.entries.firstOrNull { it.key.endsWith("MainActivity.kt") }?.value
        ?: files.entries.firstOrNull { it.key.endsWith(".kt") }?.value
        ?: return null
    val m = Regex("""^package\s+([\w.]+)""", RegexOption.MULTILINE).find(main)
    return m?.groupValues?.get(1)
}
