package app.lingyun.astrbot.remote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lingyun.astrbot.remote.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

private const val REPO_URL = "https://github.com/lynmist/astrbot-remote"
private const val RELEASE_API = "https://api.github.com/repos/lynmist/astrbot-remote/releases/latest"
private const val BUILD_DATE = "2026-12-07"

private data class LatestRelease(val version: String, val publishedAt: String)

@Composable
fun AboutScreen(
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    var checking by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var latest by remember { mutableStateOf<LatestRelease?>(null) }
    var notifications by rememberSaveable { mutableStateOf(true) }
    var haptics by rememberSaveable { mutableStateOf(true) }

    fun checkUpdate() {
        if (checking) return
        checking = true
        status = null
        scope.launch {
            val release = fetchLatestRelease()
            checking = false
            if (release == null) {
                status = "检查失败，请检查网络后重试"
            } else if (release.version.isEmpty()) {
                latest = null
                status = "GitHub 上还没有发布 Release，发布后这里会提示新版本"
            } else {
                latest = release
                status = if (isNewer(release.version, BuildConfig.VERSION_NAME)) {
                    "发现新版本 v${release.version} · ${release.publishedAt}"
                } else {
                    "已是最新（v${BuildConfig.VERSION_NAME}）"
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
    ) {
        item {
            Text(
                text = "关于与设置",
                style = MaterialTheme.typography.headlineLarge,
                color = colors.onBackground,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "只影响这个 App，不会修改 AstrBot 服务器上的任何配置。",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
        }

        item { SectionLabel("版本") }
        item { InfoRow("当前版本", "v${BuildConfig.VERSION_NAME}") }
        item { InfoRow("构建日期", BUILD_DATE) }
        latest?.let { item { InfoRow("最新版本", "v${it.version} · ${it.publishedAt}") } }
        item {
            ActionRow(
                label = "检查更新",
                value = if (checking) "检查中…" else "检查",
                onClick = { checkUpdate() },
            )
        }
        status?.let {
            item {
                Text(
                    text = it,
                    fontSize = 11.sp,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
        }
        item {
            LinkRow("在 GitHub 查看版本与更新说明") {
                uri.openUri("$REPO_URL/releases")
            }
        }

        item { SectionLabel("外观") }
        item {
            ThemeRow(
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange,
            )
        }

        item { SectionLabel("通用") }
        item {
            SwitchRow("通知", notifications) { notifications = it }
        }
        item {
            SwitchRow("触感反馈", haptics) { haptics = it }
        }
        item {
            ActionRow("清理缓存", "0 B") { /* 缓存层在 M1 接入 */ }
        }

        item { SectionLabel("其他") }
        item {
            ActionRow("开源许可", "AGPL-3.0") {
                uri.openUri("$REPO_URL/blob/main/LICENSE")
            }
        }
        item {
            ActionRow("反馈", "GitHub Issues") {
                uri.openUri("$REPO_URL/issues")
            }
        }

        item {
            Spacer(Modifier.height(16.dp))
            Text(
                text = "AstrBot 是独立项目；本 App 不是官方客户端，设置项只作用于本机 App。",
                fontSize = 10.5.sp,
                lineHeight = 16.sp,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 10.sp,
        letterSpacing = 1.6.sp,
        modifier = Modifier.padding(top = 18.dp, bottom = 4.dp),
    )
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = value,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        RowDivider()
    }
}

@Composable
private fun ActionRow(
    label: String,
    value: String,
    onClick: () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = value,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "›",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        RowDivider()
    }
}

@Composable
private fun LinkRow(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        fontSize = 11.5.sp,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
    )
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = onChange)
        }
        RowDivider()
    }
}

@Composable
private fun ThemeRow(
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val options = listOf(
        "system" to "跟随系统",
        "light" to "浅色",
        "dark" to "深色",
    )
    Column(modifier = Modifier.padding(vertical = 10.dp)) {
        Text(
            text = "主题",
            fontSize = 13.sp,
            color = colors.onBackground,
        )
        Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (key, label) ->
                val selected = themeMode == key
                Box(
                    modifier = Modifier
                        .border(
                            width = 1.dp,
                            color = if (selected) colors.onBackground else colors.outline,
                            shape = RoundedCornerShape(2.dp),
                        )
                        .clickable { onThemeModeChange(key) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        color = if (selected) colors.onBackground else colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
    RowDivider()
}

private suspend fun fetchLatestRelease(): LatestRelease? = withContext(Dispatchers.IO) {
    runCatching {
        val connection = URL(RELEASE_API).openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "AstrBotRemote/${BuildConfig.VERSION_NAME}")
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        try {
            if (connection.responseCode == 404) return@runCatching LatestRelease("", "")
            if (connection.responseCode !in 200..299) return@runCatching null
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val tag = Regex("\"tag_name\"\\s*:\\s*\"([^\"]+)\"")
                .find(body)?.groupValues?.get(1) ?: return@runCatching null
            val date = Regex("\"published_at\"\\s*:\\s*\"([^\"]+)\"")
                .find(body)?.groupValues?.get(1)?.take(10).orEmpty()
            LatestRelease(tag.removePrefix("v"), date)
        } finally {
            connection.disconnect()
        }
    }.getOrNull()
}

private fun isNewer(latest: String, current: String): Boolean {
    fun parts(value: String) = value.split('.').mapNotNull { it.toIntOrNull() }
    val a = parts(latest)
    val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}
