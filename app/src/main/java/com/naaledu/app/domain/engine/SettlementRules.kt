package com.naaledu.app.domain.engine

import com.naaledu.app.domain.model.MemberRole
import com.naaledu.app.domain.model.Settlement
import com.naaledu.app.domain.model.SettlementStatus
import java.time.LocalDate

class AlreadyPaidException(val paidByUid: String?) :
    IllegalStateException("Week already paid by $paidByUid")

class SettlementBlockedByConflictException :
    IllegalStateException("Resolve attendance conflicts before marking paid")

/**
 * Settlement lifecycle on the deterministic doc `{weekStart}_{weekEnd}_{workerId}`:
 * NEW -> PAID -> VOIDED -> PAID. A second PAID attempt is refused ("Already paid by Appa").
 * Any farm member who can mark a worker paid may also un-mark/void that payment if tapped by mistake.
 */
object SettlementStateMachine {

    fun markPaid(existing: Settlement?, snapshot: Settlement, hasOpenConflict: Boolean): Settlement {
        if (hasOpenConflict) throw SettlementBlockedByConflictException()
        if (existing?.status == SettlementStatus.PAID) throw AlreadyPaidException(existing.paidByUid)
        require(snapshot.status == SettlementStatus.PAID) { "Snapshot must be a PAID settlement" }
        return snapshot
    }

    fun unmarkPaid(existing: Settlement, @Suppress("UNUSED_PARAMETER") role: MemberRole): Settlement {
        check(existing.status == SettlementStatus.PAID) { "Only a PAID settlement can be un-marked" }
        return existing.copy(status = SettlementStatus.VOIDED)
    }
}

/**
 * Per-worker week locks. Paying Murugan locks only Murugan's week; other workers stay editable.
 * Mirrors `workerLocks/{workerId}` enforced in firestore.rules.
 */
object SettlementLocks {

    fun lockingSettlement(workerId: String, date: LocalDate, settlements: Iterable<Settlement>): Settlement? =
        settlements.firstOrNull {
            it.workerId == workerId &&
                it.status == SettlementStatus.PAID &&
                !date.isBefore(it.weekStart) &&
                !date.isAfter(it.weekEnd)
        }

    fun isLocked(workerId: String, date: LocalDate, settlements: Iterable<Settlement>): Boolean =
        lockingSettlement(workerId, date, settlements) != null

    fun canEdit(workerId: String, date: LocalDate, settlements: Iterable<Settlement>): Boolean =
        !isLocked(workerId, date, settlements)
}
