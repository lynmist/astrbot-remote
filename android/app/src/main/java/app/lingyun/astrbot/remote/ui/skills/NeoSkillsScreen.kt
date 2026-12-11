package app.lingyun.astrbot.remote.ui.skills
import app.lingyun.astrbot.remote.ui.common.LoadOnce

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.core.api.NeoSkillItem

/**
 * Neo 技能：只在服务端 runtime=sandbox 且 driver=shipyard_neo 时从 Skills 页进来。
 * 手机端只保留评估、发布 Canary/Stable、停用/回滚；删除、同步、payload 留给桌面端。
 */
@Composable
fun NeoSkillsScreen(
    onLocal: () -> Unit,
    viewModel: NeoSkillsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    // first = 候选/发布，second = 要删的记录
    var pendingDelete by remember { mutableStateOf<Pair<String, NeoSkillItem>?>(null) }

    LoadOnce("neo-skills") { viewModel.refresh() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 32.dp),
    ) {
        item {
            Text(
                text = "MANAGE / 06 · NEO",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Neo 技能", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { viewModel.refresh() }, enabled = state.busy == null) {
                    Text(if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(2.dp))
            Row {
                TextButton(onClick = onLocal) {
                    Text("本地技能", fontSize = 12.sp, color = colors.onSurfaceVariant)
                }
                TextButton(onClick = {}) {
                    Text("Neo 技能", fontSize = 12.sp, color = colors.onBackground)
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Shipyard Neo 的候选与发布记录",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        }

        state.message?.let { message ->
            item {
                Spacer(Modifier.height(10.dp))
                Text(message, fontSize = 11.sp, color = colors.tertiary)
            }
        }
        state.error?.let { error ->
            item {
                Spacer(Modifier.height(10.dp))
                Text(error, fontSize = 12.sp, color = colors.error)
            }
        }

        item {
            Spacer(Modifier.height(16.dp))
            SectionTitle("候选", state.candidates.size)
        }
        if (state.loading && state.candidates.isEmpty()) {
            item { Text("读取中…", fontSize = 12.sp, color = colors.onSurfaceVariant) }
        } else if (state.candidates.isEmpty()) {
            item { Text("没有候选记录。", fontSize = 12.sp, color = colors.onSurfaceVariant) }
        } else {
            items(items = state.candidates, key = { "c:${it.id}" }) { item ->
                CandidateRow(
                    item = item,
                    busy = state.busy != null,
                    onEvaluate = { passed -> viewModel.evaluate(item, passed) },
                    onPromote = { stage -> viewModel.promote(item, stage) },
                    onDelete = { pendingDelete = "候选" to item },
                )
                HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.35f))
            }
        }

        item {
            Spacer(Modifier.height(18.dp))
            SectionTitle("发布", state.releases.size)
        }
        if (state.loading && state.releases.isEmpty()) {
            item { Text("读取中…", fontSize = 12.sp, color = colors.onSurfaceVariant) }
        } else if (state.releases.isEmpty()) {
            item { Text("没有发布记录。", fontSize = 12.sp, color = colors.onSurfaceVariant) }
        } else {
            items(items = state.releases, key = { "r:${it.id}" }) { item ->
                ReleaseRow(
                    item = item,
                    busy = state.busy != null,
                    onRollback = { viewModel.rollback(item) },
                    onDelete = { pendingDelete = "发布" to item },
                )
                HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.35f))
            }
        }
    }

    pendingDelete?.let { (kind, item) ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除$kind？") },
            text = { Text("${item.skillKey}（${item.id}）会从 Neo 永久删除，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    if (kind == "候选") viewModel.deleteCandidate(item) else viewModel.deleteRelease(item)
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun SectionTitle(title: String, count: Int) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = "$title · $count",
        fontSize = 10.sp,
        letterSpacing = 1.4.sp,
        fontFamily = FontFamily.Monospace,
        color = colors.onSurfaceVariant,
    )
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun CandidateRow(
    item: NeoSkillItem,
    busy: Boolean,
    onEvaluate: (Boolean) -> Unit,
    onPromote: (String) -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(item.skillKey, fontSize = 14.sp, color = colors.onBackground)
        Spacer(Modifier.height(3.dp))
        Text(
            text = buildString {
                append(item.status)
                item.score?.let { append(" · score ").append(it) }
                append(" · ").append(item.id)
            },
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        Row {
            TextButton(onClick = { onEvaluate(true) }, enabled = !busy) {
                Text("通过", fontSize = 11.sp)
            }
            TextButton(onClick = { onEvaluate(false) }, enabled = !busy) {
                Text("拒绝", fontSize = 11.sp, color = colors.error)
            }
            TextButton(onClick = { onPromote("canary") }, enabled = !busy) {
                Text("Canary", fontSize = 11.sp)
            }
            TextButton(onClick = { onPromote("stable") }, enabled = !busy) {
                Text("Stable", fontSize = 11.sp)
            }
            TextButton(onClick = onDelete, enabled = !busy) {
                Text("删除", fontSize = 11.sp, color = colors.error)
            }
        }
    }
}

@Composable
private fun ReleaseRow(item: NeoSkillItem, busy: Boolean, onRollback: () -> Unit, onDelete: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(item.skillKey, fontSize = 14.sp, color = colors.onBackground)
        Spacer(Modifier.height(3.dp))
        Text(
            text = buildString {
                append(item.status)
                item.version?.let { append(" · v").append(it) }
                append(" · ").append(if (item.active) "active" else "inactive")
            },
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        Row {
            TextButton(onClick = onRollback, enabled = !busy) {
                Text(if (item.active) "停用" else "回滚", fontSize = 11.sp)
            }
            TextButton(onClick = onDelete, enabled = !busy) {
                Text("删除", fontSize = 11.sp, color = colors.error)
            }
        }
    }
}
