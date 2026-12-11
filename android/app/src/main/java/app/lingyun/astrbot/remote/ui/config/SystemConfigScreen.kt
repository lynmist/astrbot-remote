package app.lingyun.astrbot.remote.ui.config

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import app.lingyun.astrbot.remote.ui.common.RetryRow
import app.lingyun.astrbot.remote.ui.theme.AstrDivider

@Composable
fun SystemConfigScreen(viewModel: SystemConfigViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    LaunchedEffect(Unit) { viewModel.load() }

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
                text = "MANAGE / 15",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("系统配置", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                if (state.editing) {
                    TextButton(onClick = { viewModel.cancelEdit() }, enabled = !state.saving) {
                        Text("取消", fontSize = 12.sp)
                    }
                } else {
                    TextButton(onClick = { viewModel.startEdit() }, enabled = !state.loading) {
                        Text("编辑", fontSize = 12.sp)
                    }
                }
                TextButton(onClick = { viewModel.load() }) {
                    Text(if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = buildString {
                    append("整份 JSON")
                    if (state.schemaSections > 0) append(" · ${state.schemaSections} 个分组")
                    state.serverTime?.let { append(" · 服务器 $it") }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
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
                // 编辑中的错误多半是校验或保存失败：重试等于重载，会丢掉没保存的 JSON，所以只给红字。
                if (state.editing) {
                    Text(message, color = colors.error, style = MaterialTheme.typography.bodyMedium)
                } else {
                    RetryRow(message = message, onRetry = { viewModel.load() })
                }
            }
        }

        if (state.editing) {
            item {
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = state.text,
                    onValueChange = viewModel::updateText,
                    label = { Text("系统配置 JSON") },
                    minLines = 14,
                    maxLines = 40,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = { viewModel.save() },
                    enabled = !state.saving,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (state.saving) "保存中…" else "保存", fontSize = 13.sp)
                }
                Text(
                    text = "保存会把整份配置写回服务器；platform / provider / provider_sources 会被服务端固定为默认档。涉及 TOTP 的改动可能要求验证码。",
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = colors.onSurfaceVariant,
                )
            }
        } else {
            // 配置动辄上千行，整块 Text 的一次性测量很贵；按 120 行切块放进 LazyColumn。
            val chunks = state.text.split('\n').chunked(120)
            chunks.forEach { lines ->
                item {
                    Text(
                        text = lines.joinToString("\n"),
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colors.onBackground,
                    )
                }
            }
            if (state.text.isBlank()) {
                item {
                    Spacer(Modifier.height(14.dp))
                    Text("读取中…", color = colors.onSurfaceVariant)
                }
            }
        }

        item {
            Spacer(Modifier.height(16.dp))
            Text(
                text = "只读预览；点「编辑」后才会出现输入框。整份回传是为了避免服务端按 schema 补默认值时丢字段。",
                fontSize = 10.sp,
                lineHeight = 14.sp,
                color = colors.onSurfaceVariant,
            )
        }
    }
}
