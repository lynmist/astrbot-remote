package app.lingyun.astrbot.remote.ui.knowledge
import app.lingyun.astrbot.remote.ui.common.LoadOnce

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.core.api.KnowledgeBase
import app.lingyun.astrbot.remote.ui.common.RetryRow
import app.lingyun.astrbot.remote.ui.theme.AstrDivider
import app.lingyun.astrbot.remote.ui.theme.AstrLine

@Composable
fun KnowledgeScreen(
    onOpen: (String) -> Unit,
    viewModel: KnowledgeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var deleting by remember { mutableStateOf<KnowledgeBase?>(null) }

    LoadOnce("knowledge") { viewModel.refresh() }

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
                text = "MANAGE / 20",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("知识库", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { viewModel.openCreate() }) { Text("新建", fontSize = 12.sp) }
                TextButton(onClick = { viewModel.refresh() }) {
                    Text(if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${state.rows.size} 个知识库 · 需要管理员会话",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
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
                    "还没有知识库。新建需要一个 embedding 模型提供商。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            else -> items(items = state.rows, key = { it.id }) { kb ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(kb.id) }
                        .padding(vertical = 11.dp),
                ) {
                    Text("${kb.icon} ${kb.title}", fontSize = 14.sp, color = colors.onBackground)
                    kb.description?.takeIf { it.isNotBlank() }?.let { text ->
                        Spacer(Modifier.height(2.dp))
                        Text(text, fontSize = 10.sp, color = colors.onSurfaceVariant, maxLines = 2)
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append(kb.id.take(8))
                            kb.embeddingProvider?.let { append(" · ").append(it) }
                        },
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                    kb.initError?.takeIf { it.isNotBlank() }?.let { error ->
                        Text(error, fontSize = 9.sp, color = colors.error, maxLines = 2)
                    }
                    Row {
                        TextButton(onClick = { deleting = kb }) {
                            Text("删除", fontSize = 10.sp, color = colors.error)
                        }
                    }
                }
                AstrDivider(AstrLine.FAINT)
            }
        }
    }

    if (state.creating) {
        AlertDialog(
            onDismissRequest = { viewModel.closeCreate() },
            properties = DialogProperties(dismissOnClickOutside = false),
            title = { Text("新建知识库") },
            text = {
                Column {
                    OutlinedTextField(
                        value = state.name,
                        onValueChange = viewModel::updateName,
                        label = { Text("名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = state.emoji,
                        onValueChange = viewModel::updateEmoji,
                        label = { Text("图标（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = state.description,
                        onValueChange = viewModel::updateDescription,
                        label = { Text("描述（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("嵌入模型", fontSize = 10.sp, color = colors.onSurfaceVariant)
                    if (state.embeddingProviders.isEmpty()) {
                        Text(
                            "没有 embedding 类型的提供商，先到「模型提供商」加一个。",
                            fontSize = 10.sp,
                            color = colors.error,
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            state.embeddingProviders.forEach { provider ->
                                TextButton(
                                    onClick = { viewModel.updateEmbedding(provider.id) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = (if (state.embedding == provider.id) "● " else "○ ") + provider.title,
                                        fontSize = 11.sp,
                                        color = if (state.embedding == provider.id) colors.tertiary else colors.onBackground,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.create() }, enabled = !state.createBusy) {
                    Text(if (state.createBusy) "创建中…" else "创建", fontSize = 12.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.closeCreate() }) { Text("取消") }
            },
        )
    }

    deleting?.let { kb ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除知识库？") },
            text = { Text("${kb.title} 的文档与分块会一起删掉，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    viewModel.delete(kb)
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("取消") }
            },
        )
    }
}
