package app.lingyun.astrbot.remote.ui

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
import app.lingyun.astrbot.remote.ui.chat.ChatScreen
import app.lingyun.astrbot.remote.ui.connections.ConnectionEditorScreen
import app.lingyun.astrbot.remote.ui.connections.ConnectionsScreen
import app.lingyun.astrbot.remote.ui.deck.DeckScreen
import app.lingyun.astrbot.remote.ui.manage.ManageScreen
import app.lingyun.astrbot.remote.ui.market.MarketScreen
import app.lingyun.astrbot.remote.ui.mcp.McpScreen
import app.lingyun.astrbot.remote.ui.personas.PersonasScreen
import app.lingyun.astrbot.remote.ui.plugins.PluginConfigScreen
import app.lingyun.astrbot.remote.ui.plugins.PluginDetailScreen
import app.lingyun.astrbot.remote.ui.plugins.PluginDocScreen
import app.lingyun.astrbot.remote.ui.plugins.PluginSourcesScreen
import app.lingyun.astrbot.remote.ui.plugins.PluginsScreen
import app.lingyun.astrbot.remote.ui.providers.ProviderDetailScreen
import app.lingyun.astrbot.remote.ui.providers.ProvidersScreen
import app.lingyun.astrbot.remote.ui.skills.SkillsScreen

private data class Dest(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val destinations = listOf(
    Dest("links", "连接", Icons.Outlined.Link),
    Dest("deck", "总览", Icons.Outlined.Speed),
    Dest("chat", "聊天", Icons.Outlined.ChatBubbleOutline),
    Dest("manage", "管理", Icons.Outlined.Tune),
)

@Composable
fun AstrBotApp(
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    val isSubPage = current == "about" ||
        current?.startsWith("adapter") == true ||
        current?.startsWith("plugin") == true ||
        current?.startsWith("provider") == true ||
        current?.startsWith("persona") == true ||
        current?.startsWith("skill") == true ||
        current == "mcp" ||
        current == "market" ||
        current?.startsWith("connection") == true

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
            destinations
                .filter { it.route != "links" && it.route != "deck" && it.route != "manage" && it.route != "chat" }
                .forEach { dest -> composable(dest.route) { PlaceholderScreen(dest.label) } }
            composable("chat") {
                ChatScreen(
                    onOpenConnections = {
                        nav.navigate("links") { launchSingleTop = true }
                    },
                )
            }
            composable("manage") {
                ManageScreen(
                    onOpenAdapters = { nav.navigate("adapters") },
                    onOpenProviders = { nav.navigate("providers") },
                    onOpenPlugins = { nav.navigate("plugins") },
                    onOpenPluginSources = { nav.navigate("plugin-sources") },
                    onOpenPersonas = { nav.navigate("personas") },
                    onOpenSkills = { nav.navigate("skills") },
                    onOpenMcp = { nav.navigate("mcp") },
                    onOpenMarket = { nav.navigate("market") },
                )
            }
            composable("plugin-sources") { PluginSourcesScreen() }
            composable("personas") { PersonasScreen() }
            composable("skills") { SkillsScreen() }
            composable("mcp") { McpScreen() }
            composable("market") { MarketScreen() }
            composable("plugins") {
                PluginsScreen(onOpenPlugin = { id -> nav.navigate("plugin?pluginId=$id") })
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
                    onOpenConfig = { nav.navigate("plugin/config?pluginId=$pluginId") },
                    onOpenDoc = { nav.navigate("plugin/doc?pluginId=$pluginId") },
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
                ProvidersScreen(onOpenSource = { id -> nav.navigate("provider?sourceId=$id") })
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
                ProviderDetailScreen(sourceId = entry.arguments?.getString("sourceId").orEmpty())
            }
            composable("adapters") {
                AdaptersScreen(
                    onOpenConnections = {
                        nav.navigate("links") { launchSingleTop = true }
                    },
                    onEdit = { id -> nav.navigate("adapter?botId=$id") },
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
                    onEdit = { id -> nav.navigate("connection?id=" + (id ?: "")) },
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

@Composable
private fun AstrTopBar(
    showBack: Boolean,
    onBack: () -> Unit,
    onAbout: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBack) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = colors.onBackground,
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(colors.onBackground),
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    text = "ASTRBOT",
                    color = colors.onBackground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.4.sp,
                )
            }
            Spacer(Modifier.weight(1f))
            if (!showBack) {
                IconButton(onClick = onAbout) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "关于与设置",
                        tint = colors.onSurfaceVariant,
                    )
                }
            }
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = colors.outline.copy(alpha = 0.45f),
        )
    }
}

/**
 * Endfield-style flat dock: hairline top border, 2dp accent line for the
 * selected item, line icons, no pill indicator and no ripple.
 */
@Composable
private fun AstrDock(current: String?, onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background),
    ) {
        HorizontalDivider(
            thickness = 1.dp,
            color = colors.outline.copy(alpha = 0.45f),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .height(62.dp),
        ) {
            destinations.forEach { dest ->
                val selected = current == dest.route
                val tint = if (selected) colors.onBackground else colors.onSurfaceVariant
                val interaction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                        ) { onSelect(dest.route) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .width(16.dp)
                                .height(2.dp)
                                .background(
                                    if (selected) colors.tertiary else colors.background,
                                ),
                        )
                        Spacer(Modifier.height(6.dp))
                        Icon(
                            imageVector = dest.icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = dest.label,
                            color = tint,
                            fontSize = 10.sp,
                            letterSpacing = 0.2.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceholderScreen(title: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "M0 · SKELETON",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "工程骨架已就位。M1 接连接、认证与 /api/v1/plugins 真实冒烟。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
