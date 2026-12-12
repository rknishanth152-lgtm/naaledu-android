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
    private val wageHistory: List<WorkerWageHistory>,
) {
    fun dayWagePaise(worker: Worker, date: LocalDate): Long? {
        val wage = wageHistory
            .filter { it.workerId == worker.id && !it.validFrom.isAfter(date) }
            .maxWithOrNull(compareBy<WorkerWageHistory>({ it.validFrom }, { it.id }))
            ?.dailyWagePaise
            ?: worker.dailyWagePaise
        return wage.takeIf { it > 0L }
    }
}
