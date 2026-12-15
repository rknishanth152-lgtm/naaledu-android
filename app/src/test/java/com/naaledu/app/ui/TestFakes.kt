package com.naaledu.app.ui

import android.net.Uri
import com.naaledu.app.data.FarmSessionSource
import com.naaledu.app.data.FarmSessionState
import com.naaledu.app.domain.engine.DuplicateMoneyDetector
import com.naaledu.app.domain.engine.MoneyEntryDraft
import com.naaledu.app.domain.engine.OwnerOnlyAction
import com.naaledu.app.domain.engine.RolePolicy
import com.naaledu.app.domain.engine.SettlementStateMachine
import com.naaledu.app.domain.model.Attendance
import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.domain.model.AttendanceResolution
import com.naaledu.app.domain.model.Farm
import com.naaledu.app.domain.model.Gender
import com.naaledu.app.domain.model.Group
import com.naaledu.app.domain.model.GroupColor
import com.naaledu.app.domain.model.Member
import com.naaledu.app.domain.model.MemberRole
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.Settlement
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.model.WorkerStatus
import com.naaledu.app.domain.repository.AttendanceRepository
import com.naaledu.app.domain.repository.FarmInvite
import com.naaledu.app.domain.repository.FarmMembership
import com.naaledu.app.domain.repository.FarmRepository
import com.naaledu.app.domain.repository.MoneyAndSettlementRepository
import com.naaledu.app.domain.repository.WorkerPhotoRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import java.io.File
import java.time.LocalDate

// In-memory fakes shared by ViewModelsTest and the Robolectric Compose UI tests.

internal class FakeSessionSource(initial: FarmSessionState) : FarmSessionSource {
    override val state = MutableStateFlow(initial)
    override suspend fun switchFarm(farmId: String) {}
    override fun refreshToday(today: LocalDate) { state.value = state.value.copy(today = today) }
    override fun clearAccessRevokedNotice() { state.value = state.value.copy(accessRevokedNotice = false) }
}

internal class FakeAttendanceRepository : AttendanceRepository {
    var lastSavedMarks: Map<String, AttendanceMark> = emptyMap()
    val savedCalls = mutableListOf<Pair<LocalDate, Map<String, AttendanceMark>>>()
    var allAttendance: List<Attendance> = emptyList()
    override fun observeAttendanceWindow(farmId: String, windowStart: LocalDate): Flow<List<Attendance>> = emptyFlow()
    override suspend fun fetchAttendanceRange(farmId: String, start: LocalDate, end: LocalDate) = Result.success(emptyList<Attendance>())
    override suspend fun fetchAllAttendance(farmId: String) = Result.success(allAttendance.filter { it.farmId == farmId })
    override suspend fun saveDailyMarks(farmId: String, date: LocalDate, uid: String, marksByWorker: Map<String, AttendanceMark>, nowEpochMs: Long): Result<Unit> {
        lastSavedMarks = marksByWorker
        savedCalls += date to marksByWorker
        return Result.success(Unit)
    }
    override suspend fun resolveConflict(farmId: String, attendance: Attendance, keepMark: AttendanceMark, resolverUid: String, otherUid: String, nowEpochMs: Long) =
        Result.success(AttendanceResolution(keepMark, resolverUid, nowEpochMs))
}

internal class FakeMoneyAndSettlementRepository : MoneyAndSettlementRepository {
    val addedEntries = mutableListOf<MoneyEntry>()
    val softDeletedIds = mutableListOf<String>()
    val paidSettlements = mutableListOf<Settlement>()
    var allMoney: List<MoneyEntry> = emptyList()
    var allSettlements: List<Settlement> = emptyList()

    override fun observeMoneyWindow(farmId: String, windowStart: LocalDate): Flow<List<MoneyEntry>> = emptyFlow()
    override fun observeSettlementsWindow(farmId: String, windowStart: LocalDate): Flow<List<Settlement>> = emptyFlow()
    override suspend fun fetchMoneyRange(farmId: String, start: LocalDate, end: LocalDate) = Result.success(emptyList<MoneyEntry>())
    override suspend fun fetchSettlementsRange(farmId: String, start: LocalDate, end: LocalDate) = Result.success(emptyList<Settlement>())
    override suspend fun fetchAllMoneyEntries(farmId: String) = Result.success(allMoney.filter { it.farmId == farmId })
    override suspend fun fetchAllSettlements(farmId: String) = Result.success(allSettlements.filter { it.farmId == farmId })
    override suspend fun fetchWorkerMoneyHistory(farmId: String, workerId: String, limit: Long) = Result.success(emptyList<MoneyEntry>())
    override suspend fun addMoneyEntry(entry: MoneyEntry): Result<MoneyEntry> {
        val saved = entry.copy(id = "saved-${addedEntries.size + 1}")
        addedEntries += saved
        return Result.success(saved)
    }
    override suspend fun softDeleteMoneyEntry(farmId: String, entryId: String): Result<Unit> {
        softDeletedIds += entryId
        return Result.success(Unit)
    }
    override fun findPossibleDuplicate(draft: MoneyEntryDraft, cached: List<MoneyEntry>): MoneyEntry? =
        DuplicateMoneyDetector.findPossibleDuplicate(draft, cached)
    override suspend fun markAsPaid(farmId: String, settlement: Settlement, hasOpenConflict: Boolean, existingCached: Settlement?): Result<Settlement> = runCatching {
        val validated = SettlementStateMachine.markPaid(existingCached, settlement, hasOpenConflict)
        paidSettlements += validated
        validated
    }
    override suspend fun unmarkPaid(farmId: String, settlement: Settlement, actorRole: MemberRole): Result<Settlement> = runCatching {
        SettlementStateMachine.unmarkPaid(settlement, actorRole)
    }
}

internal class FakeFarmRepository : FarmRepository {
    override fun observeMemberships(uid: String) = emptyFlow<List<FarmMembership>>()
    override fun observeFarm(farmId: String) = emptyFlow<Farm?>()
    override fun observeMembers(farmId: String) = emptyFlow<List<Member>>()
    override fun observeGroups(farmId: String) = emptyFlow<List<Group>>()
    override fun observeWorkers(farmId: String) = emptyFlow<List<Worker>>()
    override fun observeWorkerGroupHistory(farmId: String) = emptyFlow<List<com.naaledu.app.domain.model.WorkerGroupHistory>>()
    override fun observeWorkerWageHistory(farmId: String) = emptyFlow<List<com.naaledu.app.domain.model.WorkerWageHistory>>()
    override suspend fun createFarm(farmName: String, ownerDisplayName: String, ownerUid: String) = Result.failure<Farm>(UnsupportedOperationException())
    override suspend fun createInvite(farmId: String, farmName: String, createdByUid: String) = Result.failure<FarmInvite>(UnsupportedOperationException())
    override suspend fun redeemInvite(code: String, memberDisplayName: String, memberUid: String) = Result.failure<FarmMembership>(UnsupportedOperationException())
    override suspend fun removeMember(farmId: String, targetUid: String, actorRole: MemberRole) = Result.success(Unit)
    override suspend fun touchLastSync(farmId: String, uid: String) {}
    override suspend fun setLastClosedWeekEnd(farmId: String, closedEnd: LocalDate) = Result.success(Unit)
    override suspend fun addGroup(farmId: String, name: String, color: GroupColor, actorRole: MemberRole) = runCatching {
        val group = Group("g-new-${addedGroups.size}", farmId, name, color, active = true)
        addedGroups += group
        group
    }
    override suspend fun updateGroup(farmId: String, groupId: String, name: String, color: GroupColor, actorRole: MemberRole) = runCatching {
        updatedGroups += Triple(groupId, name, color)
        Unit
    }
    val addedWorkers = mutableListOf<Worker>()
    val addedGroups = mutableListOf<Group>()
    val updatedGroups = mutableListOf<Triple<String, String, GroupColor>>()
    val wageEdits = mutableListOf<Triple<String, Long, LocalDate>>()
    val deletedGroups = mutableListOf<Pair<String, List<String>>>()
    val assignedToGroups = mutableListOf<Pair<String, List<String>>>()
    val removedFromGroupWorkerIds = mutableListOf<String>()
    val deletedWorkerOutcomes = mutableListOf<Pair<String, com.naaledu.app.domain.repository.WorkerDeleteOutcome>>()
    var workersWithHistoryIds: Set<String> = emptySet()

    override suspend fun deleteGroup(farmId: String, groupId: String, workerIdsInGroup: List<String>, actorRole: MemberRole) = runCatching {
        RolePolicy.requireAllowed(actorRole, OwnerOnlyAction.DELETE_GROUP)
        deletedGroups += groupId to workerIdsInGroup
        Unit
    }

    override suspend fun addWorker(farmId: String, name: String, gender: Gender, groupId: String?, dailyWagePaise: Long, validFrom: LocalDate) =
        runCatching {
            require(dailyWagePaise > 0)
            Worker("w-new-${addedWorkers.size}", farmId, name, gender, groupId, dailyWagePaise).also { addedWorkers += it }
        }
    override suspend fun updateWorker(farmId: String, worker: Worker, newName: String, newGender: Gender, newGroupId: String?, changeValidFrom: LocalDate) =
        Result.success(Unit)
    override suspend fun assignWorkersToGroup(farmId: String, groupId: String, workerIds: List<String>) = runCatching {
        assignedToGroups += groupId to workerIds
        Unit
    }
    override suspend fun removeWorkerFromGroup(farmId: String, workerId: String) = runCatching {
        removedFromGroupWorkerIds += workerId
        Unit
    }
    override suspend fun setWorkerDailyWage(
        farmId: String,
        workerId: String,
        dailyWagePaise: Long,
        validFrom: LocalDate,
        actorRole: MemberRole,
        preserveBaselinePaise: Long?,
    ) = runCatching {
        require(dailyWagePaise in 1L..10_000_000L)
        wageEdits += Triple(workerId, dailyWagePaise, validFrom)
        Unit
    }
    override suspend fun setWorkerStatus(farmId: String, workerId: String, status: WorkerStatus) = Result.success(Unit)

    override suspend fun hasWorkerHistory(farmId: String, workerId: String): Result<Boolean> =
        Result.success(workerId in workersWithHistoryIds)

    override suspend fun deleteWorker(farmId: String, workerId: String): Result<com.naaledu.app.domain.repository.WorkerDeleteOutcome> = runCatching {
        val outcome = if (workerId in workersWithHistoryIds) {
            com.naaledu.app.domain.repository.WorkerDeleteOutcome.SOFT_DELETED
        } else {
            com.naaledu.app.domain.repository.WorkerDeleteOutcome.HARD_DELETED
        }
        deletedWorkerOutcomes += workerId to outcome
        outcome
    }
}

internal class FakeWorkerPhotoRepository : WorkerPhotoRepository {
    override val cachedPhotos: StateFlow<Map<String, File>> = MutableStateFlow(emptyMap())
    override fun getLocalPhotoFile(workerId: String, photoVersion: Int): File? = null
    override suspend fun compressPhoto(uri: Uri) = Result.success(ByteArray(100))
    override suspend fun uploadWorkerPhoto(farmId: String, workerId: String, currentPhotoVersion: Int, webpBytes: ByteArray) = Result.success(currentPhotoVersion + 1)
    override suspend fun syncWorkerPhotos(farmId: String, workers: List<Worker>) {}
    override fun createTempCameraUri(): Uri = Uri.EMPTY
}
