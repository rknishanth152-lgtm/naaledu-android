package com.naaledu.app.ui.workers

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import com.naaledu.app.BuildConfig
import com.naaledu.app.R
import com.naaledu.app.data.FarmSessionSource
import com.naaledu.app.data.FarmSessionState
import com.naaledu.app.data.InviteQrHelper
import com.naaledu.app.domain.engine.ConflictResolver
import com.naaledu.app.domain.engine.OwnerOnlyException
import com.naaledu.app.domain.engine.PayBreakdown
import com.naaledu.app.domain.engine.PayInput
import com.naaledu.app.domain.engine.SettlementLocks
import com.naaledu.app.domain.model.Gender
import com.naaledu.app.domain.model.Group
import com.naaledu.app.domain.model.GroupColor
import com.naaledu.app.domain.model.Member
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.PAISE_PER_RUPEE
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.model.WorkerStatus
import com.naaledu.app.domain.repository.FarmInvite
import com.naaledu.app.domain.repository.FarmRepository
import com.naaledu.app.domain.repository.MoneyAndSettlementRepository
import com.naaledu.app.domain.repository.PhotoTooLargeException
import com.naaledu.app.domain.repository.WorkerPhotoRepository
import com.naaledu.app.ui.common.UndoManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

data class GroupListItem(
    val group: Group,
    val workerCount: Int,
)

data class WorkerCardItem(
    val worker: Worker,
    val groupName: String?,
    val groupColor: GroupColor?,
    val currentDailyWagePaise: Long?,
    val photoFile: File?,
)

data class WorkersGroupSection(
    val groupId: String?,
    val groupName: String?,
    val groupColor: GroupColor?,
    val workers: List<WorkerCardItem>,
)

data class GroupDetailState(
    val group: Group,
    val workers: List<WorkerCardItem>,
    val pickerUngroupedCandidates: List<WorkerCardItem>,
    val pickerOtherGroupCandidates: List<WorkerCardItem>,
) {
    val workerCount: Int get() = workers.size
}

data class WorkerDetailState(
    val item: WorkerCardItem,
    val thisWeekBreakdown: PayBreakdown,
    val moneyHistory: List<MoneyEntry>,
    val lockedDates: Set<LocalDate>,
)

/** Add Worker wizard steps: 1=Photo, 2=Name, 3=Gender, 4=Group, 5=Daily wage. */
const val WIZARD_STEP_COUNT = 5

/** Wages are typed in whole rupees on the phone keyboard: up to ₹99,999 (5 digits). */
const val MAX_WAGE_DIGITS = 5

data class AddWorkerWizardState(
    val step: Int = 1,
    val photoBytes: ByteArray? = null,
    val name: String = "",
    val gender: Gender = Gender.MAN,
    val selectedGroupId: String? = null,
    /** Plain rupee digits, e.g. "600"; shown as ₹600 with Indian grouping. */
    val wageDigits: String = "",
    val isBusy: Boolean = false,
    @StringRes val errorRes: Int? = null,
)

data class InviteDisplayState(
    val invite: FarmInvite,
    val qrBitmap: Bitmap,
)

data class WorkersGroupsUiState(
    val activeFarmId: String? = null,
    val selectedTab: Int = 0, // 0=Workers, 1=Groups, 2=Family phones
    val searchQuery: String = "",
    val activeWorkers: List<WorkerCardItem> = emptyList(),
    val activeWorkerSections: List<WorkersGroupSection> = emptyList(),
    val notComingWorkers: List<WorkerCardItem> = emptyList(),
    val hasGroups: Boolean = false,
    val groups: List<GroupListItem> = emptyList(),
    val members: List<Member> = emptyList(),
    val currentUid: String = "",
    val farmName: String = "",
    val isOwner: Boolean = false,
    val today: LocalDate = LocalDate.now(),
    val weekStart: LocalDate = LocalDate.now(),
    val workerDetail: WorkerDetailState? = null,
    val groupDetail: GroupDetailState? = null,
    val wizard: AddWorkerWizardState? = null,
    val inviteDisplay: InviteDisplayState? = null,
    val deleteWorkerPrompt: com.naaledu.app.ui.summary.DeleteWorkerPrompt? = null,
    val isGeneratingInvite: Boolean = false,
    val isBusy: Boolean = false,
    @StringRes val messageRes: Int? = null,
)

@HiltViewModel
class WorkersGroupsViewModel @Inject constructor(
    private val sessionSource: FarmSessionSource,
    private val farmRepository: FarmRepository,
    private val moneyRepository: MoneyAndSettlementRepository,
    private val photoRepository: WorkerPhotoRepository,
    private val undoManager: UndoManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkersGroupsUiState())
    val uiState: StateFlow<WorkersGroupsUiState> = _uiState.asStateFlow()

    private var selectedWorkerDetailId: String? = null
    private var selectedGroupDetailId: String? = null
    private var fetchedWorkerHistory: List<MoneyEntry> = emptyList()
    private var initializedTab: Int? = null
    private var observedFarmId: String? = null
    private val wizardSaveInFlight = AtomicBoolean(false)
    private val groupAssignInFlight = AtomicBoolean(false)
    private val groupRemoveInFlight = AtomicBoolean(false)
    private val mutationInFlight = AtomicBoolean(false)
    private val inviteInFlight = AtomicBoolean(false)

    init {
        viewModelScope.launch {
            sessionSource.state.collect { session ->
                if (observedFarmId != null && observedFarmId != session.activeFarmId) {
                    selectedWorkerDetailId = null
                    selectedGroupDetailId = null
                    fetchedWorkerHistory = emptyList()
                    _uiState.update {
                        it.copy(
                            activeFarmId = session.activeFarmId,
                            searchQuery = "",
                            workerDetail = null,
                            groupDetail = null,
                            wizard = null,
                            inviteDisplay = null,
                            deleteWorkerPrompt = null,
                            messageRes = null,
                        )
                    }
                }
                observedFarmId = session.activeFarmId
                rebuildState(session)
            }
        }
    }

    fun initialize(initialTab: Int) {
        if (initializedTab == initialTab) return
        initializedTab = initialTab
        _uiState.update { it.copy(selectedTab = initialTab.coerceIn(0, 2)) }
    }

    fun selectTab(tab: Int) {
        _uiState.update { it.copy(selectedTab = tab.coerceIn(0, 2), messageRes = null) }
    }

    fun updateSearch(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        rebuildState(sessionSource.state.value)
    }

    fun dismissMessage() {
        _uiState.update { it.copy(messageRes = null) }
    }

    // ---- 5-Step Add Worker Wizard ----

    fun startAddWorkerWizard() {
        _uiState.update {
            it.copy(
                wizard = AddWorkerWizardState(
                    step = 1,
                    selectedGroupId = null,
                ),
                messageRes = null,
            )
        }
    }

    fun closeWizard() {
        _uiState.update { it.copy(wizard = null) }
    }

    fun wizardBack() {
        val current = _uiState.value.wizard ?: return
        if (current.step <= 1) {
            _uiState.update { it.copy(wizard = null) }
        } else {
            _uiState.update { it.copy(wizard = current.copy(step = current.step - 1, errorRes = null)) }
        }
    }

    fun wizardNext() {
        val current = _uiState.value.wizard ?: return
        if (current.step == 2 && current.name.trim().isEmpty()) {
            _uiState.update { it.copy(wizard = current.copy(errorRes = R.string.error_name_required)) }
            return
        }
        if (current.step < WIZARD_STEP_COUNT) {
            _uiState.update { it.copy(wizard = current.copy(step = current.step + 1, errorRes = null)) }
        }
    }

    fun wizardUpdateName(name: String) {
        _uiState.update { state ->
            state.copy(wizard = state.wizard?.copy(name = name, errorRes = null))
        }
    }

    fun wizardSelectGender(gender: Gender) {
        _uiState.update { state ->
            state.copy(wizard = state.wizard?.copy(gender = gender, errorRes = null))
        }
    }

    fun wizardUpdateWage(typed: String) {
        val digits = typed.filter(Char::isDigit).trimStart('0').take(MAX_WAGE_DIGITS)
        _uiState.update { state ->
            state.copy(wizard = state.wizard?.copy(wageDigits = digits, errorRes = null))
        }
    }

    fun wizardSelectGroup(groupId: String?) {
        _uiState.update { state ->
            state.copy(wizard = state.wizard?.copy(selectedGroupId = groupId, errorRes = null))
        }
    }

    fun createTempCameraUri(): Uri = photoRepository.createTempCameraUri()

    fun onWizardPhotoPicked(uri: Uri) {
        val current = _uiState.value.wizard ?: return
        _uiState.update { it.copy(wizard = current.copy(isBusy = true, errorRes = null)) }
        viewModelScope.launch {
            photoRepository.compressPhoto(uri).fold(
                onSuccess = { bytes ->
                    _uiState.update { state ->
                        state.copy(wizard = state.wizard?.copy(photoBytes = bytes, isBusy = false, errorRes = null))
                    }
                },
                onFailure = { err ->
                    val res = if (err is PhotoTooLargeException) R.string.error_photo_too_large else R.string.error_generic
                    _uiState.update { state ->
                        state.copy(wizard = state.wizard?.copy(isBusy = false, errorRes = res))
                    }
                },
            )
        }
    }

    fun wizardSaveWorker() {
        val wizard = _uiState.value.wizard ?: return
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        if (wizard.isBusy || !wizardSaveInFlight.compareAndSet(false, true)) return
        if (wizard.name.trim().isEmpty()) {
            wizardSaveInFlight.set(false)
            _uiState.update { it.copy(wizard = wizard.copy(step = 2, errorRes = R.string.error_name_required)) }
            return
        }
        val wageRupees = wizard.wageDigits.toLongOrNull() ?: 0L
        if (wageRupees !in 1L..MAX_WAGE_RUPEES) {
            wizardSaveInFlight.set(false)
            _uiState.update {
                it.copy(wizard = wizard.copy(step = WIZARD_STEP_COUNT, errorRes = R.string.error_wage_required))
            }
            return
        }

        _uiState.update { it.copy(wizard = wizard.copy(isBusy = true, errorRes = null)) }
        viewModelScope.launch {
            try {
                farmRepository.addWorker(
                    farmId = farmId,
                    name = wizard.name.trim(),
                    gender = wizard.gender,
                    groupId = wizard.selectedGroupId,
                    dailyWagePaise = wageRupees * PAISE_PER_RUPEE,
                    validFrom = session.currentWeek.start,
                ).fold(
                    onSuccess = { created ->
                        val bytes = wizard.photoBytes
                        if (bytes != null) {
                            photoRepository.uploadWorkerPhoto(
                                farmId = farmId,
                                workerId = created.id,
                                currentPhotoVersion = 0,
                                webpBytes = bytes,
                            ).onFailure { photoErr ->
                                debugLogError("uploadWorkerPhoto", photoErr)
                                _uiState.update { it.copy(messageRes = errorResFor(photoErr)) }
                            }
                        }
                        _uiState.update { it.copy(wizard = null) }
                    },
                    onFailure = { err ->
                        debugLogError("wizardSaveWorker", err)
                        _uiState.update { state ->
                            state.copy(wizard = state.wizard?.copy(isBusy = false, errorRes = errorResFor(err)))
                        }
                    },
                )
            } finally {
                wizardSaveInFlight.set(false)
            }
        }
    }

    // ---- Worker Detail ----

    fun openWorkerDetail(workerId: String) {
        selectedWorkerDetailId = workerId
        fetchedWorkerHistory = emptyList()
        rebuildState(sessionSource.state.value)
        val farmId = sessionSource.state.value.activeFarmId ?: return
        viewModelScope.launch {
            moneyRepository.fetchWorkerMoneyHistory(farmId, workerId).onSuccess { list ->
                if (observedFarmId != farmId || selectedWorkerDetailId != workerId) return@onSuccess
                fetchedWorkerHistory = list
                rebuildState(sessionSource.state.value)
            }
        }
    }

    fun closeWorkerDetail() {
        selectedWorkerDetailId = null
        fetchedWorkerHistory = emptyList()
        _uiState.update { it.copy(workerDetail = null) }
    }

    fun updateWorkerDetails(
        worker: Worker,
        newName: String,
        newGender: Gender,
        newGroupId: String?,
        effectiveFrom: LocalDate,
    ) {
        val farmId = sessionSource.state.value.activeFarmId ?: return
        if (newName.trim().isEmpty()) {
            _uiState.update { it.copy(messageRes = R.string.error_name_required) }
            return
        }
        if (!mutationInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                farmRepository.updateWorker(
                    farmId = farmId,
                    worker = worker,
                    newName = newName.trim(),
                    newGender = newGender,
                    newGroupId = newGroupId,
                    changeValidFrom = effectiveFrom,
                ).onFailure { err ->
                    debugLogError("updateWorkerDetails", err)
                    _uiState.update { it.copy(messageRes = errorResFor(err)) }
                }
            } finally {
                mutationInFlight.set(false)
            }
        }
    }

    fun updateWorkerPhoto(worker: Worker, uri: Uri) {
        val farmId = sessionSource.state.value.activeFarmId ?: return
        if (!mutationInFlight.compareAndSet(false, true)) return
        _uiState.update { it.copy(isBusy = true, messageRes = null) }
        viewModelScope.launch {
            try {
                photoRepository.compressPhoto(uri).fold(
                    onSuccess = { bytes ->
                        photoRepository.uploadWorkerPhoto(
                            farmId = farmId,
                            workerId = worker.id,
                            currentPhotoVersion = worker.photoVersion,
                            webpBytes = bytes,
                        ).fold(
                            onSuccess = { _uiState.update { it.copy(isBusy = false) } },
                            onFailure = { err ->
                                debugLogError("updateWorkerPhoto.upload", err)
                                _uiState.update { it.copy(isBusy = false, messageRes = errorResFor(err)) }
                            },
                        )
                    },
                    onFailure = { err ->
                        debugLogError("updateWorkerPhoto.compress", err)
                        _uiState.update { it.copy(isBusy = false, messageRes = errorResFor(err)) }
                    },
                )
            } finally {
                mutationInFlight.set(false)
            }
        }
    }

    /** New daily wage from [validFrom]; earlier weeks keep the old wage. Open to any farm member. */
    fun setWorkerDailyWage(workerId: String, wageRupees: Long, validFrom: LocalDate) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        if (wageRupees !in 1L..MAX_WAGE_RUPEES) {
            _uiState.update { it.copy(messageRes = R.string.error_wage_required) }
            return
        }
        if (!mutationInFlight.compareAndSet(false, true)) return
        val existingWorker = session.workers.firstOrNull { it.id == workerId }
        val preserveBaseline = if (existingWorker != null && session.workerWageHistory.none { it.workerId == workerId }) {
            existingWorker.dailyWagePaise
        } else {
            null
        }
        viewModelScope.launch {
            try {
                farmRepository.setWorkerDailyWage(
                    farmId = farmId,
                    workerId = workerId,
                    dailyWagePaise = wageRupees * PAISE_PER_RUPEE,
                    validFrom = validFrom,
                    actorRole = session.currentRole,
                    preserveBaselinePaise = preserveBaseline,
                ).onFailure { err ->
                    debugLogError("setWorkerDailyWage", err)
                    _uiState.update { it.copy(messageRes = errorResFor(err)) }
                }
            } finally {
                mutationInFlight.set(false)
            }
        }
    }

    fun toggleWorkerStatus(worker: Worker) {
        val farmId = sessionSource.state.value.activeFarmId ?: return
        if (!mutationInFlight.compareAndSet(false, true)) return
        val next = if (worker.status == WorkerStatus.ACTIVE) WorkerStatus.NOT_COMING else WorkerStatus.ACTIVE
        viewModelScope.launch {
            try {
                farmRepository.setWorkerStatus(farmId, worker.id, next).onFailure { err ->
                    debugLogError("toggleWorkerStatus", err)
                    _uiState.update { it.copy(messageRes = errorResFor(err)) }
                }
            } finally {
                mutationInFlight.set(false)
            }
        }
    }

    fun requestDeleteWorker(worker: Worker) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        if (worker.deleted) return
        if (!mutationInFlight.compareAndSet(false, true)) return
        _uiState.update { it.copy(isBusy = true, messageRes = null) }
        viewModelScope.launch {
            try {
                val localHasHistory = fetchedWorkerHistory.any { it.workerId == worker.id } ||
                    session.attendanceWindow.any { it.workerId == worker.id } ||
                    session.moneyWindow.any { it.workerId == worker.id } ||
                    session.settlementsWindow.any { it.workerId == worker.id }
                val hasHistory = if (localHasHistory) {
                    true
                } else {
                    farmRepository.hasWorkerHistory(farmId, worker.id).getOrDefault(true)
                }
                if (observedFarmId != farmId) return@launch
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        deleteWorkerPrompt = com.naaledu.app.ui.summary.DeleteWorkerPrompt(
                            workerId = worker.id,
                            workerName = worker.name,
                            hasHistory = hasHistory,
                        ),
                    )
                }
            } finally {
                mutationInFlight.set(false)
            }
        }
    }

    fun dismissDeleteWorkerPrompt() {
        _uiState.update { it.copy(deleteWorkerPrompt = null) }
    }

    fun confirmDeleteWorker() {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        val prompt = _uiState.value.deleteWorkerPrompt ?: return
        if (!mutationInFlight.compareAndSet(false, true)) return
        _uiState.update { it.copy(isBusy = true, deleteWorkerPrompt = null, messageRes = null) }
        viewModelScope.launch {
            try {
                farmRepository.deleteWorker(farmId, prompt.workerId).fold(
                    onSuccess = {
                        if (selectedWorkerDetailId == prompt.workerId) {
                            selectedWorkerDetailId = null
                            fetchedWorkerHistory = emptyList()
                        }
                        _uiState.update { it.copy(isBusy = false, workerDetail = null) }
                    },
                    onFailure = { err ->
                        debugLogError("confirmDeleteWorker", err)
                        _uiState.update { it.copy(isBusy = false, messageRes = errorResFor(err)) }
                    },
                )
            } finally {
                mutationInFlight.set(false)
            }
        }
    }

    fun softDeleteMoneyEntry(entry: MoneyEntry) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        if (SettlementLocks.isLocked(entry.workerId, entry.date, session.settlementsWindow)) {
            _uiState.update { it.copy(messageRes = R.string.error_week_locked) }
            return
        }
        if (!mutationInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                moneyRepository.softDeleteMoneyEntry(farmId, entry.id).onSuccess {
                    if (observedFarmId == farmId) {
                        fetchedWorkerHistory = fetchedWorkerHistory.map {
                            if (it.id == entry.id) it.copy(deleted = true) else it
                        }
                        rebuildState(sessionSource.state.value)
                    }
                }.onFailure { err ->
                    debugLogError("softDeleteMoneyEntry", err)
                    _uiState.update { it.copy(messageRes = errorResFor(err)) }
                }
            } finally {
                mutationInFlight.set(false)
            }
        }
    }

    // ---- Group Detail & Membership ----

    fun openGroupDetail(groupId: String) {
        selectedGroupDetailId = groupId
        _uiState.update { it.copy(messageRes = null) }
        rebuildState(sessionSource.state.value)
    }

    fun closeGroupDetail() {
        selectedGroupDetailId = null
        _uiState.update { it.copy(groupDetail = null) }
    }

    fun assignWorkersToGroup(groupId: String, workerIds: List<String>) {
        val farmId = sessionSource.state.value.activeFarmId ?: return
        if (workerIds.isEmpty()) return
        if (!groupAssignInFlight.compareAndSet(false, true)) return
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                farmRepository.assignWorkersToGroup(
                    farmId = farmId,
                    groupId = groupId,
                    workerIds = workerIds,
                ).onFailure { err ->
                    debugLogError("assignWorkersToGroup", err)
                    _uiState.update { it.copy(messageRes = errorResFor(err)) }
                }
            } finally {
                groupAssignInFlight.set(false)
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun removeWorkerFromGroup(workerId: String) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        if (!groupRemoveInFlight.compareAndSet(false, true)) return
        val previousGroupId = session.workers.firstOrNull { it.id == workerId }?.groupId
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                farmRepository.removeWorkerFromGroup(
                    farmId = farmId,
                    workerId = workerId,
                ).onSuccess {
                    if (previousGroupId != null && observedFarmId == farmId) {
                        undoManager.show(
                            messageRes = R.string.group_worker_removed,
                            undoneMessageRes = R.string.group_worker_restored,
                        ) {
                            farmRepository.assignWorkersToGroup(farmId, previousGroupId, listOf(workerId))
                        }
                    }
                }.onFailure { err ->
                    debugLogError("removeWorkerFromGroup", err)
                    _uiState.update { it.copy(messageRes = errorResFor(err)) }
                }
            } finally {
                groupRemoveInFlight.set(false)
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    // ---- Groups CRUD (create/edit: any farm member; archive/delete: Owner-only) ----

    fun addGroup(name: String, color: GroupColor) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        if (name.trim().isEmpty()) {
            _uiState.update { it.copy(messageRes = R.string.error_name_required) }
            return
        }
        if (!mutationInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                farmRepository.addGroup(
                    farmId = farmId,
                    name = name.trim(),
                    color = color,
                    actorRole = session.currentRole,
                ).onFailure { err ->
                    debugLogError("addGroup", err)
                    _uiState.update { it.copy(messageRes = errorResFor(err)) }
                }
            } finally {
                mutationInFlight.set(false)
            }
        }
    }

    fun updateGroup(item: GroupListItem, newName: String, newColor: GroupColor) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        if (newName.trim().isEmpty()) {
            _uiState.update { it.copy(messageRes = R.string.error_name_required) }
            return
        }
        if (!mutationInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                farmRepository.updateGroup(
                    farmId = farmId,
                    groupId = item.group.id,
                    name = newName.trim(),
                    color = newColor,
                    actorRole = session.currentRole,
                ).onFailure { err ->
                    debugLogError("updateGroup", err)
                    _uiState.update { it.copy(messageRes = errorResFor(err)) }
                }
            } finally {
                mutationInFlight.set(false)
            }
        }
    }

    fun deleteGroup(item: GroupListItem) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        if (!mutationInFlight.compareAndSet(false, true)) return
        val workerIdsInGroup = session.workers
            .filter { it.groupId == item.group.id }
            .map { it.id }
        viewModelScope.launch {
            try {
                farmRepository.deleteGroup(
                    farmId = farmId,
                    groupId = item.group.id,
                    workerIdsInGroup = workerIdsInGroup,
                    actorRole = session.currentRole,
                ).onSuccess {
                    if (selectedGroupDetailId == item.group.id) {
                        selectedGroupDetailId = null
                        _uiState.update { it.copy(groupDetail = null) }
                    }
                }.onFailure { err ->
                    debugLogError("deleteGroup", err)
                    _uiState.update { it.copy(messageRes = errorResFor(err)) }
                }
            } finally {
                mutationInFlight.set(false)
            }
        }
    }

    // ---- Family Phones & 24h Invites ----

    fun generateInvite() {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        val uid = session.authUser?.uid ?: return
        val farmName = session.farm?.name
            ?: session.memberships.firstOrNull { it.farmId == farmId }?.farmName
            ?: return
        if (_uiState.value.isGeneratingInvite || !inviteInFlight.compareAndSet(false, true)) return

        _uiState.update { it.copy(isGeneratingInvite = true, messageRes = null) }
        viewModelScope.launch {
            try {
                farmRepository.createInvite(farmId, farmName, uid).fold(
                    onSuccess = { invite ->
                        val qr = withContext(Dispatchers.Default) {
                            InviteQrHelper.generateQrBitmap(InviteQrHelper.buildQrPayload(invite.code))
                        }
                        _uiState.update {
                            it.copy(
                                isGeneratingInvite = false,
                                inviteDisplay = InviteDisplayState(invite, qr),
                            )
                        }
                    },
                    onFailure = { err ->
                        debugLogError("generateInvite", err)
                        _uiState.update {
                            it.copy(isGeneratingInvite = false, messageRes = errorResFor(err))
                        }
                    },
                )
            } finally {
                inviteInFlight.set(false)
            }
        }
    }

    fun dismissInviteDialog() {
        _uiState.update { it.copy(inviteDisplay = null) }
    }

    fun removeMember(targetUid: String) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        if (!mutationInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                farmRepository.removeMember(
                    farmId = farmId,
                    targetUid = targetUid,
                    actorRole = session.currentRole,
                ).onFailure { err ->
                    debugLogError("removeMember", err)
                    _uiState.update { it.copy(messageRes = errorResFor(err)) }
                }
            } finally {
                mutationInFlight.set(false)
            }
        }
    }

    private fun rebuildState(session: FarmSessionState) {
        val wageResolver = session.wageResolver()
        val groupMap = session.groupById
        val query = _uiState.value.searchQuery.trim().lowercase()

        fun Worker.toCard(): WorkerCardItem {
            val g = groupId?.let { groupMap[it] }
            return WorkerCardItem(
                worker = this,
                groupName = g?.name,
                groupColor = g?.color,
                currentDailyWagePaise = wageResolver.dayWagePaise(this, session.today),
                photoFile = session.photoFiles[id],
            )
        }

        val activeCards = session.activeWorkersOrdered
            .filter { query.isEmpty() || it.name.lowercase().contains(query) }
            .map { it.toCard() }
        val activeSections = activeCards
            .groupBy { card -> card.worker.groupId?.takeIf { it in groupMap } }
            .entries
            .sortedWith(
                compareBy<Map.Entry<String?, List<WorkerCardItem>>> { it.key == null }
                    .thenBy { it.key?.let { id -> groupMap[id]?.name?.lowercase() }.orEmpty() },
            )
            .map { (groupId, cards) ->
                val g = groupId?.let { groupMap[it] }
                WorkersGroupSection(
                    groupId = groupId,
                    groupName = g?.name,
                    groupColor = g?.color,
                    workers = cards.sortedBy { it.worker.name.lowercase() },
                )
            }
        val notComingCards = session.notComingWorkersOrdered
            .filter { query.isEmpty() || it.name.lowercase().contains(query) }
            .map { it.toCard() }

        val groupItems = session.groups.map { group ->
            GroupListItem(group = group, workerCount = session.workers.count { !it.deleted && it.groupId == group.id })
        }

        val groupDetail = selectedGroupDetailId?.let { gid ->
            val group = session.groups.firstOrNull { it.id == gid } ?: return@let null
            val assignedWorkers = session.workers
                .filter { !it.deleted && it.groupId == gid }
                .sortedWith(
                    compareBy<Worker> { it.status != WorkerStatus.ACTIVE }
                        .thenBy { it.name.lowercase() },
                )
                .map { it.toCard() }
            val activeNotInGroup = session.workers
                .filter { !it.deleted && it.status == WorkerStatus.ACTIVE && it.groupId != gid }
            val ungroupedCandidates = activeNotInGroup
                .filter { it.groupId == null || it.groupId !in groupMap }
                .sortedBy { it.name.lowercase() }
                .map { it.toCard() }
            val otherGroupCandidates = activeNotInGroup
                .filter { it.groupId != null && it.groupId in groupMap }
                .sortedWith(
                    compareBy<Worker> { it.groupId?.let { id -> groupMap[id]?.name?.lowercase() }.orEmpty() }
                        .thenBy { it.name.lowercase() },
                )
                .map { it.toCard() }
            GroupDetailState(
                group = group,
                workers = assignedWorkers,
                pickerUngroupedCandidates = ungroupedCandidates,
                pickerOtherGroupCandidates = otherGroupCandidates,
            )
        }

        val detail = selectedWorkerDetailId?.let { id ->
            val worker = session.workers.firstOrNull { it.id == id } ?: return@let null
            val card = worker.toCard()
            val week = session.currentWeek
            val dayMarks = session.attendanceWindow
                .filter { it.workerId == worker.id && it.date in week }
                .associate { it.date to ConflictResolver.evaluate(it).effectiveMark }
            val breakdown = session.payCalculator().calculate(
                PayInput(
                    worker = worker,
                    week = week,
                    dayMarks = dayMarks,
                    moneyEntries = session.moneyWindow,
                ),
            )
            val mergedMoney = LinkedHashMap<String, MoneyEntry>()
            fetchedWorkerHistory.forEach { mergedMoney[it.id] = it }
            session.moneyWindow.filter { it.workerId == worker.id }.forEach { mergedMoney[it.id] = it }
            val history = mergedMoney.values
                .filter { !it.deleted }
                .sortedByDescending { it.addedAtEpochMs }
            val lockedDates = history.map { it.date }
                .filterTo(mutableSetOf()) { d -> SettlementLocks.isLocked(worker.id, d, session.settlementsWindow) }
            WorkerDetailState(
                item = card,
                thisWeekBreakdown = breakdown,
                moneyHistory = history,
                lockedDates = lockedDates,
            )
        }

        val farmName = session.farm?.name
            ?: session.memberships.firstOrNull { it.farmId == session.activeFarmId }?.farmName
            ?: ""

        _uiState.update {
            it.copy(
                activeFarmId = session.activeFarmId,
                activeWorkers = activeCards,
                activeWorkerSections = activeSections,
                notComingWorkers = notComingCards,
                hasGroups = session.groups.isNotEmpty(),
                groups = groupItems,
                members = session.members,
                currentUid = session.authUser?.uid.orEmpty(),
                farmName = farmName,
                isOwner = session.isOwner,
                today = session.today,
                weekStart = session.currentWeek.start,
                workerDetail = detail,
                groupDetail = groupDetail,
            )
        }
    }

    @StringRes
    private fun errorResFor(err: Throwable): Int = when (err) {
        is OwnerOnlyException -> R.string.error_owner_only
        is PhotoTooLargeException -> R.string.error_photo_too_large
        is IllegalArgumentException -> R.string.error_invalid_input
        is FirebaseFirestoreException -> when (err.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> R.string.error_permission_denied
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> R.string.error_network_retry
            FirebaseFirestoreException.Code.INVALID_ARGUMENT -> R.string.error_invalid_input
            else -> R.string.error_generic
        }
        else -> R.string.error_generic
    }

    private fun debugLogError(action: String, err: Throwable) {
        if (BuildConfig.DEBUG) {
            Log.e(TAG, "$action failed: ${err.javaClass.simpleName}: ${err.message}", err)
        }
    }

    private companion object {
        const val TAG = "WorkersGroupsVM"
        const val MAX_WAGE_RUPEES: Long = 99_999L
    }
}
