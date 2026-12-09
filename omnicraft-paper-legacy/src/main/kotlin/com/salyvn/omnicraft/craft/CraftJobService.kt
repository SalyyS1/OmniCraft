package com.salyvn.omnicraft.craft

import com.salyvn.omnicraft.OmniCraftPlugin
import com.salyvn.omnicraft.core.CraftJob
import com.salyvn.omnicraft.core.CraftJobState
import com.salyvn.omnicraft.core.CraftJobStopReason
import com.salyvn.omnicraft.core.RecipeKey
import io.papermc.paper.threadedregions.scheduler.ScheduledTask
import org.bukkit.entity.Player
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

class CraftJobService(private val plugin: OmniCraftPlugin) {
    private data class ActiveJob(val job: CraftJob, val task: ScheduledTask, val onCancel: (CraftJobStopReason) -> Unit)
    private val active = ConcurrentHashMap<UUID, ActiveJob>()

    fun activeJob(playerId: UUID): CraftJob? = active[playerId]?.job

    fun remainingSeconds(playerId: UUID): Int {
        val job = active[playerId]?.job ?: return 0
        val remainingNanos = job.dueAtMonotonicNanos - System.nanoTime()
        if (remainingNanos <= 0L) return 0
        return ceil(remainingNanos / 1_000_000_000.0).toInt().coerceAtLeast(1)
    }

    fun start(
        player: Player,
        recipeKey: RecipeKey,
        requestedAmount: Int,
        durationSeconds: Int,
        onTick: (Int) -> Unit,
        onComplete: () -> Unit,
        onCancel: (CraftJobStopReason) -> Unit
    ): CraftJob? {
        val playerId = player.uniqueId
        if (active.containsKey(playerId) || requestedAmount <= 0) return null
        val duration = durationSeconds.coerceAtLeast(1)
        val now = System.nanoTime()
        val job = CraftJob(UUID.randomUUID(), playerId, recipeKey, System.currentTimeMillis(), now + duration * 1_000_000_000L, requestedAmount, duration)
        val task = player.scheduler.runAtFixedRate(
            plugin,
            { scheduledTask ->
                val current = active[playerId] ?: run {
                    scheduledTask.cancel()
                    return@runAtFixedRate
                }
                if (current.job.jobId != job.jobId) return@runAtFixedRate
                val remainingNanos = job.dueAtMonotonicNanos - System.nanoTime()
                if (remainingNanos <= 0L) {
                    active.remove(playerId)?.task?.cancel()
                    onComplete()
                    return@runAtFixedRate
                }
                onTick(ceil(remainingNanos / 1_000_000_000.0).toInt().coerceAtLeast(1))
            },
            {
                cancel(playerId, CraftJobStopReason.LOGOUT)
            },
            1L,
            20L
        ) ?: return null
        active[playerId] = ActiveJob(job, task, onCancel)
        return job
    }

    fun cancel(playerId: UUID, reason: CraftJobStopReason): CraftJob? {
        val removed = active.remove(playerId) ?: return null
        removed.task.cancel()
        removed.onCancel(reason)
        return removed.job.copy(state = CraftJobState.CANCELLED, stopReason = reason)
    }

    fun cancelAll(reason: CraftJobStopReason) {
        active.keys.toList().forEach { cancel(it, reason) }
    }

    fun shutdown() {
        cancelAll(CraftJobStopReason.SERVER_STOPPING)
    }
}
