package app.lingyun.astrbot.remote.core.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.lingyun.astrbot.remote.MainActivity
import app.lingyun.astrbot.remote.R
import app.lingyun.astrbot.remote.core.api.AstrApi
import app.lingyun.astrbot.remote.core.api.BackupTask
import app.lingyun.astrbot.remote.core.api.ChatSession
import app.lingyun.astrbot.remote.core.api.CronJob
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.conn.AstrSession
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient

/**
 * 后台检查两类事件：定时任务失败（`/cron/jobs`）和备份导出/导入任务完成（`/backups/tasks/{id}`）。
 * WorkManager 最短 15 分钟一轮，需要通知权限和可用连接。
 */
class NotifyWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val entry = EntryPointAccessors.fromApplication(
            applicationContext,
            NotifyWorkerEntryPoint::class.java,
        )
        val prefs = entry.notifyPrefs()
        if (!prefs.isEnabled()) return Result.success()
        if (!hasNotificationPermission(applicationContext)) return Result.success()

        val session = ActiveConnection.session(entry.profileStore(), entry.okHttp())
            ?: return Result.success()

        checkCron(applicationContext, session.api, prefs)
        checkBackupTasks(applicationContext, session, prefs)
        checkChatSessions(applicationContext, session.api, prefs)
        return Result.success()
    }

    private suspend fun checkCron(context: Context, api: AstrApi, prefs: NotifyPrefs) {
        val jobs = runCatching { api.cronJobs() }.getOrNull() ?: return
        val notified = prefs.notifiedFailures()
        val failures = newCronFailures(jobs, notified)
        if (failures.isNotEmpty()) {
            ensureChannel(context, CRON_CHANNEL_ID, "定时任务", "定时任务执行失败时提醒")
            failures.forEach { job -> notifyCronFailure(context, job) }
        }
        // 只保留当前失败集合：任务修好后 token 自然消失，下次再坏会重新提醒。
        prefs.setNotifiedFailures(failedCronTokens(jobs))
    }

    private suspend fun checkBackupTasks(context: Context, session: AstrSession, prefs: NotifyPrefs) {
        for (token in prefs.pendingBackupTasks()) {
            val profileId = token.substringBefore('|', "")
            val taskId = token.substringAfter('|', "")
            if (taskId.isBlank() || profileId != session.profile.id) continue
            val task = try {
                session.api.backupTask(taskId)
            } catch (failure: Exception) {
                // 任务被清理/服务器重启后 404，别让这个 id 永远留在 DataStore 里。
                if (failure is AstrException.HttpFailure && failure.code == 404) {
                    prefs.removePendingBackupTask(token)
                }
                continue
            }
            if (!task.done) continue
            notifyBackupTask(context, task)
            prefs.removePendingBackupTask(token)
        }
    }

    private suspend fun checkChatSessions(context: Context, api: AstrApi, prefs: NotifyPrefs) {
        // 前台时先不推进基线：用户可能只在别的页面，等退到后台再提醒。
        if (AppForegroundState.foreground) return
        val sessions = runCatching { api.chatSessions().sessions }.getOrNull() ?: return
        val seen = prefs.chatSeen()
        val changed = newChatSessions(sessions, seen)
        if (changed.isNotEmpty()) {
            ensureChannel(context, CHAT_CHANNEL_ID, "聊天", "会话有新消息时提醒")
            changed.forEach { session -> notifyChatMessage(context, session) }
        }
        prefs.setChatSeen(
            sessions.mapNotNull { session ->
                session.updatedAt?.takeIf { it.isNotBlank() }?.let { session.id to it }
            }.toMap(),
        )
    }

    private fun notifyChatMessage(context: Context, session: ChatSession) {
        if (!hasNotificationPermission(context)) return
        val notification = NotificationCompat.Builder(context, CHAT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("新消息：${session.title}")
            .setContentText("点开 App 查看会话")
            .setAutoCancel(true)
            .setContentIntent(appIntent(context, session.id.hashCode()))
            .build()
        NotificationManagerCompat.from(context).notify(session.id.hashCode(), notification)
    }

    private fun notifyCronFailure(context: Context, job: CronJob) {
        if (!hasNotificationPermission(context)) return
        val detail = job.lastError?.take(240).orEmpty()
        val notification = NotificationCompat.Builder(context, CRON_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("定时任务失败：${job.title}")
            .setContentText(detail.ifBlank { "上次执行出错" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setAutoCancel(true)
            .setContentIntent(appIntent(context, job.id.hashCode()))
            .build()
        NotificationManagerCompat.from(context).notify(job.id.hashCode(), notification)
    }

    private fun notifyBackupTask(context: Context, task: BackupTask) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context, TASK_CHANNEL_ID, "长任务", "备份导出/导入完成时提醒")
        val completed = task.status == "completed"
        val notification = NotificationCompat.Builder(context, TASK_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(if (completed) "备份任务完成" else "备份任务失败")
            .setContentText(if (completed) "点开 App 查看" else (task.error ?: "执行过程中出错"))
            .setAutoCancel(true)
            .setContentIntent(appIntent(context, task.id.hashCode()))
            .build()
        NotificationManagerCompat.from(context).notify(task.id.hashCode(), notification)
    }

    private fun appIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun ensureChannel(
        context: Context,
        channelId: String,
        name: String,
        description: String,
    ) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(channelId, name, NotificationManager.IMPORTANCE_DEFAULT).apply {
                this.description = description
            },
        )
    }

    private fun hasNotificationPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val CRON_CHANNEL_ID = "astrbot_cron"
        const val TASK_CHANNEL_ID = "astrbot_tasks"
        const val CHAT_CHANNEL_ID = "astrbot_chat"
    }
}

/** Worker 由默认工厂创建，依赖从 Hilt 的 EntryPoint 取，免得引 hilt-work 全家桶。 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface NotifyWorkerEntryPoint {
    fun profileStore(): ProfileStore
    fun okHttp(): OkHttpClient
    fun notifyPrefs(): NotifyPrefs
}
