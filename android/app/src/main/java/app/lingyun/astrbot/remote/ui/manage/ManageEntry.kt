package app.lingyun.astrbot.remote.ui.manage

/**
 * 管理页 01–20 的唯一来源：序号、标题、副标题、路由都从这里取。
 * 顺序固定，不再分 MANAGE / SYSTEM / DATA 这类分组。
 */
enum class ManageEntry(
    val index: Int,
    val title: String,
    val subtitle: String,
    val route: String,
) {
    ADAPTERS(1, "适配器", "平台接入、启停与异常", "adapters"),
    PROVIDERS(2, "模型提供商", "来源、Key、测试与拉取模型", "providers"),
    PLUGINS(3, "插件", "启停、配置与更新", "plugins"),
    PLUGIN_SOURCES(4, "插件源", "自定义 registry 地址", "plugin-sources"),
    PERSONAS(5, "人格", "提示词与默认人格", "personas"),
    SKILLS(6, "Skills", "已安装的 Skill 与状态", "skills"),
    MCP(7, "MCP", "MCP 服务器与传输方式", "mcp"),
    MARKET(8, "插件市场", "从 registry 搜索并安装", "market"),
    IM(9, "消息推送", "直接发文本到群或私聊", "im"),
    LOGS(10, "日志", "历史缓存与实时 tail", "logs"),
    CRON(11, "定时任务", "cron 表达式、启停与立即运行", "cron"),
    API_KEYS(12, "API Key", "新建、吊销与删除", "apikeys"),
    BACKUPS(13, "备份", "导出、下载、检查与导入", "backups"),
    CONVERSATIONS(14, "对话记录", "平台历史库，按平台筛选与删除", "conversations"),
    SYSTEM_CONFIG(15, "系统配置", "整份 JSON 的查看与保存", "system-config"),
    CONFIG_PROFILES(16, "配置档", "新建、改名与删除", "config-profiles"),
    COMMANDS(17, "命令", "启停、别名与权限组", "commands"),
    TRACES(18, "调用链", "TRACE 采集的请求记录", "traces"),
    SESSIONS(19, "会话管理", "规则解绑与自定义分组", "sessions"),
    KNOWLEDGE(20, "知识库", "新建、文档上传与删除", "knowledge"),
    ;

    /** 各管理页顶部的眉题；全部统一成 `MANAGE / NN`。 */
    val eyebrow: String get() = "MANAGE / " + index.toString().padStart(2, '0')

    companion object {
        /** 所有管理页的路由，用来判断当前是否在二级页。 */
        val routes: List<String> = ManageEntry.entries.map { it.route }

        fun byRoute(route: String?): ManageEntry? =
            ManageEntry.entries.firstOrNull { it.route == route }
    }
}
