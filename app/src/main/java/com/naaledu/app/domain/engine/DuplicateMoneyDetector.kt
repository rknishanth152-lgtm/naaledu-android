package com.naaledu.app.domain.engine

import com.naaledu.app.domain.model.MoneyType
import com.naaledu.app.domain.model.MoneyEntry
import java.time.LocalDate
import kotlin.math.abs

/** The entry about to be saved. */
data class MoneyEntryDraft(
    val workerId: String,
    val date: LocalDate,
    val type: MoneyType,
    val amountPaise: Long,
    val addedByUid: String,
    val addedAtEpochMs: Long,
)

/**
 * 1-hour duplicate guard: before saving, look in the local cache for an identical
 * (workerId, type, amountPaise, date) entry added by a DIFFERENT member within 1 hour
 * (<= 3,600,000 ms), ignoring soft-deleted entries. A hit shows "Is this the same?";
 * it never blocks saving.
 */
object DuplicateMoneyDetector {

    const val WINDOW_MS: Long = 3_600_000L

    fun findPossibleDuplicate(draft: MoneyEntryDraft, cached: Iterable<MoneyEntry>): MoneyEntry? =
        cached
            .filter {
                !it.deleted &&
                    it.workerId == draft.workerId &&
                    it.type == draft.type &&
                    it.amountPaise == draft.amountPaise &&
                    it.date == draft.date &&
                    it.addedByUid != draft.addedByUid &&
                    abs(draft.addedAtEpochMs - it.addedAtEpochMs) <= WINDOW_MS
            }
            .maxByOrNull { it.addedAtEpochMs }
}
