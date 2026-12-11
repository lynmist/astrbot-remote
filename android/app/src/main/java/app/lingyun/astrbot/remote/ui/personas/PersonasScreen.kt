package app.lingyun.astrbot.remote.ui.personas
import app.lingyun.astrbot.remote.ui.common.LoadOnce

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.core.api.Persona
import app.lingyun.astrbot.remote.ui.common.RetryRow
import app.lingyun.astrbot.remote.ui.theme.AstrDivider
import app.lingyun.astrbot.remote.ui.theme.AstrLine

@Composable
fun PersonasScreen(viewModel: PersonasViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var editing by remember { mutableStateOf<Persona?>(null) }
    var creating by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Persona?>(null) }
    var managingFolders by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf<Persona?>(null) }
    var sorting by remember { mutableStateOf(false) }

    fun indentOf(folderId: String): String = "· ".repeat(state.folderDepth[folderId] ?: 0)

    val visibleRows = state.rows.filter { persona ->
        when (val filter = state.filter) {
            null -> true
            "" -> persona.folderId == null
            else -> persona.folderId == filter
        }
    }

    LoadOnce("personas") { viewModel.refresh() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 24.dp,
            bottom = 32.dp,
        ),
    ) {
        item {
            Text(
                text = "MANAGE / 05",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("人格", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { sorting = !sorting }) {
                    Text(if (sorting) "完成" else "排序", fontSize = 12.sp)
                }
                TextButton(onClick = { managingFolders = true }) { Text("文件夹", fontSize = 12.sp) }
                TextButton(onClick = { creating = true }) { Text("新建", fontSize = 12.sp) }
                TextButton(onClick = { viewModel.refresh() }) {
                    Text(if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (sorting) {
                    "点 ↑ ↓ 调整顺序，自动保存；只在「全部」里可用"
                } else {
                    "${state.rows.size} 个人格 · 点一行改提示词"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            AstrDivider()
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                FilterChip("全部", state.filter == null) { viewModel.setFilter(null) }
                FilterChip("未分组", state.filter == "") { viewModel.setFilter("") }
                state.folders.forEach { folder ->
                    FilterChip(indentOf(folder.id) + folder.title, state.filter == folder.id) {
                        viewModel.setFilter(folder.id)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        when {
            state.error != null -> item {
                Spacer(Modifier.height(14.dp))
                RetryRow(message = state.error ?: "", onRetry = { viewModel.refresh() })
            }
            state.rows.isEmpty() && state.loading -> item {
                Spacer(Modifier.height(14.dp))
                Text("读取中…", color = colors.onSurfaceVariant)
            }
            state.rows.isEmpty() -> item {
                Spacer(Modifier.height(14.dp))
                Text(
                    "服务器上还没有人格。新建人格在桌面端做。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            visibleRows.isEmpty() -> item {
                Spacer(Modifier.height(14.dp))
                Text(
                    "这个文件夹还是空的。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            else -> items(items = visibleRows, key = { it.id }) { persona ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                ) {
                    Text(persona.title, fontSize = 14.sp, color = colors.onBackground)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = persona.prompt.lineSequence().firstOrNull().orEmpty().take(80)
                            .ifBlank { "（无提示词）" },
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                    )
                    Spacer(Modifier.height(4.dp))
                    if (sorting) {
                        Row {
                            TextButton(onClick = { viewModel.moveUp(persona) }) {
                                Text("↑", fontSize = 13.sp)
                            }
                            TextButton(onClick = { viewModel.moveDown(persona) }) {
                                Text("↓", fontSize = 13.sp)
                            }
                        }
                    } else {
                        Row {
                            TextButton(onClick = { editing = persona }) {
                                Text("编辑提示词", fontSize = 11.sp)
                            }
                            TextButton(onClick = { moving = persona }) {
                                Text("移动", fontSize = 11.sp)
                            }
                            TextButton(onClick = { pendingDelete = persona }) {
                                Text("删除", fontSize = 11.sp, color = colors.error)
                            }
                        }
                    }
                }
                AstrDivider(AstrLine.FAINT)
            }
        }

        state.message?.let { message ->
            item {
                Spacer(Modifier.height(14.dp))
                Text(message, fontSize = 11.sp, color = colors.onSurfaceVariant)
            }
        }
    }

    editing?.let { persona ->
        var prompt by rememberSaveable(persona.id) { mutableStateOf(persona.prompt) }
        AlertDialog(
            onDismissRequest = { editing = null },
            properties = DialogProperties(dismissOnClickOutside = false),
            title = { Text(persona.title) },
            text = {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("系统提示词") },
                    minLines = 8,
                    textStyle = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    editing = null
                    viewModel.save(persona.id, prompt)
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("取消") } },
        )
    }

    if (creating) {
        var newId by rememberSaveable { mutableStateOf("") }
        var newPrompt by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { creating = false },
            properties = DialogProperties(dismissOnClickOutside = false),
            title = { Text("新建人格") },
            text = {
                Column {
                    OutlinedTextField(
                        value = newId,
                        onValueChange = { newId = it },
                        label = { Text("persona_id") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newPrompt,
                        onValueChange = { newPrompt = it },
                        label = { Text("系统提示词") },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    creating = false
                    viewModel.create(newId, newPrompt)
                }) { Text("创建") }
            },
            dismissButton = { TextButton(onClick = { creating = false }) { Text("取消") } },
        )
    }

    pendingDelete?.let { persona ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除人格？") },
            text = { Text("${persona.title} 的提示词、开场对话与工具绑定都会一起删掉。") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    viewModel.delete(persona.id)
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } },
        )
    }

    moving?.let { persona ->
        AlertDialog(
            onDismissRequest = { moving = null },
            title = { Text("移动 ${persona.title}") },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            moving = null
                            viewModel.move(persona.id, null)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("未分组", fontSize = 12.sp) }
                    state.folders.forEach { folder ->
                        TextButton(
                            onClick = {
                                moving = null
                                viewModel.move(persona.id, folder.id)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(indentOf(folder.id) + folder.title, fontSize = 12.sp) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { moving = null }) { Text("取消") }
            },
        )
    }

    if (managingFolders) {
        var folderName by remember { mutableStateOf("") }
        var folderParent by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { managingFolders = false },
            properties = DialogProperties(dismissOnClickOutside = false),
            title = { Text("人格文件夹") },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = folderName,
                            onValueChange = { folderName = it },
                            label = { Text("新文件夹") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = {
                            viewModel.createFolder(folderName, folderParent)
                            folderName = ""
                        }) { Text("创建", fontSize = 12.sp) }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "父文件夹",
                        fontSize = 10.sp,
                        letterSpacing = 1.2.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colors.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        TextButton(onClick = { folderParent = null }) {
                            Text(
                                text = "顶层",
                                fontSize = 11.sp,
                                color = if (folderParent == null) colors.onBackground else colors.onSurfaceVariant,
                            )
                        }
                        state.folders.forEach { folder ->
                            TextButton(onClick = { folderParent = folder.id }) {
                                Text(
                                    text = indentOf(folder.id) + folder.title,
                                    fontSize = 11.sp,
                                    color = if (folderParent == folder.id) colors.onBackground else colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    state.folders.forEach { folder ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = indentOf(folder.id) + folder.title,
                                fontSize = 12.sp,
                                color = colors.onBackground,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { viewModel.deleteFolder(folder) }) {
                                Text("删除", fontSize = 10.sp, color = colors.error)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { managingFolders = false }) { Text("关闭") }
            },
        )
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .padding(end = 12.dp)
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = if (selected) colors.onBackground else colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(if (selected) 16.dp else 6.dp)
                .height(2.dp)
                .background(if (selected) colors.tertiary else colors.outline.copy(alpha = 0.5f)),
        )
    }
}
