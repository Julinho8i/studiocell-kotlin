package com.studiocell.app.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.studiocell.app.core.ApkInstaller
import com.studiocell.app.core.SecretsStore
import com.studiocell.app.data.AiRepository
import com.studiocell.app.data.GitHubException
import com.studiocell.app.data.GitHubRepository
import com.studiocell.app.data.ProjectMeta
import com.studiocell.app.data.ProjectStore
import com.studiocell.app.data.ProjectTemplates
import com.studiocell.app.data.SecretsKeys
import com.studiocell.app.data.SettingsStore
import com.studiocell.app.data.guessPackageFromFiles
import com.studiocell.app.data.slugify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class ProblemItem(val file: String, val line: Int, val message: String, val raw: String)

data class BuildUiState(
    val running: Boolean = false,
    val stage: String = "",
    val message: String = "",
    val runId: Long = 0,
    val conclusion: String = "",
    val logs: String = "",
    val problems: List<ProblemItem> = emptyList(),
    val hasArtifact: Boolean = false
)

data class AiMessage(val role: String, val text: String) // user | assistant | error

class StudioCellViewModel(app: Application) : AndroidViewModel(app) {

    val store = ProjectStore(app)
    val settings = SettingsStore(app)
    val secrets = SecretsStore(app)

    var projects by mutableStateOf<List<ProjectMeta>>(emptyList())
    var current by mutableStateOf<ProjectMeta?>(null)
    var files by mutableStateOf<Map<String, String>>(emptyMap())
    var openFiles by mutableStateOf<List<String>>(emptyList())
    var activeFile by mutableStateOf("")
    var saveStatus by mutableStateOf("")
    var buildState by mutableStateOf(BuildUiState())
    var aiMessages by mutableStateOf<List<AiMessage>>(emptyList())
    var aiBusy by mutableStateOf(false)
    var toast by mutableStateOf<String?>(null)

    /** Pedido de ir para linha (arquivo, linha) consumido pela tela de código. */
    var gotoLineRequest by mutableStateOf<Pair<String, Int>?>(null)

    // Formulários de ajustes (inicializados de stores/segredos)
    var ghToken by mutableStateOf(secrets.get(SecretsKeys.GITHUB_TOKEN))
    var ghOwner by mutableStateOf(settings.ghOwner)
    var ghRepo by mutableStateOf(settings.ghRepo)
    var aiKey by mutableStateOf(secrets.get(SecretsKeys.aiKey(settings.aiProvider)))
    var aiProvider by mutableStateOf(settings.aiProvider)
    var aiBaseUrl by mutableStateOf(settings.aiBaseUrl)
    var aiModel by mutableStateOf(settings.aiModel)
    var aiEnabled by mutableStateOf(settings.aiEnabled)

    private var buildJob: Job? = null
    private var artifactFile: File? = null

    init {
        refreshProjects()
    }

    fun showToast(msg: String) { toast = msg }
    fun clearToast() { toast = null }

    // ---------- Projetos ----------
    fun refreshProjects() {
        projects = store.listMetas()
    }

    fun createProject(name: String, pkg: String, template: String): ProjectMeta? {
        val cleanName = name.trim().ifEmpty { "Meu App" }
        val cleanPkg = pkg.trim().ifEmpty { "com.example." + slugify(cleanName) }
        val meta = ProjectMeta(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            packageName = cleanPkg,
            template = if (template == "compose") "compose" else "views"
        )
        val fileMap = ProjectTemplates.create(meta.template, meta.name, meta.packageName)
        store.createProject(meta, fileMap)
        refreshProjects()
        openProject(meta.id)
        showToast("Projeto criado: ${meta.name}")
        return meta
    }

    fun openProject(id: String) {
        val meta = store.loadMeta(id) ?: return
        current = meta
        files = store.readFiles(id)
        val def = defaultFile(files)
        openFiles = listOfNotNull(def)
        activeFile = def ?: ""
        saveStatus = if (files.isEmpty()) "Projeto vazio" else "Salvo"
        aiMessages = emptyList()
        buildState = BuildUiState(
            runId = meta.lastRunId,
            conclusion = meta.lastConclusion
        )
        artifactFile = null
    }

    fun closeProject() {
        current = null
        files = emptyMap()
        openFiles = emptyList()
        activeFile = ""
    }

    fun deleteProjectById(id: String) {
        store.deleteProject(id)
        if (current?.id == id) closeProject()
        refreshProjects()
        showToast("Projeto excluído")
    }

    fun exportProjectZip(id: String): File? {
        return try {
            val meta = store.loadMeta(id) ?: return null
            val dir = File(getApplication<Application>().cacheDir, "shared").apply { mkdirs() }
            val dest = File(dir, slugify(meta.name) + ".zip")
            store.exportZip(id, dest)
            dest
        } catch (e: Exception) {
            showToast("Falha ao exportar: ${e.message}")
            null
        }
    }

    fun importProjectZip(uri: Uri, name: String): ProjectMeta? {
        val app = getApplication<Application>()
        val baseName = name.substringAfterLast('/').substringBeforeLast('.').ifEmpty { "Projeto importado" }
        val meta = ProjectMeta(
            id = UUID.randomUUID().toString(),
            name = baseName,
            packageName = "com.example." + slugify(baseName),
            template = "views"
        )
        return try {
            val input = app.contentResolver.openInputStream(uri) ?: throw IllegalStateException("Não abriu o ZIP")
            input.use { store.importZip(it, meta) }
            val imported = store.readFiles(meta.id)
            val guessed = guessPackageFromFiles(imported)
            val hasCompose = imported.values.any { it.contains("androidx.compose") }
            val updated = meta.copy(
                packageName = guessed ?: meta.packageName,
                template = if (hasCompose) "compose" else "views"
            )
            store.saveMeta(updated)
            refreshProjects()
            showToast("Projeto importado")
            updated
        } catch (e: Exception) {
            showToast("Falha ao importar: ${e.message}")
            null
        }
    }

    private fun defaultFile(map: Map<String, String>): String? {
        return map.keys.firstOrNull { it.endsWith("MainActivity.kt") }
            ?: map.keys.firstOrNull { it.endsWith("activity_main.xml") }
            ?: map.keys.firstOrNull { it.endsWith("AndroidManifest.xml") }
            ?: map.keys.firstOrNull()
    }

    // ---------- Arquivos ----------
    fun updateFileContent(path: String, content: String) {
        val cur = current ?: return
        if (files[path] == content) return
        files = files.toMutableMap().apply { this[path] = content }
        if (path !in openFiles) openFiles = openFiles + path
        activeFile = path
        saveStatus = "Salvando…"
        viewModelScope.launch(Dispatchers.IO) {
            store.writeFile(cur.id, path, content)
            withContext(Dispatchers.Main) { saveStatus = "Salvo" }
        }
    }

    fun refreshFilesFromDisk() {
        val cur = current ?: return
        files = store.readFiles(cur.id)
        openFiles = openFiles.filter { it in files }
        if (activeFile !in files) activeFile = defaultFile(files) ?: ""
        if (activeFile.isNotEmpty() && activeFile !in openFiles) openFiles = openFiles + activeFile
    }

    fun createFileAt(path: String, content: String = "") {
        val cur = current ?: return
        store.writeFile(cur.id, path, content)
        refreshFilesFromDisk()
        openFile(path)
    }

    fun createFolderAt(path: String) {
        val cur = current ?: return
        store.createFolder(cur.id, path)
        refreshFilesFromDisk()
        showToast("Pasta criada: $path")
    }

    fun renamePathAt(old: String, newPath: String) {
        val cur = current ?: return
        if (store.renamePath(cur.id, old, newPath)) {
            openFiles = openFiles.map { if (it == old) newPath else it }
            if (activeFile == old) activeFile = newPath
            refreshFilesFromDisk()
        } else {
            showToast("Não foi possível renomear (destino existe?)")
        }
    }

    fun deletePathAt(path: String) {
        val cur = current ?: return
        store.deletePath(cur.id, path)
        openFiles = openFiles.filter { it != path }
        refreshFilesFromDisk()
        showToast("Excluído: $path")
    }

    fun openFile(path: String) {
        if (path !in openFiles) openFiles = openFiles + path
        activeFile = path
    }

    fun closeOpenFile(path: String) {
        openFiles = openFiles.filter { it != path }
        if (activeFile == path) activeFile = openFiles.lastOrNull() ?: ""
    }

    fun openFileAt(path: String, line: Int) {
        val resolved = resolveFilePath(path)
        if (resolved == null) {
            showToast("Arquivo do erro não está no projeto: $path")
            return
        }
        openFile(resolved)
        gotoLineRequest = resolved to line
    }

    fun consumeGotoLineRequest() { gotoLineRequest = null }

    private fun resolveFilePath(path: String): String? {
        val clean = path.replace('\\', '/')
        if (files.containsKey(clean)) return clean
        val fromApp = clean.substringAfterLast("/app/src/", "").let {
            if (it == clean) null else "app/src/$it"
        }
        if (fromApp != null && files.containsKey(fromApp)) return fromApp
        val base = clean.substringAfterLast('/')
        return files.keys.firstOrNull { it.substringAfterLast('/') == base }
    }

    // ---------- Ajustes ----------
    fun setGhToken(v: String) { ghToken = v; secrets.set(SecretsKeys.GITHUB_TOKEN, v) }
    fun setGhOwner(v: String) { ghOwner = v; settings.ghOwner = v }
    fun setGhRepo(v: String) { ghRepo = v; settings.ghRepo = v }
    fun setAiKey(v: String) { aiKey = v; secrets.set(SecretsKeys.aiKey(aiProvider), v) }
    fun setAiProvider(v: String, presetModel: String) {
        // salva a chave antiga no provedor anterior já está salva em setAiKey; só troca o estado
        aiProvider = v
        settings.aiProvider = v
        aiModel = presetModel
        settings.aiModel = presetModel
        aiBaseUrl = SettingsStore.defaultBaseFor(v)
        settings.aiBaseUrl = aiBaseUrl
        aiKey = secrets.get(SecretsKeys.aiKey(v))
    }
    fun setAiBaseUrl(v: String) { aiBaseUrl = v; settings.aiBaseUrl = v }
    fun setAiModel(v: String) { aiModel = v; settings.aiModel = v }
    fun setAiEnabled(v: Boolean) { aiEnabled = v; settings.aiEnabled = v }

    fun testGithub() {
        viewModelScope.launch {
            try {
                val user = GitHubRepository.testUser(ghToken)
                val login = user.optString("login")
                if (login.isNotEmpty()) {
                    ghOwner = login; settings.ghOwner = login
                }
                showToast("GitHub OK: ${user.optString("name", login)} (@$login)")
            } catch (e: GitHubException) {
                showToast("GitHub falhou (${e.status}): ${e.message}")
            } catch (e: Exception) {
                showToast("GitHub falhou: ${e.message}")
            }
        }
    }

    fun createRepoCurrent(repoName: String, repoPrivate: Boolean = true) {
        val name = repoName.trim().ifEmpty { ghRepo }
        if (name.isEmpty()) { showToast("Informe o nome do repositório"); return }
        viewModelScope.launch {
            try {
                if (ghOwner.isEmpty()) {
                    val user = GitHubRepository.testUser(ghToken)
                    ghOwner = user.optString("login"); settings.ghOwner = ghOwner
                }
                val created = GitHubRepository.createRepo(ghToken, name, repoPrivate, ghOwner)
                val full = created.optString("full_name")
                val parts = full.split("/")
                if (parts.size == 2) {
                    ghOwner = parts[0]; ghRepo = parts[1]
                    settings.ghOwner = parts[0]; settings.ghRepo = parts[1]
                } else {
                    ghRepo = name; settings.ghRepo = name
                }
                current?.let { meta ->
                    val updated = meta.copy(repoOwner = ghOwner, repoName = ghRepo)
                    current = updated
                    store.saveMeta(updated)
                    refreshProjects()
                }
                showToast("Repositório criado: $full")
            } catch (e: GitHubException) {
                // 422 = já existe: vincula mesmo assim
                if (e.status == 422) {
                    ghRepo = name; settings.ghRepo = name
                    current?.let { meta ->
                        val updated = meta.copy(
                            repoOwner = meta.repoOwner.ifEmpty { ghOwner },
                            repoName = name
                        )
                        current = updated
                        store.saveMeta(updated)
                    }
                    showToast("Repositório já existe — vinculado: $name")
                } else {
                    showToast("Criar repo falhou (${e.status}): ${e.message}")
                }
            } catch (e: Exception) {
                showToast("Criar repo falhou: ${e.message}")
            }
        }
    }

    fun openRepoOnline() {
        val owner = current?.repoOwner?.ifEmpty { ghOwner } ?: ghOwner
        val repo = current?.repoName?.ifEmpty { ghRepo } ?: ghRepo
        if (owner.isEmpty() || repo.isEmpty()) {
            showToast("Nenhum repositório vinculado ainda")
            return
        }
        val url = "https://github.com/$owner/$repo"
        try {
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url))
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            getApplication<Application>().startActivity(intent)
        } catch (e: Exception) {
            showToast("Abra: $url")
        }
    }

    // ---------- IA ----------
    fun testAiConnection() {
        viewModelScope.launch {
            aiBusy = true
            try {
                val r = AiRepository.test(aiProvider, aiBaseUrl, aiModel, aiKey)
                showToast("IA OK: ${r.take(40)}")
            } catch (e: Exception) {
                showToast("IA falhou: ${e.message}")
            } finally {
                aiBusy = false
            }
        }
    }

    fun askAi(display: String, context: String) {
        if (!aiEnabled) {
            aiMessages = aiMessages + AiMessage("error", "A IA está desligada nas configurações.")
            return
        }
        if (secrets.get(SecretsKeys.aiKey(aiProvider)).isEmpty() && aiKey.isEmpty()) {
            aiMessages = aiMessages + AiMessage("error", "Cole sua chave de IA nas configurações (Ajustes > IA).")
            return
        }
        aiMessages = aiMessages + AiMessage("user", display)
        aiBusy = true
        val system = "Você é o assistente do StudioCell, um IDE Android no celular. " +
            "Responda em português, direto e curto. Quando sugerir um arquivo completo ou novo, " +
            "coloque o caminho na cerca do bloco: ```kotlin:app/src/main/java/com/example/App.kt " +
            "Só edite o que foi pedido; não invente APIs inexistentes."
        viewModelScope.launch {
            try {
                val answer = AiRepository.chat(aiProvider, aiBaseUrl, aiModel, aiKey, system, context)
                aiMessages = aiMessages + AiMessage("assistant", answer)
            } catch (e: Exception) {
                aiMessages = aiMessages + AiMessage("error", e.message ?: "Erro de IA")
            } finally {
                aiBusy = false
            }
        }
    }

    fun clearAi() { aiMessages = emptyList() }

    // ---------- Build ----------
    private fun setBuild(running: Boolean = buildState.running, stage: String = buildState.stage,
                         message: String = buildState.message, runId: Long = buildState.runId,
                         conclusion: String = buildState.conclusion, logs: String = buildState.logs,
                         problems: List<ProblemItem> = buildState.problems,
                         hasArtifact: Boolean = buildState.hasArtifact) {
        buildState = BuildUiState(running, stage, message, runId, conclusion, logs, problems, hasArtifact)
    }

    fun startBuild() {
        if (buildState.running) return
        val meta = current ?: run { showToast("Abra um projeto primeiro"); return }
        val owner = meta.repoOwner.ifEmpty { ghOwner }
        val repo = meta.repoName.ifEmpty { ghRepo }
        if (owner.isEmpty() || repo.isEmpty()) {
            showToast("Vincule um repositório em Ajustes > GitHub antes de compilar")
            return
        }
        if (ghToken.isBlank()) {
            showToast("Cole o token do GitHub em Ajustes > GitHub")
            return
        }
        buildJob = viewModelScope.launch {
            setBuild(running = true, stage = "Sincronizar", message = "Enviando arquivos para $owner/$repo…",
                problems = emptyList(), hasArtifact = false, logs = "", conclusion = "")
            try {
                // garante workflow no projeto (projetos importados podem não ter)
                val wfPath = ".github/workflows/build-apk.yml"
                if (files[wfPath] == null) {
                    val tpl = ProjectTemplates.create(meta.template, meta.name, meta.packageName)
                    val wf = tpl[wfPath]
                    if (wf != null) {
                        withContext(Dispatchers.IO) { store.writeFile(meta.id, wfPath, wf) }
                        files = files.toMutableMap().apply { this[wfPath] = wf }
                    }
                }
                val prevRun = try {
                    GitHubRepository.latestRun(owner, repo, ghToken)?.optLong("id") ?: 0L
                } catch (e: Exception) { 0L }

                val snapshot = files.toMap()
                var synced = meta.lastSynced
                var count = 0
                for ((path, content) in snapshot.entries.sortedBy { it.key }) {
                    if (synced[path] != content) {
                        GitHubRepository.putFile(owner, repo, path, content, ghToken)
                        synced = synced.toMutableMap().apply { this[path] = content }
                        count++
                        setBuild(stage = "Sincronizar", message = "Sincronizando… ($count) $path")
                    }
                }
                val afterSync = (current ?: meta).copy(lastSynced = synced)
                current = afterSync
                withContext(Dispatchers.IO) { store.saveMeta(afterSync) }
                refreshProjects()

                setBuild(stage = "Disparar", message = "Disparando GitHub Actions…")
                GitHubRepository.dispatch(owner, repo, ghToken)

                var runId = 0L
                var status = ""
                var conclusion = ""
                setBuild(stage = "Compilar", message = "Na fila do GitHub Actions…")
                repeat(180) {
                    delay(5000)
                    val run = GitHubRepository.latestRun(owner, repo, ghToken) ?: return@repeat
                    val id = run.optLong("id")
                    if (id > prevRun) runId = id
                    val st = run.optString("status")
                    val cc = run.optString("conclusion")
                    if (runId > 0L) {
                        status = st; conclusion = cc
                        setBuild(stage = "Compilar", runId = runId,
                            message = when {
                                st == "queued" -> "Na fila do GitHub Actions…"
                                st == "in_progress" -> "Compilando no GitHub Actions…"
                                else -> "Build $st ${cc}"
                            })
                        if (st == "completed") return@repeat
                    }
                }
                if (runId == 0L) {
                    setBuild(running = false, stage = "Fim", message = "Não encontrei o run disparado. Tente de novo.")
                    return@launch
                }
                // logs e problemas
                val logs = try { GitHubRepository.jobLogs(owner, repo, runId, ghToken) } catch (e: Exception) { "" }
                val problems = parseProblems(logs)
                setBuild(stage = "Fim", runId = runId, logs = logs, problems = problems, conclusion = conclusion)

                val finalMeta = (current ?: afterSync).copy(lastRunId = runId, lastConclusion = conclusion)
                current = finalMeta
                withContext(Dispatchers.IO) { store.saveMeta(finalMeta) }
                refreshProjects()

                if (conclusion == "success" || status == "completed" && conclusion.isEmpty()) {
                    setBuild(stage = "Baixar APK", message = "Build OK — baixando o APK…")
                    val url = GitHubRepository.artifactDownloadUrl(owner, repo, runId, ghToken)
                    if (url != null) {
                        val zip = GitHubRepository.downloadArtifact(getApplication(), url, ghToken)
                        artifactFile = zip
                        setBuild(running = false, stage = "Pronto", hasArtifact = true,
                            message = "APK pronto. Toque em Instalar APK.")
                    } else {
                        setBuild(running = false, stage = "Pronto",
                            message = "Build OK, mas o artefato não apareceu ainda.")
                    }
                } else {
                    setBuild(running = false, stage = "Fim",
                        message = "Build falhou ($conclusion). Veja Problemas e Logs.")
                }
            } catch (e: GitHubException) {
                setBuild(running = false, stage = "Erro",
                    message = "GitHub ${e.status}: ${e.message}")
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) {
                    setBuild(running = false, stage = "Cancelado", message = "Build cancelado.")
                } else {
                    setBuild(running = false, stage = "Erro", message = "Falha: ${e.message}")
                }
            }
        }
    }

    fun cancelBuild() {
        buildJob?.cancel()
        buildJob = null
        val runId = buildState.runId
        val meta = current
        val owner = meta?.repoOwner?.ifEmpty { ghOwner } ?: ghOwner
        val repo = meta?.repoName?.ifEmpty { ghRepo } ?: ghRepo
        if (runId > 0 && owner.isNotEmpty() && repo.isNotEmpty()) {
            viewModelScope.launch {
                runCatching { GitHubRepository.cancelRun(owner, repo, runId, ghToken) }
            }
        }
        setBuild(running = false, stage = "Cancelado", message = "Build cancelado.")
    }

    fun installBuiltApk() {
        val zip = artifactFile
        if (zip == null || !zip.exists()) {
            showToast("Nenhum APK baixado ainda — conclua um build primeiro")
            return
        }
        val msg = ApkInstaller.installFromZip(getApplication(), zip)
        showToast(msg)
    }

    fun loadBuildLogs() {
        val runId = buildState.runId
        val meta = current ?: return
        val owner = meta.repoOwner.ifEmpty { ghOwner }
        val repo = meta.repoName.ifEmpty { ghRepo }
        if (runId <= 0 || owner.isEmpty() || repo.isEmpty()) {
            showToast("Sem run para carregar logs")
            return
        }
        viewModelScope.launch {
            try {
                val logs = GitHubRepository.jobLogs(owner, repo, runId, ghToken)
                setBuild(logs = logs, problems = parseProblems(logs))
            } catch (e: Exception) {
                showToast("Logs falharam: ${e.message}")
            }
        }
    }

    fun parseProblems(logs: String): List<ProblemItem> {
        if (logs.isEmpty()) return emptyList()
        val out = mutableListOf<ProblemItem>()
        val seen = mutableSetOf<String>()
        val patterns = listOf(
            Regex("""^e:\s*file:///(.+?):\((\d+),\d+\):\s*(.*)$"""),
            Regex("""^e:\s*(.+?):(\d+),\d+:\s*(.*)$"""),
            Regex("""([\w./-]+\.(?:kt|java|xml|kts)):(\d+):\d+:\s*(?:error:\s*)?(.*)$"""),
            Regex("""([\w./-]+\.(?:kt|java|xml|kts)):(\d+):.*\berror\b.*$""")
        )
        for (rawLine in logs.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            for (p in patterns) {
                val m = p.find(line) ?: continue
                val file = m.groupValues.getOrNull(1)?.trim().orEmpty()
                val num = m.groupValues.getOrNull(2)?.toIntOrNull() ?: continue
                val msg = m.groupValues.getOrNull(3)?.trim().orEmpty().ifEmpty { line }
                val key = "$file:$num:$msg"
                if (file.isNotEmpty() && seen.add(key)) {
                    out += ProblemItem(file, num, msg, line)
                }
                break
            }
        }
        return out.take(80)
    }
}
