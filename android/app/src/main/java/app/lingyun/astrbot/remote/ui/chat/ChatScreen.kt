package app.lingyun.astrbot.remote.ui.chat

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ChatScreen(
    onOpenConnections: () -> Unit,
    viewModel: ChatViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var picking by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<app.lingyun.astrbot.remote.core.api.ChatSession?>(null) }
    var deleting by remember { mutableStateOf<app.lingyun.astrbot.remote.core.api.ChatSession?>(null) }
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val resolver = context.contentResolver
            val bytes = runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "upload"
            if (bytes != null) viewModel.attach(bytes, name, resolver.getType(uri))
        }
    }

    LaunchedEffect(Unit) { viewModel.load() }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp)) {
            Text(
                text = "CHAT",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("聊天", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { picking = true }, enabled = state.sessions.isNotEmpty()) {
                    Text("切换", fontSize = 12.sp)
                }
                TextButton(onClick = { viewModel.refresh() }) {
                    Text(if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = state.activeSession?.title ?: "还没有会话",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        }

        when {
            state.locked -> LockedCard(onOpenConnections)

            state.error != null -> Text(
                text = state.error ?: "",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.error,
                modifier = Modifier.padding(horizontal = 20.dp),
            )

            state.loading && state.messages.isEmpty() -> Text(
                text = "读取中…",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )

            state.messages.isEmpty() -> Text(
                text = "这个会话还没有消息。发送消息的输入框在下一批接入（SSE 流式）。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )

            else -> LazyColumn(modifier = Modifier.weight(1f)) {
                items(items = state.messages, key = { it.id }) { message ->
                    MessageRow(message, onClick = { viewModel.quote(message) })
                }
                if (state.streaming.isNotBlank()) {
                    item {
                        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
                            Text(
                                text = "Bot · 生成中",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = colors.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = state.streaming,
                                fontSize = 14.sp,
                                lineHeight = 21.sp,
                                color = colors.onBackground,
                            )
                            if (state.streamingTools.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "工具 · ${state.streamingTools.joinToString(", ")}",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }

        if (!state.locked) {
            state.quote?.let { quoted ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "引用 · ${quoted.text.take(40)}",
                        fontSize = 10.sp,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                    )
                    TextButton(onClick = { viewModel.clearQuote() }) {
                        Text("取消", fontSize = 10.sp)
                    }
                }
            }
            state.attachment?.let { file ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "附件 · ${file.name}",
                        fontSize = 10.sp,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                    )
                    TextButton(onClick = { viewModel.clearAttachment() }) {
                        Text("移除", fontSize = 10.sp)
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { picker.launch("*/*") }, enabled = !state.uploading) {
                    Text(if (state.uploading) "上传中" else "附件", fontSize = 12.sp)
                }
                OutlinedTextField(
                    value = state.draft,
                    onValueChange = viewModel::updateDraft,
                    placeholder = { Text("发消息…", fontSize = 12.sp) },
                    maxLines = 4,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { if (state.sending) viewModel.stop() else viewModel.send() },
                    enabled = if (state.sending) true else state.draft.isNotBlank(),
                ) {
                    Text(if (state.sending) "停止" else "发送", fontSize = 12.sp)
                }
            }
        }
    }

    if (picking) {
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("选择会话") },
            text = {
                Column {
                    state.sessions.take(12).forEach { session ->
                        TextButton(
                            onClick = {
                                picking = false
                                viewModel.select(session)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = session.title,
                                    fontSize = 13.sp,
                                    color = colors.onBackground,
                                )
                                Text(
                                    text = session.id.take(8),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = colors.onSurfaceVariant,
                                )
                                Row {
                                    TextButton(onClick = { picking = false; renaming = session }) {
                                        Text("重命名", fontSize = 10.sp)
                                    }
                                    TextButton(onClick = { picking = false; deleting = session }) {
                                        Text("删除", fontSize = 10.sp, color = colors.error)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { picking = false }) { Text("取消") }
            },
        )
    }

    renaming?.let { session ->
        var name by remember(session.id) { mutableStateOf(session.displayName.orEmpty()) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("重命名会话") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = session
                    renaming = null
                    viewModel.rename(target, name)
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("取消") } },
        )
    }

    deleting?.let { session ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除会话？") },
            text = { Text("${session.title} 的消息会一起删掉，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    val target = session
                    deleting = null
                    viewModel.delete(target)
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun MessageRow(message: ChatViewModel.UiMessage, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (message.mine) "我" else (message.sender ?: "Bot"),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = if (message.mine) FontWeight.Normal else FontWeight.Medium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "#${message.id}",
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(4.dp))
        if (message.text.isNotBlank()) {
            Text(
                text = message.text,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                color = colors.onBackground,
            )
        }
        message.reasoning?.let { reasoning ->
            var expanded by remember(message.id) { mutableStateOf(false) }
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (expanded) "收起思考" else "思考 · ${reasoning.length} 字",
                fontSize = 10.sp,
                color = colors.onSurfaceVariant,
                modifier = Modifier.clickable { expanded = !expanded },
            )
            if (expanded) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = reasoning,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        if (message.tools.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "工具 · ${message.tools.joinToString(", ")}",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
        }
        message.attachments.forEach { name ->
            Spacer(Modifier.height(4.dp))
            Text(
                text = "附件 · $name",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.25f))
    }
}

@Composable
private fun LockedCard(onOpenConnections: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .border(1.dp, colors.outline.copy(alpha = 0.6f))
            .padding(18.dp),
    ) {
        Text("LOCKED", fontSize = 10.sp, letterSpacing = 1.6.sp, fontFamily = FontFamily.Monospace, color = colors.error)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "聊天需要管理员会话。",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onBackground,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "会话历史按创建者隔离，API Key 的身份是 api_key:<id>，读不到你自己的会话。去连接页登录管理员账号即可。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        TextButton(onClick = onOpenConnections) {
            Text("去连接页", fontSize = 12.sp)
        }
    }
}
