package com.naaledu.app.domain.engine

import com.naaledu.app.domain.model.GroupWage
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.model.WorkerGroupHistory
import java.time.LocalDate

/**
 * Daily-wage precedence for a date:
 *  1. `worker.specialWagePaise` if non-null;
 *  2. otherwise the worker's group + gender in force on that date (latest WorkerGroupHistory
 *     with validFrom <= date, falling back to the worker's current group/gender);
 *  3. then the latest GroupWage for that group with validFrom <= date.
 * Returns null when no wage is defined yet for that date.
 */
class WageResolver(
    private val groupWages: List<GroupWage>,
    private val groupHistory: List<WorkerGroupHistory>,
) {
    fun dayWagePaise(worker: Worker, date: LocalDate): Long? {
        worker.specialWagePaise?.let { return it }

        val assignment = groupHistory
            .filter { it.workerId == worker.id && !it.validFrom.isAfter(date) }
            .maxByOrNull { it.validFrom }
        val groupId = assignment?.groupId ?: worker.groupId
        val gender = assignment?.gender ?: worker.gender

        return groupWages
            .filter { it.groupId == groupId && !it.validFrom.isAfter(date) }
            .maxByOrNull { it.validFrom }
            ?.wageFor(gender)
    }
}
