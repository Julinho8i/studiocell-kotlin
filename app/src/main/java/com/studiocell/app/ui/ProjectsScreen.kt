package com.studiocell.app.ui

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.studiocell.app.core.ApkInstaller
import com.studiocell.app.data.ProjectMeta
import com.studiocell.app.data.slugify
import kotlinx.coroutines.delay

/**
 * Tela inicial estilo Sketchware: "Meus Projetos" em cards (grade 2 colunas)
 * + aba "Modelos" (templates Views/Compose) + FAB de novo projeto.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(
    vm: StudioCellViewModel,
    onOpenProject: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) } // 0 Projetos | 1 Modelos
    var showCreate by remember { mutableStateOf(false) }
    var presetTemplate by remember { mutableStateOf("views") }
    var pendingDelete by remember { mutableStateOf<ProjectMeta?>(null) }

    fun openCreate(template: String) {
        presetTemplate = template
        showCreate = true
    }

    val context = LocalContext.current
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val filename = queryDisplayName(context, uri) ?: uri.lastPathSegment ?: "projeto.zip"
            val meta = vm.importProjectZip(uri, filename)
            if (meta != null) onOpenProject(meta.id)
        }
    }

    fun launchImport() {
        importLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed"))
    }

    // Toast vindo do ViewModel: mostra e limpa sozinho depois de alguns segundos.
    val toast = vm.toast
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(3500)
            vm.clearToast()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("StudioCell", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Meus projetos",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = onOpenSettings, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.Settings, contentDescription = "Ajustes")
                        }
                    }
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = { openCreate("views") },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("Novo Projeto") }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Projetos") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Modelos") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }

                if (selectedTab == 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        OutlinedButton(onClick = { launchImport() }) {
                            Icon(
                                Icons.Filled.Upload,
                                contentDescription = null,
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .size(18.dp)
                            )
                            Text("Importar ZIP")
                        }
                    }

                    if (vm.projects.isEmpty()) {
                        EmptyProjects(
                            onCreate = { openCreate("views") },
                            onImport = { launchImport() },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp)
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(vm.projects, key = { it.id }) { project ->
                                ProjectCard(
                                    project = project,
                                    onClick = {
                                        vm.openProject(project.id)
                                        onOpenProject(project.id)
                                    },
                                    onExport = {
                                        val file = vm.exportProjectZip(project.id)
                                        if (file != null) {
                                            ApkInstaller.shareFile(context, file, "application/zip")
                                        }
                                    },
                                    onDelete = { pendingDelete = project }
                                )
                            }
                        }
                    }
                } else {
                    ModelsTab(
                        onUseTemplate = { openCreate(it) },
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp)
                    )
                }
            }
        }

        if (toast != null) {
            Snackbar(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp, bottom = 88.dp),
                action = {
                    TextButton(onClick = { vm.clearToast() }) { Text("Fechar") }
                }
            ) {
                Text(toast)
            }
        }
    }

    if (showCreate) {
        CreateProjectDialog(
            presetTemplate = presetTemplate,
            onDismiss = { showCreate = false },
            onCreate = { name, pkg, template ->
                val meta = vm.createProject(name, pkg, template)
                showCreate = false
                if (meta != null) onOpenProject(meta.id)
            }
        )
    }

    pendingDelete?.let { project ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Excluir projeto?") },
            text = {
                Text("Excluir \"${project.name}\" (${project.packageName})? Isso apaga todos os arquivos do projeto neste aparelho. Não dá para desfazer.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.deleteProjectById(project.id)
                        pendingDelete = null
                    }
                ) { Text("Excluir", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancelar") }
            }
        )
    }
}

private fun queryDisplayName(context: android.content.Context, uri: android.net.Uri): String? {
    val cursor = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
    } catch (e: Exception) {
        null
    }
    return cursor?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}

@Composable
private fun EmptyProjects(onCreate: () -> Unit, onImport: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(88.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Filled.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp)
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Nenhum projeto ainda", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "Crie seu primeiro app com um toque no botão Novo Projeto, ou importe um ZIP de projeto já existente.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onCreate, modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
            Text("Novo Projeto")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onImport, modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(
                Icons.Filled.Upload,
                contentDescription = null,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(18.dp)
            )
            Text("Importar ZIP")
        }
    }
}

@Composable
private fun ModelsTab(onUseTemplate: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Escolha um modelo para começar. Você pode trocar depois importando/exportando o projeto.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TemplateCard(
            title = "Views (XML)",
            subtitle = "Clássico estilo Sketchware: MainActivity em Kotlin + layout XML (activity_main.xml). A aba Vista mostra a prévia do layout.",
            icon = { Icon(Icons.Filled.Layers, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            onClick = { onUseTemplate("views") }
        )
        TemplateCard(
            title = "Compose",
            subtitle = "Interface moderna em Jetpack Compose, tudo em Kotlin (sem XML). Ideal para telas dinâmicas e listas.",
            icon = { Icon(Icons.Filled.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            onClick = { onUseTemplate("compose") }
        )
    }
}

@Composable
private fun TemplateCard(
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(modifier = Modifier.padding(end = 14.dp)) { icon() }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Usar este modelo",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Icon(
                Icons.Filled.OpenInNew,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ProjectCard(
    project: ProjectMeta,
    onClick: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val letter = project.name.trim().firstOrNull()?.uppercase() ?: "?"

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            letter,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Opções do projeto")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Abrir") },
                            leadingIcon = { Icon(Icons.Filled.OpenInNew, contentDescription = null) },
                            onClick = { menuOpen = false; onClick() },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        DropdownMenuItem(
                            text = { Text("Exportar ZIP") },
                            leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                            onClick = { menuOpen = false; onExport() },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        DropdownMenuItem(
                            text = { Text("Excluir") },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = { menuOpen = false; onDelete() },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                project.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                project.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniChip(
                    text = if (project.template == "compose") "Compose" else "Views",
                    container = MaterialTheme.colorScheme.primaryContainer,
                    content = MaterialTheme.colorScheme.onPrimaryContainer
                )
                if (project.lastConclusion.isNotBlank()) {
                    val (label, container, content) = conclusionStyle(project.lastConclusion)
                    MiniChip(text = label, container = container, content = content)
                }
            }
        }
    }
}

private fun conclusionStyle(conclusion: String): Triple<String, Color, Color> {
    return when (conclusion.lowercase()) {
        "success" -> Triple("Build OK", Color(0xFF14361F), Color(0xFFA5D6A7))
        "failure", "cancelled", "timed_out" -> Triple("Build falhou", Color(0xFF3D1713), Color(0xFFFFDAD6))
        else -> Triple(conclusion, Color(0xFF26364A), Color(0xFFB3C7DD))
    }
}

@Composable
private fun MiniChip(text: String, container: Color, content: Color) {
    Surface(shape = RoundedCornerShape(50), color = container) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            maxLines = 1
        )
    }
}

/**
 * Diálogo de novo projeto estilo Sketchware: nome do app, pacote gerado
 * automaticamente a partir do nome (editável), código de versão 1 implícito
 * no ViewModel e seleção do template (Views ou Compose).
 */
@Composable
private fun CreateProjectDialog(
    presetTemplate: String,
    onDismiss: () -> Unit,
    onCreate: (name: String, pkg: String, template: String) -> Unit
) {
    var appName by remember(presetTemplate) { mutableStateOf("") }
    var template by remember(presetTemplate) { mutableStateOf(if (presetTemplate == "compose") "compose" else "views") }
    var pkgTouched by remember { mutableStateOf(false) }
    var pkgTyped by remember { mutableStateOf("") }

    val effectivePkg = if (pkgTouched) pkgTyped else "com.example." + slugify(appName)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Novo Projeto") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = appName,
                    onValueChange = { appName = it },
                    label = { Text("Nome do app") },
                    placeholder = { Text("Meu App") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = effectivePkg,
                    onValueChange = {
                        pkgTyped = it
                        pkgTouched = true
                    },
                    label = { Text("Pacote do app") },
                    supportingText = {
                        Text("Gerado do nome (com.example.<nome>). Edite se quiser outro pacote. Versão inicial: 1.")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Modelo", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    TemplateChoiceCard(
                        title = "Views",
                        subtitle = "Kotlin + XML",
                        icon = { Icon(Icons.Filled.Layers, contentDescription = null) },
                        selected = template == "views",
                        onClick = { template = "views" },
                        modifier = Modifier.weight(1f)
                    )
                    TemplateChoiceCard(
                        title = "Compose",
                        subtitle = "Kotlin UI moderna",
                        icon = { Icon(Icons.Filled.Code, contentDescription = null) },
                        selected = template == "compose",
                        onClick = { template = "compose" },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(appName.trim(), effectivePkg.trim(), template) },
                enabled = appName.isNotBlank()
            ) { Text("Criar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun TemplateChoiceCard(
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline
    }
    val container = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = container,
        border = BorderStroke(2.dp, borderColor),
        modifier = modifier.heightIn(min = 96.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .clickable { onClick() },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            icon()
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
