package app.lingyun.astrbot.remote.ui.adapters
import app.lingyun.astrbot.remote.ui.common.LoadOnce

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun AdaptersScreen(
    onOpenConnections: () -> Unit,
    onEdit: (String) -> Unit,
    onCreate: () -> Unit,
    viewModel: AdaptersViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    LoadOnce("adapters") { viewModel.refresh() }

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
                text = "MANAGE / 01",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "适配器",
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.onBackground,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { viewModel.refresh() }) {
                    Text(text = if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    state.locked -> "需要 bot 权限"
                    state.rows.isEmpty() -> "还没有配置适配器"
                    else -> "${state.rows.size} 个适配器 · ${state.running} 启用 · ${state.stopped} 停用"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
        }

        when {
            state.locked -> item { LockedCard(onOpenConnections) }

            state.error != null -> item {
                Text(
                    text = state.error ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.error,
                )
            }

            state.rows.isEmpty() && state.loading -> item {
                Text(
                    text = "读取中…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }

            state.rows.isEmpty() && !state.loading -> item {
                Text(
                    text = "这台服务器还没有接入平台。添加适配器的表单按 `/bot-types` 的 schema 渲染，下一批接。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }

            else -> {
                item {
                    Row(Modifier.fillMaxWidth()) {
                        StatCell("运行", state.running.toString(), Modifier.weight(1f))
                        StatCell("停用", state.stopped.toString(), Modifier.weight(1f))
                        StatCell("异常", state.errors.toString(), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
                    Spacer(Modifier.height(8.dp))
                }
                items(items = state.rows, key = { it.bot.id }) { row ->
                    AdapterRow(
                        row = row,
                        onToggle = { viewModel.toggle(row) },
                        onClick = { onEdit(row.bot.id) },
                    )
                }
            }
        }

        item {
            Spacer(Modifier.height(20.dp))
            androidx.compose.material3.OutlinedButton(
                onClick = onCreate,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraSmall,
            ) {
                Text(text = "新建适配器", fontSize = 13.sp)
            }
        }

        state.message?.let { message ->
            item {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = message,
                    fontSize = 11.sp,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = modifier) {
        Text(
            text = value,
            fontSize = 22.sp,
            fontWeight = FontWeight.Light,
            fontFamily = FontFamily.Monospace,
            color = colors.onBackground,
        )
        Text(
            text = label,
            fontSize = 10.sp,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun AdapterRow(
    row: AdaptersViewModel.Row,
    onToggle: () -> Unit,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val failed = row.stat?.status == "error"

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.typeTitle,
                    fontSize = 15.sp,
                    color = colors.onBackground,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = row.bot.id,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant,
                )
                if (failed) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "运行异常" + (row.stat?.errorCount?.takeIf { it > 0 }?.let { " · $it 次" } ?: ""),
                        fontSize = 10.sp,
                        color = colors.error,
                    )
                }
            }
            Text(
                text = if (row.bot.enable) "启用" else "停用",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(end = 10.dp),
            )
            Switch(
                checked = row.bot.enable,
                onCheckedChange = { onToggle() },
            )
        }
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.35f))
    }
}

@Composable
private fun LockedCard(onOpenConnections: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.outline.copy(alpha = 0.6f))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "LOCKED",
            fontSize = 10.sp,
            letterSpacing = 1.6.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.error,
        )
        Text(
            text = "当前凭据没有 bot 权限。",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onBackground,
        )
        Text(
            text = "换一把带 bot scope 的 API Key，或在连接里建立管理员会话。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        TextButton(onClick = onOpenConnections) {
            Text(text = "去连接页", fontSize = 12.sp)
        }
    }
}
