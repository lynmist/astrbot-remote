package app.lingyun.astrbot.remote.ui.mcp
import app.lingyun.astrbot.remote.ui.common.LoadOnce

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.ui.common.RetryRow
import app.lingyun.astrbot.remote.ui.theme.AstrDivider
import app.lingyun.astrbot.remote.ui.theme.AstrLine

@Composable
fun McpScreen(viewModel: McpViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    LoadOnce("mcp") { viewModel.refresh() }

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
                text = "MANAGE / 07",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("MCP", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { viewModel.openCreate() }) {
                    Text("新建", fontSize = 12.sp)
                }
                TextButton(onClick = { viewModel.refresh() }) {
                    Text(if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${state.rows.size} 个 MCP 服务器",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            AstrDivider()
        }

        state.message?.let { message ->
            item {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = message,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.tertiary,
                )
            }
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
                    "还没有挂 MCP 服务器。点右上角「新建」加一个。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            else -> items(items = state.rows, key = { it.name }) { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.openEdit(row) }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(row.name, fontSize = 14.sp, color = colors.onBackground)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = buildString {
                                append(row.transport ?: "unknown")
                                if (row.connected) append(" · 已连接")
                                if (row.toolCount > 0) append(" · ${row.toolCount} 个工具")
                            },
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    row.enabled?.let { enabled ->
                        Switch(
                            checked = enabled,
                            onCheckedChange = { viewModel.toggle(row, it) },
                        )
                    }
                }
                AstrDivider(AstrLine.FAINT)
            }
        }
    }

    val editor = state.editor
    if (editor.open) {
        AlertDialog(
            onDismissRequest = { viewModel.closeEditor() },
            properties = DialogProperties(dismissOnClickOutside = false),
            title = {
                Text(if (editor.originalName == null) "新建 MCP 服务器" else "编辑 MCP 服务器")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editor.name,
                        onValueChange = viewModel::updateEditorName,
                        label = { Text("名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = editor.configText,
                        onValueChange = viewModel::updateEditorConfig,
                        label = { Text("配置 JSON（url / type / command / headers）") },
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "启用",
                            fontSize = 12.sp,
                            color = colors.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = editor.enabled,
                            onCheckedChange = viewModel::updateEditorEnabled,
                        )
                    }
                    editor.error?.let { Text(it, fontSize = 11.sp, color = colors.error) }
                    editor.notice?.let {
                        Text(it, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = colors.tertiary)
                    }
                    if (editor.originalName != null) {
                        TextButton(onClick = { viewModel.askDelete(editor.originalName) }) {
                            Text("删除这个服务器", fontSize = 11.sp, color = colors.error)
                        }
                    }
                }
            },
            confirmButton = {
                Row {
                    if (editor.originalName != null) {
                        TextButton(onClick = { viewModel.testEditor() }, enabled = !editor.busy) {
                            Text("测试", fontSize = 12.sp)
                        }
                    }
                    TextButton(onClick = { viewModel.saveEditor() }, enabled = !editor.busy) {
                        Text(if (editor.busy) "保存中…" else "保存", fontSize = 12.sp)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.closeEditor() }) { Text("取消") }
            },
        )
    }

    state.confirmDelete?.let { name ->
        AlertDialog(
            onDismissRequest = { viewModel.cancelDelete() },
            title = { Text("删除 MCP 服务器？") },
            text = { Text("$name 会从 AstrBot 的 MCP 配置里移除，工具随即下线。") },
            confirmButton = {
                TextButton(onClick = { viewModel.delete(name) }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelDelete() }) { Text("取消") }
            },
        )
    }
}
