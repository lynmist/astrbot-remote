package app.lingyun.astrbot.remote.ui.skills
import app.lingyun.astrbot.remote.ui.common.LoadOnce

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.ui.common.displayName
import app.lingyun.astrbot.remote.ui.common.readUriBytes
import kotlinx.coroutines.launch

@Composable
fun SkillsScreen(
    onOpenSkill: (String) -> Unit = {},
    viewModel: SkillsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingDelete by remember { mutableStateOf<SkillsViewModel.SkillRow?>(null) }
    var showNeo by rememberSaveable { mutableStateOf(false) }

    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = readUriBytes(context, uri) ?: return@launch
                val rawName = displayName(uri, "")
                val filename = when {
                    rawName.isBlank() -> "skill.zip"
                    rawName.endsWith(".zip", ignoreCase = true) -> rawName
                    else -> "$rawName.zip"
                }
                viewModel.installZip(bytes, filename)
            }
        }
    }

    LoadOnce("skills") { viewModel.refresh() }

    // Neo 页有自己的 LazyColumn 和 ViewModel，直接整页切换，避免嵌套滚动。
    if (showNeo) {
        NeoSkillsScreen(
            onLocal = {
                showNeo = false
                // Neo 发布可能刚把技能同步到本地，回列表时顺手刷新。
                viewModel.refresh()
            },
        )
        return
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
                text = "MANAGE / 06",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Skills", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { zipPicker.launch("*/*") }, enabled = !state.installing) {
                    Text(if (state.installing) "安装中…" else "安装 ZIP", fontSize = 12.sp)
                }
                TextButton(onClick = { viewModel.refresh() }) {
                    Text(if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${state.rows.size} 个 Skill",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            if (state.neoAvailable) {
                Spacer(Modifier.height(2.dp))
                Row {
                    TextButton(onClick = {}) {
                        Text("本地技能", fontSize = 12.sp, color = colors.onBackground)
                    }
                    TextButton(onClick = { showNeo = true }) {
                        Text("Neo 技能", fontSize = 12.sp, color = colors.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        }

        state.message?.let { message ->
            item {
                Spacer(Modifier.height(10.dp))
                Text(message, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = colors.tertiary)
            }
        }

        when {
            state.error != null -> item {
                Spacer(Modifier.height(14.dp))
                Text(state.error ?: "", color = colors.error, style = MaterialTheme.typography.bodyMedium)
            }
            state.rows.isEmpty() && state.loading -> item {
                Spacer(Modifier.height(14.dp))
                Text("读取中…", color = colors.onSurfaceVariant)
            }
            state.rows.isEmpty() -> item {
                Spacer(Modifier.height(14.dp))
                Text(
                    "服务器上还没有 Skill。点右上「安装 ZIP」上传 skill.zip。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            else -> items(items = state.rows, key = { it.name }) { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(row.name, fontSize = 14.sp, color = colors.onBackground)
                        row.description?.let { description ->
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = description,
                                fontSize = 10.sp,
                                color = colors.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                    }
                    row.active?.let { active ->
                        Switch(
                            checked = active,
                            onCheckedChange = { viewModel.toggle(row) },
                        )
                    }
                    TextButton(onClick = { onOpenSkill(row.name) }) {
                        Text("文件", fontSize = 10.sp)
                    }
                    TextButton(
                        onClick = { pendingDelete = row },
                        enabled = state.deleting != row.name,
                    ) {
                        Text("删除", fontSize = 10.sp, color = colors.error)
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.35f))
            }
        }
    }

    pendingDelete?.let { row ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除 Skill？") },
            text = { Text("${row.name} 会从服务器上删掉（包含它的文件），无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    viewModel.delete(row)
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            },
        )
    }
}
