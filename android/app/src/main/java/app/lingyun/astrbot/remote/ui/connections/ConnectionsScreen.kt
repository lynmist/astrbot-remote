package app.lingyun.astrbot.remote.ui.connections

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.lingyun.astrbot.remote.core.conn.Capability
import app.lingyun.astrbot.remote.core.conn.ProbeResult
import kotlinx.coroutines.delay

@Composable
fun ConnectionsScreen(
    onEdit: (String?) -> Unit,
    viewModel: ConnectionsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val lifecycleOwner = LocalLifecycleOwner.current

    // 只在页面可见（RESUMED）时探测，退到后台立刻停：否则会一直发请求、一直重组。
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                viewModel.refresh()
                delay(8_000)
            }
        }
    }

    val online = state.rows.count { it.probe?.reachable == true }
    val invalid = state.rows.count { row -> row.probe?.let { it.reachable && !it.authorized } == true }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 32.dp),
    ) {
        item {
            Text(
                text = "LINK",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                color = colors.onSurfaceVariant,
                fontFamily = FontFamily.Monospace,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "连接",
                style = MaterialTheme.typography.headlineLarge,
                color = colors.onBackground,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (state.rows.isEmpty()) {
                    "还没有连接，先加一台 AstrBot。"
                } else {
                    "${state.rows.size} 个连接 · $online 在线"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(22.dp))
        }

        item {
            Row(modifier = Modifier.fillMaxWidth()) {
                StatCell(
                    value = online.toString(),
                    label = "在线",
                    modifier = Modifier.weight(1f),
                )
                StatCell(
                    value = state.rows.size.toString(),
                    label = "连接",
                    modifier = Modifier.weight(1f),
                )
                StatCell(
                    value = invalid.toString(),
                    label = "凭据失效",
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
            Spacer(Modifier.height(22.dp))
        }

        if (state.rows.isEmpty()) {
            item {
                Text(
                    text = "点下面的按钮填地址和 API Key。密钥会进 Android Keystore，不落明文。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(20.dp))
            }
        } else {
            item {
                Text(
                    text = "实例",
                    fontSize = 10.sp,
                    letterSpacing = 1.6.sp,
                    color = colors.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace,
                )
                Spacer(Modifier.height(6.dp))
            }
            items(items = state.rows, key = { it.profile.id }) { row ->
                ConnectionRow(
                    row = row,
                    active = row.profile.id == state.activeId,
                    onClick = { viewModel.activate(row.profile.id) },
                    onEdit = { onEdit(row.profile.id) },
                )
            }
            item { Spacer(Modifier.height(20.dp)) }
        }

        item {
            OutlinedButton(
                onClick = { onEdit(null) },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraSmall,
            ) {
                Text(text = "新建连接", fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun StatCell(value: String, label: String, modifier: Modifier = Modifier) {    val colors = MaterialTheme.colorScheme
    Column(modifier = modifier) {
        Text(
            text = value,
            fontSize = 24.sp,
            fontWeight = FontWeight.Light,
            fontFamily = FontFamily.Monospace,
            color = colors.onBackground,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun ConnectionRow(
    row: ConnectionsViewModel.Row,
    active: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val probe = row.probe
    val statusColor = when {
        probe == null -> colors.onSurfaceVariant
        !probe.reachable -> colors.error
        !probe.authorized -> colors.error
        else -> colors.primary
    }

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(32.dp)
                    .background(if (active) colors.tertiary else Color.Transparent),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height(6.dp)
                            .background(statusColor, CircleShape),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = row.profile.name.ifBlank { "未命名" },
                        fontSize = 15.sp,
                        color = colors.onBackground,
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = row.profile.baseUrl,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant,
                )
                val granted = capabilityLabel(probe?.capability)
                if (granted.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = granted,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = statusText(probe),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = statusColor,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = credentialText(row),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant,
                )
            }
            TextButton(onClick = onEdit) {
                Text(text = "编辑", fontSize = 11.sp, color = colors.onSurfaceVariant)
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.35f))
    }
}

private fun statusText(probe: ProbeResult?): String = when {
    probe == null -> "检查中"
    !probe.reachable -> "离线"
    !probe.authorized -> "凭据无效"
    else -> "${probe.latencyMs ?: 0} ms"
}

private fun credentialText(row: ConnectionsViewModel.Row): String {
    val version = row.probe?.version
    return when {
        version != null -> "v$version"
        row.profile.hasApiKey -> "KEY ONLY"
        else -> "无凭据"
    }
}

/** 已探测到的 scope 列表；一个都没有就返回空串，不占一行。 */
private fun capabilityLabel(capability: Capability?): String {
    if (capability == null) return ""
    return buildList {
        if (capability.bots) add("BOT")
        if (capability.plugins) add("PLUGIN")
        if (capability.provider) add("PROVIDER")
        if (capability.chat) add("CHAT")
        if (capability.mcp) add("MCP")
        if (capability.skill) add("SKILL")
        if (capability.file) add("FILE")
        if (capability.system) add("SYSTEM")
    }.joinToString(" · ")
}
