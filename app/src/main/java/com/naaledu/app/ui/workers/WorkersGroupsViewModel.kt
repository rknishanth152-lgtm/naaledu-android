package com.naaledu.app.ui.workers

import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.model.WorkerStatus
import com.naaledu.app.domain.repository.FarmInvite
import com.naaledu.app.domain.repository.FarmRepository
import com.naaledu.app.domain.repository.MoneyAndSettlementRepository
import com.naaledu.app.domain.repository.PhotoTooLargeException
import com.naaledu.app.domain.repository.WorkerPhotoRepository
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
import javax.inject.Inject

data class GroupListItem(
    val group: Group,
    val menWagePaise: Long?,
    val womenWagePaise: Long?,
    val workerCount: Int,
)

data class WorkerCardItem(
    val worker: Worker,
    val groupName: String,
    val groupColor: GroupColor,
    val currentDailyWagePaise: Long?,
    val photoFile: File?,
)

data class WorkerDetailState(
    val item: WorkerCardItem,
    val thisWeekBreakdown: PayBreakdown,
    val moneyHistory: List<MoneyEntry>,
    val lockedDates: Set<LocalDate>,
)

data class AddWorkerWizardState(
    val step: Int = 1, // 1=Photo, 2=Name, 3=Gender, 4=Group
    val photoBytes: ByteArray? = null,
    val name: String = "",
    val gender: Gender = Gender.MAN,
    val selectedGroupId: String? = null,
    val isBusy: Boolean = false,
    @StringRes val errorRes: Int? = null,
)

data class InviteDisplayState(
    val invite: FarmInvite,
    val qrBitmap: Bitmap,
)

data class WorkersGroupsUiState(
    val selectedTab: Int = 0, // 0=Workers, 1=Groups, 2=Family phones
    val searchQuery: String = "",
    val activeWorkers: List<WorkerCardItem> = emptyList(),
    val notComingWorkers: List<WorkerCardItem> = emptyList(),
    val groups: List<GroupListItem> = emptyList(),
    val members: List<Member> = emptyList(),
    val currentUid: String = "",
    val farmName: String = "",
    val isOwner: Boolean = false,
    val today: LocalDate = LocalDate.now(),
    val weekStart: LocalDate = LocalDate.now(),
    val workerDetail: WorkerDetailState? = null,
    val wizard: AddWorkerWizardState? = null,
    val inviteDisplay: InviteDisplayState? = null,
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
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkersGroupsUiState())
    val uiState: StateFlow<WorkersGroupsUiState> = _uiState.asStateFlow()

    private var selectedWorkerDetailId: String? = null
    private var fetchedWorkerHistory: List<MoneyEntry> = emptyList()
    private var initializedTab: Int? = null

    init {
        viewModelScope.launch {
            sessionSource.state.collect { session ->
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

    // ---- 4-Step Add Worker Wizard ----

    fun startAddWorkerWizard() {
        val groups = _uiState.value.groups
        if (groups.isEmpty()) {
            _uiState.update { it.copy(selectedTab = 1, messageRes = R.string.wg_no_groups) }
            return
        }
        _uiState.update {
            it.copy(
                wizard = AddWorkerWizardState(
                    step = 1,
                    selectedGroupId = groups.firstOrNull()?.group?.id,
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
        if (current.step < 4) {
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

    fun wizardSelectGroup(groupId: String) {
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
        val groupId = wizard.selectedGroupId ?: return
        if (wizard.isBusy) return
        if (wizard.name.trim().isEmpty()) {
            _uiState.update { it.copy(wizard = wizard.copy(step = 2, errorRes = R.string.error_name_required)) }
            return
        }

        _uiState.update { it.copy(wizard = wizard.copy(isBusy = true, errorRes = null)) }
        viewModelScope.launch {
            farmRepository.addWorker(
                farmId = farmId,
                name = wizard.name.trim(),
                gender = wizard.gender,
                groupId = groupId,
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
                        )
                    }
                    _uiState.update { it.copy(wizard = null) }
                },
                onFailure = {
                    _uiState.update { state ->
                        state.copy(wizard = state.wizard?.copy(isBusy = false, errorRes = R.string.error_generic))
                    }
                },
            )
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
        newGroupId: String,
        effectiveFrom: LocalDate,
    ) {
        val farmId = sessionSource.state.value.activeFarmId ?: return
        if (newName.trim().isEmpty()) {
            _uiState.update { it.copy(messageRes = R.string.error_name_required) }
            return
        }
        viewModelScope.launch {
            farmRepository.updateWorker(
                farmId = farmId,
                worker = worker,
                newName = newName.trim(),
                newGender = newGender,
                newGroupId = newGroupId,
                changeValidFrom = effectiveFrom,
            ).onFailure {
                _uiState.update { it.copy(messageRes = R.string.error_generic) }
            }
        }
    }

    fun updateWorkerPhoto(worker: Worker, uri: Uri) {
        val farmId = sessionSource.state.value.activeFarmId ?: return
        _uiState.update { it.copy(isBusy = true, messageRes = null) }
        viewModelScope.launch {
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
                            val res = if (err is PhotoTooLargeException) R.string.error_photo_too_large else R.string.error_generic
                            _uiState.update { it.copy(isBusy = false, messageRes = res) }
                        },
                    )
                },
                onFailure = { err ->
                    val res = if (err is PhotoTooLargeException) R.string.error_photo_too_large else R.string.error_generic
                    _uiState.update { it.copy(isBusy = false, messageRes = res) }
                },
            )
        }
    }

    fun setSpecialWage(workerId: String, specialRupees: Long?) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        val paise = specialRupees?.let { it * 100L }
        viewModelScope.launch {
            farmRepository.setWorkerSpecialWage(
                farmId = farmId,
                workerId = workerId,
                specialWagePaise = paise,
                actorRole = session.currentRole,
            ).onFailure { err ->
                val res = if (err is OwnerOnlyException) R.string.error_owner_only else R.string.error_generic
                _uiState.update { it.copy(messageRes = res) }
            }
        }
    }

    fun toggleWorkerStatus(worker: Worker) {
        val farmId = sessionSource.state.value.activeFarmId ?: return
        val next = if (worker.status == WorkerStatus.ACTIVE) WorkerStatus.NOT_COMING else WorkerStatus.ACTIVE
        viewModelScope.launch {
            farmRepository.setWorkerStatus(farmId, worker.id, next).onFailure {
                _uiState.update { it.copy(messageRes = R.string.error_generic) }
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
        viewModelScope.launch {
            moneyRepository.softDeleteMoneyEntry(farmId, entry.id).onSuccess {
                fetchedWorkerHistory = fetchedWorkerHistory.map {
                    if (it.id == entry.id) it.copy(deleted = true) else it
                }
                rebuildState(sessionSource.state.value)
            }.onFailure {
                _uiState.update { it.copy(messageRes = R.string.error_generic) }
            }
        }
    }

    // ---- Groups CRUD (Owner-only) ----

    fun addGroup(
        name: String,
        color: GroupColor,
        menRupees: Long,
        womenRupees: Long,
        validFrom: LocalDate,
    ) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        if (name.trim().isEmpty()) {
            _uiState.update { it.copy(messageRes = R.string.error_name_required) }
            return
        }
        if (menRupees <= 0L || womenRupees <= 0L) {
            _uiState.update { it.copy(messageRes = R.string.error_wage_required) }
            return
        }
        viewModelScope.launch {
            farmRepository.addGroup(
                farmId = farmId,
                name = name.trim(),
                color = color,
                menWagePaise = menRupees * 100L,
                womenWagePaise = womenRupees * 100L,
                validFrom = validFrom,
                actorRole = session.currentRole,
            ).onFailure { err ->
                val res = if (err is OwnerOnlyException) R.string.error_owner_only else R.string.error_generic
                _uiState.update { it.copy(messageRes = res) }
            }
        }
    }

    fun updateGroup(
        item: GroupListItem,
        newName: String,
        newColor: GroupColor,
        newMenRupees: Long,
        newWomenRupees: Long,
        wageValidFrom: LocalDate,
    ) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        if (newName.trim().isEmpty()) {
            _uiState.update { it.copy(messageRes = R.string.error_name_required) }
            return
        }
        if (newMenRupees <= 0L || newWomenRupees <= 0L) {
            _uiState.update { it.copy(messageRes = R.string.error_wage_required) }
            return
        }
        val newMenPaise = newMenRupees * 100L
        val newWomenPaise = newWomenRupees * 100L
        val wageChanged = newMenPaise != item.menWagePaise || newWomenPaise != item.womenWagePaise
        viewModelScope.launch {
            farmRepository.updateGroup(
                farmId = farmId,
                groupId = item.group.id,
                name = newName.trim(),
                color = newColor,
                newMenWagePaise = newMenPaise,
                newWomenWagePaise = newWomenPaise,
                wageValidFrom = wageValidFrom,
                wageChanged = wageChanged,
                actorRole = session.currentRole,
            ).onFailure { err ->
                val res = if (err is OwnerOnlyException) R.string.error_owner_only else R.string.error_generic
                _uiState.update { it.copy(messageRes = res) }
            }
        }
    }

    fun deleteGroup(item: GroupListItem) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        if (item.workerCount > 0) {
            _uiState.update { it.copy(messageRes = R.string.group_delete_blocked) }
            return
        }
        viewModelScope.launch {
            farmRepository.deleteGroup(
                farmId = farmId,
                groupId = item.group.id,
                workersInGroup = item.workerCount,
                actorRole = session.currentRole,
            ).onFailure { err ->
                val res = if (err is OwnerOnlyException) R.string.error_owner_only else R.string.error_generic
                _uiState.update { it.copy(messageRes = res) }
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
        if (_uiState.value.isGeneratingInvite) return

        _uiState.update { it.copy(isGeneratingInvite = true, messageRes = null) }
        viewModelScope.launch {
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
                onFailure = {
                    _uiState.update {
                        it.copy(isGeneratingInvite = false, messageRes = R.string.error_generic)
                    }
                },
            )
        }
    }

    fun dismissInviteDialog() {
        _uiState.update { it.copy(inviteDisplay = null) }
    }

    fun removeMember(targetUid: String) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        viewModelScope.launch {
            farmRepository.removeMember(
                farmId = farmId,
                targetUid = targetUid,
                actorRole = session.currentRole,
            ).onFailure { err ->
                val res = if (err is OwnerOnlyException) R.string.error_owner_only else R.string.error_generic
                _uiState.update { it.copy(messageRes = res) }
            }
        }
    }

    private fun rebuildState(session: FarmSessionState) {
        val wageResolver = session.wageResolver()
        val groupMap = session.groupById
        val query = _uiState.value.searchQuery.trim().lowercase()

        fun Worker.toCard(): WorkerCardItem {
            val g = groupMap[groupId]
            return WorkerCardItem(
                worker = this,
                groupName = g?.name.orEmpty(),
                groupColor = g?.color ?: GroupColor.VIOLET,
                currentDailyWagePaise = wageResolver.dayWagePaise(this, session.today),
                photoFile = session.photoFiles[id],
            )
        }

        val activeCards = session.activeWorkersOrdered
            .filter { query.isEmpty() || it.name.lowercase().contains(query) }
            .map { it.toCard() }
        val notComingCards = session.notComingWorkersOrdered
            .filter { query.isEmpty() || it.name.lowercase().contains(query) }
            .map { it.toCard() }

        val groupItems = session.groups.map { group ->
            val latestWage = session.groupWages
                .filter { it.groupId == group.id && !it.validFrom.isAfter(session.today) }
                .maxByOrNull { it.validFrom }
                ?: session.groupWages.filter { it.groupId == group.id }.maxByOrNull { it.validFrom }
            val count = session.workers.count { it.groupId == group.id }
            GroupListItem(
                group = group,
                menWagePaise = latestWage?.menWagePaise,
                womenWagePaise = latestWage?.womenWagePaise,
                workerCount = count,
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
                activeWorkers = activeCards,
                notComingWorkers = notComingCards,
                groups = groupItems,
                members = session.members,
                currentUid = session.authUser?.uid.orEmpty(),
                farmName = farmName,
                isOwner = session.isOwner,
                today = session.today,
                weekStart = session.currentWeek.start,
                workerDetail = detail,
            )
        }
    }
}
