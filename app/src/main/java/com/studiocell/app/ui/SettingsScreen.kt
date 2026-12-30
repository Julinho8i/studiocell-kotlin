package com.studiocell.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Provedor de IA: chave salva no ViewModel, rótulo exibido e modelo predefinido. */
private data class AiProviderPreset(val key: String, val label: String, val presetModel: String)

private val AI_PROVIDERS = listOf(
    AiProviderPreset("gemini", "Gemini", "gemini-2.0-flash"),
    AiProviderPreset("openai", "OpenAI", "gpt-4o-mini"),
    AiProviderPreset("anthropic", "Anthropic", "claude-3-5-sonnet-latest"),
    AiProviderPreset("openrouter", "OpenRouter", "openai/gpt-4o-mini"),
    AiProviderPreset("custom", "Personalizado", "")
)

/**
 * Ajustes estilo Sketchware: abas GitHub | IA. Tudo salva imediatamente
 * via setters do ViewModel (onValueChange), sem botão "Salvar".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: StudioCellViewModel, onBack: () -> Unit) {
    var selectedTab by remember { mutableStateOf(0) } // 0 GitHub | 1 IA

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
                    title = { Text("Ajustes") },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = "Voltar")
                        }
                    }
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
                        text = { Text("GitHub") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("IA") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (selectedTab == 0) {
                        GithubTab(vm)
                    } else {
                        AiTab(vm)
                    }
                }
            }
        }

        if (toast != null) {
            Snackbar(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
                action = {
                    TextButton(onClick = { vm.clearToast() }) { Text("Fechar") }
                }
            ) {
                Text(toast)
            }
        }
    }
}

@Composable
private fun GithubTab(vm: StudioCellViewModel) {
    var tokenVisible by remember { mutableStateOf(false) }

    Text("GitHub", style = MaterialTheme.typography.titleMedium)
    Text(
        "O StudioCell compila seus projetos no GitHub Actions. Para isso, ele precisa de um token pessoal com acesso ao repositório.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(
        "Como criar o token: abra github.com/settings/tokens no navegador. O token clássico precisa dos escopos \"repo\" e \"workflow\"; o fine-grained precisa de acesso de leitura/escrita ao repositório e às Actions. Cole o token abaixo — ele fica criptografado neste aparelho.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    OutlinedTextField(
        value = vm.ghToken,
        onValueChange = { vm.setGhToken(it) },
        label = { Text("Token do GitHub") },
        placeholder = { Text("ghp_... ou github_pat_...") },
        singleLine = true,
        visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { tokenVisible = !tokenVisible }, modifier = Modifier.size(48.dp)) {
                Icon(
                    if (tokenVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (tokenVisible) "Ocultar token" else "Mostrar token"
                )
            }
        },
        modifier = Modifier.fillMaxWidth()
    )

    OutlinedButton(
        onClick = { vm.testGithub() },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
        Text("Testar conexão")
    }

    OutlinedTextField(
        value = vm.ghOwner,
        onValueChange = { vm.setGhOwner(it) },
        label = { Text("Usuário ou organização (dono)") },
        placeholder = { Text("seu-usuario") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    OutlinedTextField(
        value = vm.ghRepo,
        onValueChange = { vm.setGhRepo(it) },
        label = { Text("Repositório") },
        placeholder = { Text("meu-app") },
        supportingText = {
            if (vm.current != null) {
                Text("Projeto atual será vinculado a este repositório ao criar/usar.")
            } else {
                Text("Nome do repositório. Se o projeto aberto não tiver repo, este vira o padrão.")
            }
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    Button(
        onClick = { vm.createRepoCurrent(vm.ghRepo.trim()) },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Text("Criar repositório")
    }

    OutlinedButton(
        onClick = { vm.openRepoOnline() },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
        Text("Abrir repositório")
    }

    Spacer(Modifier.height(4.dp))
    Text(
        "Nota de segurança: o token fica criptografado neste aparelho (armazenamento seguro do Android) e só é enviado ao github.com. Nunca compartilhe seu token.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(
        "As alterações são salvas automaticamente ao digitar.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun AiTab(vm: StudioCellViewModel) {
    var keyVisible by remember { mutableStateOf(false) }
    var providerMenuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Ativar IA", style = MaterialTheme.typography.titleMedium)
            Text(
                "Liga/desliga o assistente na aba IA do projeto.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = vm.aiEnabled,
            onCheckedChange = { vm.setAiEnabled(it) },
            modifier = Modifier.heightIn(min = 48.dp)
        )
    }

    Text("Provedor de IA", style = MaterialTheme.typography.labelLarge)
    Box {
        OutlinedButton(
            onClick = { providerMenuOpen = true },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            val current = AI_PROVIDERS.firstOrNull { it.key == vm.aiProvider }
            Text(current?.label ?: vm.aiProvider.ifBlank { "Selecione" })
        }
        DropdownMenu(expanded = providerMenuOpen, onDismissRequest = { providerMenuOpen = false }) {
            AI_PROVIDERS.forEach { preset ->
                DropdownMenuItem(
                    text = { Text(preset.label) },
                    onClick = {
                        vm.setAiProvider(preset.key, preset.presetModel)
                        providerMenuOpen = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
    }
    Text(
        "Trocar de provedor preenche o modelo padrão dele (você pode editar abaixo) e carrega a chave salva daquele provedor.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    if (vm.aiProvider == "openrouter" || vm.aiProvider == "custom") {
        OutlinedTextField(
            value = vm.aiBaseUrl,
            onValueChange = { vm.setAiBaseUrl(it) },
            label = { Text("URL base") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            supportingText = {
                Text(
                    if (vm.aiProvider == "openrouter") {
                        "Padrão: https://openrouter.ai/api/v1"
                    } else {
                        "Ex.: https://meu-provedor/v1 — sem o /chat/completions no fim."
                    }
                )
            },
            modifier = Modifier.fillMaxWidth()
        )
    }

    OutlinedTextField(
        value = vm.aiModel,
        onValueChange = { vm.setAiModel(it) },
        label = { Text("Modelo") },
        placeholder = { Text("ex.: gemini-2.0-flash") },
        supportingText = { Text("Nome exato do modelo no provedor. Editável.") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    OutlinedTextField(
        value = vm.aiKey,
        onValueChange = { vm.setAiKey(it) },
        label = { Text("Chave de API") },
        placeholder = { Text("Cole sua chave do provedor") },
        supportingText = { Text("Chave do provedor selecionado, salva criptografada neste aparelho.") },
        singleLine = true,
        visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { keyVisible = !keyVisible }, modifier = Modifier.size(48.dp)) {
                Icon(
                    if (keyVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (keyVisible) "Ocultar chave" else "Mostrar chave"
                )
            }
        },
        modifier = Modifier.fillMaxWidth()
    )

    OutlinedButton(
        onClick = { vm.testAiConnection() },
        enabled = !vm.aiBusy,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        if (vm.aiBusy) {
            CircularProgressIndicator(modifier = Modifier
                .padding(end = 8.dp)
                .size(18.dp))
            Text("Testando…")
        } else {
            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
            Text("Testar conexão")
        }
    }

    OutlinedButton(
        onClick = { vm.setAiKey("") },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Icon(
            Icons.Filled.Delete,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text("Apagar chave", color = MaterialTheme.colorScheme.error)
    }

    Text(
        "As alterações são salvas automaticamente ao digitar.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
