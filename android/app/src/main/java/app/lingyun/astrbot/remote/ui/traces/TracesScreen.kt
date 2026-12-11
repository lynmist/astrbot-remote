package app.lingyun.astrbot.remote.ui.traces
import app.lingyun.astrbot.remote.ui.common.LoadOnce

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

@Composable
fun TracesScreen(
    onOpen: (String) -> Unit,
    viewModel: TracesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }

    LoadOnce("traces") { viewModel.refresh() }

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
                text = "MANAGE / 18",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("调用链", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { viewModel.setErrorsOnly(!state.errorsOnly) }) {
                    Text(
                        text = if (state.errorsOnly) "只看错误" else "全部",
                        fontSize = 11.sp,
                        color = if (state.errorsOnly) colors.error else colors.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { viewModel.refresh() }) {
                    Text(if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${state.total} 条 · 需要管理员会话",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("搜索消息 / 会话 / 插件") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(onClick = {
                viewModel.setQuery(query)
                viewModel.refresh()
            }) {
                Text("搜索", fontSize = 11.sp, color = colors.primary)
            }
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
                    "没有调用链。先在日志页打开 TRACE 采集，再触发一次对话。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            else -> items(items = state.rows, key = { it.id }) { row ->
                TraceRowView(row = row, onClick = { onOpen(row.id) })
            }
        }
    }
}

@Composable
private fun TraceRowView(row: TracesViewModel.TraceRow, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.title,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onBackground,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = buildString {
                        append(row.state)
                        append(" · ")
                        append(formatTraceTime(row.startedAt))
                        if (row.errors) append(" · 错误")
                        if (row.models) append(" · 模型")
                        if (row.plugins) append(" · 插件")
                    },
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    color = if (row.errors) colors.error else colors.onSurfaceVariant,
                )
                if (row.name.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = row.id,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            Text("›", fontSize = 16.sp, color = colors.onSurfaceVariant)
        }
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.3f))
    }
}
