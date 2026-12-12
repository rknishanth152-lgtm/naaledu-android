package com.naaledu.app.data.mapper

import com.google.firebase.firestore.DocumentSnapshot
import com.naaledu.app.domain.model.Attendance
import com.naaledu.app.domain.model.AttendanceConflict
import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.domain.model.AttendanceResolution
import com.naaledu.app.domain.model.Farm
import com.naaledu.app.domain.model.Gender
import com.naaledu.app.domain.model.Group
import com.naaledu.app.domain.model.GroupColor
import com.naaledu.app.domain.model.Member
import com.naaledu.app.domain.model.MemberMark
import com.naaledu.app.domain.model.MemberRole
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.MoneyReason
import com.naaledu.app.domain.model.MoneyType
import com.naaledu.app.domain.model.PAYMENT_MODE_CASH
import com.naaledu.app.domain.model.Settlement
import com.naaledu.app.domain.model.SettlementStatus
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.model.WorkerGroupHistory
import com.naaledu.app.domain.model.WorkerWageHistory
import com.naaledu.app.domain.model.WorkerStatus
import com.naaledu.app.domain.repository.FarmInvite
import com.naaledu.app.domain.repository.FarmMembership
import java.time.DayOfWeek
import java.time.LocalDate

internal object FirestoreMappers {

    fun toFarm(doc: DocumentSnapshot): Farm? {
        if (!doc.exists()) return null
        val name = doc.getString("name") ?: return null
        val ownerUid = doc.getString("ownerUid") ?: return null
        val settleDay = runCatching { DayOfWeek.valueOf(doc.getString("settleDay") ?: "SATURDAY") }
            .getOrDefault(DayOfWeek.SATURDAY)
        val createdAt = doc.getLong("createdAtEpochMs") ?: 0L
        val lastClosed = doc.getString("lastClosedWeekEnd")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        return Farm(
            id = doc.id,
            name = name,
            ownerUid = ownerUid,
            settleDay = settleDay,
            createdAtEpochMs = createdAt,
            lastClosedWeekEnd = lastClosed,
        )
    }

    fun farmToMap(farm: Farm): Map<String, Any?> = buildMap {
        put("id", farm.id)
        put("name", farm.name)
        put("ownerUid", farm.ownerUid)
        put("settleDay", farm.settleDay.name)
        put("createdAtEpochMs", farm.createdAtEpochMs)
        if (farm.lastClosedWeekEnd != null) {
            put("lastClosedWeekEnd", farm.lastClosedWeekEnd.toString())
        }
    }

    fun toMembership(doc: DocumentSnapshot): FarmMembership? {
        if (!doc.exists()) return null
        val farmName = doc.getString("farmName") ?: return null
        val role = runCatching { MemberRole.valueOf(doc.getString("role") ?: "MEMBER") }
            .getOrDefault(MemberRole.MEMBER)
        return FarmMembership(
            farmId = doc.getString("farmId") ?: doc.id,
            farmName = farmName,
            role = role,
            joinedAtEpochMs = doc.getLong("joinedAtEpochMs") ?: 0L,
        )
    }

    fun membershipToMap(membership: FarmMembership): Map<String, Any> = mapOf(
        "farmId" to membership.farmId,
        "farmName" to membership.farmName,
        "role" to membership.role.name,
        "joinedAtEpochMs" to membership.joinedAtEpochMs,
    )

    fun toMember(doc: DocumentSnapshot, farmIdFallback: String): Member? {
        if (!doc.exists()) return null
        val displayName = doc.getString("displayName") ?: return null
        val role = runCatching { MemberRole.valueOf(doc.getString("role") ?: "MEMBER") }
            .getOrDefault(MemberRole.MEMBER)
        return Member(
            uid = doc.getString("uid") ?: doc.id,
            farmId = doc.getString("farmId") ?: farmIdFallback,
            displayName = displayName,
            role = role,
            joinedAtEpochMs = doc.getLong("joinedAtEpochMs") ?: 0L,
            lastSyncAtEpochMs = doc.getLong("lastSyncAtEpochMs"),
        )
    }

    fun memberToMap(member: Member, inviteCode: String? = null): Map<String, Any?> = buildMap {
        put("uid", member.uid)
        put("farmId", member.farmId)
        put("displayName", member.displayName)
        put("role", member.role.name)
        put("joinedAtEpochMs", member.joinedAtEpochMs)
        if (member.lastSyncAtEpochMs != null) put("lastSyncAtEpochMs", member.lastSyncAtEpochMs)
        if (inviteCode != null) put("inviteCode", inviteCode)
    }

    fun toInvite(doc: DocumentSnapshot): FarmInvite? {
        if (!doc.exists()) return null
        val farmId = doc.getString("farmId") ?: return null
        val farmName = doc.getString("farmName") ?: return null
        val createdByUid = doc.getString("createdByUid") ?: return null
        return FarmInvite(
            code = doc.getString("code") ?: doc.id,
            farmId = farmId,
            farmName = farmName,
            createdByUid = createdByUid,
            createdAtEpochMs = doc.getLong("createdAtEpochMs") ?: 0L,
            expiresAtEpochMs = doc.getLong("expiresAtEpochMs") ?: 0L,
            used = doc.getBoolean("used") ?: false,
        )
    }

    fun inviteToMap(invite: FarmInvite): Map<String, Any> = mapOf(
        "code" to invite.code,
        "farmId" to invite.farmId,
        "farmName" to invite.farmName,
        "createdByUid" to invite.createdByUid,
        "createdAtEpochMs" to invite.createdAtEpochMs,
        "expiresAtEpochMs" to invite.expiresAtEpochMs,
        "used" to invite.used,
    )

    fun toGroup(doc: DocumentSnapshot, farmIdFallback: String): Group? {
        if (!doc.exists()) return null
        val name = doc.getString("name") ?: return null
        val color = runCatching { GroupColor.valueOf(doc.getString("color") ?: "VIOLET") }
            .getOrDefault(GroupColor.VIOLET)
        return Group(
            id = doc.id,
            farmId = doc.getString("farmId") ?: farmIdFallback,
            name = name,
            color = color,
            active = doc.getBoolean("active") ?: true,
        )
    }

    fun groupToMap(group: Group): Map<String, Any> = mapOf(
        "id" to group.id,
        "farmId" to group.farmId,
        "name" to group.name,
        "color" to group.color.name,
        "active" to group.active,
    )

    fun toWorkerWageHistory(doc: DocumentSnapshot, farmIdFallback: String): WorkerWageHistory? {
        if (!doc.exists()) return null
        val workerId = doc.getString("workerId") ?: return null
        val validFrom = doc.getString("validFrom")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: return null
        return WorkerWageHistory(
            id = doc.id,
            farmId = doc.getString("farmId") ?: farmIdFallback,
            workerId = workerId,
            dailyWagePaise = doc.getLong("dailyWagePaise") ?: return null,
            validFrom = validFrom,
        )
    }

    fun workerWageHistoryToMap(wage: WorkerWageHistory): Map<String, Any> = mapOf(
        "id" to wage.id,
        "farmId" to wage.farmId,
        "workerId" to wage.workerId,
        "dailyWagePaise" to wage.dailyWagePaise,
        "validFrom" to wage.validFrom.toString(),
    )

    fun toWorker(doc: DocumentSnapshot, farmIdFallback: String): Worker? {
        if (!doc.exists()) return null
        val name = doc.getString("name") ?: return null
        val groupId = doc.getString("groupId")?.takeIf { it.isNotBlank() }
        val gender = runCatching { Gender.valueOf(doc.getString("gender") ?: "MAN") }.getOrDefault(Gender.MAN)
        val status = runCatching { WorkerStatus.valueOf(doc.getString("status") ?: "ACTIVE") }
            .getOrDefault(WorkerStatus.ACTIVE)
        return Worker(
            id = doc.id,
            farmId = doc.getString("farmId") ?: farmIdFallback,
            name = name,
            gender = gender,
            groupId = groupId,
            dailyWagePaise = doc.getLong("dailyWagePaise") ?: 0L,
            status = status,
            photoVersion = (doc.getLong("photoVersion") ?: 0L).toInt(),
            deleted = doc.getBoolean("deleted") ?: false,
            deletedAtEpochMs = doc.getLong("deletedAtEpochMs"),
        )
    }

    fun workerToMap(worker: Worker): Map<String, Any?> = buildMap {
        put("id", worker.id)
        put("farmId", worker.farmId)
        put("name", worker.name)
        put("gender", worker.gender.name)
        put("groupId", worker.groupId)
        put("dailyWagePaise", worker.dailyWagePaise)
        put("status", worker.status.name)
        put("photoVersion", worker.photoVersion)
        if (worker.deleted) {
            put("deleted", true)
            worker.deletedAtEpochMs?.let { put("deletedAtEpochMs", it) }
        }
    }

    fun toWorkerGroupHistory(doc: DocumentSnapshot): WorkerGroupHistory? {
        if (!doc.exists()) return null
        val workerId = doc.getString("workerId") ?: return null
        val groupId = doc.getString("groupId")?.takeIf { it.isNotBlank() }
        val gender = runCatching { Gender.valueOf(doc.getString("gender") ?: "MAN") }.getOrDefault(Gender.MAN)
        val validFrom = doc.getString("validFrom")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: return null
        return WorkerGroupHistory(
            workerId = workerId,
            groupId = groupId,
            gender = gender,
            validFrom = validFrom,
        )
    }

    fun workerGroupHistoryToMap(farmId: String, history: WorkerGroupHistory): Map<String, Any?> = mapOf(
        "farmId" to farmId,
        "workerId" to history.workerId,
        "groupId" to history.groupId,
        "gender" to history.gender.name,
        "validFrom" to history.validFrom.toString(),
    )

    @Suppress("UNCHECKED_CAST")
    fun toAttendance(doc: DocumentSnapshot, farmIdFallback: String): Attendance? {
        if (!doc.exists()) return null
        val workerId = doc.getString("workerId") ?: return null
        val date = doc.getString("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        val rawMarks = doc.get("marks") as? Map<String, Any?> ?: emptyMap()
        val parsedMarks = buildMap<String, MemberMark> {
            for ((uid, value) in rawMarks) {
                val entry = value as? Map<String, Any?> ?: continue
                val markStr = entry["mark"] as? String ?: continue
                val mark = runCatching { AttendanceMark.valueOf(markStr) }.getOrNull() ?: continue
                val at = (entry["atEpochMs"] as? Number)?.toLong() ?: continue
                put(uid, MemberMark(mark = mark, atEpochMs = at))
            }
        }
        val rawRes = doc.get("resolution") as? Map<String, Any?>
        val resolution = rawRes?.let { res ->
            val markStr = res["mark"] as? String
            val resolvedBy = res["resolvedByUid"] as? String
            val resolvedAt = (res["resolvedAtEpochMs"] as? Number)?.toLong()
            if (markStr != null && resolvedBy != null && resolvedAt != null) {
                runCatching { AttendanceMark.valueOf(markStr) }.getOrNull()?.let { mark ->
                    AttendanceResolution(mark = mark, resolvedByUid = resolvedBy, resolvedAtEpochMs = resolvedAt)
                }
            } else {
                null
            }
        }
        return Attendance(
            farmId = doc.getString("farmId") ?: farmIdFallback,
            workerId = workerId,
            date = date,
            marks = parsedMarks,
            resolution = resolution,
        )
    }

    fun attendanceConflictToMap(log: AttendanceConflict): Map<String, Any> = mapOf(
        "id" to log.id,
        "farmId" to log.farmId,
        "workerId" to log.workerId,
        "date" to log.date.toString(),
        "markA" to log.markA.name,
        "byA" to log.byA,
        "markB" to log.markB.name,
        "byB" to log.byB,
        "resolvedMark" to log.resolvedMark.name,
        "resolvedBy" to log.resolvedBy,
        "resolvedAtEpochMs" to log.resolvedAtEpochMs,
    )

    fun toMoneyEntry(doc: DocumentSnapshot, farmIdFallback: String): MoneyEntry? {
        if (!doc.exists()) return null
        val workerId = doc.getString("workerId") ?: return null
        val date = doc.getString("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        val type = runCatching { MoneyType.valueOf(doc.getString("type") ?: return null) }.getOrNull()
            ?: return null
        val amountPaise = doc.getLong("amountPaise") ?: return null
        val reason = doc.getString("reason")?.let { runCatching { MoneyReason.valueOf(it) }.getOrNull() }
        return MoneyEntry(
            id = doc.id,
            farmId = doc.getString("farmId") ?: farmIdFallback,
            workerId = workerId,
            date = date,
            type = type,
            amountPaise = amountPaise,
            reason = reason,
            note = doc.getString("note"),
            addedByUid = doc.getString("addedByUid") ?: "",
            addedAtEpochMs = doc.getLong("addedAtEpochMs") ?: 0L,
            deleted = doc.getBoolean("deleted") ?: false,
        )
    }

    fun moneyEntryToMap(entry: MoneyEntry): Map<String, Any?> = buildMap {
        put("id", entry.id)
        put("farmId", entry.farmId)
        put("workerId", entry.workerId)
        put("date", entry.date.toString())
        put("type", entry.type.name)
        put("amountPaise", entry.amountPaise)
        put("reason", entry.reason?.name)
        put("note", entry.note)
        put("addedByUid", entry.addedByUid)
        put("addedAtEpochMs", entry.addedAtEpochMs)
        put("deleted", entry.deleted)
    }

    fun toSettlement(doc: DocumentSnapshot, farmIdFallback: String): Settlement? {
        if (!doc.exists()) return null
        val workerId = doc.getString("workerId") ?: return null
        val weekStart = doc.getString("weekStart")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: return null
        val weekEnd = doc.getString("weekEnd")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: return null
        val status = runCatching { SettlementStatus.valueOf(doc.getString("status") ?: "NEW") }
            .getOrDefault(SettlementStatus.NEW)
        return Settlement(
            farmId = doc.getString("farmId") ?: farmIdFallback,
            workerId = workerId,
            weekStart = weekStart,
            weekEnd = weekEnd,
            wagesPaise = doc.getLong("wagesPaise") ?: 0L,
            extrasPaise = doc.getLong("extrasPaise") ?: 0L,
            cutsPaise = doc.getLong("cutsPaise") ?: 0L,
            advancesPaise = doc.getLong("advancesPaise") ?: 0L,
            carriedInPaise = doc.getLong("carriedInPaise") ?: 0L,
            adjustmentPaise = doc.getLong("adjustmentPaise") ?: 0L,
            paidAmountPaise = doc.getLong("paidAmountPaise") ?: 0L,
            carriedOutPaise = doc.getLong("carriedOutPaise") ?: 0L,
            status = status,
            paymentMode = doc.getString("paymentMode") ?: PAYMENT_MODE_CASH,
            paidByUid = doc.getString("paidByUid"),
            paidAtEpochMs = doc.getLong("paidAtEpochMs"),
        )
    }

    fun settlementToMap(settlement: Settlement): Map<String, Any?> = mapOf(
        "id" to settlement.id,
        "farmId" to settlement.farmId,
        "workerId" to settlement.workerId,
        "weekStart" to settlement.weekStart.toString(),
        "weekEnd" to settlement.weekEnd.toString(),
        "wagesPaise" to settlement.wagesPaise,
        "extrasPaise" to settlement.extrasPaise,
        "cutsPaise" to settlement.cutsPaise,
        "advancesPaise" to settlement.advancesPaise,
        "carriedInPaise" to settlement.carriedInPaise,
        "adjustmentPaise" to settlement.adjustmentPaise,
        "paidAmountPaise" to settlement.paidAmountPaise,
        "carriedOutPaise" to settlement.carriedOutPaise,
        "status" to settlement.status.name,
        "paymentMode" to PAYMENT_MODE_CASH,
        "paidByUid" to settlement.paidByUid,
        "paidAtEpochMs" to settlement.paidAtEpochMs,
    )
}
