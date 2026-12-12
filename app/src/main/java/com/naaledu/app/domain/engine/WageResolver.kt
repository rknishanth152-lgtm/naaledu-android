package com.naaledu.app.domain.engine

import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.model.WorkerWageHistory
import java.time.LocalDate

/**
 * Per-worker daily wage for a date: the latest [WorkerWageHistory] row for that worker with
 * validFrom <= date, falling back to `worker.dailyWagePaise`. Because history is append-only,
 * editing a worker's wage from a later date never changes earlier weeks.
 * Two rows with the same validFrom (edited twice on one day): the larger id wins — ids are
 * `{workerId}_{validFrom}_{createdEpochMs}` (see [WorkerWageHistory.newId]), so the latest edit wins.
 * Returns null when no positive wage is defined for that date.
 */
class WageResolver(
    wageHistory: List<WorkerWageHistory>,
) {
    // Pre-indexed by workerId and sorted newest-first so 120 workers x 180 days resolves in O(1) lookup.
    private val historyByWorker: Map<String, List<WorkerWageHistory>> = wageHistory
        .groupBy { it.workerId }
        .mapValues { (_, list) ->
            list.sortedWith(compareByDescending<WorkerWageHistory> { it.validFrom }.thenByDescending { it.id })
        }

    fun dayWagePaise(worker: Worker, date: LocalDate): Long? {
        val wage = historyByWorker[worker.id]
            ?.firstOrNull { !it.validFrom.isAfter(date) }
            ?.dailyWagePaise
            ?: worker.dailyWagePaise
        return wage.takeIf { it > 0L }
    }

    /** Append-only wage history for a single worker, newest-first. */
    fun historyForWorker(workerId: String): List<WorkerWageHistory> =
        historyByWorker[workerId].orEmpty()
}
