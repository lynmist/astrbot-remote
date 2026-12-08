package app.lingyun.astrbot.remote.ui.deck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
internal fun RuntimeBlock(seconds: Long) {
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
internal fun Metrics(stats: app.lingyun.astrbot.remote.core.api.SystemStats) {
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
internal fun MetricCell(label: String, value: String, unit: String, modifier: Modifier = Modifier) {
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
internal fun HostBlock(stats: app.lingyun.astrbot.remote.core.api.SystemStats) {
    val system = stats.system ?: return
    val memory = system.memory
    val disk = system.disk
    if (memory == null && disk == null) return

    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "宿主机",
            fontSize = 10.sp,
            letterSpacing = 1.2.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        memory?.let {
            UsageBar(
                label = "内存",
                percent = it.percent,
                detail = "${gib(it.used)} / ${gib(it.total)} GiB",
            )
        }
        disk?.let {
            UsageBar(
                label = "磁盘",
                percent = it.percent,
                detail = "${gib(it.used)} / ${gib(it.total)} GiB",
            )
        }
        Spacer(Modifier.height(2.dp))
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
    }
}

/** 今日用量；服务端按天聚合，`yesterday` 放在小字里做对照。 */
@Composable
internal fun UsageBlock(stats: app.lingyun.astrbot.remote.core.api.SystemStats) {
    val usage = stats.dailyUsage ?: return
    val colors = MaterialTheme.colorScheme
    Column {
        Text(
            text = "今日用量",
            fontSize = 10.sp,
            letterSpacing = 1.2.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            MetricCell(label = "TOKENS", value = usage.today.tokens.toString(), unit = "", modifier = Modifier.weight(1f))
            MetricCell(label = "消息", value = usage.today.messages.toString(), unit = "条", modifier = Modifier.weight(1f))
            MetricCell(label = "会话", value = usage.today.activeSessions.toString(), unit = "个", modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "昨天 · ${usage.yesterday.tokens} tokens · ${usage.yesterday.messages} 条 · ${usage.yesterday.activeSessions} 个会话",
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
    }
}

@Composable
private fun UsageBar(label: String, percent: Double, detail: String) {
    val colors = MaterialTheme.colorScheme
    val fraction = (percent / 100.0).coerceIn(0.0, 1.0).toFloat()
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(
                text = label,
                fontSize = 10.sp,
                letterSpacing = 1.2.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "$detail · %.0f%%".format(percent),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(colors.outline.copy(alpha = 0.3f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(3.dp)
                    .background(colors.tertiary),
            )
        }
    }
}

private fun gib(bytes: Long): String = "%.1f".format(bytes / 1024.0 / 1024.0 / 1024.0)

@Composable
internal fun LatencyCard(samples: List<Long>) {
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
internal fun LockedCard(onOpenConnections: () -> Unit) {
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

internal fun formatUptime(seconds: Long): String {
    if (seconds <= 0) return "--:--:--"
    val days = seconds / 86_400
    val hours = (seconds % 86_400) / 3_600
    val minutes = (seconds % 3_600) / 60
    val secs = seconds % 60
    val clock = "%02d:%02d:%02d".format(hours, minutes, secs)
    return if (days > 0) "${days}d $clock" else clock
}
