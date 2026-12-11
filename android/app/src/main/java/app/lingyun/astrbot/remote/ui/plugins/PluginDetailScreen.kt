package app.lingyun.astrbot.remote.ui.plugins

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.ui.common.RetryRow
import app.lingyun.astrbot.remote.ui.theme.AstrDivider
import app.lingyun.astrbot.remote.ui.theme.AstrLine

@Composable
fun PluginDetailScreen(
    pluginId: String,
    onOpenConfig: () -> Unit,
    onOpenDoc: () -> Unit,
    onOpenView: (String) -> Unit,
    viewModel: PluginDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val plugin = state.plugin

    LaunchedEffect(pluginId) { viewModel.load(pluginId) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Text(
            text = "PLUGIN",
            fontSize = 10.sp,
            letterSpacing = 1.6.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = plugin?.title ?: pluginId,
            style = MaterialTheme.typography.headlineMedium,
            color = colors.onBackground,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = listOfNotNull(pluginId, plugin?.version).joinToString(" · "),
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        when {
            state.loading -> Text("读取中…", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            plugin == null -> RetryRow(
                message = state.error ?: "找不到这个插件",
                onRetry = { viewModel.load(pluginId) },
            )
            else -> {
                plugin.desc?.takeIf { it.isNotBlank() }?.let { desc ->
                    Text(desc, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Spacer(Modifier.height(14.dp))
                }

                InfoRow("作者", plugin.author ?: "未知")
                InfoRow("状态", when {
                    plugin.failed -> "加载失败"
                    plugin.activated -> "已启用"
                    else -> "已停用"
                })
                InfoRow("可用版本", plugin.onlineVersion ?: plugin.version ?: "—")
                plugin.repo?.takeIf { it.isNotBlank() }?.let { InfoRow("仓库", it) }

                if (plugin.failed) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = plugin.error ?: "插件加载失败",
                        fontSize = 11.sp,
                        color = colors.error,
                    )
                }

                Spacer(Modifier.height(18.dp))
                AstrDivider()
                Spacer(Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.update(pluginId) },
                        enabled = !state.busy && plugin.hasUpdate,
                        shape = MaterialTheme.shapes.extraSmall,
                    ) {
                        Text(if (plugin.hasUpdate) "更新到 ${plugin.onlineVersion}" else "已是最新", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { viewModel.reload(pluginId) },
                        enabled = !state.busy,
                        shape = MaterialTheme.shapes.extraSmall,
                    ) {
                        Text("重载", fontSize = 12.sp)
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onOpenConfig) { Text("编辑配置", fontSize = 12.sp) }
                    TextButton(onClick = onOpenDoc) { Text("文档", fontSize = 12.sp) }
                }

                val pages = plugin.views.filter { it.isStandalonePage }
                if (pages.isNotEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    AstrDivider()
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "PLUGIN VIEWS",
                        fontSize = 10.sp,
                        letterSpacing = 1.6.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colors.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    pages.forEach { page ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenView(page.name) }
                                .padding(vertical = 10.dp),
                        ) {
                            Text(
                                text = page.displayTitle,
                                fontSize = 14.sp,
                                color = colors.onBackground,
                            )
                            page.description.takeIf { it.isNotBlank() }?.let { description ->
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                        AstrDivider(AstrLine.FAINT)
                    }
                }

                state.message?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, fontSize = 11.sp, color = colors.onSurfaceVariant)
                }
                state.error?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, fontSize = 11.sp, color = colors.error)
                }
            }
        }
    }
}

@Composable
fun PluginDocScreen(
    pluginId: String,
    viewModel: PluginDocViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    LaunchedEffect(pluginId) { viewModel.load(pluginId) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Text(
            text = "PLUGIN / DOCS",
            fontSize = 10.sp,
            letterSpacing = 1.6.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Text(pluginId, style = MaterialTheme.typography.headlineMedium, color = colors.onBackground)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "原始 Markdown 文本，未做渲染。",
            fontSize = 10.sp,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(18.dp))

        if (state.loading) {
            Text("读取中…", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        } else {
            DocSection(
                title = "README",
                content = state.readme,
                missing = state.readmeError,
            )
            Spacer(Modifier.height(22.dp))
            DocSection(
                title = "CHANGELOG",
                content = state.changelog,
                missing = state.changelogError ?: "该插件没有更新日志",
            )
        }
    }
}

@Composable
private fun DocSection(title: String, content: String?, missing: String?) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = title,
        fontSize = 10.sp,
        letterSpacing = 1.4.sp,
        fontFamily = FontFamily.Monospace,
        color = colors.onSurfaceVariant,
    )
    Spacer(Modifier.height(8.dp))
    when {
        content.isNullOrBlank() -> Text(
            text = missing ?: "没有内容",
            fontSize = 11.sp,
            color = colors.onSurfaceVariant,
        )

        else -> {
            val shown = if (content.length > MAX_DOC_CHARS) content.take(MAX_DOC_CHARS) else content
            Text(
                text = shown,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onBackground,
            )
            if (content.length > MAX_DOC_CHARS) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "已截断，全文 ${content.length} 字符",
                    fontSize = 10.sp,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(
            text = label,
            fontSize = 10.sp,
            letterSpacing = 1.2.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onBackground,
        )
    }
}

private const val MAX_DOC_CHARS = 20_000
