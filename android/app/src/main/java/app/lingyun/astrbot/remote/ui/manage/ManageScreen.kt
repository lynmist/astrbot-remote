package app.lingyun.astrbot.remote.ui.manage

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ManageScreen(
    onOpenAdapters: () -> Unit,
    onOpenProviders: () -> Unit,
    onOpenPlugins: () -> Unit,
    onOpenPluginSources: () -> Unit,
    onOpenPersonas: () -> Unit,
    onOpenSkills: () -> Unit,
    onOpenMcp: () -> Unit,
    onOpenMarket: () -> Unit,
    onOpenIm: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenCron: () -> Unit,
    onOpenApiKeys: () -> Unit,
    onOpenBackups: () -> Unit,
    onOpenConversations: () -> Unit,
    onOpenSystemConfig: () -> Unit,
    onOpenConfigProfiles: () -> Unit,
    onOpenCommands: () -> Unit,
    onOpenTraces: () -> Unit,
    onOpenSessions: () -> Unit,
    onOpenKnowledge: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Text(
            text = "MANAGE",
            fontSize = 10.sp,
            letterSpacing = 1.6.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "管理",
            style = MaterialTheme.typography.headlineLarge,
            color = colors.onBackground,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "服务器上的配置，一行进一个页面。",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))

        ManageRow(index = "01", title = "适配器", subtitle = "平台接入、启停与异常", onClick = onOpenAdapters)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        ManageRow(index = "02", title = "模型提供商", subtitle = "来源、Key、测试与拉取模型", onClick = onOpenProviders)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        ManageRow(index = "03", title = "插件", subtitle = "启停、配置与更新", onClick = onOpenPlugins)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        ManageRow(index = "04", title = "插件源", subtitle = "自定义 registry 地址", onClick = onOpenPluginSources)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        ManageRow(index = "05", title = "人格", subtitle = "提示词与默认人格", onClick = onOpenPersonas)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        ManageRow(index = "06", title = "Skills", subtitle = "已安装的 Skill 与状态", onClick = onOpenSkills)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        ManageRow(index = "07", title = "MCP", subtitle = "MCP 服务器与传输方式", onClick = onOpenMcp)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        ManageRow(index = "08", title = "插件市场", subtitle = "从 registry 搜索并安装", onClick = onOpenMarket)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        ManageRow(index = "09", title = "消息推送", subtitle = "直接发文本到群或私聊", onClick = onOpenIm)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        ManageRow(index = "10", title = "日志", subtitle = "历史缓存与实时 tail", onClick = onOpenLogs)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        ManageRow(index = "11", title = "定时任务", subtitle = "cron 表达式、启停与立即运行", onClick = onOpenCron)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        ManageRow(index = "12", title = "API Key", subtitle = "新建、吊销与删除", onClick = onOpenApiKeys)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        ManageRow(index = "13", title = "备份", subtitle = "导出、下载、检查与导入", onClick = onOpenBackups)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        ManageRow(index = "14", title = "对话记录", subtitle = "平台历史库，按平台筛选与删除", onClick = onOpenConversations)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        ManageRow(index = "15", title = "系统配置", subtitle = "整份 JSON 的查看与保存", onClick = onOpenSystemConfig)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        ManageRow(index = "16", title = "配置档", subtitle = "新建、改名与删除", onClick = onOpenConfigProfiles)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        ManageRow(index = "17", title = "命令", subtitle = "启停、别名与权限组", onClick = onOpenCommands)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        ManageRow(index = "18", title = "调用链", subtitle = "TRACE 采集的请求记录", onClick = onOpenTraces)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        ManageRow(index = "19", title = "会话管理", subtitle = "规则解绑与自定义分组", onClick = onOpenSessions)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        ManageRow(index = "20", title = "知识库", subtitle = "新建、文档上传与删除", onClick = onOpenKnowledge)
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))

        Spacer(Modifier.height(20.dp))
        Text(
            text = "更新与备份上传之外的 M5 页面都在这里，顺序固定，不再加层级。",
            fontSize = 10.5.sp,
            lineHeight = 16.sp,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun ManageRow(
    index: String,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = index,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(end = 16.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                color = colors.onBackground,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = colors.onSurfaceVariant,
            )
        }
        Text(
            text = "›",
            fontSize = 16.sp,
            color = colors.onSurfaceVariant,
        )
    }
}
