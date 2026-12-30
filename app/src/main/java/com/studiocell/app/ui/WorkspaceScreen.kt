package com.studiocell.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studiocell.app.editorweb.MonacoController
import com.studiocell.app.editorweb.MonacoEditor

/**
 * Workspace do projeto (estilo Sketchware): abas inferiores Vista / Código /
 * Build / IA. Vista insere componentes no layout (Views) ou no marcador
 * `// __STUDIOCELL_INSERT__` (Compose); Código é o Monaco em WebView com
 * gaveta de arquivos; Build roda no GitHub Actions; IA usa o chat do VM.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceScreen(vm: StudioCellViewModel, onBack: () -> Unit) {
    val snackbarHostState = remember { SnackbarHostState() }
    val toast = vm.toast
    LaunchedEffect(toast) {
        if (toast != null) {
            snackbarHostState.showSnackbar(toast)
            vm.clearToast()
        }
    }

    val current = vm.current
    if (current == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Nenhum projeto aberto")
                Spacer(Modifier.height(12.dp))
                Button(onClick = onBack) { Text("Voltar") }
            }
        }
        return
    }

    var tab by rememberSaveable { mutableStateOf(0) }
    val controller = remember { MonacoController() }

    // Erro clicável no Build: troca para a aba Código e vai para a linha.
    LaunchedEffect(vm.gotoLineRequest) {
        val req = vm.gotoLineRequest
        if (req != null) {
            tab = 1
            controller.gotoLine(req.second)
            vm.consumeGotoLineRequest()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(current.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${current.packageName} · ${if (current.template == "compose") "Compose" else "Views"}",
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { vm.closeProject(); onBack() }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                actions = {
                    if (vm.saveStatus.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.padding(end = 12.dp)
                        ) {
                            Text(
                                vm.saveStatus,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(Icons.Filled.Visibility, contentDescription = null) },
                    label = { Text("Vista") }
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = { Icon(Icons.Filled.Code, contentDescription = null) },
                    label = { Text("Código") }
                )
                NavigationBarItem(
                    selected = tab == 2, onClick = { tab = 2 },
                    icon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                    label = { Text("Build") }
                )
                NavigationBarItem(
                    selected = tab == 3, onClick = { tab = 3 },
                    icon = { Icon(Icons.Filled.Star, contentDescription = null) },
                    label = { Text("IA") }
                )
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> VistaTab(vm, onOpenCode = { tab = 1 })
                1 -> CodeTab(vm, controller)
                2 -> BuildTab(vm, onOpenProblem = { file, line ->
                    vm.openFileAt(file, line)
                    tab = 1
                })
                else -> AiTab(vm, controller)
            }
        }
    }
}

// ---------------------------------------------------------------- Vista

private data class UiComponent(val index: Int, val tag: String, val attrs: Map<String, String>) {
    val shortTag: String get() = tag.substringAfterLast('.')
    val id: String get() = attrs["id"].orEmpty().substringAfter("@+id/").substringAfter("@id/")
    val text: String get() = attrs["text"].orEmpty()
}

private val tagRegex = Regex("""<([A-Za-z][\w.]*)((?:[^>"']|"[^"]*"|'[^']*')*)>""")
private val attrRegex = Regex("""android:([\w]+)="([^"]*)\"""")

private fun parseComponents(xml: String): List<UiComponent> {
    val out = mutableListOf<UiComponent>()
    var components = 0
    for (m in tagRegex.findAll(xml)) {
        val tag = m.groupValues[1]
        if (tag.startsWith("?") || tag.equals("xml", ignoreCase = true)) continue
        val attrs = attrRegex.findAll(m.groupValues[2])
            .associate { it.groupValues[1] to it.groupValues[2] }
        out += UiComponent(components, tag, attrs)
        components++
    }
    return out
}

/** Troca (ou remove, se value vazia) um atributo do n-ésimo componente. */
private fun updateComponentAttr(xml: String, componentIndex: Int, attr: String, value: String): String {
    val matches = tagRegex.findAll(xml).filter {
        !it.groupValues[1].startsWith("?") && !it.groupValues[1].equals("xml", ignoreCase = true)
    }.toList()
    val match = matches.getOrNull(componentIndex) ?: return xml
    val segment = match.value
    val name = "android:$attr"
    val pattern = Regex("""\s*$name="[^"]*\"""")
    val newSegment = when {
        value.isEmpty() -> pattern.replace(segment, "")
        pattern.containsMatchIn(segment) -> pattern.replace(segment, " $name=\"$value\"")
        segment.endsWith("/>") -> segment.dropLast(2) + " $name=\"$value\" />"
        else -> segment.dropLast(1) + " $name=\"$value\">"
    }
    return xml.substring(0, match.range.first) + newSegment + xml.substring(match.range.last + 1)
}

private fun uniqueSuffix(xml: String, base: String): Int {
    var n = 1
    while (xml.contains("@+id/${base}$n\"")) n++
    return n
}

private data class PaletteItem(
    val label: String,
    val xmlSnippet: String,
    val composeSnippet: String,
    val imports: List<String> = emptyList()
)

private fun paletteFor(xml: String): List<PaletteItem> {
    val tv = uniqueSuffix(xml, "tvNovo"); val btn = uniqueSuffix(xml, "btnNovo")
    val et = uniqueSuffix(xml, "etNovo"); val iv = uniqueSuffix(xml, "ivNovo")
    val lay = uniqueSuffix(xml, "layoutNovo")
    return listOf(
        PaletteItem("TextView",
            """<TextView
        android:id="@+id/tvNovo$tv"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="Novo texto" />""",
            """Text(text = "Novo texto", fontSize = 18.sp)"""),
        PaletteItem("Button",
            """<Button
        android:id="@+id/btnNovo$btn"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="Botão" />""",
            """Button(onClick = {}) { Text("Botão") }""",
            listOf("androidx.compose.material3.Button")),
        PaletteItem("EditText",
            """<EditText
        android:id="@+id/etNovo$et"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:hint="Digite aqui" />""",
            """OutlinedTextField(value = "", onValueChange = {}, label = { Text("Digite aqui") })""",
            listOf("androidx.compose.material3.OutlinedTextField")),
        PaletteItem("ImageView",
            """<ImageView
        android:id="@+id/ivNovo$iv"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:src="@android:drawable/ic_menu_gallery" />""",
            """Text(text = "[imagem]")"""),
        PaletteItem("Linear vertical",
            """<LinearLayout
        android:id="@+id/layoutNovo$lay"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="vertical">
        <TextView
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:text="Dentro do layout" />
    </LinearLayout>""",
            """Column { Text("Dentro do layout") }""",
            listOf("androidx.compose.foundation.layout.Column")),
        PaletteItem("Linear horizontal",
            """<LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="horizontal">
        <TextView
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:text="Linha" />
    </LinearLayout>""",
            """Row { Text("Linha") }""",
            listOf("androidx.compose.foundation.layout.Row")),
        PaletteItem("FrameLayout",
            """<FrameLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content">
        <TextView
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:text="Frame" />
    </FrameLayout>""",
            """Box { Text("Frame") }""",
            listOf("androidx.compose.foundation.layout.Box")),
        PaletteItem("ScrollView",
            """<ScrollView
        android:layout_width="match_parent"
        android:layout_height="wrap_content">
        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:orientation="vertical">
            <TextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="Rolável" />
        </LinearLayout>
    </ScrollView>""",
            """Text(text = "Rolável")""")
    )
}

@Composable
private fun VistaTab(vm: StudioCellViewModel, onOpenCode: () -> Unit) {
    val current = vm.current ?: return
    val isCompose = current.template == "compose"
    val layoutPath = vm.files.keys.firstOrNull { it.endsWith("activity_main.xml") }
    val mainPath = vm.files.keys.firstOrNull { it.endsWith("MainActivity.kt") }
    val xml = layoutPath?.let { vm.files[it] }.orEmpty()
    val components = remember(xml) { if (isCompose) emptyList() else parseComponents(xml) }

    var selectedIndex by remember { mutableStateOf(-1) }
    var showProperties by remember { mutableStateOf(false) }
    val selected = components.getOrNull(selectedIndex)

    fun insert(item: PaletteItem) {
        if (isCompose) {
            val path = mainPath ?: run { vm.showToast("MainActivity.kt não encontrado"); return }
            var content = vm.files[path].orEmpty()
            if (!content.contains("// __STUDIOCELL_INSERT__")) {
                vm.showToast("Marcador da Vista não está no MainActivity.kt")
                return
            }
            for (imp in item.imports) {
                if (!content.contains("import $imp")) {
                    val pkgEnd = content.indexOf('\n')
                    content = if (pkgEnd >= 0)
                        content.substring(0, pkgEnd + 1) + "import $imp\n" + content.substring(pkgEnd + 1)
                    else "import $imp\n$content"
                }
            }
            content = content.replaceFirst(
                "// __STUDIOCELL_INSERT__",
                item.composeSnippet + "\n                    // __STUDIOCELL_INSERT__"
            )
            vm.updateFileContent(path, content)
        } else {
            val path = layoutPath ?: run { vm.showToast("activity_main.xml não encontrado"); return }
            val content = vm.files[path].orEmpty()
            val closeIdx = content.lastIndexOf("</")
            if (closeIdx < 0) {
                vm.showToast("Layout sem tag de fechamento")
                return
            }
            vm.updateFileContent(
                path,
                content.substring(0, closeIdx) + "    " + item.xmlSnippet + "\n    " + content.substring(closeIdx)
            )
        }
        vm.showToast("${item.label} inserido")
    }

    Column(Modifier.fillMaxSize()) {
        Text(
            if (isCompose) "Paleta — toca para inserir na tela (Compose)"
            else "Paleta — toca para inserir no layout",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(paletteFor(xml)) { item ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.clickable { insert(item) }
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(item.label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        HorizontalDivider()

        // "Tela do telefone": prévia simplificada dos componentes.
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier.width(260.dp).heightIn(max = 420.dp)
                    .border(BorderStroke(2.dp, MaterialTheme.colorScheme.outline), RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(24.dp))
                    .padding(12.dp)
            ) {
                if (isCompose) {
                    val mainContent = mainPath?.let { vm.files[it] }.orEmpty()
                    val texts = remember(mainContent) {
                        Regex("""Text\(\s*text\s*=\s*"([^"]+)\"""")
                            .findAll(mainContent).mapNotNull { it.groupValues.getOrNull(1) }.toList()
                    }
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            current.name, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        if (texts.isEmpty()) Text("(sem textos na tela)", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        texts.forEach { t ->
                            Text(t, Modifier.padding(vertical = 3.dp), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                } else if (components.isEmpty()) {
                    Text("Layout vazio", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn {
                        itemsIndexed(components) { idx, comp ->
                            val isSel = idx == selectedIndex
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSel) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                                    .clickable { selectedIndex = idx; showProperties = true }
                            ) {
                                Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                    Text(comp.shortTag, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    val sub = listOfNotNull(
                                        comp.text.ifEmpty { null },
                                        comp.id.ifEmpty { null }?.let { "#$it" }
                                    ).joinToString(" · ")
                                    if (sub.isNotEmpty()) {
                                        Text(sub, style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                "Toca num componente para ver as Propriedades",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            OutlinedButton(onClick = onOpenCode) { Text("Abrir no Código") }
        }
    }

    val layoutPathNonNull = layoutPath
    val selectedIndexValue = selected?.index ?: -1
    if (showProperties && selected != null && layoutPathNonNull != null) {
        PropertiesDialog(
            component = selected,
            onDismiss = { showProperties = false },
            onApply = { updates ->
                var content = vm.files[layoutPathNonNull!!].orEmpty()
                for ((attr, value) in updates) {
                    content = updateComponentAttr(content, selectedIndexValue, attr, value)
                }
                vm.updateFileContent(layoutPathNonNull!!, content)
                showProperties = false
            }
        )
    }
}

@Composable
private fun PropertiesDialog(
    component: UiComponent,
    onDismiss: () -> Unit,
    onApply: (List<Pair<String, String>>) -> Unit
) {
    var id by remember(component.index) { mutableStateOf(component.id) }
    var text by remember(component.index) { mutableStateOf(component.text) }
    var width by remember(component.index) { mutableStateOf(component.attrs["layout_width"].orEmpty()) }
    var height by remember(component.index) { mutableStateOf(component.attrs["layout_height"].orEmpty()) }
    var gravity by remember(component.index) { mutableStateOf(component.attrs["gravity"].orEmpty()) }
    var textSize by remember(component.index) { mutableStateOf(component.attrs["textSize"].orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Propriedades — ${component.shortTag}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(id, { id = it }, label = { Text("ID (android:id)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(text, { text = it }, label = { Text("Texto (android:text)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(width, { width = it }, label = { Text("Largura") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(height, { height = it }, label = { Text("Altura") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(gravity, { gravity = it }, label = { Text("Gravidade") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(textSize, { textSize = it }, label = { Text("Tam. do texto") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text(
                    "Ver tudo: edite o XML completo na aba Código.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val idValue = when {
                    id.isBlank() -> ""
                    id.startsWith("@") -> id
                    else -> "@+id/$id"
                }
                onApply(listOf(
                    "id" to idValue,
                    "text" to text,
                    "layout_width" to width,
                    "layout_height" to height,
                    "gravity" to gravity,
                    "textSize" to textSize
                ))
            }) { Text("Aplicar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

// ---------------------------------------------------------------- Código

private fun languageFor(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
    "kt" -> "kotlin"
    "kts" -> "kotlin"
    "xml" -> "xml"
    "md" -> "markdown"
    "json" -> "json"
    "yml", "yaml" -> "yaml"
    "properties", "pro" -> "ini"
    "html" -> "html"
    "js" -> "javascript"
    else -> "plaintext"
}

@Composable
private fun CodeTab(vm: StudioCellViewModel, controller: MonacoController) {
    var showFiles by remember { mutableStateOf(true) }
    var search by remember { mutableStateOf("") }
    var showNewFile by remember { mutableStateOf(false) }
    var showNewFolder by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<String?>(null) }

    val allPaths = vm.files.keys.sorted()
    val visiblePaths = if (search.isBlank()) allPaths
        else allPaths.filter { it.contains(search, ignoreCase = true) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { showFiles = !showFiles }) {
                Icon(Icons.Filled.Folder, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp)); Text("Arquivos")
            }
            TextButton(onClick = { showNewFile = true }) {
                Icon(Icons.Filled.Add, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp)); Text("Arquivo")
            }
            TextButton(onClick = { showNewFolder = true }) {
                Icon(Icons.Filled.Add, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp)); Text("Pasta")
            }
        }

        if (showFiles) {
            OutlinedTextField(
                value = search, onValueChange = { search = it },
                label = { Text("Buscar no projeto") }, singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
            )
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 210.dp).padding(horizontal = 8.dp)) {
                items(visiblePaths) { path ->
                    val depth = path.count { it == '/' }
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (path == vm.activeFile) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .clickable { vm.openFile(path) }
                            .padding(start = (8 + depth * 12).dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            path.substringAfterLast('/'),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (path == vm.activeFile) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        IconButton(onClick = { renameTarget = path }, Modifier.size(36.dp)) {
                            Icon(Icons.Filled.Edit, contentDescription = "Renomear", Modifier.size(17.dp))
                        }
                        IconButton(onClick = { deleteTarget = path }, Modifier.size(36.dp)) {
                            Icon(Icons.Filled.Delete, contentDescription = "Excluir", Modifier.size(17.dp))
                        }
                    }
                }
                if (visiblePaths.isEmpty()) {
                    item {
                        Text("Nenhum arquivo", Modifier.padding(12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            HorizontalDivider()
        }

        if (vm.openFiles.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(vm.openFiles) { path ->
                    val isActive = path == vm.activeFile
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isActive) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable { vm.openFile(path) }
                    ) {
                        Row(
                            Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(path.substringAfterLast('/'), style = MaterialTheme.typography.labelMedium)
                            IconButton(onClick = { vm.closeOpenFile(path) }, Modifier.size(26.dp)) {
                                Icon(Icons.Filled.Close, contentDescription = "Fechar aba", Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
            HorizontalDivider()
        }

        val active = vm.activeFile
        if (active.isEmpty() || active !in vm.files) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Abre um arquivo na gaveta Arquivos para editar.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            MonacoEditor(
                controller = controller,
                path = active,
                initialContent = vm.files[active].orEmpty(),
                language = languageFor(active),
                onChanged = { p, c -> vm.updateFileContent(p, c) },
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (showNewFile) {
        PathDialog("Novo arquivo", "", "Criar", { showNewFile = false }) { path ->
            if (path.isNotBlank()) { vm.createFileAt(path.trim()); vm.openFile(path.trim()) }
        }
    }
    if (showNewFolder) {
        PathDialog("Nova pasta", "app/src/main/java/com/example/", "Criar pasta", { showNewFolder = false }) { path ->
            if (path.isNotBlank()) vm.createFolderAt(path.trim())
        }
    }
    renameTarget?.let { old ->
        PathDialog("Renomear", old, "Renomear", { renameTarget = null }) { newPath ->
            if (newPath.isNotBlank()) vm.renamePathAt(old, newPath.trim())
        }
    }
    deleteTarget?.let { path ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Excluir arquivo") },
            text = { Text("Excluir $path do projeto?") },
            confirmButton = {
                TextButton(onClick = { vm.deletePathAt(path); deleteTarget = null }) { Text("Excluir") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun PathDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember(title, initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value, onValueChange = { value = it },
                label = { Text("Caminho no projeto") }, singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value); onDismiss() }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

// ---------------------------------------------------------------- Build

@Composable
private fun BuildTab(vm: StudioCellViewModel, onOpenProblem: (String, Int) -> Unit) {
    val state = vm.buildState
    val steps = listOf("Sincronizar", "Disparar", "Compilar", "Pronto")
    val activeStep = when (state.stage) {
        "Sincronizar" -> 0
        "Disparar" -> 1
        "Compilar", "Baixar APK" -> 2
        "Pronto" -> 3
        else -> -1
    }

    Surface(color = MaterialTheme.colorScheme.surface) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("Build pelo GitHub Actions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Sincroniza os arquivos, dispara o workflow e baixa o APK quando terminar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    steps.forEachIndexed { i, label ->
                        val done = activeStep > i || state.stage == "Pronto"
                        val currentStep = activeStep == i
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = when {
                                    currentStep -> MaterialTheme.colorScheme.primary
                                    done -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("${i + 1}", style = MaterialTheme.typography.labelMedium,
                                        color = if (currentStep) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(label, style = MaterialTheme.typography.labelSmall,
                                color = if (currentStep) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (state.running) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (state.message.isNotEmpty()) {
                item { Text(state.message, style = MaterialTheme.typography.bodyMedium) }
            }
            item {
                Button(
                    onClick = { vm.startBuild() }, enabled = !state.running,
                    modifier = Modifier.fillMaxWidth().height(54.dp)
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (state.running) "Building..." else "Run — Build APK", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { vm.cancelBuild() }, enabled = state.running,
                        modifier = Modifier.weight(1f)
                    ) { Text("Cancelar") }
                    Button(
                        onClick = { vm.installBuiltApk() }, enabled = state.hasArtifact && !state.running,
                        modifier = Modifier.weight(1f)
                    ) { Text("Instalar APK") }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { vm.loadBuildLogs() }, modifier = Modifier.weight(1f)) {
                        Text("Carregar logs")
                    }
                    if (state.conclusion.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (state.conclusion.equals("success", ignoreCase = true))
                                MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(state.conclusion, Modifier.padding(10.dp), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            if (state.problems.isNotEmpty()) {
                item {
                    Text("Problemas (${state.problems.size}) — toca para abrir",
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                items(state.problems) { problem ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onOpenProblem(problem.file, problem.line) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text("${problem.file}:${problem.line}",
                                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(problem.message, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (state.logs.isNotEmpty()) {
                item {
                    Text("Logs", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            state.logs.takeLast(20000),
                            fontFamily = FontFamily.Monospace, fontSize = 11.sp,
                            modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()).padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- IA

private data class CodeBlock(val path: String?, val code: String)

private fun extractCodeBlocks(text: String): List<CodeBlock> {
    val regex = Regex("""```([A-Za-z0-9_+-]*)(?::([^\s`]+))?\s*\n(.*?)```""", RegexOption.DOT_MATCHES_ALL)
    return regex.findAll(text).mapNotNull { m ->
        val code = m.groupValues.getOrNull(3)?.trimEnd('\n').orEmpty()
        if (code.isBlank()) null else CodeBlock(m.groupValues.getOrNull(2)?.ifEmpty { null }, code)
    }.toList()
}

@Composable
private fun AiTab(vm: StudioCellViewModel, controller: MonacoController) {
    var input by remember { mutableStateOf("") }
    var useFile by remember { mutableStateOf(true) }
    var useError by remember { mutableStateOf(true) }
    var useSelection by remember { mutableStateOf(true) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    LaunchedEffect(vm.aiMessages.size) {
        if (vm.aiMessages.isNotEmpty()) listState.animateScrollToItem(vm.aiMessages.lastIndex)
    }

    fun baseContext(): String {
        val parts = mutableListOf<String>()
        if (useFile) {
            val path = vm.activeFile
            if (path.isNotEmpty() && path in vm.files) {
                parts += "Arquivo atual: $path\n```\n${vm.files[path]}\n```"
            }
        }
        if (useError) {
            val problems = vm.buildState.problems
            if (problems.isNotEmpty()) {
                parts += "Problemas do último build:\n" +
                    problems.joinToString("\n") { "- ${it.file}:${it.line} ${it.message}" }
            } else if (vm.buildState.logs.isNotEmpty()) {
                parts += "Logs recentes do build:\n${vm.buildState.logs.takeLast(4000)}"
            }
        }
        return parts.joinToString("\n\n")
    }

    fun ask(display: String, prompt: String) {
        val ctx = baseContext()
        val full = buildString {
            if (ctx.isNotEmpty()) append(ctx).append("\n\n")
            append("Pedido: ").append(prompt)
        }
        if (useSelection) {
            controller.getSelection { sel ->
                val withSel = if (sel.isNotBlank()) full + "\n\nSeleção no editor:\n$sel" else full
                vm.askAi(display, withSel)
            }
        } else {
            vm.askAi(display, full)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Contexto:", style = MaterialTheme.typography.labelLarge)
            FilterChip(selected = useFile, onClick = { useFile = !useFile }, label = { Text("Arquivo") })
            FilterChip(selected = useError, onClick = { useError = !useError }, label = { Text("Erro do build") })
            FilterChip(selected = useSelection, onClick = { useSelection = !useSelection }, label = { Text("Seleção") })
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = { ask("Explicar o arquivo atual", "Explique o arquivo atual de forma curta, seção por seção.") }) {
                Text("Explicar")
            }
            OutlinedButton(onClick = { ask("Gerar código", "Gere o código pedido a seguir e, se for arquivo, use a cerca com caminho.") }) {
                Text("Gerar")
            }
            OutlinedButton(onClick = { ask("Corrigir o arquivo atual", "Corrija o arquivo atual (e o erro do build, se houver) e mostre o arquivo completo na cerca com o caminho.") }) {
                Text("Corrigir")
            }
            TextButton(onClick = { vm.clearAi() }) { Text("Limpar") }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(vm.aiMessages) { _, msg ->
                val isUser = msg.role == "user"
                val isError = msg.role == "error"
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = when {
                            isUser -> MaterialTheme.colorScheme.primaryContainer
                            isError -> MaterialTheme.colorScheme.errorContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.fillMaxWidth(if (isUser) 0.85f else 0.95f)
                    ) {
                        Text(msg.text, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (msg.role == "assistant") {
                        extractCodeBlocks(msg.text).forEach { block ->
                            val target = block.path ?: vm.activeFile.ifEmpty { "app/src/main/java/com/example/App.kt" }
                            Spacer(Modifier.height(4.dp))
                            OutlinedButton(onClick = {
                                if (target in vm.files) vm.updateFileContent(target, block.code)
                                else vm.createFileAt(target, block.code)
                                vm.showToast("Aplicado em $target")
                            }) { Text("Aplicar em ${target.substringAfterLast('/')}") }
                        }
                    }
                }
            }
            if (vm.aiMessages.isEmpty()) {
                item {
                    Text(
                        "Pergunte sobre o projeto. A IA vê o arquivo/seleção/erro marcados acima e só aplica código quando você toca em Aplicar.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
            if (vm.aiBusy) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp)); Text("Pensando...")
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = input, onValueChange = { input = it },
                label = { Text("Pergunte à IA") }, modifier = Modifier.weight(1f),
                maxLines = 4
            )
            Button(
                onClick = {
                    val text = input.trim()
                    if (text.isNotEmpty() && !vm.aiBusy) { ask(text, text); input = "" }
                },
                enabled = input.isNotBlank() && !vm.aiBusy
            ) { Text("Enviar") }
        }
    }
}
