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
import app.lingyun.astrbot.remote.core.api.CronJob
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient

/**
 * 后台检查定时任务失败：WorkManager 最短 15 分钟一轮，需要通知权限和可用连接。
 * 只读 `/cron/jobs`，不碰会话内容；失败按 `job_id@last_run_at` 去重。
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
        val jobs = runCatching { session.api.cronJobs() }.getOrNull() ?: return Result.success()

        val notified = prefs.notifiedFailures()
        val failures = newCronFailures(jobs, notified)
        if (failures.isNotEmpty()) {
            ensureChannel(applicationContext)
            failures.forEach { job -> notifyFailure(applicationContext, job) }
        }
        // 只保留当前失败集合：任务修好后 token 自然消失，下次再坏会重新提醒。
        prefs.setNotifiedFailures(failedCronTokens(jobs))
        return Result.success()
    }

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "定时任务",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "定时任务执行失败时提醒"
            },
        )
    }

    private fun notifyFailure(context: Context, job: CronJob) {
        if (!hasNotificationPermission(context)) return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            job.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val detail = job.lastError?.take(240).orEmpty()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("定时任务失败：${job.title}")
            .setContentText(detail.ifBlank { "上次执行出错" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        NotificationManagerCompat.from(context).notify(job.id.hashCode(), notification)
    }

    private fun hasNotificationPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val CHANNEL_ID = "astrbot_cron"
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
