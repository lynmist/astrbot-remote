package app.lingyun.astrbot.remote.ui.commands
import app.lingyun.astrbot.remote.ui.common.LoadOnce

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import app.lingyun.astrbot.remote.core.api.CommandItem
import app.lingyun.astrbot.remote.ui.common.RetryRow
import app.lingyun.astrbot.remote.ui.theme.AstrDivider
import app.lingyun.astrbot.remote.ui.theme.AstrLine

@Composable
fun CommandsScreen(viewModel: CommandsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }

    LoadOnce("commands") { viewModel.refresh() }

    val visible = state.rows.filter { item ->
        query.isBlank() ||
            item.title.contains(query, ignoreCase = true) ||
            item.aliases.any { it.contains(query, ignoreCase = true) } ||
            item.description.contains(query, ignoreCase = true) ||
            item.plugin.contains(query, ignoreCase = true)
    }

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
                text = "MANAGE / 17",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("命令", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { viewModel.refresh() }) {
                    Text(if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = buildString {
                    append("${state.summary.total} 条 · ${state.summary.disabled} 停用")
                    if (state.summary.conflicts > 0) append(" · ${state.summary.conflicts} 冲突")
                    if (state.wakePrefix.isNotEmpty()) append(" · 前缀 ${state.wakePrefix.joinToString(" ")}")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("搜索命令 / 插件") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            AstrDivider()
        }

        state.message?.let { message ->
            item {
                Spacer(Modifier.height(10.dp))
                Text(message, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = colors.tertiary)
            }
        }
        state.error?.let { message ->
            item {
                Spacer(Modifier.height(10.dp))
                RetryRow(message = message, onRetry = { viewModel.refresh() })
            }
        }

        when {
            state.rows.isEmpty() && state.loading -> item {
                Spacer(Modifier.height(14.dp))
                Text("读取中…", color = colors.onSurfaceVariant)
            }
            state.rows.isEmpty() -> item {
                Spacer(Modifier.height(14.dp))
                Text(
                    "没有读到命令。命令接口需要 tool 权限，通常要管理员会话。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            visible.isEmpty() -> item {
                Spacer(Modifier.height(14.dp))
                Text("没有匹配的命令。", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            else -> items(items = visible, key = { it.handler }) { item ->
                CommandRow(
                    item = item,
                    busy = state.busyHandler == item.handler,
                    onToggle = { viewModel.toggle(item, it) },
                    onEdit = { viewModel.openEditor(item) },
                )
            }
        }
    }

    val editor = state.editor
    if (editor.open) {
        AlertDialog(
            onDismissRequest = { viewModel.closeEditor() },
            properties = DialogProperties(dismissOnClickOutside = false),
            title = { Text(editor.item?.handler ?: "编辑命令") },
            text = {
                Column {
                    OutlinedTextField(
                        value = editor.alias,
                        onValueChange = viewModel::updateAlias,
                        label = { Text("命令名（不带前缀）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editor.aliases,
                        onValueChange = viewModel::updateAliases,
                        label = { Text("别名（逗号分隔）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editor.permission,
                        onValueChange = viewModel::updatePermission,
                        label = { Text("权限组") },
                        singleLine = true,
                        placeholder = { Text("member / admin …") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "启用",
                            fontSize = 12.sp,
                            color = colors.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = editor.enabled, onCheckedChange = viewModel::updateEditorEnabled)
                    }
                    editor.error?.let { message ->
                        Spacer(Modifier.height(6.dp))
                        Text(message, fontSize = 11.sp, color = colors.error)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.saveEditor() }, enabled = !editor.busy) {
                    Text(if (editor.busy) "保存中…" else "保存", fontSize = 12.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.closeEditor() }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun CommandRow(
    item: CommandItem,
    busy: Boolean,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onEdit)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "/${item.title}",
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colors.onBackground,
                    )
                    if (item.hasConflict) {
                        Text(
                            text = "  冲突",
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colors.error,
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = item.subtitle,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
                if (item.description.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.description,
                        fontSize = 10.sp,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
                if (item.aliases.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "别名 · ${item.aliases.joinToString(", ")}",
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Switch(checked = item.enabled, onCheckedChange = onToggle, enabled = !busy)
        }
        AstrDivider(AstrLine.FAINT)
    }
}
