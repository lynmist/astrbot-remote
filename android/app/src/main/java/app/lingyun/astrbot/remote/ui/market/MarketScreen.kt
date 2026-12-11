package app.lingyun.astrbot.remote.ui.market
import app.lingyun.astrbot.remote.ui.common.LoadOnce

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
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

@Composable
fun MarketScreen(viewModel: MarketViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    LoadOnce("market") { viewModel.refresh() }

    val categories = state.market?.meta?.categories.orEmpty()
    val visible = state.market?.plugins.orEmpty().filter { plugin ->
        (state.category == null || plugin.category == state.category) && plugin.matches(state.query)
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
                text = "MANAGE / 08",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("插件市场", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { viewModel.refresh() }) {
                    Text(if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${state.market?.plugins?.size ?: 0} 个插件 · ${visible.size} 条匹配",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                label = { Text("搜索名称 / 作者 / 描述") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp),
            ) {
                TextButton(onClick = { viewModel.setCategory(null) }) {
                    Text(
                        text = "全部",
                        fontSize = 11.sp,
                        color = if (state.category == null) colors.onBackground else colors.onSurfaceVariant,
                    )
                }
                categories.forEach { category ->
                    TextButton(onClick = { viewModel.setCategory(category.id) }) {
                        Text(
                            text = category.title,
                            fontSize = 11.sp,
                            color = if (state.category == category.id) colors.onBackground else colors.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        }

        when {
            state.error != null -> item {
                Spacer(Modifier.height(14.dp))
                Text(state.error ?: "", color = colors.error, style = MaterialTheme.typography.bodyMedium)
            }
            state.loading && state.market == null -> item {
                Spacer(Modifier.height(14.dp))
                Text("读取中…", color = colors.onSurfaceVariant)
            }
            visible.isEmpty() -> item {
                Spacer(Modifier.height(14.dp))
                Text(
                    "没有匹配的插件。市场数据来自服务器配置的 registry，分类和搜索都在客户端过滤。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            else -> items(items = visible, key = { it.pluginId }) { plugin ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(plugin.title, fontSize = 15.sp, color = colors.onBackground)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = buildString {
                                append(plugin.pluginId)
                                plugin.version?.let { append(" · ").append(it) }
                            },
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colors.onSurfaceVariant,
                        )
                        if (plugin.summary.isNotBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                plugin.summary,
                                fontSize = 10.sp,
                                color = colors.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                    }
                    val isInstalled = plugin.name in state.installed
                    Column(horizontalAlignment = Alignment.End) {
                        if (isInstalled) {
                            Text(
                                text = "已安装",
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                color = colors.tertiary,
                            )
                        }
                        TextButton(
                            onClick = { viewModel.install(plugin) },
                            enabled = !isInstalled && state.installing == null,
                        ) {
                            Text(
                                text = when {
                                    state.installing == plugin.pluginId -> "安装中"
                                    isInstalled -> "已装"
                                    else -> "安装"
                                },
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.35f))
            }
        }

        state.message?.let { message ->
            item {
                Spacer(Modifier.height(14.dp))
                Text(message, fontSize = 11.sp, color = colors.onSurfaceVariant)
            }
        }
    }
}
