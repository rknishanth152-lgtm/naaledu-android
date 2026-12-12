package com.naaledu.app.data

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.naaledu.app.core.datastore.DevicePreferences
import com.naaledu.app.data.mapper.FirestoreMappers
import com.naaledu.app.domain.engine.OwnerOnlyAction
import com.naaledu.app.domain.engine.RolePolicy
import com.naaledu.app.domain.model.Farm
import com.naaledu.app.domain.model.Gender
import com.naaledu.app.domain.model.Group
import com.naaledu.app.domain.model.GroupColor
import com.naaledu.app.domain.model.Member
import com.naaledu.app.domain.model.MemberRole
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.model.WorkerGroupHistory
import com.naaledu.app.domain.model.WorkerWageHistory
import com.naaledu.app.domain.model.WorkerStatus
import com.naaledu.app.domain.repository.ExpiredInviteCodeException
import com.naaledu.app.domain.repository.FarmInvite
import com.naaledu.app.domain.repository.FarmMembership
import com.naaledu.app.domain.repository.FarmRepository
import com.naaledu.app.domain.repository.InvalidInviteCodeException
import com.naaledu.app.domain.repository.OfflineJoinRequiredException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.security.SecureRandom
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FarmRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val firestoreConfig: FirestoreConfig,
    private val devicePreferences: DevicePreferences,
    private val authRepository: com.naaledu.app.domain.repository.AuthRepository,
    private val demoSandbox: DemoSandbox,
) : FarmRepository {

    private val random = SecureRandom()

    override fun observeMemberships(uid: String): Flow<List<FarmMembership>> = callbackFlow {
        val sourceKey = "memberships:$uid"
        val registration = firestore.collection("users")
            .document(uid)
            .collection("memberships")
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                if (err != null) return@addSnapshotListener
                if (snap != null) {
                    firestoreConfig.reportSnapshotMetadata(sourceKey, snap.metadata)
                    val list = snap.documents
                        .mapNotNull(FirestoreMappers::toMembership)
                        .sortedBy { it.joinedAtEpochMs }
                    trySend(list)
                }
            }
        awaitClose {
            registration.remove()
            firestoreConfig.clearSource(sourceKey)
        }
    }

    override fun observeFarm(farmId: String): Flow<Farm?> = callbackFlow {
        val sourceKey = "farm:$farmId"
        val registration = firestore.collection("farms")
            .document(farmId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                if (err != null) {
                    trySend(null)
                    return@addSnapshotListener
                }
                if (snap != null) {
                    firestoreConfig.reportSnapshotMetadata(sourceKey, snap.metadata)
                    trySend(FirestoreMappers.toFarm(snap))
                }
            }
        awaitClose {
            registration.remove()
            firestoreConfig.clearSource(sourceKey)
        }
    }

    override fun observeMembers(farmId: String): Flow<List<Member>> = callbackFlow {
        val sourceKey = "members:$farmId"
        val registration = firestore.collection("farms")
            .document(farmId)
            .collection("members")
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                if (err != null) return@addSnapshotListener
                if (snap != null) {
                    firestoreConfig.reportSnapshotMetadata(sourceKey, snap.metadata)
                    val members = snap.documents
                        .mapNotNull { FirestoreMappers.toMember(it, farmId) }
                        .sortedWith(compareBy<Member> { it.role != MemberRole.OWNER }.thenBy { it.displayName.lowercase() })
                    firestoreConfig.updateFarmMembers(members, authRepository.currentUser.value?.uid)
                    trySend(members)
                }
            }
        awaitClose {
            registration.remove()
            firestoreConfig.clearSource(sourceKey)
        }
    }

    override fun observeGroups(farmId: String): Flow<List<Group>> = callbackFlow {
        val sourceKey = "groups:$farmId"
        val registration = firestore.collection("farms")
            .document(farmId)
            .collection("groups")
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                if (err != null) return@addSnapshotListener
                if (snap != null) {
                    firestoreConfig.reportSnapshotMetadata(sourceKey, snap.metadata)
                    val groups = snap.documents
                        .mapNotNull { FirestoreMappers.toGroup(it, farmId) }
                        .filter { it.active }
                        .sortedBy { it.name.lowercase() }
                    trySend(groups)
                }
            }
        awaitClose {
            registration.remove()
            firestoreConfig.clearSource(sourceKey)
        }
    }

    override fun observeWorkerWageHistory(farmId: String): Flow<List<WorkerWageHistory>> = callbackFlow {
        val sourceKey = "workerWageHistory:$farmId"
        val registration = firestore.collection("farms")
            .document(farmId)
            .collection("workerWageHistory")
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                if (err != null) return@addSnapshotListener
                if (snap != null) {
                    firestoreConfig.reportSnapshotMetadata(sourceKey, snap.metadata)
                    trySend(snap.documents.mapNotNull { FirestoreMappers.toWorkerWageHistory(it, farmId) })
                }
            }
        awaitClose {
            registration.remove()
            firestoreConfig.clearSource(sourceKey)
        }
    }

    override fun observeWorkers(farmId: String): Flow<List<Worker>> = callbackFlow {
        val sourceKey = "workers:$farmId"
        val registration = firestore.collection("farms")
            .document(farmId)
            .collection("workers")
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                if (err != null) return@addSnapshotListener
                if (snap != null) {
                    firestoreConfig.reportSnapshotMetadata(sourceKey, snap.metadata)
                    val workers = snap.documents
                        .mapNotNull { FirestoreMappers.toWorker(it, farmId) }
                        .sortedBy { it.name.lowercase() }
                    trySend(workers)
                }
            }
        awaitClose {
            registration.remove()
            firestoreConfig.clearSource(sourceKey)
        }
    }

    override fun observeWorkerGroupHistory(farmId: String): Flow<List<WorkerGroupHistory>> = callbackFlow {
        val sourceKey = "workerGroupHistory:$farmId"
        val registration = firestore.collection("farms")
            .document(farmId)
            .collection("workerGroupHistory")
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                if (err != null) return@addSnapshotListener
                if (snap != null) {
                    firestoreConfig.reportSnapshotMetadata(sourceKey, snap.metadata)
                    trySend(snap.documents.mapNotNull(FirestoreMappers::toWorkerGroupHistory))
                }
            }
        awaitClose {
            registration.remove()
            firestoreConfig.clearSource(sourceKey)
        }
    }

    override suspend fun createFarm(
        farmName: String,
        ownerDisplayName: String,
        ownerUid: String,
    ): Result<Farm> = runCatching {
        val cleanFarmName = farmName.trim()
        val cleanOwnerName = ownerDisplayName.trim()
        require(cleanFarmName.isNotEmpty()) { "Farm name is required" }
        require(cleanOwnerName.isNotEmpty()) { "Owner name is required" }
        if (demoSandbox.isActive.value) {
            return@runCatching demoSandbox.addDemoFarm(cleanFarmName, cleanOwnerName)
        }

        val now = System.currentTimeMillis()
        val farmRef = firestore.collection("farms").document()
        val farm = Farm(
            id = farmRef.id,
            name = cleanFarmName,
            ownerUid = ownerUid,
            settleDay = DayOfWeek.SATURDAY,
            createdAtEpochMs = now,
        )
        val ownerMember = Member(
            uid = ownerUid,
            farmId = farm.id,
            displayName = cleanOwnerName,
            role = MemberRole.OWNER,
            joinedAtEpochMs = now,
            lastSyncAtEpochMs = now,
        )
        val membership = FarmMembership(
            farmId = farm.id,
            farmName = farm.name,
            role = MemberRole.OWNER,
            joinedAtEpochMs = now,
        )

        val memberRef = farmRef.collection("members").document(ownerUid)
        val userMembershipRef = firestore.collection("users")
            .document(ownerUid)
            .collection("memberships")
            .document(farm.id)

        // Atomic farm creation batch: farm + owner member + users/{uid}/memberships/{farmId}
        val batch = firestore.batch()
        batch.set(farmRef, FirestoreMappers.farmToMap(farm))
        batch.set(memberRef, FirestoreMappers.memberToMap(ownerMember))
        batch.set(userMembershipRef, FirestoreMappers.membershipToMap(membership))
        batch.commit().awaitResult()

        devicePreferences.setActiveFarmId(farm.id)
        farm
    }

    override suspend fun createInvite(
        farmId: String,
        farmName: String,
        createdByUid: String,
    ): Result<FarmInvite> = runCatching {
        val now = System.currentTimeMillis()
        val code = (100_000 + random.nextInt(900_000)).toString()
        val invite = FarmInvite(
            code = code,
            farmId = farmId,
            farmName = farmName,
            createdByUid = createdByUid,
            createdAtEpochMs = now,
            expiresAtEpochMs = now + INVITE_TTL_MS,
            used = false,
        )
        if (demoSandbox.isActive.value) return@runCatching invite
        firestore.collection("invites")
            .document(code)
            .set(FirestoreMappers.inviteToMap(invite))
            .awaitResult()
        invite
    }

    override suspend fun redeemInvite(
        code: String,
        memberDisplayName: String,
        memberUid: String,
    ): Result<FarmMembership> = runCatching {
        if (!firestoreConfig.isOnline()) throw OfflineJoinRequiredException()
        val parsedCode = InviteQrHelper.parseInviteCode(code) ?: throw InvalidInviteCodeException()
        val cleanName = memberDisplayName.trim()
        require(cleanName.isNotEmpty()) { "Display name is required" }

        val inviteRef = firestore.collection("invites").document(parsedCode)
        val snap = inviteRef.get(Source.SERVER).awaitResult()
        val invite = FirestoreMappers.toInvite(snap) ?: throw InvalidInviteCodeException()
        val now = System.currentTimeMillis()
        if (invite.used) throw InvalidInviteCodeException()
        if (invite.expiresAtEpochMs <= now) throw ExpiredInviteCodeException()

        val member = Member(
            uid = memberUid,
            farmId = invite.farmId,
            displayName = cleanName,
            role = MemberRole.MEMBER, // Strictly MEMBER role on invite redemption
            joinedAtEpochMs = now,
            lastSyncAtEpochMs = now,
        )
        val membership = FarmMembership(
            farmId = invite.farmId,
            farmName = invite.farmName,
            role = MemberRole.MEMBER,
            joinedAtEpochMs = now,
        )

        val memberRef = firestore.collection("farms")
            .document(invite.farmId)
            .collection("members")
            .document(memberUid)
        val userMembershipRef = firestore.collection("users")
            .document(memberUid)
            .collection("memberships")
            .document(invite.farmId)

        // Atomic invite redemption batch
        val batch = firestore.batch()
        batch.set(memberRef, FirestoreMappers.memberToMap(member, inviteCode = parsedCode))
        batch.set(userMembershipRef, FirestoreMappers.membershipToMap(membership))
        batch.update(
            inviteRef,
            mapOf(
                "used" to true,
                "usedByUid" to memberUid,
                "usedAtEpochMs" to now,
            ),
        )
        batch.commit().awaitResult()

        devicePreferences.setActiveFarmId(invite.farmId)
        membership
    }

    override suspend fun removeMember(
        farmId: String,
        targetUid: String,
        actorRole: MemberRole,
    ): Result<Unit> = runCatching {
        RolePolicy.requireAllowed(actorRole, OwnerOnlyAction.REMOVE_MEMBER)
        if (demoSandbox.isActive.value) {
            demoSandbox.updateState { c -> c.copy(members = c.members.filterNot { it.uid == targetUid }) }
            return@runCatching
        }
        val memberRef = firestore.collection("farms")
            .document(farmId)
            .collection("members")
            .document(targetUid)
        val membershipRef = firestore.collection("users")
            .document(targetUid)
            .collection("memberships")
            .document(farmId)

        val batch = firestore.batch()
        batch.delete(memberRef)
        batch.delete(membershipRef)
        batch.commit().awaitResult()
    }

    override suspend fun touchLastSync(farmId: String, uid: String) {
        runCatching {
            firestore.collection("farms")
                .document(farmId)
                .collection("members")
                .document(uid)
                .update("lastSyncAtEpochMs", System.currentTimeMillis())
                .awaitResult()
        }
    }

    override suspend fun setLastClosedWeekEnd(farmId: String, closedEnd: LocalDate): Result<Unit> =
        runCatching {
            if (demoSandbox.isActive.value) {
                demoSandbox.updateState { c -> c.copy(farm = c.farm?.copy(lastClosedWeekEnd = closedEnd)) }
                return@runCatching
            }
            firestore.collection("farms")
                .document(farmId)
                .update("lastClosedWeekEnd", closedEnd.toString())
                .awaitResult()
        }

    override suspend fun addGroup(
        farmId: String,
        name: String,
        color: GroupColor,
        actorRole: MemberRole,
    ): Result<Group> = runCatching {
        RolePolicy.requireAllowed(actorRole, OwnerOnlyAction.EDIT_GROUP)
        val cleanName = name.trim().take(60)
        require(cleanName.isNotEmpty()) { "Group name required" }

        if (demoSandbox.isActive.value) {
            val group = Group("demo-grp-${System.nanoTime()}", farmId, cleanName, color, active = true)
            demoSandbox.updateState { c -> c.copy(groups = (c.groups + group).sortedBy { it.name.lowercase() }) }
            return@runCatching group
        }

        val groupRef = firestore.collection("farms").document(farmId).collection("groups").document()
        val group = Group(id = groupRef.id, farmId = farmId, name = cleanName, color = color, active = true)
        groupRef.set(FirestoreMappers.groupToMap(group)).awaitResult()
        group
    }

    override suspend fun updateGroup(
        farmId: String,
        groupId: String,
        name: String,
        color: GroupColor,
        actorRole: MemberRole,
    ): Result<Unit> = runCatching {
        RolePolicy.requireAllowed(actorRole, OwnerOnlyAction.EDIT_GROUP)
        val cleanName = name.trim().take(60)
        require(cleanName.isNotEmpty()) { "Group name required" }

        if (demoSandbox.isActive.value) {
            demoSandbox.updateState { c ->
                c.copy(groups = c.groups.map { if (it.id == groupId) it.copy(name = cleanName, color = color) else it })
            }
            return@runCatching
        }

        firestore.collection("farms").document(farmId).collection("groups").document(groupId)
            .update(mapOf("name" to cleanName, "color" to color.name))
            .awaitResult()
    }

    override suspend fun deleteGroup(
        farmId: String,
        groupId: String,
        workerIdsInGroup: List<String>,
        actorRole: MemberRole,
    ): Result<Unit> = runCatching {
        RolePolicy.requireAllowed(actorRole, OwnerOnlyAction.DELETE_GROUP)
        if (demoSandbox.isActive.value) {
            val idSet = workerIdsInGroup.toSet()
            demoSandbox.updateState { c ->
                c.copy(
                    groups = c.groups.filterNot { it.id == groupId },
                    workers = c.workers.map { w ->
                        if (w.groupId == groupId || w.id in idSet) w.copy(groupId = null) else w
                    },
                )
            }
            return@runCatching
        }
        val farmRef = firestore.collection("farms").document(farmId)
        val groupRef = farmRef.collection("groups").document(groupId)
        val distinctIds = workerIdsInGroup.distinct()
        if (distinctIds.isEmpty()) {
            groupRef.update("active", false).awaitResult()
        } else {
            val chunks = distinctIds.chunked(400)
            chunks.forEachIndexed { idx, chunk ->
                val batch = firestore.batch()
                if (idx == 0) {
                    batch.update(groupRef, "active", false)
                }
                chunk.forEach { workerId ->
                    batch.update(farmRef.collection("workers").document(workerId), "groupId", null)
                }
                batch.commit().awaitResult()
            }
        }
    }

    override suspend fun addWorker(
        farmId: String,
        name: String,
        gender: Gender,
        groupId: String?,
        dailyWagePaise: Long,
        validFrom: LocalDate,
    ): Result<Worker> = runCatching {
        val cleanName = name.trim().take(80)
        require(cleanName.isNotEmpty()) { "Worker name required" }
        require(dailyWagePaise in 1L..10_000_000L) { "Daily wage must be between ₹0.01 and ₹1,00,000" }
        val normalizedGroupId = groupId?.trim()?.takeIf { it.isNotEmpty() }?.take(128)
        val nowMs = System.currentTimeMillis()

        if (demoSandbox.isActive.value) {
            val worker = Worker("demo-w-${System.nanoTime()}", farmId, cleanName, gender, normalizedGroupId, dailyWagePaise)
            val wage = WorkerWageHistory(
                WorkerWageHistory.newId(worker.id, validFrom, nowMs), farmId, worker.id, dailyWagePaise, validFrom,
            )
            demoSandbox.updateState { c ->
                c.copy(
                    workers = c.workers + worker,
                    workerGroupHistory = if (normalizedGroupId != null) {
                        c.workerGroupHistory + WorkerGroupHistory(worker.id, normalizedGroupId, gender, validFrom)
                    } else {
                        c.workerGroupHistory
                    },
                    workerWageHistory = c.workerWageHistory + wage,
                )
            }
            return@runCatching worker
        }

        val farmRef = firestore.collection("farms").document(farmId)
        val workerRef = farmRef.collection("workers").document()

        val worker = Worker(
            id = workerRef.id,
            farmId = farmId,
            name = cleanName,
            gender = gender,
            groupId = normalizedGroupId,
            dailyWagePaise = dailyWagePaise,
            status = WorkerStatus.ACTIVE,
            photoVersion = 0,
        )

        // Initial wage row is written with the worker so past weeks stay fixed after later edits.
        val wage = WorkerWageHistory(
            id = WorkerWageHistory.newId(worker.id, validFrom, nowMs),
            farmId = farmId,
            workerId = worker.id,
            dailyWagePaise = dailyWagePaise,
            validFrom = validFrom,
        )
        val wageRef = farmRef.collection("workerWageHistory").document(wage.id)

        val batch = firestore.batch()
        batch.set(workerRef, FirestoreMappers.workerToMap(worker))
        // Only write a workerGroupHistory entry when the worker is actually assigned to a group.
        if (normalizedGroupId != null) {
            val historyRef = farmRef.collection("workerGroupHistory").document()
            val history = WorkerGroupHistory(
                workerId = worker.id,
                groupId = normalizedGroupId,
                gender = gender,
                validFrom = validFrom,
            )
            batch.set(historyRef, FirestoreMappers.workerGroupHistoryToMap(farmId, history))
        }
        batch.set(wageRef, FirestoreMappers.workerWageHistoryToMap(wage))
        batch.commit().awaitResult()
        worker
    }

    override suspend fun updateWorker(
        farmId: String,
        worker: Worker,
        newName: String,
        newGender: Gender,
        newGroupId: String?,
        changeValidFrom: LocalDate,
    ): Result<Unit> = runCatching {
        val cleanName = newName.trim().take(80)
        require(cleanName.isNotEmpty()) { "Worker name required" }
        val normalizedGroupId = newGroupId?.trim()?.takeIf { it.isNotEmpty() }?.take(128)

        if (demoSandbox.isActive.value) {
            demoSandbox.updateState { c ->
                val updatedWorkers = c.workers.map {
                    if (it.id == worker.id) it.copy(name = cleanName, gender = newGender, groupId = normalizedGroupId) else it
                }
                val updatedHistory = if ((normalizedGroupId != worker.groupId || newGender != worker.gender) && normalizedGroupId != null) {
                    c.workerGroupHistory + WorkerGroupHistory(worker.id, normalizedGroupId, newGender, changeValidFrom)
                } else {
                    c.workerGroupHistory
                }
                c.copy(workers = updatedWorkers, workerGroupHistory = updatedHistory)
            }
            return@runCatching
        }

        val farmRef = firestore.collection("farms").document(farmId)
        val workerRef = farmRef.collection("workers").document(worker.id)
        val batch = firestore.batch()
        batch.update(
            workerRef,
            mapOf(
                "name" to cleanName,
                "gender" to newGender.name,
                "groupId" to normalizedGroupId,
            ),
        )
        if ((normalizedGroupId != worker.groupId || newGender != worker.gender) && normalizedGroupId != null) {
            val historyRef = farmRef.collection("workerGroupHistory").document()
            val history = WorkerGroupHistory(
                workerId = worker.id,
                groupId = normalizedGroupId,
                gender = newGender,
                validFrom = changeValidFrom,
            )
            batch.set(historyRef, FirestoreMappers.workerGroupHistoryToMap(farmId, history))
        }
        batch.commit().awaitResult()
    }

    override suspend fun assignWorkersToGroup(
        farmId: String,
        groupId: String,
        workerIds: List<String>,
    ): Result<Unit> = runCatching {
        val cleanGroupId = groupId.trim()
        require(cleanGroupId.isNotEmpty()) { "Group id required" }
        val distinctIds = workerIds.distinct()
        if (distinctIds.isEmpty()) return@runCatching

        if (demoSandbox.isActive.value) {
            val idSet = distinctIds.toSet()
            demoSandbox.updateState { c ->
                c.copy(
                    workers = c.workers.map { w ->
                        if (w.id in idSet) w.copy(groupId = cleanGroupId) else w
                    },
                )
            }
            return@runCatching
        }

        val workersCol = firestore.collection("farms").document(farmId).collection("workers")
        distinctIds.chunked(400).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { workerId ->
                batch.update(workersCol.document(workerId), "groupId", cleanGroupId)
            }
            batch.commit().awaitResult()
        }
    }

    override suspend fun removeWorkerFromGroup(
        farmId: String,
        workerId: String,
    ): Result<Unit> = runCatching {
        if (demoSandbox.isActive.value) {
            demoSandbox.updateState { c ->
                c.copy(
                    workers = c.workers.map { w ->
                        if (w.id == workerId) w.copy(groupId = null) else w
                    },
                )
            }
            return@runCatching
        }

        // Only clears groupId; never deletes the worker, attendance, money entries, or wage history.
        firestore.collection("farms")
            .document(farmId)
            .collection("workers")
            .document(workerId)
            .update("groupId", null)
            .awaitResult()
    }

    override suspend fun setWorkerDailyWage(
        farmId: String,
        workerId: String,
        dailyWagePaise: Long,
        validFrom: LocalDate,
        actorRole: MemberRole,
    ): Result<Unit> = runCatching {
        RolePolicy.requireAllowed(actorRole, OwnerOnlyAction.EDIT_WORKER_WAGE)
        require(dailyWagePaise in 1L..10_000_000L) { "Daily wage must be between ₹0.01 and ₹1,00,000" }
        val wage = WorkerWageHistory(
            id = WorkerWageHistory.newId(workerId, validFrom, System.currentTimeMillis()),
            farmId = farmId,
            workerId = workerId,
            dailyWagePaise = dailyWagePaise,
            validFrom = validFrom,
        )
        if (demoSandbox.isActive.value) {
            demoSandbox.updateState { c ->
                c.copy(
                    workers = c.workers.map { if (it.id == workerId) it.copy(dailyWagePaise = dailyWagePaise) else it },
                    workerWageHistory = c.workerWageHistory + wage,
                )
            }
            return@runCatching
        }
        // Append-only: a new history row from validFrom; earlier rows (and past weeks) never change.
        val farmRef = firestore.collection("farms").document(farmId)
        val batch = firestore.batch()
        batch.update(farmRef.collection("workers").document(workerId), "dailyWagePaise", dailyWagePaise)
        batch.set(farmRef.collection("workerWageHistory").document(wage.id), FirestoreMappers.workerWageHistoryToMap(wage))
        batch.commit().awaitResult()
    }

    override suspend fun setWorkerStatus(
        farmId: String,
        workerId: String,
        status: WorkerStatus,
    ): Result<Unit> = runCatching {
        if (demoSandbox.isActive.value) {
            demoSandbox.updateState { c ->
                c.copy(workers = c.workers.map { if (it.id == workerId) it.copy(status = status) else it })
            }
            return@runCatching
        }
        firestore.collection("farms")
            .document(farmId)
            .collection("workers")
            .document(workerId)
            .update("status", status.name)
            .awaitResult()
    }

    companion object {
        const val INVITE_TTL_MS: Long = 24L * 60L * 60L * 1000L
    }
}
