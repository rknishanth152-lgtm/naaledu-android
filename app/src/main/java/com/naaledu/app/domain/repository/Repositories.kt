package com.naaledu.app.domain.repository

import android.content.Context
import android.net.Uri
import com.naaledu.app.domain.engine.MoneyEntryDraft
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
import com.naaledu.app.domain.model.WorkerGroupHistory
import com.naaledu.app.domain.model.WorkerStatus
import com.naaledu.app.domain.model.WorkerWageHistory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.time.LocalDate

data class AuthUser(
    val uid: String,
    val displayName: String,
    val email: String?,
)

class AuthCancelledException : Exception("Sign-in cancelled")
class NoGoogleAccountException : Exception("No Google account available")
class InvalidInviteCodeException : Exception("Invite code is invalid")
class ExpiredInviteCodeException : Exception("Invite code has expired")
class OfflineJoinRequiredException : Exception("Internet is required to join a farm")
class PhotoTooLargeException : Exception("Compressed photo exceeds 64 KB cap")

data class FarmMembership(
    val farmId: String,
    val farmName: String,
    val role: MemberRole,
    val joinedAtEpochMs: Long,
)

data class FarmInvite(
    val code: String,
    val farmId: String,
    val farmName: String,
    val createdByUid: String,
    val createdAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val used: Boolean = false,
)

sealed interface SyncStatus {
    data class Synced(
        val otherMemberNames: List<String>,
        val lastSyncedAtEpochMs: Long?,
    ) : SyncStatus

    data object Pending : SyncStatus
}

interface AuthRepository {
    val currentUser: StateFlow<AuthUser?>
    suspend fun signInWithGoogle(activityContext: Context): Result<AuthUser>
    suspend fun signOut()
}

interface FarmRepository {
    fun observeMemberships(uid: String): Flow<List<FarmMembership>>
    fun observeFarm(farmId: String): Flow<Farm?>
    fun observeMembers(farmId: String): Flow<List<Member>>
    fun observeGroups(farmId: String): Flow<List<Group>>
    fun observeWorkers(farmId: String): Flow<List<Worker>>
    fun observeWorkerGroupHistory(farmId: String): Flow<List<WorkerGroupHistory>>
    fun observeWorkerWageHistory(farmId: String): Flow<List<WorkerWageHistory>>

    suspend fun createFarm(farmName: String, ownerDisplayName: String, ownerUid: String): Result<Farm>
    suspend fun createInvite(farmId: String, farmName: String, createdByUid: String): Result<FarmInvite>
    suspend fun redeemInvite(code: String, memberDisplayName: String, memberUid: String): Result<FarmMembership>
    suspend fun removeMember(farmId: String, targetUid: String, actorRole: MemberRole): Result<Unit>
    suspend fun touchLastSync(farmId: String, uid: String)
    suspend fun setLastClosedWeekEnd(farmId: String, closedEnd: LocalDate): Result<Unit>

    suspend fun addGroup(
        farmId: String,
        name: String,
        color: GroupColor,
        actorRole: MemberRole,
    ): Result<Group>

    suspend fun updateGroup(
        farmId: String,
        groupId: String,
        name: String,
        color: GroupColor,
        actorRole: MemberRole,
    ): Result<Unit>

    suspend fun deleteGroup(
        farmId: String,
        groupId: String,
        workerIdsInGroup: List<String>,
        actorRole: MemberRole,
    ): Result<Unit>

    suspend fun addWorker(
        farmId: String,
        name: String,
        gender: Gender,
        groupId: String?,
        dailyWagePaise: Long,
        validFrom: LocalDate,
    ): Result<Worker>

    suspend fun updateWorker(
        farmId: String,
        worker: Worker,
        newName: String,
        newGender: Gender,
        newGroupId: String?,
        changeValidFrom: LocalDate,
    ): Result<Unit>

    /** Assigns one or more workers to [groupId] in a single batch (does not change wages). */
    suspend fun assignWorkersToGroup(
        farmId: String,
        groupId: String,
        workerIds: List<String>,
    ): Result<Unit>

    /** Removes a worker from their group (`groupId = null` ONLY — never deletes worker or records). */
    suspend fun removeWorkerFromGroup(
        farmId: String,
        workerId: String,
    ): Result<Unit>

    /**
     * Appends a WorkerWageHistory row from [validFrom]; never edits past rows.
     * When [preserveBaselinePaise] is supplied (e.g. legacy worker doc with no prior history rows),
     * writes a baseline history row before [validFrom] in the same batch so earlier days stay intact.
     */
    suspend fun setWorkerDailyWage(
        farmId: String,
        workerId: String,
        dailyWagePaise: Long,
        validFrom: LocalDate,
        actorRole: MemberRole,
        preserveBaselinePaise: Long? = null,
    ): Result<Unit>

    suspend fun setWorkerStatus(
        farmId: String,
        workerId: String,
        status: WorkerStatus,
    ): Result<Unit>

    /** Checks whether a worker has any attendance, money, or settlement records in Firestore. */
    suspend fun hasWorkerHistory(
        farmId: String,
        workerId: String,
    ): Result<Boolean>

    /**
     * Deletes a worker safely:
     * - If the worker has NO attendance, money, or settlement records, hard-deletes the worker
     *   plus their wage/group history and photo in one batch.
     * - If the worker HAS historical records, soft-deletes (`deleted = true`, `status = NOT_COMING`,
     *   `groupId = null`) so past Week Register, Weekly Pay, and Farm Summary totals remain intact.
     */
    suspend fun deleteWorker(
        farmId: String,
        workerId: String,
    ): Result<WorkerDeleteOutcome>
}

enum class WorkerDeleteOutcome {
    HARD_DELETED,
    SOFT_DELETED,
}

interface AttendanceRepository {
    fun observeAttendanceWindow(farmId: String, windowStart: LocalDate): Flow<List<Attendance>>
    suspend fun fetchAttendanceRange(farmId: String, start: LocalDate, end: LocalDate): Result<List<Attendance>>
    suspend fun fetchAllAttendance(farmId: String): Result<List<Attendance>>

    suspend fun saveDailyMarks(
        farmId: String,
        date: LocalDate,
        uid: String,
        marksByWorker: Map<String, AttendanceMark>,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Result<Unit>

    suspend fun resolveConflict(
        farmId: String,
        attendance: Attendance,
        keepMark: AttendanceMark,
        resolverUid: String,
        otherUid: String,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Result<AttendanceResolution>
}

interface MoneyAndSettlementRepository {
    fun observeMoneyWindow(farmId: String, windowStart: LocalDate): Flow<List<MoneyEntry>>
    fun observeSettlementsWindow(farmId: String, windowStart: LocalDate): Flow<List<Settlement>>

    suspend fun fetchMoneyRange(farmId: String, start: LocalDate, end: LocalDate): Result<List<MoneyEntry>>
    suspend fun fetchSettlementsRange(farmId: String, start: LocalDate, end: LocalDate): Result<List<Settlement>>
    suspend fun fetchAllMoneyEntries(farmId: String): Result<List<MoneyEntry>>
    suspend fun fetchAllSettlements(farmId: String): Result<List<Settlement>>
    suspend fun fetchWorkerMoneyHistory(farmId: String, workerId: String, limit: Long = 50L): Result<List<MoneyEntry>>

    suspend fun addMoneyEntry(entry: MoneyEntry): Result<MoneyEntry>
    suspend fun softDeleteMoneyEntry(farmId: String, entryId: String): Result<Unit>
    fun findPossibleDuplicate(draft: MoneyEntryDraft, cached: List<MoneyEntry>): MoneyEntry?

    suspend fun markAsPaid(
        farmId: String,
        settlement: Settlement,
        hasOpenConflict: Boolean,
        existingCached: Settlement? = null,
    ): Result<Settlement>

    suspend fun unmarkPaid(
        farmId: String,
        settlement: Settlement,
        actorRole: MemberRole,
    ): Result<Settlement>
}

interface WorkerPhotoRepository {
    val cachedPhotos: StateFlow<Map<String, File>>
    fun getLocalPhotoFile(workerId: String, photoVersion: Int): File?
    suspend fun compressPhoto(uri: Uri): Result<ByteArray>
    suspend fun uploadWorkerPhoto(
        farmId: String,
        workerId: String,
        currentPhotoVersion: Int,
        webpBytes: ByteArray,
    ): Result<Int>
    suspend fun syncWorkerPhotos(farmId: String, workers: List<Worker>)
    fun createTempCameraUri(): Uri
}
