package com.naaledu.app.domain.engine

import com.naaledu.app.domain.model.Attendance
import com.naaledu.app.domain.model.AttendanceConflict
import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.domain.model.AttendanceResolution
import com.naaledu.app.domain.model.MemberMark

/** What the UI and pay engine see for one worker on one day. */
data class AttendanceState(
    /** Mark used for pay. While conflicted this is the newest live mark (provisional). */
    val effectiveMark: AttendanceMark,
    val hasConflict: Boolean,
    /** Live (post-resolution) marks per member uid; >1 distinct value means conflict. */
    val liveMarks: Map<String, MemberMark>,
)

/**
 * Non-destructive attendance sync: each member writes only `marks.{uid}`.
 *
 * Rules:
 *  - Marks with `atEpochMs <= resolution.resolvedAtEpochMs` are superseded by the resolution.
 *  - The remaining "live" marks decide: none -> resolution mark (or ABSENT when unresolved);
 *    all equal -> that mark; disagreement -> conflict (never silently pick a winner).
 *  - Any conflict in a worker's week blocks "Mark as paid".
 */
object ConflictResolver {

    fun evaluate(attendance: Attendance): AttendanceState {
        val resolution = attendance.resolution
        val live = if (resolution == null) {
            attendance.marks
        } else {
            attendance.marks.filterValues { it.atEpochMs > resolution.resolvedAtEpochMs }
        }

        val distinct = live.values.map { it.mark }.toSet()
        return when {
            live.isEmpty() -> AttendanceState(
                effectiveMark = resolution?.mark ?: AttendanceMark.ABSENT,
                hasConflict = false,
                liveMarks = live,
            )
            distinct.size == 1 -> AttendanceState(
                effectiveMark = distinct.single(),
                hasConflict = false,
                liveMarks = live,
            )
            else -> AttendanceState(
                effectiveMark = live.values.maxBy { it.atEpochMs }.mark,
                hasConflict = true,
                liveMarks = live,
            )
        }
    }

    /** True when any day of this worker's week is in conflict: Weekly Pay must refuse "Mark as paid". */
    fun blocksSettlement(weekAttendance: Iterable<Attendance>): Boolean =
        weekAttendance.any { evaluate(it).hasConflict }

    /**
     * Builds the resolution to merge into the attendance doc plus the audit-log record
     * for `attendanceConflicts`. [otherUid] is the member whose differing mark is shown on the card.
     */
    fun resolve(
        attendance: Attendance,
        keepMark: AttendanceMark,
        resolverUid: String,
        otherUid: String,
        nowEpochMs: Long,
        conflictLogId: String,
    ): Pair<AttendanceResolution, AttendanceConflict> {
        val state = evaluate(attendance)
        require(state.hasConflict) { "Attendance ${attendance.id} has no open conflict" }
        val mine = state.liveMarks[resolverUid]
        val theirs = state.liveMarks[otherUid]
        requireNotNull(theirs) { "Member $otherUid has no live mark on ${attendance.id}" }

        val resolution = AttendanceResolution(
            mark = keepMark,
            resolvedByUid = resolverUid,
            resolvedAtEpochMs = nowEpochMs,
        )
        val log = AttendanceConflict(
            id = conflictLogId,
            farmId = attendance.farmId,
            workerId = attendance.workerId,
            date = attendance.date,
            markA = theirs.mark,
            byA = otherUid,
            markB = mine?.mark ?: AttendanceMark.ABSENT,
            byB = resolverUid,
            resolvedMark = keepMark,
            resolvedBy = resolverUid,
            resolvedAtEpochMs = nowEpochMs,
        )
        return resolution to log
    }

    fun applyResolution(attendance: Attendance, resolution: AttendanceResolution): Attendance =
        attendance.copy(resolution = resolution)

    /** Client-side equivalent of `set({marks: {uid: ...}}, SetOptions.merge())`. */
    fun withMemberMark(attendance: Attendance, uid: String, mark: AttendanceMark, atEpochMs: Long): Attendance =
        attendance.copy(marks = attendance.marks + (uid to MemberMark(mark, atEpochMs)))
}
