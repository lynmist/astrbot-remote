package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrClient

/**
 * 全部端点的门面：每个域一个 `XxxEndpoints` 接口 + 内部实现，这里只做 `by` 委托。
 * 调用方仍然只依赖 [AstrApi]，加端点时改对应域的文件，不碰这个类。
 */
class AstrApi(client: AstrClient) :
    StatsEndpoints by StatsApi(client),
    BotEndpoints by BotApi(client),
    ProviderEndpoints by ProviderApi(client),
    PluginEndpoints by PluginApi(client),
    PersonaEndpoints by PersonaApi(client),
    ToolEndpoints by ToolApi(client),
    ChatEndpoints by ChatApi(client),
    LogEndpoints by LogApi(client),
    CronEndpoints by CronApi(client),
    ApiKeyEndpoints by ApiKeyApi(client),
    BackupEndpoints by BackupApi(client),
    ConfigEndpoints by ConfigApi(client),
    DataEndpoints by DataApi(client)
