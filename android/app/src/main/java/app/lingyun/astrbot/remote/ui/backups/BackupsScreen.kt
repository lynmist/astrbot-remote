package app.lingyun.astrbot.remote.ui.backups
import app.lingyun.astrbot.remote.ui.common.LoadOnce

import android.content.Intent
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.core.api.BackupItem
import app.lingyun.astrbot.remote.core.api.BackupPrecheck
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun BackupsScreen(viewModel: BackupsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    var renaming by remember { mutableStateOf<BackupItem?>(null) }
    var deleting by remember { mutableStateOf<BackupItem?>(null) }
    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val resolver = context.contentResolver
            val bytes = runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            val rawName = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':').orEmpty()
            val filename = when {
                rawName.isBlank() -> "backup.zip"
                rawName.endsWith(".zip", ignoreCase = true) -> rawName
                else -> "$rawName.zip"
            }
            if (bytes != null) viewModel.uploadZip(bytes, filename)
        }
    }

    LoadOnce("backups") { viewModel.refresh() }

    // 下载完成后把 ZIP 交给系统分享面板，存到哪由用户选。
    val saved = state.saved
    LaunchedEffect(saved) {
        if (saved != null) {
            runCatching {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", saved)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/zip"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "导出备份"))
            }
            viewModel.dismissSaved()
        }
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
                text = "MANAGE / 13",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("备份", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { zipPicker.launch("*/*") }, enabled = !state.uploading) {
                    Text(if (state.uploading) "上传中…" else "上传", fontSize = 12.sp)
                }
                TextButton(onClick = { viewModel.create() }, enabled = state.busy == null) {
                    Text(if (state.busy == "create") "导出中…" else "新建备份", fontSize = 12.sp)
                }
                TextButton(onClick = { viewModel.refresh() }) {
                    Text(if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${state.total} 个备份 · 导入会覆盖现有数据",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        }

        state.task?.let { task ->
            item {
                Spacer(Modifier.height(10.dp))
                val progress = task.progress
                Text(
                    text = buildString {
                        append(task.type.ifBlank { "任务" })
                        append(" · ")
                        append(task.status)
                        progress?.takeIf { it.total > 0 }?.let { append(" · ${it.current}/${it.total}") }
                    },
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.tertiary,
                )
                progress?.message?.takeIf { it.isNotBlank() }?.let { message ->
                    Text(message, fontSize = 10.sp, color = colors.onSurfaceVariant)
                }
                task.error?.takeIf { it.isNotBlank() }?.let { error ->
                    Text(error, fontSize = 10.sp, color = colors.error)
                }
            }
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
                    "服务器上还没有备份。点「新建备份」生成一个。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            else -> items(items = state.rows, key = { it.filename }) { item ->
                BackupRow(
                    item = item,
                    busy = state.busy == item.filename,
                    downloading = state.downloading == item.filename,
                    onDownload = { viewModel.download(item) },
                    onCheck = { viewModel.check(item) },
                    onRename = { renaming = item },
                    onDelete = { deleting = item },
                )
            }
        }
    }

    state.precheck?.let { precheck ->
        PrecheckDialog(
            precheck = precheck,
            filename = state.precheckFile.orEmpty(),
            onDismiss = { viewModel.dismissPrecheck() },
            onImport = { viewModel.confirmImport() },
        )
    }

    renaming?.let { item ->
        var name by rememberSaveable(item.filename) { mutableStateOf(item.filename) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            properties = DialogProperties(dismissOnClickOutside = false),
            title = { Text("重命名备份") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("文件名") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = item
                    renaming = null
                    viewModel.rename(target, name)
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { renaming = null }) { Text("取消") }
            },
        )
    }

    deleting?.let { item ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除备份？") },
            text = { Text("${item.filename} 会从服务器磁盘上删掉，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    val target = item
                    deleting = null
                    viewModel.delete(target)
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun PrecheckDialog(
    precheck: BackupPrecheck,
    filename: String,
    onDismiss: () -> Unit,
    onImport: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (precheck.canImport) "可以导入" else "不能导入") },
        text = {
            Column {
                Text(filename, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = colors.onBackground)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "备份版本 ${precheck.backupVersion.ifBlank { "未知" }} · 当前 ${precheck.currentVersion} · ${precheck.versionStatus}",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant,
                )
                precheck.confirmMessage.takeIf { it.isNotBlank() }?.let { message ->
                    Spacer(Modifier.height(6.dp))
                    Text(message, fontSize = 11.sp, color = colors.onBackground)
                }
                precheck.error.takeIf { it.isNotBlank() }?.let { error ->
                    Spacer(Modifier.height(6.dp))
                    Text(error, fontSize = 11.sp, color = colors.error)
                }
                precheck.warnings.forEach { warning ->
                    Spacer(Modifier.height(4.dp))
                    Text("· $warning", fontSize = 10.sp, color = colors.tertiary)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "导入会清空并覆盖现有数据，此操作不可撤销。",
                    fontSize = 11.sp,
                    color = colors.error,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onImport, enabled = precheck.canImport) {
                Text("覆盖导入", fontSize = 12.sp, color = if (precheck.canImport) colors.error else colors.onSurfaceVariant)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun BackupRow(
    item: BackupItem,
    busy: Boolean,
    downloading: Boolean,
    onDownload: () -> Unit,
    onCheck: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(item.filename, fontSize = 13.sp, fontFamily = FontFamily.Monospace, color = colors.onBackground)
        Spacer(Modifier.height(3.dp))
        Text(
            text = "${formatSize(item.size)} · ${formatDate(item.createdAt)} · ${item.version ?: "未知版本"}",
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Row {
            TextButton(onClick = onDownload, enabled = !downloading) {
                Text(if (downloading) "下载中…" else "下载", fontSize = 11.sp)
            }
            TextButton(onClick = onCheck, enabled = !busy) {
                Text(if (busy) "检查中…" else "检查并导入", fontSize = 11.sp)
            }
            TextButton(onClick = onRename) { Text("重命名", fontSize = 11.sp) }
            TextButton(onClick = onDelete) {
                Text("删除", fontSize = 11.sp, color = colors.error)
            }
        }
    }
    HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.35f))
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "%.2f GiB".format(bytes / 1024.0 / 1024 / 1024)
    bytes >= 1024L * 1024 -> "%.1f MiB".format(bytes / 1024.0 / 1024)
    bytes >= 1024 -> "%.0f KiB".format(bytes / 1024.0)
    else -> "$bytes B"
}

private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

private fun formatDate(epochSeconds: Double): String {
    if (epochSeconds <= 0.0) return "未知时间"
    return runCatching {
        Instant.ofEpochSecond(epochSeconds.toLong())
            .atZone(ZoneId.systemDefault())
            .format(DATE_FORMAT)
    }.getOrDefault("未知时间")
}
