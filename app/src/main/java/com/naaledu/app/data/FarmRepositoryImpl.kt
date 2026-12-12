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
import com.naaledu.app.domain.model.GroupWage
import com.naaledu.app.domain.model.Member
import com.naaledu.app.domain.model.MemberRole
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.model.WorkerGroupHistory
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

    override fun observeGroupWages(farmId: String): Flow<List<GroupWage>> = callbackFlow {
        val sourceKey = "groupWages:$farmId"
        val registration = firestore.collection("farms")
            .document(farmId)
            .collection("groupWages")
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                if (err != null) return@addSnapshotListener
                if (snap != null) {
                    firestoreConfig.reportSnapshotMetadata(sourceKey, snap.metadata)
                    trySend(snap.documents.mapNotNull(FirestoreMappers::toGroupWage))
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
        menWagePaise: Long,
        womenWagePaise: Long,
        validFrom: LocalDate,
        actorRole: MemberRole,
    ): Result<Group> = runCatching {
        RolePolicy.requireAllowed(actorRole, OwnerOnlyAction.EDIT_GROUP)
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Group name required" }
        require(menWagePaise > 0 && womenWagePaise > 0) { "Wages must be positive" }

        if (demoSandbox.isActive.value) {
            val id = "demo-grp-${System.nanoTime()}"
            val group = Group(id, farmId, cleanName, color, active = true)
            val wage = GroupWage("demo-gw-${System.nanoTime()}", id, menWagePaise, womenWagePaise, validFrom)
            demoSandbox.updateState { c ->
                c.copy(groups = (c.groups + group).sortedBy { it.name.lowercase() }, groupWages = c.groupWages + wage)
            }
            return@runCatching group
        }

        val farmRef = firestore.collection("farms").document(farmId)
        val groupRef = farmRef.collection("groups").document()
        val wageRef = farmRef.collection("groupWages").document()

        val group = Group(id = groupRef.id, farmId = farmId, name = cleanName, color = color, active = true)
        val wage = GroupWage(
            id = wageRef.id,
            groupId = group.id,
            menWagePaise = menWagePaise,
            womenWagePaise = womenWagePaise,
            validFrom = validFrom,
        )

        val batch = firestore.batch()
        batch.set(groupRef, FirestoreMappers.groupToMap(group))
        batch.set(wageRef, FirestoreMappers.groupWageToMap(farmId, wage))
        batch.commit().awaitResult()
        group
    }

    override suspend fun updateGroup(
        farmId: String,
        groupId: String,
        name: String,
        color: GroupColor,
        newMenWagePaise: Long,
        newWomenWagePaise: Long,
        wageValidFrom: LocalDate,
        wageChanged: Boolean,
        actorRole: MemberRole,
    ): Result<Unit> = runCatching {
        RolePolicy.requireAllowed(actorRole, OwnerOnlyAction.EDIT_GROUP)
        if (wageChanged) RolePolicy.requireAllowed(actorRole, OwnerOnlyAction.EDIT_WAGE)
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Group name required" }
        require(newMenWagePaise > 0 && newWomenWagePaise > 0) { "Wages must be positive" }

        if (demoSandbox.isActive.value) {
            demoSandbox.updateState { c ->
                val updatedGroups = c.groups.map {
                    if (it.id == groupId) it.copy(name = cleanName, color = color) else it
                }
                val updatedWages = if (wageChanged) {
                    c.groupWages + GroupWage("demo-gw-${System.nanoTime()}", groupId, newMenWagePaise, newWomenWagePaise, wageValidFrom)
                } else {
                    c.groupWages
                }
                c.copy(groups = updatedGroups, groupWages = updatedWages)
            }
            return@runCatching
        }

        val farmRef = firestore.collection("farms").document(farmId)
        val groupRef = farmRef.collection("groups").document(groupId)
        val batch = firestore.batch()
        batch.update(
            groupRef,
            mapOf(
                "name" to cleanName,
                "color" to color.name,
            ),
        )
        if (wageChanged) {
            // Append-only wage history: never overwrite earlier GroupWage rows
            val wageRef = farmRef.collection("groupWages").document()
            val wage = GroupWage(
                id = wageRef.id,
                groupId = groupId,
                menWagePaise = newMenWagePaise,
                womenWagePaise = newWomenWagePaise,
                validFrom = wageValidFrom,
            )
            batch.set(wageRef, FirestoreMappers.groupWageToMap(farmId, wage))
        }
        batch.commit().awaitResult()
    }

    override suspend fun deleteGroup(
        farmId: String,
        groupId: String,
        workersInGroup: Int,
        actorRole: MemberRole,
    ): Result<Unit> = runCatching {
        RolePolicy.requireAllowed(actorRole, OwnerOnlyAction.DELETE_GROUP)
        check(workersInGroup == 0) { "Cannot delete a group that still has workers" }
        if (demoSandbox.isActive.value) {
            demoSandbox.updateState { c -> c.copy(groups = c.groups.filterNot { it.id == groupId }) }
            return@runCatching
        }
        firestore.collection("farms")
            .document(farmId)
            .collection("groups")
            .document(groupId)
            .update("active", false)
            .awaitResult()
    }

    override suspend fun addWorker(
        farmId: String,
        name: String,
        gender: Gender,
        groupId: String,
        validFrom: LocalDate,
    ): Result<Worker> = runCatching {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Worker name required" }

        if (demoSandbox.isActive.value) {
            val worker = Worker("demo-w-${System.nanoTime()}", farmId, cleanName, gender, groupId)
            val history = WorkerGroupHistory(worker.id, groupId, gender, validFrom)
            demoSandbox.updateState { c ->
                c.copy(workers = c.workers + worker, workerGroupHistory = c.workerGroupHistory + history)
            }
            return@runCatching worker
        }

        val farmRef = firestore.collection("farms").document(farmId)
        val workerRef = farmRef.collection("workers").document()
        val historyRef = farmRef.collection("workerGroupHistory").document()

        val worker = Worker(
            id = workerRef.id,
            farmId = farmId,
            name = cleanName,
            gender = gender,
            groupId = groupId,
            specialWagePaise = null,
            status = WorkerStatus.ACTIVE,
            photoVersion = 0,
        )
        val history = WorkerGroupHistory(
            workerId = worker.id,
            groupId = groupId,
            gender = gender,
            validFrom = validFrom,
        )

        val batch = firestore.batch()
        batch.set(workerRef, FirestoreMappers.workerToMap(worker))
        batch.set(historyRef, FirestoreMappers.workerGroupHistoryToMap(farmId, history))
        batch.commit().awaitResult()
        worker
    }

    override suspend fun updateWorker(
        farmId: String,
        worker: Worker,
        newName: String,
        newGender: Gender,
        newGroupId: String,
        changeValidFrom: LocalDate,
    ): Result<Unit> = runCatching {
        val cleanName = newName.trim()
        require(cleanName.isNotEmpty()) { "Worker name required" }

        if (demoSandbox.isActive.value) {
            demoSandbox.updateState { c ->
                val updatedWorkers = c.workers.map {
                    if (it.id == worker.id) it.copy(name = cleanName, gender = newGender, groupId = newGroupId) else it
                }
                val updatedHistory = if (newGroupId != worker.groupId || newGender != worker.gender) {
                    c.workerGroupHistory + WorkerGroupHistory(worker.id, newGroupId, newGender, changeValidFrom)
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
                "groupId" to newGroupId,
            ),
        )
        if (newGroupId != worker.groupId || newGender != worker.gender) {
            val historyRef = farmRef.collection("workerGroupHistory").document()
            val history = WorkerGroupHistory(
                workerId = worker.id,
                groupId = newGroupId,
                gender = newGender,
                validFrom = changeValidFrom,
            )
            batch.set(historyRef, FirestoreMappers.workerGroupHistoryToMap(farmId, history))
        }
        batch.commit().awaitResult()
    }

    override suspend fun setWorkerSpecialWage(
        farmId: String,
        workerId: String,
        specialWagePaise: Long?,
        actorRole: MemberRole,
    ): Result<Unit> = runCatching {
        RolePolicy.requireAllowed(actorRole, OwnerOnlyAction.SET_SPECIAL_WAGE)
        if (specialWagePaise != null) require(specialWagePaise > 0) { "Special wage must be positive" }
        if (demoSandbox.isActive.value) {
            demoSandbox.updateState { c ->
                c.copy(workers = c.workers.map { if (it.id == workerId) it.copy(specialWagePaise = specialWagePaise) else it })
            }
            return@runCatching
        }
        firestore.collection("farms")
            .document(farmId)
            .collection("workers")
            .document(workerId)
            .update("specialWagePaise", specialWagePaise)
            .awaitResult()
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
