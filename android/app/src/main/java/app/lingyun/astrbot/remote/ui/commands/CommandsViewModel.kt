package app.lingyun.astrbot.remote.ui.commands

import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.CommandItem
import app.lingyun.astrbot.remote.core.api.CommandListPayload
import app.lingyun.astrbot.remote.core.api.CommandSummary
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import app.lingyun.astrbot.remote.ui.common.ConnectionAwareViewModel
import app.lingyun.astrbot.remote.ui.common.apiCall
import app.lingyun.astrbot.remote.ui.common.displayMessage
import app.lingyun.astrbot.remote.ui.common.launchApi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

/**
 * 命令管理：列表 + 启用/停用 + 改名/别名 + 权限组。
 * 服务端 PATCH 一次只认一个分支，所以编辑弹窗保存时按改动字段逐条发。
 */
@HiltViewModel
class CommandsViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

    data class EditorState(
        val open: Boolean = false,
        val item: CommandItem? = null,
        val alias: String = "",
        val aliases: String = "",
        val permission: String = "",
        val enabled: Boolean = true,
        val busy: Boolean = false,
        val error: String? = null,
    )

    data class UiState(
        val rows: List<CommandItem> = emptyList(),
        val summary: CommandSummary = CommandSummary(),
        val wakePrefix: List<String> = emptyList(),
        val query: String = "",
        val loading: Boolean = true,
        val locked: Boolean = false,
        val error: String? = null,
        val message: String? = null,
        val busyHandler: String? = null,
        val editor: EditorState = EditorState(),
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun refresh() {
        viewModelScope.launch {
            val api = apiCall { requireApi() }.getOrElse { failure ->
                _state.update { it.copy(loading = false, error = failure.displayMessage("读取失败")) }
                return@launch
            }
            _state.update { it.copy(loading = true, error = null) }
            val payload = apiCall { api.commands() }.getOrElse { failure ->
                _state.update { it.copy(loading = false, error = failure.displayMessage("读取失败")) }
                return@launch
            }
            apply(payload)
        }
    }

    private fun apply(payload: CommandListPayload) {
        _state.update {
            it.copy(
                rows = payload.items,
                summary = payload.summary,
                wakePrefix = payload.wakePrefix,
                loading = false,
                locked = false,
                error = null,
            )
        }
    }

    fun setQuery(value: String) = _state.update { it.copy(query = value) }

    fun toggle(item: CommandItem, enabled: Boolean) {
        if (_state.value.busyHandler != null) return
        _state.update { it.copy(busyHandler = item.handler, error = null) }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(busyHandler = null, error = failure.displayMessage("切换失败")) }
            },
        ) {
            requireApi().setCommandEnabled(item.handler, enabled)
            _state.update {
                it.copy(
                    busyHandler = null,
                    message = "${item.title} 已${if (enabled) "启用" else "停用"}",
                    rows = it.rows.map { row ->
                        if (row.handler == item.handler) row.copy(enabled = enabled) else row
                    },
                )
            }
        }
    }

    fun openEditor(item: CommandItem) {
        _state.update {
            it.copy(
                editor = EditorState(
                    open = true,
                    item = item,
                    alias = item.command.ifBlank { item.handlerName },
                    aliases = item.aliases.joinToString(", "),
                    permission = item.permission,
                    enabled = item.enabled,
                ),
            )
        }
    }

    fun closeEditor() = _state.update { it.copy(editor = it.editor.copy(open = false)) }

    fun updateAlias(value: String) = _state.update { it.copy(editor = it.editor.copy(alias = value, error = null)) }

    fun updateAliases(value: String) = _state.update { it.copy(editor = it.editor.copy(aliases = value, error = null)) }

    fun updatePermission(value: String) =
        _state.update { it.copy(editor = it.editor.copy(permission = value, error = null)) }

    fun updateEditorEnabled(value: Boolean) =
        _state.update { it.copy(editor = it.editor.copy(enabled = value)) }

    fun saveEditor() {
        val editor = _state.value.editor
        val item = editor.item ?: return
        if (editor.busy) return
        val alias = editor.alias.trim()
        val aliases = editor.aliases.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (alias.isBlank()) {
            _state.update { it.copy(editor = editor.copy(error = "命令名不能为空")) }
            return
        }

        _state.update { it.copy(editor = editor.copy(busy = true, error = null)) }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(editor = it.editor.copy(busy = false, error = failure.displayMessage("保存失败"))) }
            },
        ) {
            val api = requireApi()
            if (editor.enabled != item.enabled) api.setCommandEnabled(item.handler, editor.enabled)
            if (alias != item.command || aliases != item.aliases) {
                api.renameCommand(item.handler, alias, aliases)
            }
            if (editor.permission.trim() != item.permission) {
                api.setCommandPermission(item.handler, editor.permission.trim())
            }
            _state.update {
                it.copy(
                    editor = EditorState(),
                    message = "已保存 ${item.handler}",
                )
            }
            refresh()
        }
    }
}
