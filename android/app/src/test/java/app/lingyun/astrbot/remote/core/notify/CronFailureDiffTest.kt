package app.lingyun.astrbot.remote.core.notify

import app.lingyun.astrbot.remote.core.api.CronJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CronFailureDiffTest {

    @Test
    fun `only new failures are reported`() {
        val old = job("b", lastRunAt = "2026-12-11T09:00:00Z", error = "old")
        val fresh = job("a", lastRunAt = "2026-12-12T09:00:00Z", error = "boom")
        val healthy = job("c", lastRunAt = "2026-12-12T09:00:00Z", error = null)

        val reported = newCronFailures(
            jobs = listOf(fresh, old, healthy),
            notified = setOf("b@2026-12-11T09:00:00Z"),
        )

        assertEquals(listOf("a"), reported.map { it.id })
    }

    @Test
    fun `failure without a run timestamp is ignored`() {
        val neverRan = job("a", lastRunAt = null, error = "boom")

        assertTrue(newCronFailures(listOf(neverRan), emptySet()).isEmpty())
        assertTrue(failedCronTokens(listOf(neverRan)).isEmpty())
    }

    @Test
    fun `a job failing again on a new run is reported again`() {
        val rerun = job("a", lastRunAt = "2026-12-13T09:00:00Z", error = "boom")

        assertEquals(listOf("a"), newCronFailures(listOf(rerun), setOf("a@2026-12-12T09:00:00Z")).map { it.id })
    }

    private fun job(id: String, lastRunAt: String?, error: String?) = CronJob(
        id = id,
        name = "job-$id",
        lastRunAt = lastRunAt,
        lastError = error,
    )
}
