package app.lingyun.astrbot.remote.core.notify

import app.lingyun.astrbot.remote.core.api.CronJob

/**
 * 定时任务失败的去重键：`job_id@last_run_at`。同一个任务同一轮失败只提醒一次；
 * 没有 `last_run_at`（还没跑过）或没有 `last_error` 都不算失败。
 */
internal fun cronFailureToken(job: CronJob): String? {
    if (job.lastError.isNullOrBlank()) return null
    val runAt = job.lastRunAt?.takeIf { it.isNotBlank() } ?: return null
    return "${job.id}@$runAt"
}

internal fun failedCronTokens(jobs: List<CronJob>): Set<String> =
    jobs.mapNotNull(::cronFailureToken).toSet()

/** 这次新出现的失败任务，已经提醒过的不再重复。 */
internal fun newCronFailures(jobs: List<CronJob>, notified: Set<String>): List<CronJob> =
    jobs.filter { job -> cronFailureToken(job)?.let { it !in notified } == true }
