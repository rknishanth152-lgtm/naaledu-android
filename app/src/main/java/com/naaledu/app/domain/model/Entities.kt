package com.naaledu.app.domain.model

import java.time.DayOfWeek
import java.time.LocalDate

/*
 * Pure-Kotlin domain entities. No Android or Firebase types here, so every rule
 * in domain/engine is JVM-unit-testable. ALL money is Long paise (₹1 = 100L).
 *
 * The ten persisted records: Farm, Member, Group, Worker, WorkerWageHistory,
 * WorkerGroupHistory, Attendance, AttendanceConflict, MoneyEntry, Settlement.
 */

const val PAISE_PER_RUPEE: Long = 100L

enum class MemberRole { OWNER, MEMBER }

enum class Gender { MAN, WOMAN }

enum class WorkerStatus { ACTIVE, NOT_COMING }

/** Keys of the six fixed group swatches. Hex values live only in NaaleduColors. */
enum class GroupColor { VIOLET, TEAL, ORCHID, BRONZE, UMBER, SLATE }

/** A single member's mark. Writing ABSENT is how a member explicitly clears their own mark. */
enum class AttendanceMark { PRESENT, HALF, ABSENT }

enum class MoneyType { EXTRA, CUT, ADVANCE }

enum class MoneyReason {
    OVERTIME, BONUS, TEA_FOOD,          // Extra
    CAME_LATE, LEFT_EARLY, DAMAGE,      // Cut
    FAMILY_NEED, MEDICAL,               // Advance
    OTHER,
    ;

    companion object {
        fun choicesFor(type: MoneyType): List<MoneyReason> = when (type) {
            MoneyType.EXTRA -> listOf(OVERTIME, BONUS, TEA_FOOD, OTHER)
            MoneyType.CUT -> listOf(CAME_LATE, LEFT_EARLY, DAMAGE, OTHER)
            MoneyType.ADVANCE -> listOf(FAMILY_NEED, MEDICAL, OTHER)
        }
    }
}

/** Settlement lifecycle: NEW -> PAID -> (Owner) VOIDED -> PAID. */
enum class SettlementStatus { NEW, PAID, VOIDED }

const val PAYMENT_MODE_CASH: String = "CASH"

/** 1. Farm — the data and sharing boundary. */
data class Farm(
    val id: String,
    val name: String,
    val ownerUid: String,
    val settleDay: DayOfWeek = DayOfWeek.SATURDAY,
    val createdAtEpochMs: Long,
    val lastClosedWeekEnd: LocalDate? = null,
)

/** 2. Member — one person on one farm. Language is per-device (DataStore), not stored here. */
data class Member(
    val uid: String,
    val farmId: String,
    val displayName: String,
    val role: MemberRole,
    val joinedAtEpochMs: Long,
    val lastSyncAtEpochMs: Long? = null,
)

/** 3. Group — a named, coloured set of workers (colour rings + section grouping). Holds no wage. */
data class Group(
    val id: String,
    val farmId: String,
    val name: String,
    val color: GroupColor,
    val active: Boolean = true,
)

/**
 * 4. Worker — every worker has their own daily wage. [dailyWagePaise] is the latest value;
 * dated changes live in append-only [WorkerWageHistory] so past weeks never change.
 * Current group/gender are the latest values; dated group changes live in WorkerGroupHistory.
 */
data class Worker(
    val id: String,
    val farmId: String,
    val name: String,
    val gender: Gender,
    val groupId: String? = null,
    val dailyWagePaise: Long,
    val status: WorkerStatus = WorkerStatus.ACTIVE,
    val photoVersion: Int = 0,
    val deleted: Boolean = false,
    val deletedAtEpochMs: Long? = null,
)

/** 5. WorkerWageHistory — append-only; a new row per wage change, never overwritten. */
data class WorkerWageHistory(
    val id: String,
    val farmId: String,
    val workerId: String,
    val dailyWagePaise: Long,
    val validFrom: LocalDate,
) {
    companion object {
        /** Sortable id: same-day edits order by creation time (13-digit epoch ms). */
        fun newId(workerId: String, validFrom: LocalDate, createdEpochMs: Long): String =
            "${workerId}_${validFrom}_$createdEpochMs"
    }
}

/** 6. WorkerGroupHistory — which group (and gender) applies from [validFrom]. */
data class WorkerGroupHistory(
    val workerId: String,
    val groupId: String?,
    val gender: Gender,
    val validFrom: LocalDate,
)

/** One member's mark inside an attendance doc's `marks.{uid}` map. */
data class MemberMark(
    val mark: AttendanceMark,
    val atEpochMs: Long,
)

/** Saved answer to a conflict ("Keep Appa's" / "Keep mine"). */
data class AttendanceResolution(
    val mark: AttendanceMark,
    val resolvedByUid: String,
    val resolvedAtEpochMs: Long,
)

/** 7. Attendance — doc `farms/{farmId}/attendance/{yyyy-MM-dd}_{workerId}`; no doc = absent. */
data class Attendance(
    val farmId: String,
    val workerId: String,
    val date: LocalDate,
    val marks: Map<String, MemberMark> = emptyMap(),
    val resolution: AttendanceResolution? = null,
) {
    val id: String get() = docId(date, workerId)

    companion object {
        fun docId(date: LocalDate, workerId: String): String = "${date}_$workerId"
    }
}

/** 8. AttendanceConflict — audit log entry written when a conflict is resolved. */
data class AttendanceConflict(
    val id: String,
    val farmId: String,
    val workerId: String,
    val date: LocalDate,
    val markA: AttendanceMark,
    val byA: String,
    val markB: AttendanceMark,
    val byB: String,
    val resolvedMark: AttendanceMark,
    val resolvedBy: String,
    val resolvedAtEpochMs: Long,
)

/** 9. MoneyEntry — append-only; soft-deleted entries keep `deleted = true`. */
data class MoneyEntry(
    val id: String,
    val farmId: String,
    val workerId: String,
    val date: LocalDate,
    val type: MoneyType,
    val amountPaise: Long,
    val reason: MoneyReason? = null,
    val note: String? = null,
    val addedByUid: String,
    val addedAtEpochMs: Long,
    val deleted: Boolean = false,
)

/** 10. Settlement — frozen breakdown at payment time; id `{weekStart}_{weekEnd}_{workerId}`. */
data class Settlement(
    val farmId: String,
    val workerId: String,
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val wagesPaise: Long,
    val extrasPaise: Long,
    val cutsPaise: Long,
    val advancesPaise: Long,
    val carriedInPaise: Long,
    val adjustmentPaise: Long,
    val paidAmountPaise: Long,
    val carriedOutPaise: Long,
    val status: SettlementStatus,
    val paymentMode: String = PAYMENT_MODE_CASH,
    val paidByUid: String? = null,
    val paidAtEpochMs: Long? = null,
) {
    val id: String get() = docId(weekStart, weekEnd, workerId)

    companion object {
        fun docId(weekStart: LocalDate, weekEnd: LocalDate, workerId: String): String =
            "${weekStart}_${weekEnd}_$workerId"
    }
}
