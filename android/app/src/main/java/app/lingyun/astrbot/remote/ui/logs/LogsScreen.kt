package app.lingyun.astrbot.remote.ui.logs

import android.content.Intent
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.core.api.LogEntry
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun LogsScreen(viewModel: LogsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.refresh()
        viewModel.refreshTraceSettings()
    }

    // 导出完成后把 ZIP 交给系统分享面板。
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
                context.startActivity(Intent.createChooser(intent, "导出日志"))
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
                text = "MANAGE / 10",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("日志", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { viewModel.refresh() }) {
                    Text(if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${state.entries.size} 行 · 最近在顶部",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { viewModel.toggleLive() }) {
                    Text(
                        text = if (state.live) "停止实时" else "实时",
                        fontSize = 11.sp,
                        color = if (state.live) colors.tertiary else colors.primary,
                    )
                }
                TextButton(
                    onClick = { viewModel.exportLogs() },
                    enabled = !state.exporting,
                ) {
                    Text(if (state.exporting) "导出中…" else "导出 ZIP", fontSize = 11.sp)
                }
                TextButton(
                    onClick = { viewModel.toggleTrace() },
                    enabled = !state.traceBusy && state.traceEnabled != null,
                ) {
                    Text(
                        text = when (state.traceEnabled) {
                            true -> "TRACE 开"
                            false -> "TRACE 关"
                            null -> "TRACE —"
                        },
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = if (state.traceEnabled == true) colors.tertiary else colors.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        }

        state.error?.let { message ->
            item {
                Spacer(Modifier.height(12.dp))
                Text(message, color = colors.error, style = MaterialTheme.typography.bodyMedium)
            }
        }

        if (state.entries.isEmpty() && state.loading) {
            item {
                Spacer(Modifier.height(14.dp))
                Text("读取中…", color = colors.onSurfaceVariant)
            }
        } else if (state.entries.isEmpty()) {
            item {
                Spacer(Modifier.height(14.dp))
                Text(
                    "这台服务器还没有可读的日志缓存。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        } else {
            items(items = state.entries.asReversed()) { entry ->
                LogRow(entry)
            }
        }
    }
}

@Composable
private fun LogRow(entry: LogEntry) {
    val colors = MaterialTheme.colorScheme
    val level = entry.level.uppercase()
    val levelColor = when {
        level.startsWith("ERROR") || level.startsWith("CRIT") || level.startsWith("FATAL") -> colors.error
        level.startsWith("WARN") -> colors.tertiary
        else -> colors.onSurfaceVariant
    }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = formatTime(entry.time),
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = level,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                color = levelColor,
            )
            if (!entry.traceId.isNullOrBlank()) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "trace ${entry.traceId.take(8)}",
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = entry.text,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onBackground,
            maxLines = 8,
        )
    }
    HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.25f))
}

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

private fun formatTime(epochSeconds: Double): String {
    if (epochSeconds <= 0.0) return "--:--:--"
    return runCatching {
        Instant.ofEpochSecond(epochSeconds.toLong())
            .atZone(ZoneId.systemDefault())
            .format(TIME_FORMAT)
    }.getOrDefault("--:--:--")
}
