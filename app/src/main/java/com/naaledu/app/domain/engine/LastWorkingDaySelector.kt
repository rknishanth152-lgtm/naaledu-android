package com.naaledu.app.domain.engine

import com.naaledu.app.domain.model.AttendanceMark
import java.time.LocalDate

/** The day "Same as yesterday" copies from, and the marks it will apply (shown on the button). */
data class LastWorkingDay(
    val date: LocalDate,
    /** workerId -> PRESENT/HALF, active workers only. */
    val marks: Map<String, AttendanceMark>,
)

/**
 * "Same as yesterday" copies the LAST WORKING DAY: the most recent past day within
 * [LOOKBACK_DAYS] that has at least one PRESENT/HALF mark for an active worker.
 * Empty Sundays/holidays are skipped; "Not coming" workers are excluded.
 */
object LastWorkingDaySelector {

    const val LOOKBACK_DAYS: Long = 14L

    /**
     * @param effectiveMarks date -> (workerId -> effective mark) from the local cache.
     * @param activeWorkerIds workers whose status is ACTIVE (NOT_COMING excluded).
     */
    fun select(
        today: LocalDate,
        effectiveMarks: Map<LocalDate, Map<String, AttendanceMark>>,
        activeWorkerIds: Set<String>,
    ): LastWorkingDay? {
        for (back in 1..LOOKBACK_DAYS) {
            val day = today.minusDays(back)
            val copied = effectiveMarks[day].orEmpty().filter { (workerId, mark) ->
                workerId in activeWorkerIds && mark != AttendanceMark.ABSENT
            }
            if (copied.isNotEmpty()) return LastWorkingDay(day, copied)
        }
        return null
    }
}
