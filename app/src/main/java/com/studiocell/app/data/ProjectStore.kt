package com.studiocell.app.data

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Persiste projetos em filesDir/projects/{id}/ (meta.json + files/...).
 * Fonte da verdade do código do usuário é a pasta files/; meta guarda repo/sync/build.
 */
class ProjectStore(private val context: Context) {

    private val root: File = File(context.filesDir, "projects").apply { mkdirs() }
    private val binaryExt = setOf(
        "png", "jpg", "jpeg", "gif", "webp", "ico", "bmp", "mp3", "wav", "ogg",
        "mp4", "webm", "zip", "apk", "jar", "class", "so", "woff", "woff2", "ttf", "otf", "eot"
    )

    private fun projectDir(id: String) = File(root, id)
    private fun filesDir(id: String) = File(projectDir(id), "files")
    private fun metaFile(id: String) = File(projectDir(id), "meta.json")

    fun listMetas(): List<ProjectMeta> {
        val out = mutableListOf<ProjectMeta>()
        root.listFiles()?.forEach { dir ->
            val mf = File(dir, "meta.json")
            if (dir.isDirectory && mf.exists()) {
                runCatching {
                    out += ProjectMeta.fromJson(JSONObject(mf.readText()))
                }
            }
        }
        return out.sortedByDescending { it.createdAt }
    }

    fun loadMeta(id: String): ProjectMeta? {
        val mf = metaFile(id)
        if (!mf.exists()) return null
        return runCatching { ProjectMeta.fromJson(JSONObject(mf.readText())) }.getOrNull()
    }

    fun saveMeta(meta: ProjectMeta) {
        projectDir(meta.id).mkdirs()
        metaFile(meta.id).writeText(meta.toJson().toString())
    }

    fun createProject(meta: ProjectMeta, files: Map<String, String>) {
        val base = filesDir(meta.id)
        base.mkdirs()
        files.forEach { (path, content) -> writeFile(meta.id, path, content) }
        saveMeta(meta)
    }

    fun deleteProject(id: String) {
        projectDir(id).deleteRecursively()
    }

    fun readFiles(id: String): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        val base = filesDir(id)
        if (!base.exists()) return out
        base.walkTopDown().filter { it.isFile }.forEach { f ->
            val rel = f.relativeTo(base).path.replace(File.separatorChar, '/')
            if (rel == ".gitkeep") return@forEach
            val ext = rel.substringAfterLast('.', "").lowercase()
            if (ext in binaryExt) return@forEach
            if (f.length() > 2_000_000) return@forEach
            runCatching { out[rel] = f.readText(Charsets.UTF_8) }
        }
        return out
    }

    private fun safeFile(id: String, path: String): File? {
        val clean = path.replace('\\', '/').trim().trimStart('/')
        if (clean.isEmpty() || clean.split('/').any { it == ".." || it.isEmpty() }) return null
        return File(filesDir(id), clean)
    }

    fun writeFile(id: String, path: String, content: String) {
        val f = safeFile(id, path) ?: return
        f.parentFile?.mkdirs()
        f.writeText(content, Charsets.UTF_8)
    }

    fun deletePath(id: String, path: String): Boolean {
        val f = safeFile(id, path) ?: return false
        return if (f.isDirectory) f.deleteRecursively() else f.delete()
    }

    fun renamePath(id: String, oldPath: String, newPath: String): Boolean {
        val from = safeFile(id, oldPath) ?: return false
        val to = safeFile(id, newPath) ?: return false
        if (!from.exists() || to.exists()) return false
        to.parentFile?.mkdirs()
        return from.renameTo(to)
    }

    fun createFolder(id: String, path: String) {
        val f = safeFile(id, path) ?: return
        f.mkdirs()
        // marcador para pastas vazias sobreviverem à leitura (ignorado em readFiles/hashes)
        File(f, ".gitkeep").writeText("")
    }

    /** Exporta o projeto para um ZIP em [dest]. */
    fun exportZip(id: String, dest: File) {
        val base = filesDir(id)
        dest.parentFile?.mkdirs()
        ZipOutputStream(FileOutputStream(dest)).use { zip ->
            base.walkTopDown().filter { it.isFile }.forEach { f ->
                val rel = f.relativeTo(base).path.replace(File.separatorChar, '/')
                zip.putNextEntry(ZipEntry(rel))
                FileInputStream(f).use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /**
     * Importa um ZIP (InputStream) criando o projeto [meta].
     * Remove pasta-raiz única, ignora binários e >1,5MB, protege contra "../".
     */
    fun importZip(input: java.io.InputStream, meta: ProjectMeta) {
        val entries = mutableListOf<Pair<String, ByteArray>>()
        ZipInputStream(input).use { zis ->
            var e: ZipEntry? = zis.nextEntry
            var guard = 0
            while (e != null && guard++ < 500) {
                val name = e.name.replace('\\', '/')
                if (!e.isDirectory && safeRel(name) != null) {
                    val ext = name.substringAfterLast('.', "").lowercase()
                    if (ext !in binaryExt && e.size <= 1_500_000) {
                        val bytes = zis.readBytes()
                        if (bytes.size <= 1_500_000) entries += name to bytes
                    } else {
                        zis.skipBytes(Long.MAX_VALUE / 4)
                    }
                }
                zis.closeEntry()
                e = zis.nextEntry
            }
        }
        // remove raiz única comum (ex.: pasta do ZIP do GitHub)
        var strip = ""
        if (entries.size > 1) {
            val firstSeg = entries.map { it.first.substringBefore('/') }.toSet()
            val allHaveSlash = entries.all { it.first.contains('/') }
            if (firstSeg.size == 1 && allHaveSlash) strip = firstSeg.first() + "/"
        }
        val base = filesDir(meta.id)
        base.mkdirs()
        entries.forEach { (name, bytes) ->
            val rel = if (strip.isNotEmpty()) name.removePrefix(strip) else name
            val f = safeFile(meta.id, rel) ?: return@forEach
            f.parentFile?.mkdirs()
            f.writeBytes(bytes)
        }
        saveMeta(meta)
    }

    private fun safeRel(name: String): String? {
        val clean = name.trim().trimStart('/')
        if (clean.isEmpty() || clean.split('/').any { it == ".." }) return null
        return clean
    }
}

/** Leitura/escrita de ajustes não-secretos. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("studiocell_settings", Context.MODE_PRIVATE)

    fun getString(key: String, def: String = ""): String = prefs.getString(key, def) ?: def
    fun putString(key: String, value: String) { prefs.edit().putString(key, value).apply() }
    fun getBool(key: String, def: Boolean = false): Boolean = prefs.getBoolean(key, def)
    fun putBool(key: String, value: Boolean) { prefs.edit().putBoolean(key, value).apply() }

    // GitHub
    var ghOwner: String
        get() = getString("gh_owner")
        set(v) = putString("gh_owner", v)
    var ghRepo: String
        get() = getString("gh_repo")
        set(v) = putString("gh_repo", v)

    // IA
    var aiEnabled: Boolean
        get() = getBool("ai_enabled", true)
        set(v) = putBool("ai_enabled", v)
    var aiProvider: String
        get() = getString("ai_provider", "gemini")
        set(v) = putString("ai_provider", v)
    var aiBaseUrl: String
        get() = getString("ai_base_url")
        set(v) = putString("ai_base_url", v)
    var aiModel: String
        get() = getString("ai_model", defaultModelFor(aiProvider))
        set(v) = putString("ai_model", v)

    companion object {
        fun defaultBaseFor(provider: String): String = when (provider) {
            "openai" -> "https://api.openai.com/v1"
            "openrouter" -> "https://openrouter.ai/api/v1"
            else -> ""
        }

        fun defaultModelFor(provider: String): String = when (provider) {
            "openai" -> "gpt-4o-mini"
            "anthropic" -> "claude-3-5-sonnet-latest"
            "openrouter" -> "openai/gpt-4o-mini"
            else -> "gemini-2.0-flash"
        }
    }
}
