package app.lingyun.astrbot.remote.ui.skills

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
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
import app.lingyun.astrbot.remote.core.api.SkillEntry
import app.lingyun.astrbot.remote.ui.common.RetryRow
import app.lingyun.astrbot.remote.ui.theme.AstrDivider
import app.lingyun.astrbot.remote.ui.theme.AstrLine

/** 技能文件树 + 文本编辑器：服务端只给可编辑的文本文件，插件内置技能整体只读。 */
@Composable
fun SkillFilesScreen(
    skillName: String,
    viewModel: SkillFilesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    LaunchedEffect(skillName) { viewModel.load(skillName) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 32.dp),
    ) {
        item {
            Text(
                text = "MANAGE / 06 · FILES",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = skillName,
                style = MaterialTheme.typography.headlineMedium,
                color = colors.onBackground,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = state.file?.path ?: ("/" + state.path).ifBlank { "/" },
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            AstrDivider()
            Spacer(Modifier.height(10.dp))
        }

        val file = state.file
        if (file != null) {
            item {
                OutlinedTextField(
                    value = state.draft,
                    onValueChange = viewModel::updateDraft,
                    readOnly = !file.editable,
                    label = { Text(file.path.substringAfterLast('/'), fontSize = 12.sp) },
                    minLines = 14,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = when {
                        !file.editable -> "这个文件只读（插件内置技能或非文本类型）。"
                        else -> "保存后会立即写回服务端并同步到沙箱。"
                    },
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row {
                    Button(
                        onClick = { viewModel.save() },
                        enabled = file.editable && !state.saving,
                    ) { Text(if (state.saving) "保存中…" else "保存") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { viewModel.closeFile() }) { Text("返回目录", fontSize = 12.sp) }
                }
            }
        } else {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.path.isNotEmpty()) {
                        TextButton(onClick = { viewModel.back() }) { Text("上级", fontSize = 12.sp) }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { viewModel.load(skillName, state.path) }) {
                        Text(if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                    }
                }
            }

            when {
                state.loading -> item {
                    Text("读取中…", fontSize = 12.sp, color = colors.onSurfaceVariant)
                }
                state.error != null -> item {
                    RetryRow(
                        message = state.error ?: "",
                        onRetry = { viewModel.load(skillName, state.path) },
                    )
                }
                state.entries.isEmpty() -> item {
                    Text("这个目录是空的。", fontSize = 12.sp, color = colors.onSurfaceVariant)
                }
                else -> items(items = state.entries, key = { it.path }) { entry ->
                    EntryRow(entry = entry, onClick = { viewModel.openEntry(entry) })
                    AstrDivider(AstrLine.FAINT)
                }
            }
        }

        state.message?.let { message ->
            item {
                Spacer(Modifier.height(12.dp))
                Text(message, fontSize = 11.sp, color = colors.tertiary)
            }
        }
    }
}

@Composable
private fun EntryRow(entry: SkillEntry, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = if (entry.isDirectory) "${entry.name}/" else entry.name,
                fontSize = 14.sp,
                color = colors.onBackground,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = when {
                    entry.isDirectory -> "目录"
                    entry.editable -> "可编辑 · ${formatSize(entry.size)}"
                    else -> "只读 · ${formatSize(entry.size)}"
                },
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
        }
        Text(
            text = if (entry.isDirectory) "›" else "打开",
            fontSize = 11.sp,
            color = colors.onSurfaceVariant,
        )
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> "${bytes / 1024 / 1024} MB"
}
