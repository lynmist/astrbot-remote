package app.lingyun.astrbot.remote.ui.chat

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.ui.common.LockedCard
import app.lingyun.astrbot.remote.ui.common.RetryRow
import app.lingyun.astrbot.remote.ui.common.readUriBytes
import app.lingyun.astrbot.remote.ui.theme.AstrDivider
import app.lingyun.astrbot.remote.ui.theme.AstrLine
import app.lingyun.astrbot.remote.ui.theme.LocalDarkTheme
import app.lingyun.astrbot.remote.ui.plugins.PluginPageSession
import app.lingyun.astrbot.remote.ui.plugins.PluginPageWebView
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(
    onOpenConnections: () -> Unit,
    onOpenView: (String) -> Unit,
    onOpenWorkbench: (String) -> Unit,
    viewModel: ChatViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var picking by remember { mutableStateOf(false) }
    var configPicking by remember { mutableStateOf(false) }
    // 草稿留在本地：每敲一个字都写 ViewModel 会让整页（含消息列表）重组。
    var draft by rememberSaveable { mutableStateOf("") }
    // 工作台 chat.fill 的命令经 VM 转成 pendingFill，回到聊天页时再并进本地草稿。
    LaunchedEffect(state.pendingFill) {
        val fill = state.pendingFill ?: return@LaunchedEffect
        draft = if (draft.isBlank()) fill else draft + fill
        viewModel.consumeFill()
    }
    var renaming by remember { mutableStateOf<app.lingyun.astrbot.remote.core.api.ChatSession?>(null) }
    var deleting by remember { mutableStateOf<app.lingyun.astrbot.remote.core.api.ChatSession?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = readUriBytes(context, uri) ?: return@launch
                val name = uri.lastPathSegment?.substringAfterLast('/') ?: "upload"
                val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
                viewModel.attach(bytes, name, mime)
            }
        }
    }

    LaunchedEffect(Unit) { viewModel.load() }

    // 新消息要多滚一次，否则长会话里回复会停在屏幕外面。
    LaunchedEffect(state.messages.size, state.activeSession?.id) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp)) {
            Text(
                text = "CHAT",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("聊天", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { onOpenWorkbench(state.activeSession?.id.orEmpty()) }) {
                    Text("插件", fontSize = 12.sp)
                }
                TextButton(onClick = { picking = true }, enabled = state.sessions.isNotEmpty()) {
                    Text("切换", fontSize = 12.sp)
                }
                TextButton(onClick = { viewModel.refresh() }) {
                    Text(if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = state.activeSession?.title ?: "还没有会话",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            AstrDivider()
        }

        when {
            state.locked -> LockedCard(
                title = "聊天需要管理员会话。",
                hint = "会话历史按创建者隔离，API Key 的身份是 api_key:<id>，读不到你自己的会话。去连接页登录管理员账号即可。",
                modifier = Modifier.padding(horizontal = 20.dp),
                onOpenConnections = onOpenConnections,
            )

            state.error != null -> RetryRow(
                message = state.error ?: "",
                onRetry = { viewModel.refresh() },
                modifier = Modifier.padding(horizontal = 20.dp),
            )

            state.loading && state.messages.isEmpty() -> Text(
                text = "读取中…",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )

            state.messages.isEmpty() -> Text(
                text = "这个会话还没有消息。在下面的输入框里发一条试试。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )

            else -> LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
                items(items = state.messages, key = { it.id }) { message ->
                    MessageRow(
                        message = message,
                        onClick = { viewModel.quote(message) },
                        loadImage = viewModel::image,
                        loadView = viewModel::viewPage,
                        onOpenView = onOpenView,
                    )
                }
                item {
                    // 流式状态单独订阅：刷 token 时只重组这一块，不动消息列表。
                    val stream by viewModel.stream.collectAsStateWithLifecycle()
                    if (stream.text.isNotBlank()) {
                        StreamingBlock(stream)
                    }
                    // 流式文字变长时跟着滚到底部；用即时滚动，避免每个 token 都打断动画。
                    LaunchedEffect(stream.text.length) {
                        val last = listState.layoutInfo.totalItemsCount - 1
                        if (stream.text.isNotBlank() && last >= 0) {
                            listState.scrollToItem(last)
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }

        if (!state.locked) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { configPicking = true },
                ) {
                    Text(
                        text = "配置 · ${state.configTitle}",
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colors.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.weight(1f))
                if (state.configs.isEmpty()) {
                    Text(
                        text = "只读到默认配置",
                        fontSize = 9.sp,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            state.quote?.let { quoted ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "引用 · ${quoted.text.take(40)}",
                        fontSize = 10.sp,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                    )
                    TextButton(onClick = { viewModel.clearQuote() }) {
                        Text("取消", fontSize = 10.sp)
                    }
                }
            }
            state.attachment?.let { file ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "附件 · ${file.name}",
                            fontSize = 10.sp,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                        )
                        TextButton(onClick = { viewModel.clearAttachment() }) {
                            Text("移除", fontSize = 10.sp)
                        }
                    }
                    if (file.image) {
                        RemoteImage(file.id, viewModel::image, maxHeight = 120.dp)
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { picker.launch("*/*") }, enabled = !state.uploading) {
                    Text(if (state.uploading) "上传中" else "附件", fontSize = 12.sp)
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("发消息…", fontSize = 12.sp) },
                    maxLines = 4,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        if (state.sending) {
                            viewModel.stop()
                        } else {
                            viewModel.updateDraft(draft)
                            draft = ""
                            viewModel.send()
                        }
                    },
                    enabled = if (state.sending) true else draft.isNotBlank(),
                ) {
                    Text(if (state.sending) "停止" else "发送", fontSize = 12.sp)
                }
            }
        }
    }

    if (picking) {
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("选择会话") },
            text = {
                Column {
                    state.sessions.take(12).forEach { session ->
                        TextButton(
                            onClick = {
                                picking = false
                                viewModel.select(session)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = session.title,
                                    fontSize = 13.sp,
                                    color = colors.onBackground,
                                )
                                Text(
                                    text = session.id.take(8),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = colors.onSurfaceVariant,
                                )
                                Row {
                                    TextButton(onClick = { picking = false; renaming = session }) {
                                        Text("重命名", fontSize = 10.sp)
                                    }
                                    TextButton(onClick = { picking = false; deleting = session }) {
                                        Text("删除", fontSize = 10.sp, color = colors.error)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { picking = false }) { Text("取消") }
            },
        )
    }

    if (configPicking) {
        AlertDialog(
            onDismissRequest = { configPicking = false },
            title = { Text("对话配置") },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            configPicking = false
                            viewModel.selectConfig(null)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "默认配置",
                                fontSize = 13.sp,
                                color = if (state.configId == null || state.configId == CHAT_DEFAULT_CONFIG_ID) {
                                    colors.tertiary
                                } else {
                                    colors.onBackground
                                },
                            )
                            Text(
                                text = "服务端当前配置",
                                fontSize = 10.sp,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                    state.configs
                        .filterNot { it.id == CHAT_DEFAULT_CONFIG_ID }
                        .forEach { config ->
                        TextButton(
                            onClick = {
                                configPicking = false
                                viewModel.selectConfig(config)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = config.title,
                                    fontSize = 13.sp,
                                    color = if (config.id == state.configId) colors.tertiary else colors.onBackground,
                                )
                                Text(
                                    text = config.id,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { configPicking = false }) { Text("取消") }
            },
        )
    }

    renaming?.let { session ->
        var name by remember(session.id) { mutableStateOf(session.displayName.orEmpty()) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            properties = DialogProperties(dismissOnClickOutside = false),
            title = { Text("重命名会话") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = session
                    renaming = null
                    viewModel.rename(target, name)
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("取消") } },
        )
    }

    deleting?.let { session ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除会话？") },
            text = { Text("${session.title} 的消息会一起删掉，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    val target = session
                    deleting = null
                    viewModel.delete(target)
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun StreamingBlock(stream: ChatViewModel.StreamState) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
        Text(
            text = "Bot · 生成中",
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stream.text,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            color = colors.onBackground,
        )
        if (stream.tools.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "工具 · ${stream.tools.joinToString(", ")}",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MessageRow(
    message: ChatViewModel.UiMessage,
    onClick: () -> Unit,
    loadImage: suspend (String) -> ImageBitmap?,
    loadView: suspend (String) -> PluginPageSession?,
    onOpenView: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (message.mine) "我" else (message.sender ?: "Bot"),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = if (message.mine) FontWeight.Normal else FontWeight.Medium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "#${message.id}",
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(4.dp))
        if (message.text.isNotBlank()) {
            Text(
                text = message.text,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                color = colors.onBackground,
            )
        }
        message.reasoning?.let { reasoning ->
            var expanded by remember(message.id) { mutableStateOf(false) }
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (expanded) "收起思考" else "思考 · ${reasoning.length} 字",
                fontSize = 10.sp,
                color = colors.onSurfaceVariant,
                modifier = Modifier.clickable { expanded = !expanded },
            )
            if (expanded) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = reasoning,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        if (message.tools.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "工具 · ${message.tools.joinToString(", ")}",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
        }
        message.attachments.forEach { file ->
            if (file.image && file.id.isNotBlank()) {
                RemoteImage(file.id, loadImage, maxHeight = 220.dp)
            } else {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "附件 · ${file.name}",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        message.views.forEach { viewId ->
            InlineChatView(
                viewId = viewId,
                loadView = loadView,
                onOpenFull = onOpenView,
            )
        }
        Spacer(Modifier.height(8.dp))
        AstrDivider(AstrLine.FAINT)
    }
}

/** 消息里的交互卡片：默认内嵌一个固定高度的 WebView，复杂卡片再点「全屏」。 */
@Composable
private fun InlineChatView(
    viewId: String,
    loadView: suspend (String) -> PluginPageSession?,
    onOpenFull: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dark = LocalDarkTheme.current
    var page by remember(viewId) { mutableStateOf<PluginPageSession?>(null) }
    var failed by remember(viewId) { mutableStateOf(false) }
    var reload by remember(viewId) { mutableIntStateOf(0) }

    LaunchedEffect(viewId, reload) {
        failed = false
        page = loadView(viewId)
        failed = page == null
    }

    val loaded = page
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
    ) {
        when {
            loaded != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                ) {
                    PluginPageWebView(
                        session = loaded,
                        dark = dark,
                        revision = 0,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { onOpenFull(viewId) }) {
                        Text("全屏", fontSize = 11.sp)
                    }
                }
            }

            failed -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "交互卡片不可用",
                    fontSize = 11.sp,
                    color = colors.error,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { reload += 1 }) { Text("重试", fontSize = 11.sp) }
            }

            else -> Text(
                text = "读取交互卡片…",
                fontSize = 11.sp,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 6.dp),
            )
        }
    }
}

/** 图片按 attachment_id 带鉴权取字节；取不到就退化成一行提示，不打断整条消息。 */
@Composable
private fun RemoteImage(
    attachmentId: String,
    loadImage: suspend (String) -> ImageBitmap?,
    maxHeight: Dp,
) {
    val colors = MaterialTheme.colorScheme
    var settled by remember(attachmentId) { mutableStateOf(false) }
    val bitmap by produceState<ImageBitmap?>(initialValue = null, attachmentId) {
        value = loadImage(attachmentId)
        settled = true
    }

    Spacer(Modifier.height(6.dp))
    val loaded = bitmap
    when {
        loaded != null -> Image(
            bitmap = loaded,
            contentDescription = "图片",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight),
        )

        settled -> Text(
            text = "图片 · 加载失败",
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )

        else -> Text(
            text = "图片 · 加载中…",
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
    }
}
