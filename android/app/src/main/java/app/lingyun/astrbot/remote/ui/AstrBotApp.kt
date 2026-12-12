package app.lingyun.astrbot.remote.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.lingyun.astrbot.remote.ui.adapters.AdapterEditorScreen
import app.lingyun.astrbot.remote.ui.adapters.AdaptersScreen
import app.lingyun.astrbot.remote.ui.apikeys.ApiKeysScreen
import app.lingyun.astrbot.remote.ui.backups.BackupsScreen
import app.lingyun.astrbot.remote.ui.chat.ChatScreen
import app.lingyun.astrbot.remote.ui.chat.ChatViewScreen
import app.lingyun.astrbot.remote.ui.chat.WorkbenchScreen
import app.lingyun.astrbot.remote.ui.chat.WorkbenchViewScreen
import app.lingyun.astrbot.remote.ui.commands.CommandsScreen
import app.lingyun.astrbot.remote.ui.connections.ConnectionEditorScreen
import app.lingyun.astrbot.remote.ui.connections.ConnectionsScreen
import app.lingyun.astrbot.remote.ui.config.ConfigProfileDetailScreen
import app.lingyun.astrbot.remote.ui.config.ConfigProfilesScreen
import app.lingyun.astrbot.remote.ui.config.SystemConfigScreen
import app.lingyun.astrbot.remote.ui.conversations.ConversationDetailScreen
import app.lingyun.astrbot.remote.ui.conversations.ConversationsScreen
import app.lingyun.astrbot.remote.ui.cron.CronScreen
import app.lingyun.astrbot.remote.ui.deck.DeckScreen
import app.lingyun.astrbot.remote.ui.im.ImScreen
import app.lingyun.astrbot.remote.ui.knowledge.KnowledgeDocsScreen
import app.lingyun.astrbot.remote.ui.knowledge.KnowledgeScreen
import app.lingyun.astrbot.remote.ui.logs.LogsScreen
import app.lingyun.astrbot.remote.ui.manage.ManageScreen
import app.lingyun.astrbot.remote.ui.market.MarketScreen
import app.lingyun.astrbot.remote.ui.mcp.McpScreen
import app.lingyun.astrbot.remote.ui.personas.PersonasScreen
import app.lingyun.astrbot.remote.ui.plugins.PluginConfigScreen
import app.lingyun.astrbot.remote.ui.plugins.PluginDetailScreen
import app.lingyun.astrbot.remote.ui.plugins.PluginDocScreen
import app.lingyun.astrbot.remote.ui.plugins.PluginSourcesScreen
import app.lingyun.astrbot.remote.ui.plugins.PluginViewScreen
import app.lingyun.astrbot.remote.ui.plugins.PluginsScreen
import app.lingyun.astrbot.remote.ui.providers.ProviderDetailScreen
import app.lingyun.astrbot.remote.ui.providers.ProviderSourceNewScreen
import app.lingyun.astrbot.remote.ui.providers.ProvidersScreen
import app.lingyun.astrbot.remote.ui.sessions.SessionsScreen
import app.lingyun.astrbot.remote.ui.skills.SkillFilesScreen
import app.lingyun.astrbot.remote.ui.skills.SkillsScreen
import app.lingyun.astrbot.remote.ui.traces.TraceDetailScreen
import app.lingyun.astrbot.remote.ui.traces.TracesScreen

/** 底部 dock 的四个顶层页；其余路由都算二级页。 */
private val TOP_LEVEL_ROUTES = setOf("links", "deck", "chat", "manage")

@Composable
fun AstrBotApp(
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    // 只有四个 tab 是顶层；其余（含带参数的路由模板）都显示返回箭头并隐藏 dock。
    val isSubPage = current != null && current !in TOP_LEVEL_ROUTES

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AstrTopBar(
                showBack = isSubPage,
                onBack = { nav.popBackStack() },
                onAbout = { nav.navigate("about") },
            )
        },
        bottomBar = {
            if (!isSubPage) {
                AstrDock(
                    current = current,
                    onSelect = { route ->
                        nav.navigate(route) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        },
    ) { inner ->
        NavHost(
            navController = nav,
            startDestination = "links",
            modifier = Modifier
                .padding(inner)
                .fillMaxSize(),
        ) {
            composable("chat") {
                ChatScreen(
                    onOpenConnections = {
                        nav.navigate("links") { launchSingleTop = true }
                    },
                    onOpenView = { viewId ->
                        nav.navigate("chat-view?id=${Uri.encode(viewId)}")
                    },
                    onOpenWorkbench = { sessionId ->
                        nav.navigate("workbench?session=${Uri.encode(sessionId)}")
                    },
                )
            }
            composable(
                route = "workbench?session={session}",
                arguments = listOf(
                    navArgument("session") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                val sessionId = entry.arguments?.getString("session").orEmpty()
                WorkbenchScreen(
                    sessionId = sessionId,
                    onOpenView = { pluginName, viewName ->
                        nav.navigate(
                            "workbench-view?plugin=${Uri.encode(pluginName)}" +
                                "&view=${Uri.encode(viewName)}&session=${Uri.encode(sessionId)}",
                        )
                    },
                )
            }
            composable(
                route = "workbench-view?plugin={plugin}&view={view}&session={session}",
                arguments = listOf(
                    navArgument("plugin") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                    navArgument("view") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                    navArgument("session") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                WorkbenchViewScreen(
                    pluginName = entry.arguments?.getString("plugin").orEmpty(),
                    viewName = entry.arguments?.getString("view").orEmpty(),
                    sessionId = entry.arguments?.getString("session").orEmpty(),
                )
            }
            composable(
                route = "chat-view?id={id}",
                arguments = listOf(
                    navArgument("id") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                ChatViewScreen(viewId = entry.arguments?.getString("id").orEmpty())
            }
            composable("manage") {
                ManageScreen(onOpen = { entry -> nav.navigate(entry.route) })
            }
            composable("plugin-sources") { PluginSourcesScreen() }
            composable("personas") { PersonasScreen() }
            composable("skills") {
                SkillsScreen(
                    onOpenSkill = { name -> nav.navigate("skill-files?name=${Uri.encode(name)}") },
                )
            }
            composable(
                route = "skill-files?name={name}",
                arguments = listOf(
                    navArgument("name") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                SkillFilesScreen(skillName = entry.arguments?.getString("name").orEmpty())
            }
            composable("mcp") { McpScreen() }
            composable("market") { MarketScreen() }
            composable("im") { ImScreen() }
            composable("logs") { LogsScreen() }
            composable("cron") { CronScreen() }
            composable("apikeys") { ApiKeysScreen() }
            composable("backups") { BackupsScreen() }
            composable("system-config") { SystemConfigScreen() }
            composable("config-profiles") {
                ConfigProfilesScreen(
                    onOpen = { id -> nav.navigate("config-profile?id=${Uri.encode(id)}") },
                )
            }
            composable(
                route = "config-profile?id={id}",
                arguments = listOf(
                    navArgument("id") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                ConfigProfileDetailScreen(
                    configId = entry.arguments?.getString("id").orEmpty(),
                )
            }
            composable("commands") { CommandsScreen() }
            composable("sessions") { SessionsScreen() }
            composable("knowledge") {
                KnowledgeScreen(onOpen = { kbId -> nav.navigate("knowledge-docs?kb=${Uri.encode(kbId)}") })
            }
            composable(
                route = "knowledge-docs?kb={kb}",
                arguments = listOf(
                    navArgument("kb") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                KnowledgeDocsScreen(kbId = entry.arguments?.getString("kb").orEmpty())
            }
            composable("traces") {
                TracesScreen(onOpen = { id -> nav.navigate("trace?id=${Uri.encode(id)}") })
            }
            composable(
                route = "trace?id={id}",
                arguments = listOf(
                    navArgument("id") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                TraceDetailScreen(traceId = entry.arguments?.getString("id").orEmpty())
            }
            composable("conversations") {
                ConversationsScreen(
                    onOpen = { cid, uid ->
                        nav.navigate("conversation?cid=${Uri.encode(cid)}&uid=${Uri.encode(uid)}")
                    },
                )
            }
            composable(
                route = "conversation?cid={cid}&uid={uid}",
                arguments = listOf(
                    navArgument("cid") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                    navArgument("uid") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                ConversationDetailScreen(
                    cid = entry.arguments?.getString("cid").orEmpty(),
                    userId = entry.arguments?.getString("uid").orEmpty(),
                    onDeleted = { nav.popBackStack() },
                )
            }
            composable("plugins") {
                PluginsScreen(onOpenPlugin = { id -> nav.navigate("plugin?pluginId=${Uri.encode(id)}") })
            }
            composable(
                route = "plugin?pluginId={pluginId}",
                arguments = listOf(
                    navArgument("pluginId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                val pluginId = entry.arguments?.getString("pluginId").orEmpty()
                PluginDetailScreen(
                    pluginId = pluginId,
                    onOpenConfig = { nav.navigate("plugin/config?pluginId=${Uri.encode(pluginId)}") },
                    onOpenDoc = { nav.navigate("plugin/doc?pluginId=${Uri.encode(pluginId)}") },
                    onOpenView = { viewName ->
                        nav.navigate("plugin/view?pluginId=${Uri.encode(pluginId)}&view=${Uri.encode(viewName)}")
                    },
                )
            }
            composable(
                route = "plugin/view?pluginId={pluginId}&view={viewName}",
                arguments = listOf(
                    navArgument("pluginId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                    navArgument("viewName") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                PluginViewScreen(
                    pluginId = entry.arguments?.getString("pluginId").orEmpty(),
                    viewName = entry.arguments?.getString("viewName").orEmpty(),
                )
            }
            composable(
                route = "plugin/config?pluginId={pluginId}",
                arguments = listOf(
                    navArgument("pluginId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                PluginConfigScreen(pluginId = entry.arguments?.getString("pluginId").orEmpty())
            }
            composable(
                route = "plugin/doc?pluginId={pluginId}",
                arguments = listOf(
                    navArgument("pluginId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                PluginDocScreen(pluginId = entry.arguments?.getString("pluginId").orEmpty())
            }
            composable("providers") {
                ProvidersScreen(
                    onOpenSource = { id -> nav.navigate("provider?sourceId=${Uri.encode(id)}") },
                    onCreate = { nav.navigate("provider-new") },
                )
            }
            composable("provider-new") {
                ProviderSourceNewScreen(onDone = { nav.popBackStack() })
            }
            composable(
                route = "provider?sourceId={sourceId}",
                arguments = listOf(
                    navArgument("sourceId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                ProviderDetailScreen(
                    sourceId = entry.arguments?.getString("sourceId").orEmpty(),
                    onDeleted = { nav.popBackStack() },
                )
            }
            composable("adapters") {
                AdaptersScreen(
                    onOpenConnections = {
                        nav.navigate("links") { launchSingleTop = true }
                    },
                    onEdit = { id -> nav.navigate("adapter?botId=${Uri.encode(id)}") },
                    onCreate = { nav.navigate("adapter?botId=") },
                )
            }
            composable(
                route = "adapter?botId={botId}",
                arguments = listOf(
                    navArgument("botId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                AdapterEditorScreen(
                    botId = entry.arguments?.getString("botId")?.takeIf { it.isNotBlank() },
                    onDone = { nav.popBackStack() },
                )
            }
            composable("deck") {
                DeckScreen(
                    onOpenConnections = {
                        nav.navigate("links") { launchSingleTop = true }
                    },
                )
            }
            composable("links") {
                ConnectionsScreen(
                    onEdit = { id -> nav.navigate("connection?id=" + Uri.encode(id ?: "")) },
                )
            }
            composable(
                route = "connection?id={id}",
                arguments = listOf(
                    navArgument("id") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                ConnectionEditorScreen(
                    profileId = entry.arguments?.getString("id")?.takeIf { it.isNotBlank() },
                    onDone = { nav.popBackStack() },
                )
            }
            composable("about") {
                AboutScreen(
                    themeMode = themeMode,
                    onThemeModeChange = onThemeModeChange,
                )
            }
        }
    }
}

