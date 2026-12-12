package app.lingyun.astrbot.remote.core.notify

/** 进程级前后台标记：后台任务完成的通知只在 App 不在前台时发。 */
object AppForegroundState {

    @Volatile
    var foreground: Boolean = false
}
