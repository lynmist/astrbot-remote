package app.lingyun.astrbot.remote.ui.conversations
import app.lingyun.astrbot.remote.ui.common.LoadOnce

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.core.api.ConversationSummary
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun ConversationsScreen(
    onOpen: (String, String) -> Unit,
    viewModel: ConversationsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    // 关键词留在本地，点「搜索」才写 ViewModel，避免每敲一个字都重组整个列表。
    var keyword by rememberSaveable { mutableStateOf("") }

    LoadOnce("conversations") { viewModel.refresh() }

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
                text = "MANAGE / 14",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("对话记录", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { viewModel.refresh() }) {
                    Text(if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${state.total} 条 · 平台历史库，和聊天页不同源",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = keyword,
                onValueChange = { keyword = it },
                label = { Text("搜索消息内容") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { viewModel.setPlatform(null) }) {
                    Text(
                        text = "全部",
                        fontSize = 11.sp,
                        color = if (state.platform == null) colors.onBackground else colors.onSurfaceVariant,
                    )
                }
                state.bots.forEach { bot ->
                    TextButton(onClick = { viewModel.setPlatform(bot.id) }) {
                        Text(
                            text = bot.id,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = if (state.platform == bot.id) colors.onBackground else colors.onSurfaceVariant,
                        )
                    }
                }
                TextButton(onClick = {
                    viewModel.setKeyword(keyword)
                    viewModel.search()
                }) {
                    Text("搜索", fontSize = 11.sp, color = colors.primary)
                }
            }
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        }

        state.error?.let { message ->
            item {
                Spacer(Modifier.height(12.dp))
                Text(message, color = colors.error, style = MaterialTheme.typography.bodyMedium)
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
                    "没有匹配的对话。换平台或关键词再试。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            else -> items(items = state.rows, key = { "${it.userId}/${it.cid}" }) { row ->
                ConversationRow(row = row, onClick = { onOpen(row.cid, row.userId) })
            }
        }

        item {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { viewModel.previousPage() },
                    enabled = !state.loading && state.page > 1,
                ) { Text("上一页", fontSize = 11.sp) }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "第 ${state.page} / ${state.totalPages} 页",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = { viewModel.nextPage() },
                    enabled = !state.loading && state.page < state.totalPages,
                ) { Text("下一页", fontSize = 11.sp) }
            }
        }
    }
}

@Composable
private fun ConversationRow(row: ConversationSummary, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(row.label, fontSize = 14.sp, color = colors.onBackground)
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${row.source} · ${row.platformId}",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${formatTime(row.updatedAt)} · ${row.tokenUsage} tokens",
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant,
                )
            }
            Text(
                text = "›",
                fontSize = 16.sp,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.35f))
    }
}

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

private fun formatTime(epochSeconds: Long): String {
    if (epochSeconds <= 0) return "未知时间"
    return runCatching {
        Instant.ofEpochSecond(epochSeconds)
            .atZone(ZoneId.systemDefault())
            .format(TIME_FORMAT)
    }.getOrDefault("未知时间")
}
