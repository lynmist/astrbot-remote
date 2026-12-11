package app.lingyun.astrbot.remote.ui.providers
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
import androidx.compose.material3.MaterialTheme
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.ui.common.LockedCard
import app.lingyun.astrbot.remote.ui.common.RetryRow
import app.lingyun.astrbot.remote.ui.theme.AstrDivider
import app.lingyun.astrbot.remote.ui.theme.AstrLine

@Composable
fun ProvidersScreen(
    onOpenSource: (String) -> Unit,
    onCreate: () -> Unit,
    viewModel: ProvidersViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    LoadOnce("providers") { viewModel.refresh() }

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
                text = "MANAGE / 02",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "模型提供商",
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.onBackground,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onCreate) {
                    Text(text = "新建", fontSize = 12.sp)
                }
                TextButton(onClick = { viewModel.refresh() }) {
                    Text(text = if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    state.locked -> "需要 provider 权限"
                    state.rows.isEmpty() -> "还没有配置提供商"
                    else -> "${state.rows.size} 个来源 · ${state.rows.sumOf { it.count }} 个模型"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
        }

        when {
            state.locked -> item {
                LockedCard(
                    title = "当前凭据没有 provider 权限。",
                    hint = "换一把带 provider scope 的 API Key，或在连接里建立管理员会话。",
                )
            }

            state.error != null -> item {
                RetryRow(
                    message = state.error ?: "",
                    onRetry = { viewModel.refresh() },
                )
            }

            state.rows.isEmpty() && state.loading -> item {
                Text(
                    text = "读取中…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }

            state.rows.isEmpty() -> item {
                Text(
                    text = "这台服务器还没有模型来源。点右上角「新建」加一个。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }

            else -> items(items = state.rows, key = { it.source.id }) { row ->
                SourceRow(row = row, onClick = { onOpenSource(row.source.id) })
            }
        }
    }
}

@Composable
private fun SourceRow(row: ProvidersViewModel.SourceRow, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.source.id,
                    fontSize = 15.sp,
                    color = colors.onBackground,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = row.source.apiBase ?: "未设置 Base URL",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${row.count} 个模型",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = row.source.type.ifBlank { row.source.provider },
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant,
                )
            }
            Text(text = "›", fontSize = 16.sp, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
        }
        AstrDivider(AstrLine.FAINT)
    }
}
