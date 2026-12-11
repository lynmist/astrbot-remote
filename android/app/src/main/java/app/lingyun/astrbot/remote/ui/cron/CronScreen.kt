package app.lingyun.astrbot.remote.ui.cron
import app.lingyun.astrbot.remote.ui.common.LoadOnce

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import app.lingyun.astrbot.remote.core.api.CronJob
import app.lingyun.astrbot.remote.ui.common.RetryRow
import app.lingyun.astrbot.remote.ui.theme.AstrDivider
import app.lingyun.astrbot.remote.ui.theme.AstrLine

@Composable
fun CronScreen(viewModel: CronViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var pendingDelete by remember { mutableStateOf<CronJob?>(null) }

    LoadOnce("cron") { viewModel.refresh() }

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
                text = "MANAGE / 11",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("定时任务", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { viewModel.openCreate() }) { Text("新建", fontSize = 12.sp) }
                TextButton(onClick = { viewModel.refresh() }) {
                    Text(if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${state.rows.size} 个任务 · 用 5 段 cron 表达式",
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
                    "还没有定时任务。点右上角「新建」加一个。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            else -> items(items = state.rows, key = { it.id }) { job ->
                CronRow(
                    job = job,
                    busy = state.busyId == job.id,
                    onToggle = { enabled -> viewModel.toggle(job, enabled) },
                    onRun = { viewModel.runNow(job) },
                    onEdit = { viewModel.openEdit(job) },
                    onDelete = { pendingDelete = job },
                )
            }
        }
    }

    val editor = state.editor
    if (editor.open) {
        AlertDialog(
            onDismissRequest = { viewModel.closeEditor() },
            properties = DialogProperties(dismissOnClickOutside = false),
            title = { Text(if (editor.jobId == null) "新建定时任务" else "编辑定时任务") },
            text = {
                Column {
                    OutlinedTextField(
                        value = editor.name,
                        onValueChange = viewModel::updateName,
                        label = { Text("名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editor.cron,
                        onValueChange = viewModel::updateCron,
                        label = { Text("cron 表达式") },
                        placeholder = { Text("0 9 * * *") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editor.session,
                        onValueChange = viewModel::updateSession,
                        label = { Text("会话 UMO（可选）") },
                        placeholder = { Text("aiocqhttp:GroupMessage:123456") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editor.note,
                        onValueChange = viewModel::updateNote,
                        label = { Text("备注（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    editor.error?.let { message ->
                        Spacer(Modifier.height(6.dp))
                        Text(message, fontSize = 11.sp, color = colors.error)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.saveEditor() }, enabled = !editor.busy) {
                    Text(if (editor.busy) "保存中…" else "保存", fontSize = 12.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.closeEditor() }) { Text("取消") }
            },
        )
    }

    pendingDelete?.let { job ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除定时任务？") },
            text = { Text("${job.title} 会从调度器里移除，已经排队的执行也会取消。") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    viewModel.delete(job)
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun CronRow(
    job: CronJob,
    busy: Boolean,
    onToggle: (Boolean) -> Unit,
    onRun: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(job.title, fontSize = 14.sp, color = colors.onBackground)
                job.note?.takeIf { it.isNotBlank() }?.let { note ->
                    Spacer(Modifier.height(2.dp))
                    Text(note, fontSize = 10.sp, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
            Switch(checked = job.enabled, onCheckedChange = onToggle, enabled = !busy)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = buildString {
                append(job.schedule)
                append(" · ")
                append(job.session.ifBlank { "未绑定会话" })
            },
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        job.nextRunTime?.takeIf { it.isNotBlank() }?.let { next ->
            Spacer(Modifier.height(2.dp))
            Text(
                text = "下次 · $next",
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
        }
        job.lastError?.takeIf { it.isNotBlank() }?.let { error ->
            Spacer(Modifier.height(2.dp))
            Text(
                text = "上次失败 · ${error.take(120)}",
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.error,
            )
        }
        Row {
            TextButton(onClick = onRun, enabled = !busy) {
                Text(if (busy) "执行中…" else "立即运行", fontSize = 11.sp)
            }
            TextButton(onClick = onEdit) { Text("编辑", fontSize = 11.sp) }
            TextButton(onClick = onDelete) {
                Text("删除", fontSize = 11.sp, color = colors.error)
            }
        }
    }
    AstrDivider(AstrLine.FAINT)
}
