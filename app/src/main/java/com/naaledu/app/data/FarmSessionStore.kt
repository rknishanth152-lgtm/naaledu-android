package com.naaledu.app.data

import com.naaledu.app.core.datastore.DevicePreferences
import com.naaledu.app.domain.engine.ConflictResolver
import com.naaledu.app.domain.engine.PayCalculator
import com.naaledu.app.domain.engine.WageResolver
import com.naaledu.app.domain.engine.WeekPeriodCalculator
import com.naaledu.app.domain.model.Attendance
import com.naaledu.app.domain.model.Farm
import com.naaledu.app.domain.model.Group
import com.naaledu.app.domain.model.Member
import com.naaledu.app.domain.model.MemberRole
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.Settlement
import com.naaledu.app.domain.model.WeekPeriod
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.model.WorkerGroupHistory
import com.naaledu.app.domain.model.WorkerWageHistory
import com.naaledu.app.domain.model.WorkerStatus
import com.naaledu.app.domain.repository.AttendanceRepository
import com.naaledu.app.domain.repository.AuthRepository
import com.naaledu.app.domain.repository.AuthUser
import com.naaledu.app.domain.repository.FarmMembership
import com.naaledu.app.domain.repository.FarmRepository
import com.naaledu.app.domain.repository.MoneyAndSettlementRepository
import com.naaledu.app.domain.repository.SyncStatus
import com.naaledu.app.domain.repository.WorkerPhotoRepository
import com.naaledu.app.ui.common.UndoManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

data class FarmSessionState(
    val authUser: AuthUser? = null,
    val membershipsLoaded: Boolean = false,
    val memberships: List<FarmMembership> = emptyList(),
    val activeFarmId: String? = null,
    val farm: Farm? = null,
    val members: List<Member> = emptyList(),
    val groups: List<Group> = emptyList(),
    val workers: List<Worker> = emptyList(),
    val workerWageHistory: List<WorkerWageHistory> = emptyList(),
    val workerGroupHistory: List<WorkerGroupHistory> = emptyList(),
    val attendanceWindow: List<Attendance> = emptyList(),
    val moneyWindow: List<MoneyEntry> = emptyList(),
    val settlementsWindow: List<Settlement> = emptyList(),
    val photoFiles: Map<String, File> = emptyMap(),
    val syncStatus: SyncStatus = SyncStatus.Synced(emptyList(), null),
    val today: LocalDate = LocalDate.now(),
    val accessRevokedNotice: Boolean = false,
) {
    val currentMember: Member?
        get() = authUser?.uid?.let { uid -> members.firstOrNull { it.uid == uid } }

    val currentRole: MemberRole
        get() = currentMember?.role
            ?: memberships.firstOrNull { it.farmId == activeFarmId }?.role
            ?: MemberRole.MEMBER

    val isOwner: Boolean
        get() = currentRole == MemberRole.OWNER

    val settleDay: DayOfWeek
        get() = farm?.settleDay ?: DayOfWeek.SATURDAY

    val currentWeek: WeekPeriod
        get() = WeekPeriodCalculator.periodContaining(
            date = today,
            settleDay = settleDay,
            lastClosedEnd = farm?.lastClosedWeekEnd,
        )

    val groupById: Map<String, Group>
        get() = groups.associateBy { it.id }

    /** Active workers ordered by named group (alphabetical), then ungrouped, then worker name. */
    val activeWorkersOrdered: List<Worker>
        get() {
            val gMap = groupById
            return workers
                .filter { !it.deleted && it.status == WorkerStatus.ACTIVE }
                .sortedWith(
                    compareBy<Worker> { it.groupId == null || it.groupId !in gMap }
                        .thenBy { it.groupId?.let { id -> gMap[id]?.name?.lowercase() }.orEmpty() }
                        .thenBy { it.name.lowercase() },
                )
        }

    val notComingWorkersOrdered: List<Worker>
        get() = workers
            .filter { !it.deleted && it.status == WorkerStatus.NOT_COMING }
            .sortedBy { it.name.lowercase() }

    fun memberName(uid: String): String =
        members.firstOrNull { it.uid == uid }?.displayName
            ?: if (uid == authUser?.uid) authUser.displayName else ""

    fun wageResolver(): WageResolver = WageResolver(workerWageHistory)

    fun payCalculator(): PayCalculator = PayCalculator(wageResolver())

    fun unresolvedConflictsInWeek(week: WeekPeriod): List<Attendance> =
        attendanceWindow.filter { it.date in week && ConflictResolver.evaluate(it).hasConflict }
}

interface FarmSessionSource {
    val state: StateFlow<FarmSessionState>
    suspend fun switchFarm(farmId: String)
    fun refreshToday(today: LocalDate = LocalDate.now())
    fun clearAccessRevokedNotice()
}

/**
 * Holds one single set of bounded real-time Firestore listeners (rolling 21-day window)
 * for the active farm so every screen stays instant and Spark reads remain minimal.
 */
@Singleton
class FarmSessionStore internal constructor(
    private val authRepository: AuthRepository,
    private val farmRepository: FarmRepository,
    private val attendanceRepository: AttendanceRepository,
    private val moneyAndSettlementRepository: MoneyAndSettlementRepository,
    private val workerPhotoRepository: WorkerPhotoRepository,
    private val activeFarmIdFlow: Flow<String?>,
    private val setPreferredFarmId: suspend (String?) -> Unit,
    private val syncStatusFlow: Flow<SyncStatus>,
    private val clearAllSourcesAction: () -> Unit,
    private val clearFarmSourcesAction: () -> Unit,
    private val demoSandbox: DemoSandbox,
    private val undoManager: UndoManager,
    private val scope: CoroutineScope,
    private val enableMidnightTicker: Boolean,
) : FarmSessionSource {

    @Inject
    constructor(
        authRepository: AuthRepository,
        farmRepository: FarmRepository,
        attendanceRepository: AttendanceRepository,
        moneyAndSettlementRepository: MoneyAndSettlementRepository,
        workerPhotoRepository: WorkerPhotoRepository,
        devicePreferences: DevicePreferences,
        firestoreConfig: FirestoreConfig,
        demoSandbox: DemoSandbox,
        undoManager: UndoManager,
    ) : this(
        authRepository = authRepository,
        farmRepository = farmRepository,
        attendanceRepository = attendanceRepository,
        moneyAndSettlementRepository = moneyAndSettlementRepository,
        workerPhotoRepository = workerPhotoRepository,
        activeFarmIdFlow = devicePreferences.activeFarmId,
        setPreferredFarmId = { devicePreferences.setActiveFarmId(it) },
        syncStatusFlow = firestoreConfig.syncStatus,
        clearAllSourcesAction = { firestoreConfig.clearAllSources() },
        clearFarmSourcesAction = { firestoreConfig.clearFarmSources() },
        demoSandbox = demoSandbox,
        undoManager = undoManager,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        enableMidnightTicker = true,
    )

    private val _state = MutableStateFlow(FarmSessionState(authUser = authRepository.currentUser.value))
    override val state: StateFlow<FarmSessionState> = combine(_state, demoSandbox.demoState) { real, demo ->
        demo ?: real
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = _state.value,
    )

    private var membershipsJob: Job? = null
    private var farmJob: Job? = null
    private var photoSyncJob: Job? = null
    @Volatile
    private var activeListeningFarmId: String? = null

    init {
        scope.launch {
            syncStatusFlow.collect { status ->
                _state.update { it.copy(syncStatus = status) }
            }
        }
        scope.launch {
            workerPhotoRepository.cachedPhotos.collect { photos ->
                // Filter against active farm workers so prior-farm cached photos never bleed across switches.
                _state.update { current ->
                    val validWorkerIds = current.workers.mapTo(HashSet(current.workers.size)) { it.id }
                    val scoped = if (validWorkerIds.isEmpty()) emptyMap() else photos.filterKeys { it in validWorkerIds }
                    current.copy(photoFiles = scoped)
                }
            }
        }
        scope.launch {
            authRepository.currentUser.collect { user ->
                onAuthChanged(user)
            }
        }
        // Midnight rollover: "today" used to change only when a Firestore snapshot arrived, so an
        // app left open overnight on a quiet farm defaulted attendance/money to yesterday.
        // Doze can delay this tick; MainActivity also calls refreshToday() on every resume.
        if (enableMidnightTicker) {
            scope.launch {
                while (isActive) {
                    val now = LocalDateTime.now()
                    val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay()
                    delay(Duration.between(now, nextMidnight).toMillis() + MIDNIGHT_SLACK_MS)
                    refreshToday()
                }
            }
        }
    }

    private fun onAuthChanged(user: AuthUser?) {
        membershipsJob?.cancel()
        farmJob?.cancel()
        photoSyncJob?.cancel()
        activeListeningFarmId = null

        if (user == null) {
            clearAllSourcesAction()
            _state.value = FarmSessionState(
                authUser = null,
                membershipsLoaded = true,
                today = LocalDate.now(),
            )
            return
        }

        _state.update { it.copy(authUser = user, membershipsLoaded = false) }

        membershipsJob = scope.launch {
            combine(
                farmRepository.observeMemberships(user.uid),
                activeFarmIdFlow,
            ) { memberships, preferredFarmId ->
                memberships to preferredFarmId
            }.distinctUntilChanged().collect { (memberships, preferredFarmId) ->
                val wasRemovedFromFarm = activeListeningFarmId != null &&
                    memberships.none { it.farmId == activeListeningFarmId }

                val resolvedFarmId = when {
                    preferredFarmId != null && memberships.any { it.farmId == preferredFarmId } -> preferredFarmId
                    memberships.isNotEmpty() -> {
                        val firstId = memberships.first().farmId
                        // Only persist fallback when no farm was chosen yet or the active farm was revoked;
                        // do NOT clobber a freshly created/joined farmId before its membership snapshot arrives.
                        if (preferredFarmId == null || wasRemovedFromFarm) {
                            scope.launch { setPreferredFarmId(firstId) }
                        }
                        firstId
                    }
                    else -> null
                }

                _state.update {
                    it.copy(
                        authUser = user,
                        membershipsLoaded = true,
                        memberships = memberships,
                        activeFarmId = resolvedFarmId,
                        accessRevokedNotice = it.accessRevokedNotice || wasRemovedFromFarm,
                    )
                }

                if (resolvedFarmId != activeListeningFarmId) {
                    startListeningToFarm(resolvedFarmId, user.uid)
                }
            }
        }
    }

    private fun startListeningToFarm(farmId: String?, uid: String) {
        farmJob?.cancel()
        photoSyncJob?.cancel()
        activeListeningFarmId = farmId
        clearFarmSourcesAction()
        // Immediately clear prior farm's data so Farm A rows never flash on Farm B while new listeners attach.
        _state.update {
            it.copy(
                farm = null,
                members = emptyList(),
                groups = emptyList(),
                workerWageHistory = emptyList(),
                workers = emptyList(),
                workerGroupHistory = emptyList(),
                attendanceWindow = emptyList(),
                moneyWindow = emptyList(),
                settlementsWindow = emptyList(),
                photoFiles = emptyMap(),
            )
        }
        if (farmId == null) {
            return
        }

        val today = LocalDate.now()
        val windowStart = WeekPeriodCalculator.defaultPeriodContaining(today)
            .start
            .minusDays(FirestoreConfig.ROLLING_WINDOW_DAYS)

        scope.launch { farmRepository.touchLastSync(farmId, uid) }

        farmJob = scope.launch {
            val coreFlow = combine(
                farmRepository.observeFarm(farmId),
                farmRepository.observeMembers(farmId),
                farmRepository.observeGroups(farmId),
                farmRepository.observeWorkerWageHistory(farmId),
                farmRepository.observeWorkers(farmId),
            ) { farm, members, groups, wages, workers ->
                CoreFarmSnapshot(farm, members, groups, wages, workers)
            }

            val ledgerFlow = combine(
                farmRepository.observeWorkerGroupHistory(farmId),
                attendanceRepository.observeAttendanceWindow(farmId, windowStart),
                moneyAndSettlementRepository.observeMoneyWindow(farmId, windowStart),
                moneyAndSettlementRepository.observeSettlementsWindow(farmId, windowStart),
            ) { history, attendance, money, settlements ->
                LedgerSnapshot(history, attendance, money, settlements)
            }

            combine(coreFlow, ledgerFlow) { core, ledger -> core to ledger }
                .collect { (core, ledger) ->
                    if (activeListeningFarmId != farmId) return@collect
                    val cachedPhotos = workerPhotoRepository.cachedPhotos.value
                    val validWorkerIds = core.workers.mapTo(HashSet(core.workers.size)) { it.id }
                    val scopedPhotos = if (validWorkerIds.isEmpty()) emptyMap() else cachedPhotos.filterKeys { it in validWorkerIds }
                    _state.update { current ->
                        if (activeListeningFarmId != farmId || current.activeFarmId != farmId) {
                            return@update current
                        }
                        current.copy(
                            farm = core.farm,
                            members = core.members,
                            groups = core.groups,
                            workerWageHistory = core.wageHistory,
                            workers = core.workers,
                            workerGroupHistory = ledger.history,
                            attendanceWindow = ledger.attendance,
                            moneyWindow = ledger.money,
                            settlementsWindow = ledger.settlements,
                            photoFiles = scopedPhotos,
                            today = LocalDate.now(),
                        )
                    }
                    photoSyncJob?.cancel()
                    photoSyncJob = scope.launch {
                        if (activeListeningFarmId == farmId) {
                            workerPhotoRepository.syncWorkerPhotos(farmId, core.workers)
                        }
                    }
                }
        }
    }

    override suspend fun switchFarm(farmId: String) {
        undoManager.clear()
        if (demoSandbox.isActive.value) {
            demoSandbox.switchFarm(farmId)
            return
        }
        setPreferredFarmId(farmId)
    }

    override fun refreshToday(today: LocalDate) {
        _state.update { if (it.today == today) it else it.copy(today = today) }
    }

    override fun clearAccessRevokedNotice() {
        _state.update { it.copy(accessRevokedNotice = false) }
    }

    private companion object {
        const val MIDNIGHT_SLACK_MS = 1_000L
    }

    private data class CoreFarmSnapshot(
        val farm: Farm?,
        val members: List<Member>,
        val groups: List<Group>,
        val wageHistory: List<WorkerWageHistory>,
        val workers: List<Worker>,
    )

    private data class LedgerSnapshot(
        val history: List<WorkerGroupHistory>,
        val attendance: List<Attendance>,
        val money: List<MoneyEntry>,
        val settlements: List<Settlement>,
    )
}
