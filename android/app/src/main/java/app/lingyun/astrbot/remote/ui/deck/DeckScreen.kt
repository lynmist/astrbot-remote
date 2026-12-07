package app.lingyun.astrbot.remote.ui.deck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

@Composable
fun DeckScreen(
    onOpenConnections: () -> Unit,
    viewModel: DeckViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    LaunchedEffect(Unit) {
        while (true) {
            viewModel.refresh()
            delay(4_000)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Text(
            text = "OPS",
            fontSize = 10.sp,
            letterSpacing = 1.6.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "总览",
            style = MaterialTheme.typography.headlineLarge,
            color = colors.onBackground,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = listOfNotNull(
                state.profileName,
                state.version?.takeIf { it.isNotBlank() }?.let { "v$it" },
            ).joinToString(" · ").ifBlank { "未连接" },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(26.dp))

        when {
            state.error != null -> Text(
                text = state.error ?: "",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.error,
            )

            state.locked -> LockedCard(onOpenConnections)

            state.stats == null -> Text(
                text = "读取中…",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )

            else -> {
                val stats = state.stats!!
                RuntimeBlock(seconds = state.uptimeSeconds ?: stats.running.totalSeconds)
                Spacer(Modifier.height(26.dp))
                Metrics(stats)
                Spacer(Modifier.height(26.dp))
                LatencyCard(state.latency)
            }
        }
    }
}

@Composable
private fun RuntimeBlock(seconds: Long) {
    val colors = MaterialTheme.colorScheme
    Column {
        Text(
            text = formatUptime(seconds),
            fontSize = 40.sp,
            fontWeight = FontWeight.Light,
            fontFamily = FontFamily.Monospace,
            color = colors.onBackground,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "运行时长",
            fontSize = 10.sp,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
    }
}

@Composable
private fun Metrics(stats: app.lingyun.astrbot.remote.core.api.SystemStats) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(Modifier.fillMaxWidth()) {
            MetricCell(
                label = "CPU",
                value = "%.1f".format(stats.cpuPercent),
                unit = "%",
                modifier = Modifier.weight(1f),
            )
            MetricCell(
                label = "内存",
                value = stats.memory.process.toString(),
                unit = "MiB",
                modifier = Modifier.weight(1f),
            )
        }
        Row(Modifier.fillMaxWidth()) {
            MetricCell(
                label = "线程",
                value = stats.threadCount.toString(),
                unit = "",
                modifier = Modifier.weight(1f),
            )
            MetricCell(
                label = "消息",
                value = stats.messageCount.toString(),
                unit = "条",
                modifier = Modifier.weight(1f),
            )
        }
        Row(Modifier.fillMaxWidth()) {
            MetricCell(
                label = "适配器",
                value = stats.platformCount.toString(),
                unit = "个",
                modifier = Modifier.weight(1f),
            )
            MetricCell(
                label = "插件",
                value = stats.pluginCount.toString(),
                unit = "个",
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(2.dp))
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
    }
}

@Composable
private fun MetricCell(label: String, value: String, unit: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = modifier) {
        Text(
            text = label,
            fontSize = 10.sp,
            letterSpacing = 1.2.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Row {
            Text(
                text = value,
                fontSize = 22.sp,
                fontWeight = FontWeight.Light,
                fontFamily = FontFamily.Monospace,
                color = colors.onBackground,
            )
            if (unit.isNotEmpty()) {
                Spacer(Modifier.width(4.dp))
                Text(
                    text = unit,
                    fontSize = 10.sp,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun LatencyCard(samples: List<Long>) {
    val colors = MaterialTheme.colorScheme
    val lineColor = colors.onSurfaceVariant
    val accent = colors.tertiary

    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(
                text = "延迟",
                fontSize = 10.sp,
                letterSpacing = 1.2.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = samples.lastOrNull()?.let { "$it ms" } ?: "—",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            if (samples.size >= 2) {
                val max = (samples.maxOrNull() ?: 1L).toFloat().coerceAtLeast(1f)
                val stepX = size.width / (samples.size - 1)
                val path = Path()
                samples.forEachIndexed { index, value ->
                    val x = index * stepX
                    val y = size.height - (value.toFloat() / max) * size.height
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color = lineColor, style = Stroke(width = 1.5.dp.toPx()))
                val lastY = size.height - (samples.last().toFloat() / max) * size.height
                drawCircle(
                    color = accent,
                    radius = 2.5.dp.toPx(),
                    center = Offset(size.width, lastY),
                )
            }
        }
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
    ) {
        Text(
            text = "LOCKED",
            fontSize = 10.sp,
            letterSpacing = 1.6.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.error,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "总览读取的是系统统计，API Key 拿不到这个 scope。",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onBackground,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "在连接编辑页填管理员账号，建立一个会话就解锁。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        TextButton(onClick = onOpenConnections) {
            Text(text = "去连接页", fontSize = 12.sp)
        }
    }
}

private fun formatUptime(seconds: Long): String {
    if (seconds <= 0) return "--:--:--"
    val days = seconds / 86_400
    val hours = (seconds % 86_400) / 3_600
    val minutes = (seconds % 3_600) / 60
    val secs = seconds % 60
    val clock = "%02d:%02d:%02d".format(hours, minutes, secs)
    return if (days > 0) "${days}d $clock" else clock
}
