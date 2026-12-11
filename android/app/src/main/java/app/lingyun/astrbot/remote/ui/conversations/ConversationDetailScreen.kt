package app.lingyun.astrbot.remote.ui.conversations

import android.content.Intent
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.ui.common.RetryRow
import app.lingyun.astrbot.remote.ui.theme.AstrDivider
import app.lingyun.astrbot.remote.ui.theme.AstrLine

@Composable
fun ConversationDetailScreen(
    cid: String,
    userId: String,
    onDeleted: () -> Unit,
    viewModel: ConversationDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    LaunchedEffect(cid, userId) { viewModel.load(cid, userId) }

    val saved = state.saved
    LaunchedEffect(saved) {
        if (saved != null) {
            runCatching {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", saved)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/octet-stream"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "导出对话"))
            }
            viewModel.dismissSaved()
        }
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
                text = "CONVERSATION",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = state.title.ifBlank { "对话" },
                style = MaterialTheme.typography.headlineMedium,
                color = colors.onBackground,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = listOf(state.source, state.cid.take(8)).filter { it.isNotBlank() }.joinToString(" · "),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row {
                TextButton(onClick = { renaming = true }, enabled = !state.busy) {
                    Text("重命名", fontSize = 11.sp)
                }
                TextButton(
                    onClick = { viewModel.export() },
                    enabled = !state.busy && !state.exporting,
                ) {
                    Text(if (state.exporting) "导出中…" else "导出 JSONL", fontSize = 11.sp)
                }
                TextButton(onClick = { deleting = true }, enabled = !state.busy) {
                    Text("删除", fontSize = 11.sp, color = colors.error)
                }
            }
            Spacer(Modifier.height(8.dp))
            AstrDivider()
        }

        state.error?.let { message ->
            item {
                Spacer(Modifier.height(12.dp))
                RetryRow(message = message, onRetry = { viewModel.load(cid, userId) })
            }
        }
        state.message?.let { message ->
            item {
                Spacer(Modifier.height(8.dp))
                Text(message, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = colors.tertiary)
            }
        }

        when {
            state.loading -> item {
                Spacer(Modifier.height(14.dp))
                Text("读取中…", color = colors.onSurfaceVariant)
            }
            state.messages.isEmpty() -> item {
                Spacer(Modifier.height(14.dp))
                Text(
                    "这条对话没有可显示的上下文。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            else -> items(items = state.messages) { message ->
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Text(
                        text = roleLabel(message.role),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = if (message.role == "assistant") colors.tertiary else colors.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = message.text,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = colors.onBackground,
                    )
                }
                AstrDivider(AstrLine.FAINT)
            }
        }
    }

    if (renaming) {
        var title by remember(state.title) { mutableStateOf(state.title) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            properties = DialogProperties(dismissOnClickOutside = false),
            title = { Text("重命名对话") },
            text = {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("标题") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    renaming = false
                    viewModel.rename(title)
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { renaming = false }) { Text("取消") }
            },
        )
    }

    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("删除对话？") },
            text = { Text("${state.title} 的上下文会从服务器删掉，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    viewModel.delete(onDeleted)
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleting = false }) { Text("取消") }
            },
        )
    }
}

private fun roleLabel(role: String): String = when (role) {
    "user" -> "USER"
    "assistant" -> "BOT"
    "system" -> "SYSTEM"
    "tool" -> "TOOL"
    else -> role.uppercase()
}
