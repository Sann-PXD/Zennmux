package com.zenn.zennmux.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zenn.zennmux.R
import com.zenn.zennmux.terminal.TerminalTab
import com.zenn.zennmux.terminal.TerminalViewModel

internal data class CommandSuggestion(val label: String, val command: String, val detail: String = "")

@Composable
internal fun ZennmuxScreen(model: TerminalViewModel = viewModel()) {
    val selected = model.selectedTab
    var paletteOpen by remember { mutableStateOf(false) }
    var paletteQuery by remember { mutableStateOf("") }
    var command by remember(selected?.id) { mutableStateOf("") }

    BackHandler(enabled = paletteOpen) { paletteOpen = false }
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.isCtrlPressed && event.key == Key.K) {
                    paletteOpen = true
                    true
                } else {
                    false
                }
            },
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .background(MaterialTheme.colorScheme.background)
                .padding(WindowInsets.statusBars.union(WindowInsets.navigationBars).asPaddingValues())
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Header(
                onNewTab = model::openTab,
                onPalette = { paletteOpen = true },
                onExtraKeys = model::toggleExtraKeys,
                onClear = model::clearOutput,
            )
            Spacer(Modifier.height(14.dp))
            TabStrip(model.tabs, model.selectedTabId, model::selectTab, model::closeTab, model::openTab)
            Spacer(Modifier.height(12.dp))
            model.bootstrapProgress?.let { progress ->
                BootstrapCard(progress.percent, progress.message)
                Spacer(Modifier.height(10.dp))
            }
            model.bootstrapError?.let { error ->
                BootstrapError(error, model::installBootstrap)
                Spacer(Modifier.height(10.dp))
            }
            if (!model.bootstrapInstalled && model.bootstrapProgress == null && model.bootstrapError == null) {
                BootstrapCard(0, "Menyiapkan Linux…")
                Spacer(Modifier.height(10.dp))
            }
            TerminalPanel(
                modifier = Modifier.weight(1f),
                tab = selected,
            )
            if (model.extraKeysVisible) {
                Spacer(Modifier.height(10.dp))
                ExtraKeys(model::sendKey)
            }
            Spacer(Modifier.height(10.dp))
            CommandEntry(
                command = command,
                onCommandChange = { command = it },
                onExecute = model::sendCommand,
                onPalette = { paletteOpen = true },
            )
            Spacer(Modifier.height(8.dp))
            QuickActions(
                onNewTab = model::openTab,
                onInstall = { command = "pkg install " },
                onSearch = { command = "pkg search " },
                onFiles = { command = "cd \"\$HOME\" && ls -la" },
                onEditor = { command = "nano " },
            )
        }
    }

    if (paletteOpen) {
        CommandPalette(
            query = paletteQuery,
            onQueryChange = { paletteQuery = it },
            onDismiss = { paletteOpen = false },
            onRun = { command ->
                model.sendCommand(command)
                paletteQuery = ""
                paletteOpen = false
            },
        )
    }
}

@Composable
private fun Header(
    onNewTab: () -> Unit,
    onPalette: () -> Unit,
    onExtraKeys: () -> Unit,
    onClear: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_zennmux_logo_filled),
            contentDescription = "Zennmux",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(42.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text("Zennmux", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text("Termux, upgraded.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onPalette) {
            Icon(Icons.Default.Search, contentDescription = "Command palette")
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "More actions")
            }
            androidx.compose.material3.DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
            ) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Toggle extra keys") },
                    onClick = { menuOpen = false; onExtraKeys() },
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Clear terminal") },
                    onClick = { menuOpen = false; onClear() },
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("New tab") },
                    onClick = { menuOpen = false; onNewTab() },
                )
            }
        }
    }
}

@Composable
private fun TabStrip(
    tabs: List<TerminalTab>,
    selectedId: String,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
    onAdd: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { tab ->
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (tab.id == selectedId) Color(0xFF292A31) else Color(0xFF18181D))
                    .border(
                        BorderStroke(1.dp, Color.White.copy(alpha = if (tab.id == selectedId) 0.13f else 0.06f)),
                        CircleShape,
                    )
                    .padding(start = 14.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { onSelect(tab.id) },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                ) {
                    Text(
                        tab.label,
                        color = if (tab.id == selectedId) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { onClose(tab.id) }, modifier = Modifier.size(27.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close ${tab.label}", modifier = Modifier.size(15.dp))
                }
            }
        }
        IconButton(
            onClick = onAdd,
            modifier = Modifier
                .size(38.dp)
                .background(Color(0xFF1C1C1E), CircleShape),
        ) {
            Icon(Icons.Default.Add, contentDescription = "New tab")
        }
    }
}

@Composable
private fun BootstrapCard(percent: Int, message: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF191B21))
            .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (percent == 0) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            else Text("$percent%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(10.dp))
            Text(message, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LinearProgressIndicator(
            progress = { percent.coerceIn(0, 100) / 100f },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
            color = MaterialTheme.colorScheme.primary,
            trackColor = Color.White.copy(alpha = 0.08f),
        )
    }
}

@Composable
private fun BootstrapError(message: String, onRetry: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF351D22))
            .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(message, modifier = Modifier.weight(1f), color = Color(0xFFFFB8BE), fontSize = 12.sp)
        TextButton(onClick = onRetry) { Text("Coba lagi") }
    }
}

@Composable
private fun TerminalPanel(
    modifier: Modifier,
    tab: TerminalTab?,
) {
    val scroll = rememberScrollState()
    val clipboard = LocalClipboardManager.current
    val output = tab?.output.orEmpty()
    LaunchedEffect(tab?.id, output.length) {
        scroll.scrollTo(scroll.maxValue)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF111116))
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(24.dp))
            .padding(15.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("SESSION", fontSize = 10.sp, letterSpacing = 1.4.sp, color = Color(0xFF8F91A0))
            Spacer(Modifier.weight(1f))
            Text(if (tab?.isRunning == true) "● active" else "○ stopped", fontSize = 11.sp,
                color = if (tab?.isRunning == true) Color(0xFF9FE1B8) else Color(0xFF9696A1))
            IconButton(
                onClick = { clipboard.setText(AnnotatedString(output)) },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_copy),
                    contentDescription = "Copy terminal output",
                    modifier = Modifier.size(15.dp),
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scroll),
        ) {
            SelectionContainer {
                Text(
                    text = output.ifEmpty { "Zennmux shell\nKetik perintah untuk memulai." },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (output.isEmpty()) Color(0xFF747580) else Color(0xFFE2E2E9),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    softWrap = true,
                )
            }
        }
    }
}

@Composable
private fun ExtraKeys(onKey: (String) -> Unit) {
    val keys = listOf("ESC", "CTRL", "ALT", "TAB", "↑", "↓", "←", "→", "HOME", "END", "|", "~", "/")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        keys.forEach { key ->
            Surface(
                onClick = { onKey(key) },
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF202127),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.07f)),
            ) {
                Text(
                    key,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }
    }
}

@Composable
private fun CommandEntry(
    command: String,
    onCommandChange: (String) -> Unit,
    onExecute: (String) -> Unit,
    onPalette: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val suggestions = remember(command) { suggestionsFor(command) }
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        if (focused && suggestions.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                suggestions.take(5).forEach { suggestion ->
                    Surface(
                        onClick = {
                            onExecute(suggestion.command)
                            onCommandChange("")
                            keyboard?.hide()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF20262A),
                        border = BorderStroke(1.dp, Color(0xFFB8F3D0).copy(alpha = 0.16f)),
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(suggestion.label, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                            if (suggestion.detail.isNotEmpty()) {
                                Text(suggestion.detail, color = Color(0xFF9B9DA8), fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF1C1C22))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
                .padding(start = 15.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("$", color = MaterialTheme.colorScheme.primary, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.width(9.dp))
            BasicTextField(
                value = command,
                onValueChange = onCommandChange,
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { focused = it.isFocused },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = Color(0xFFF0F0F5),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (command.isNotBlank()) {
                            onExecute(command)
                            onCommandChange("")
                        }
                    },
                ),
                decorationBox = { inner ->
                    Box {
                        if (command.isEmpty()) {
                            Text("Run a command…", color = Color(0xFF777984), fontSize = 13.sp)
                        }
                        inner()
                    }
                },
            )
            IconButton(
                onClick = {
                    onPalette()
                },
                modifier = Modifier.size(38.dp),
            ) {
                Icon(Icons.Default.Search, contentDescription = "Open command palette", tint = Color(0xFFB7B8C2))
            }
            TextButton(
                onClick = {
                    if (command.isNotBlank()) {
                        onExecute(command)
                        onCommandChange("")
                    }
                },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 9.dp, vertical = 4.dp),
            ) {
                Text("Run", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun QuickActions(
    onNewTab: () -> Unit,
    onInstall: () -> Unit,
    onSearch: () -> Unit,
    onFiles: () -> Unit,
    onEditor: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QuickAction("+ Tab", onNewTab)
        QuickAction("Install", onInstall)
        QuickAction("Search pkg", onSearch)
        QuickAction("Files", onFiles)
        QuickAction("Editor", onEditor)
    }
}

@Composable
private fun QuickAction(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color(0xFF1B1B21),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CommandPalette(
    query: String,
    onQueryChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onRun: (String) -> Unit,
) {
    val suggestions = remember(query) {
        paletteCommands.filter { it.label.contains(query, ignoreCase = true) ||
            it.command.contains(query, ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Command palette") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Cari command atau package") },
                )
                LazyColumn(modifier = Modifier.height(260.dp)) {
                    items(suggestions, key = { it.command }) { suggestion ->
                        TextButton(
                            onClick = { onRun(suggestion.command) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(suggestion.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(suggestion.command, color = Color(0xFF9B9DA8), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onRun(query) }, enabled = query.isNotBlank()) {
                Text("Run")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private val packageSuggestions = listOf(
    "nodejs" to "JavaScript runtime",
    "python" to "Python language",
    "git" to "Version control",
    "curl" to "HTTP client",
    "vim" to "Terminal editor",
    "nano" to "Simple text editor",
    "openssh" to "SSH client and server",
    "clang" to "C/C++ compiler",
)

private val commandSuggestions = listOf(
    "ls" to "List files",
    "cd" to "Change directory",
    "cat" to "Print file contents",
    "git status" to "Show repository status",
    "python --version" to "Show Python version",
    "node --version" to "Show Node.js version",
    "curl --version" to "Show curl version",
    "vim" to "Open Vim",
    "nano" to "Open Nano",
)

private val paletteCommands = listOf(
    CommandSuggestion("Install Node.js", "pkg install nodejs", "Package"),
    CommandSuggestion("Install Python", "pkg install python", "Package"),
    CommandSuggestion("Install Git", "pkg install git", "Package"),
    CommandSuggestion("Install curl", "pkg install curl", "Package"),
    CommandSuggestion("Update system", "pkg update && pkg upgrade", "Package manager"),
    CommandSuggestion("List installed packages", "pkg list-installed", "Package manager"),
    CommandSuggestion("Search packages", "pkg search ", "Package manager"),
    CommandSuggestion("List home files", "cd \"\$HOME\" && ls -la", "Files"),
)

internal fun suggestionsFor(input: String): List<CommandSuggestion> {
    val value = input.trimStart()
    if (value.isBlank()) return emptyList()
    val packageMatch = Regex("^(?:pkg|apt)\\s+(?:install|reinstall)\\s+(.*)$", RegexOption.IGNORE_CASE)
        .matchEntire(value)
    if (packageMatch != null) {
        val query = packageMatch.groupValues[1].trim()
        return packageSuggestions
            .filter { query.isBlank() || it.first.contains(query, ignoreCase = true) }
            .map { (name, description) ->
                CommandSuggestion(name, "pkg install $name", description)
            }
    }
    val knownCommands = commandSuggestions + listOf(
        "pkg install" to "Install packages",
        "pkg update" to "Refresh package lists",
        "pkg upgrade" to "Upgrade installed packages",
        "pkg search " to "Search packages",
        "pkg list-installed" to "Show installed packages",
        "apt update" to "Refresh package lists",
        "git clone " to "Clone a repository",
        "pip install " to "Install a Python package",
        "npm install " to "Install a Node package",
        "wget " to "Download a file",
    )
    return knownCommands
        .filter { (command, _) -> command.startsWith(value, ignoreCase = true) ||
            value.startsWith(command, ignoreCase = true) }
        .distinctBy { it.first }
        .take(5)
        .map { (command, detail) -> CommandSuggestion(command, command, detail) }
}
