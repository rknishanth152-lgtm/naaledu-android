package com.naaledu.app.ui.workers

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import com.naaledu.app.core.designsystem.NaaleduShape
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naaledu.app.R
import com.naaledu.app.core.designsystem.topHairline
import com.naaledu.app.core.designsystem.SegmentOption
import com.naaledu.app.core.designsystem.SegmentedToggle
import com.naaledu.app.core.designsystem.LocalReducedMotion
import com.naaledu.app.core.designsystem.MinTouchTarget
import com.naaledu.app.core.designsystem.NaaleduColors
import com.naaledu.app.core.designsystem.NaaleduIcons
import com.naaledu.app.core.designsystem.NaaleduMotion
import com.naaledu.app.core.designsystem.NaaleduTheme
import com.naaledu.app.core.designsystem.PrimaryBottomButton
import com.naaledu.app.core.designsystem.SemanticState
import com.naaledu.app.core.designsystem.StateBadge
import com.naaledu.app.core.designsystem.WorkerAvatar
import com.naaledu.app.core.designsystem.rememberFarmHaptics
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.DateFormatter
import com.naaledu.app.core.i18n.DayCountFormatter
import com.naaledu.app.core.i18n.RupeeFormatter
import com.naaledu.app.data.InviteQrHelper
import com.naaledu.app.domain.model.Gender
import com.naaledu.app.domain.model.GroupColor
import com.naaledu.app.domain.model.Member
import com.naaledu.app.domain.model.MemberRole
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.MoneyType
import com.naaledu.app.domain.model.WorkerStatus
import com.naaledu.app.ui.common.EffectiveDateChoiceRow
import com.naaledu.app.ui.common.GroupColorDot
import com.naaledu.app.ui.common.GroupSectionHeader
import com.naaledu.app.ui.common.LanguagePill
import com.naaledu.app.ui.common.NaaleduTopBar
import com.naaledu.app.ui.common.RupeeWageField
import com.naaledu.app.ui.common.rememberWorkerGridColumns
import com.naaledu.app.ui.common.safeBottomPadding
import java.time.LocalDate

private enum class WorkersSubView { MAIN, WIZARD, WORKER_DETAIL, GROUP_DETAIL }

@Composable
fun WorkersGroupsScreen(
    language: AppLanguage,
    initialTab: Int,
    onLanguageChange: (AppLanguage) -> Unit,
    onBackHome: () -> Unit,
    onOpenMoneyForWorker: (String) -> Unit,
    onAddOrJoinFarm: () -> Unit,
    onSignOut: () -> Unit,
    onOpenWorkerProfile: ((String) -> Unit)? = null,
    viewModel: WorkersGroupsViewModel = hiltViewModel(),
) {
    LaunchedEffect(initialTab) {
        viewModel.initialize(initialTab)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = rememberFarmHaptics()
    val reduceMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val enterOffsetPx = remember(density) { with(density) { 28.dp.roundToPx() } }
    val exitOffsetPx = remember(density) { with(density) { 16.dp.roundToPx() } }
    val context = LocalContext.current

    var showSettingsDialog by remember(uiState.activeFarmId) { mutableStateOf(false) }
    var showAddGroupDialog by remember(uiState.activeFarmId) { mutableStateOf(false) }
    var editGroupTarget by remember(uiState.activeFarmId) { mutableStateOf<GroupListItem?>(null) }
    var deleteGroupTarget by remember(uiState.activeFarmId) { mutableStateOf<GroupListItem?>(null) }
    var removeMemberTarget by remember(uiState.activeFarmId) { mutableStateOf<Member?>(null) }

    // Camera + Photo Picker launchers shared by Add Worker Wizard & Worker Detail
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var photoTargetIsDetail by remember { mutableStateOf(false) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            if (photoTargetIsDetail) {
                uiState.workerDetail?.let { viewModel.updateWorkerPhoto(it.item.worker, uri) }
            } else {
                viewModel.onWizardPhotoPicked(uri)
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            if (photoTargetIsDetail) {
                uiState.workerDetail?.let { viewModel.updateWorkerPhoto(it.item.worker, uri) }
            } else {
                viewModel.onWizardPhotoPicked(uri)
            }
        }
    }

    fun launchCamera(forDetail: Boolean) {
        photoTargetIsDetail = forDetail
        runCatching {
            val uri = viewModel.createTempCameraUri()
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }.onFailure {
            haptics.reject()
        }
    }

    fun launchGallery(forDetail: Boolean) {
        photoTargetIsDetail = forDetail
        galleryLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    val activeWizard = uiState.wizard
    val activeWorkerDetail = uiState.workerDetail
    val activeGroupDetail = uiState.groupDetail

    // Retain last sub-view state during AnimatedContent exit so closing slides out cleanly.
    var lastWizard by remember { mutableStateOf<AddWorkerWizardState?>(null) }
    if (activeWizard != null) lastWizard = activeWizard
    var lastWorkerDetail by remember { mutableStateOf<WorkerDetailState?>(null) }
    if (activeWorkerDetail != null) lastWorkerDetail = activeWorkerDetail
    var lastGroupDetail by remember { mutableStateOf<GroupDetailState?>(null) }
    if (activeGroupDetail != null) lastGroupDetail = activeGroupDetail

    val currentSubView = when {
        activeWizard != null -> WorkersSubView.WIZARD
        activeWorkerDetail != null -> WorkersSubView.WORKER_DETAIL
        activeGroupDetail != null -> WorkersSubView.GROUP_DETAIL
        else -> WorkersSubView.MAIN
    }

    AnimatedContent(
        targetState = currentSubView,
        transitionSpec = {
            if (targetState != WorkersSubView.MAIN && initialState == WorkersSubView.MAIN) {
                NaaleduMotion.navForwardTransform(reduceMotion, enterOffsetPx, exitOffsetPx)
            } else {
                NaaleduMotion.navPopTransform(reduceMotion, enterOffsetPx, exitOffsetPx)
            }
        },
        contentKey = { it },
        label = "workers_subview",
    ) { targetView ->
        when (targetView) {
            // Sub-view 1: 5-step Add Worker Wizard (Photo, Name, Gender, Group [optional], Daily wage)
            WorkersSubView.WIZARD -> {
                val wizard = activeWizard ?: lastWizard
                if (wizard != null) {
                    AddWorkerWizardView(
                        wizard = wizard,
                        groups = uiState.groups,
                        onBack = {
                            haptics.segmentTick()
                            viewModel.wizardBack()
                        },
                        onTakePhoto = { launchCamera(forDetail = false) },
                        onPickGallery = { launchGallery(forDetail = false) },
                        onNext = {
                            haptics.segmentTick()
                            viewModel.wizardNext()
                        },
                        onNameChange = viewModel::wizardUpdateName,
                        onSelectGender = {
                            haptics.segmentTick()
                            viewModel.wizardSelectGender(it)
                        },
                        onSelectGroup = {
                            haptics.segmentTick()
                            viewModel.wizardSelectGroup(it)
                        },
                        onWageChange = viewModel::wizardUpdateWage,
                        onSave = {
                            haptics.confirm()
                            viewModel.wizardSaveWorker()
                        },
                    )
                }
            }

            // Sub-view 2: Worker Detail
            WorkersSubView.WORKER_DETAIL -> {
                val detail = activeWorkerDetail ?: lastWorkerDetail
                if (detail != null) {
                    WorkerDetailView(
                        detail = detail,
                        groups = uiState.groups,
                        isOwner = uiState.isOwner,
                        today = uiState.today,
                        weekStart = uiState.weekStart,
                        language = language,
                        onBack = {
                            haptics.segmentTick()
                            viewModel.closeWorkerDetail()
                        },
                        onGiveMoney = {
                            haptics.segmentTick()
                            onOpenMoneyForWorker(detail.item.worker.id)
                        },
                        onTakePhoto = { launchCamera(forDetail = true) },
                        onPickGallery = { launchGallery(forDetail = true) },
                        onUpdateWorker = { name, gender, groupId, fromDate ->
                            haptics.confirm()
                            viewModel.updateWorkerDetails(detail.item.worker, name, gender, groupId, fromDate)
                        },
                        onChangeWage = { rupees, fromDate ->
                            haptics.confirm()
                            viewModel.setWorkerDailyWage(detail.item.worker.id, rupees, fromDate)
                        },
                        onToggleStatus = {
                            haptics.confirm()
                            viewModel.toggleWorkerStatus(detail.item.worker)
                        },
                        onRequestDeleteWorker = {
                            haptics.segmentTick()
                            viewModel.requestDeleteWorker(detail.item.worker)
                        },
                        onDeleteMoneyEntry = { entry ->
                            haptics.confirm()
                            viewModel.softDeleteMoneyEntry(entry)
                        },
                    )
                }
            }

            // Sub-view 3: Group Detail (+ Add Workers multi-select picker)
            WorkersSubView.GROUP_DETAIL -> {
                val detail = activeGroupDetail ?: lastGroupDetail
                if (detail != null) {
                    GroupDetailView(
                        detail = detail,
                        isOwner = uiState.isOwner,
                        onBack = {
                            haptics.segmentTick()
                            viewModel.closeGroupDetail()
                        },
                        onEditGroup = { item ->
                            haptics.segmentTick()
                            editGroupTarget = item
                        },
                        onRemoveWorker = { workerId ->
                            haptics.confirm()
                            viewModel.removeWorkerFromGroup(workerId)
                        },
                        onAssignWorkers = { workerIds ->
                            haptics.confirm()
                            viewModel.assignWorkersToGroup(detail.group.id, workerIds)
                        },
                        onOpenWorker = { workerId ->
                            haptics.segmentTick()
                            if (onOpenWorkerProfile != null) {
                                onOpenWorkerProfile(workerId)
                            } else {
                                viewModel.openWorkerDetail(workerId)
                            }
                        },
                    )
                }
            }

            // Main Screen 6: Workers | Groups | Family + Settings
            WorkersSubView.MAIN -> {
            Scaffold(
                containerColor = NaaleduColors.PaperCanvas,
                topBar = {
                    NaaleduTopBar(
                        title = stringResource(R.string.wg_title),
                        onBack = onBackHome,
                        actions = {
                            IconButton(
                                onClick = {
                                    haptics.segmentTick()
                                    showSettingsDialog = true
                                },
                                modifier = Modifier.defaultMinSize(minWidth = MinTouchTarget, minHeight = MinTouchTarget),
                            ) {
                                Icon(
                                    imageVector = NaaleduIcons.Settings,
                                    contentDescription = stringResource(R.string.wg_settings),
                                    tint = NaaleduColors.InkPrimary,
                                )
                            }
                        },
                    )
                },
                bottomBar = {
                    val showBottomBar = uiState.selectedTab in 0..2
                    if (showBottomBar) {
                        Surface(
                            color = NaaleduColors.CardSurface,
                            modifier = Modifier.topHairline(NaaleduColors.BorderHairline),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(16.dp),
                            ) {
                                when (uiState.selectedTab) {
                                    0 -> PrimaryBottomButton(
                                        text = stringResource(R.string.worker_add),
                                        icon = NaaleduIcons.PersonAdd,
                                        containerColor = NaaleduColors.PresentInk,
                                        onClick = {
                                            haptics.segmentTick()
                                            viewModel.startAddWorkerWizard()
                                        },
                                    )
                                    1 -> PrimaryBottomButton(
                                        text = stringResource(R.string.group_add),
                                        icon = NaaleduIcons.Plus,
                                        containerColor = NaaleduColors.PresentInk,
                                        onClick = {
                                            haptics.segmentTick()
                                            showAddGroupDialog = true
                                        },
                                    )
                                    else -> PrimaryBottomButton(
                                        text = stringResource(R.string.family_invite),
                                        icon = NaaleduIcons.QrCode,
                                        containerColor = NaaleduColors.AdvanceInk,
                                        enabled = !uiState.isGeneratingInvite,
                                        onClick = {
                                            haptics.segmentTick()
                                            viewModel.generateInvite()
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                        .imePadding(),
                ) {
                    // 3-segment tab bar: Workers | Groups | Family
                    val workersLabel = stringResource(R.string.wg_tab_workers)
                    val groupsLabel = stringResource(R.string.wg_tab_groups)
                    val familyLabel = stringResource(R.string.wg_tab_family)
                    val tabOptions = remember(workersLabel, groupsLabel, familyLabel) {
                        listOf(workersLabel, groupsLabel, familyLabel).mapIndexed { idx, label ->
                            SegmentOption(
                                value = idx,
                                label = label,
                                icon = null,
                                fill = NaaleduColors.InkPrimary,
                                ink = NaaleduColors.InkSecondary,
                            )
                        }
                    }
                    // NaaleduCraft tactile toggle (no M3 checkmark, which ate ~30dp per segment and
                    // truncated the Tamil "Family" tab at 1.3x).
                    SegmentedToggle(
                        options = tabOptions,
                        selected = uiState.selectedTab,
                        onSelect = { idx ->
                            haptics.segmentTick()
                            viewModel.selectTab(idx)
                        },
                        labelMaxLines = 2,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )

                    uiState.messageRes?.let { res ->
                        Surface(
                            color = NaaleduColors.WarningSurface,
                            shape = NaaleduShape.Key,
                            border = BorderStroke(1.dp, NaaleduColors.WarningInk),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(res),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = NaaleduColors.WarningInk,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = viewModel::dismissMessage) {
                                    Text(stringResource(R.string.common_close), color = NaaleduColors.WarningInk)
                                }
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = uiState.selectedTab,
                        transitionSpec = { NaaleduMotion.localeFadeTransform(reduceMotion) },
                        contentKey = { it },
                        modifier = Modifier.weight(1f),
                        label = "workers_tab_content",
                    ) { targetTab ->
                        when (targetTab) {
                            0 -> WorkersTabContent(
                                uiState = uiState,
                                onSearchChange = viewModel::updateSearch,
                                onOpenWorker = { workerId ->
                                    haptics.segmentTick()
                                    if (onOpenWorkerProfile != null) {
                                        onOpenWorkerProfile(workerId)
                                    } else {
                                        viewModel.openWorkerDetail(workerId)
                                    }
                                },
                            )
                            1 -> GroupsTabContent(
                                uiState = uiState,
                                onOpenGroup = { groupId ->
                                    haptics.segmentTick()
                                    viewModel.openGroupDetail(groupId)
                                },
                            )
                            else -> FamilyPhonesTabContent(
                                uiState = uiState,
                                onRemoveMember = { member ->
                                    haptics.segmentTick()
                                    removeMemberTarget = member
                                },
                            )
                        }
                    }
                }
            }
        }
        }
    }

    // Add Group Dialog (Owner & Family Member)
    if (showAddGroupDialog) {
        GroupEditorDialog(
            existing = null,
            onDismiss = { showAddGroupDialog = false },
            onSave = { name, color ->
                haptics.confirm()
                viewModel.addGroup(name, color)
                showAddGroupDialog = false
            },
            onRequestDelete = null,
        )
    }

    // Edit Group Dialog (Owner & Family Member; Delete group action stays Owner-only)
    editGroupTarget?.let { target ->
        GroupEditorDialog(
            existing = target,
            onDismiss = { editGroupTarget = null },
            onSave = { name, color ->
                haptics.confirm()
                viewModel.updateGroup(target, name, color)
                editGroupTarget = null
            },
            onRequestDelete = if (uiState.isOwner) {
                {
                    haptics.segmentTick()
                    editGroupTarget = null
                    deleteGroupTarget = target
                }
            } else {
                null
            },
        )
    }

    // Delete Group confirmation (gracefully unassigns workers to Ungrouped)
    deleteGroupTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteGroupTarget = null },
            containerColor = NaaleduColors.CardSurface,
            title = { Text(stringResource(R.string.group_delete)) },
            text = {
                Text(
                    if (target.workerCount > 0) {
                        pluralStringResource(
                            R.plurals.group_delete_confirm_with_workers,
                            target.workerCount,
                            target.group.name,
                            target.workerCount,
                        )
                    } else {
                        stringResource(R.string.group_delete_confirm_empty, target.group.name)
                    },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.confirm()
                        viewModel.deleteGroup(target)
                        deleteGroupTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NaaleduColors.CutInk),
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteGroupTarget = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    // Delete Worker confirmation (hard-delete if no history, safe soft-delete if records exist)
    uiState.deleteWorkerPrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = viewModel::dismissDeleteWorkerPrompt,
            containerColor = NaaleduColors.CardSurface,
            title = {
                Text(
                    text = stringResource(R.string.worker_delete_confirm_title, prompt.workerName),
                    color = NaaleduColors.CutInk,
                )
            },
            text = {
                Text(
                    text = stringResource(
                        if (prompt.hasHistory) R.string.worker_delete_confirm_soft else R.string.worker_delete_confirm_hard,
                        prompt.workerName,
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.confirm()
                        viewModel.confirmDeleteWorker()
                    },
                    enabled = !uiState.isBusy,
                    modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                    colors = ButtonDefaults.buttonColors(containerColor = NaaleduColors.CutInk),
                ) {
                    Text(stringResource(R.string.worker_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissDeleteWorkerPrompt,
                    modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    // Remove family member confirmation (Owner-only)
    removeMemberTarget?.let { member ->
        AlertDialog(
            onDismissRequest = { removeMemberTarget = null },
            containerColor = NaaleduColors.CardSurface,
            title = { Text(stringResource(R.string.family_remove_member)) },
            text = { Text(stringResource(R.string.family_remove_confirm, member.displayName)) },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.confirm()
                        viewModel.removeMember(member.uid)
                        removeMemberTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NaaleduColors.CutInk),
                ) {
                    Text(stringResource(R.string.family_remove_member))
                }
            },
            dismissButton = {
                TextButton(onClick = { removeMemberTarget = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    // 24h 6-digit + QR + WhatsApp Invite Dialog
    uiState.inviteDisplay?.let { display ->
        var copied by remember(display.invite.code) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = viewModel::dismissInviteDialog,
            containerColor = NaaleduColors.CardSurface,
            title = { Text(stringResource(R.string.family_code_title)) },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = display.invite.code.chunked(3).joinToString(" "),
                        style = NaaleduTheme.type.amountHero,
                        color = NaaleduColors.AdvanceInk,
                    )
                    Text(
                        text = stringResource(R.string.family_code_valid),
                        style = MaterialTheme.typography.bodySmall,
                        color = NaaleduColors.InkSecondary,
                    )
                    Image(
                        bitmap = display.qrBitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.family_qr_cd),
                        modifier = Modifier
                            .size(200.dp)
                            .border(1.dp, NaaleduColors.BorderHairline, MaterialTheme.shapes.medium)
                            .padding(8.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("code", display.invite.code))
                                copied = true
                                haptics.confirm()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = MinTouchTarget),
                        ) {
                            Text(
                                text = stringResource(
                                    if (copied) R.string.family_code_copied else R.string.family_copy_code,
                                ),
                                maxLines = 1,
                            )
                        }
                        Button(
                            onClick = {
                                haptics.confirm()
                                val intent = InviteQrHelper.buildWhatsAppShareIntent(
                                    context = context,
                                    farmName = display.invite.farmName,
                                    code = display.invite.code,
                                )
                                context.startActivity(intent)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = MinTouchTarget),
                            colors = ButtonDefaults.buttonColors(containerColor = NaaleduColors.PresentInk),
                        ) {
                            Icon(NaaleduIcons.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.family_share_whatsapp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissInviteDialog) {
                    Text(stringResource(R.string.common_close))
                }
            },
        )
    }

    // Settings Dialog (per-device language, add/join farm, sign out)
    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            containerColor = NaaleduColors.CardSurface,
            title = { Text(stringResource(R.string.settings_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_language),
                            style = MaterialTheme.typography.titleMedium,
                            color = NaaleduColors.InkPrimary,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                        )
                        LanguagePill(
                            language = language,
                            onToggle = {
                                haptics.segmentTick()
                                onLanguageChange(it)
                            },
                        )
                    }
                    HorizontalDivider(color = NaaleduColors.BorderHairline)
                    OutlinedButton(
                        onClick = {
                            showSettingsDialog = false
                            onAddOrJoinFarm()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = MinTouchTarget),
                        shape = NaaleduShape.Key,
                        border = BorderStroke(1.5.dp, NaaleduColors.BorderStrong),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NaaleduColors.InkPrimary),
                    ) {
                        Text(
                            text = stringResource(R.string.onb_add_another_farm),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            showSettingsDialog = false
                            onSignOut()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = MinTouchTarget),
                        shape = NaaleduShape.Key,
                        border = BorderStroke(1.5.dp, NaaleduColors.CutInk),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NaaleduColors.CutInk),
                    ) {
                        Text(
                            text = stringResource(R.string.onb_sign_out),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showSettingsDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                ) {
                    Text(stringResource(R.string.common_close))
                }
            },
        )
    }
}

@Composable
private fun WorkersTabContent(
    uiState: WorkersGroupsUiState,
    onSearchChange: (String) -> Unit,
    onOpenWorker: (String) -> Unit,
) {
    val gridColumns = rememberWorkerGridColumns()
    val reduceMotion = LocalReducedMotion.current

    LazyVerticalGrid(
        columns = GridCells.Fixed(gridColumns),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "search", span = { GridItemSpan(gridColumns) }, contentType = "search") {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text(stringResource(R.string.worker_search_hint)) },
                leadingIcon = { Icon(NaaleduIcons.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (uiState.activeWorkers.isEmpty() && uiState.notComingWorkers.isEmpty()) {
            item(key = "empty_workers", span = { GridItemSpan(gridColumns) }, contentType = "empty") {
                Surface(
                    color = NaaleduColors.CardSurface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                ) {
                    Text(
                        text = stringResource(R.string.wg_no_workers),
                        style = MaterialTheme.typography.bodyLarge,
                        color = NaaleduColors.InkSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                    )
                }
            }
        }

        if (uiState.hasGroups && uiState.activeWorkerSections.isNotEmpty()) {
            uiState.activeWorkerSections.forEach { section ->
                item(
                    key = "wg_grp_${section.groupId ?: "ungrouped"}",
                    span = { GridItemSpan(gridColumns) },
                    contentType = "group_header",
                ) {
                    GroupSectionHeader(
                        groupName = section.groupName,
                        groupColor = section.groupColor,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                items(
                    items = section.workers,
                    key = { it.worker.id },
                    contentType = { "active_worker_tile" },
                ) { item ->
                    WorkerGridCard(
                        item = item,
                        faded = false,
                        onClick = { onOpenWorker(item.worker.id) },
                        modifier = Modifier.animateItem(
                            placementSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ItemPlacementSpring),
                        ),
                    )
                }
            }
        } else {
            items(
                items = uiState.activeWorkers,
                key = { it.worker.id },
                contentType = { "active_worker_tile" },
            ) { item ->
                WorkerGridCard(
                    item = item,
                    faded = false,
                    onClick = { onOpenWorker(item.worker.id) },
                    modifier = Modifier.animateItem(
                        placementSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ItemPlacementSpring),
                    ),
                )
            }
        }

        if (uiState.notComingWorkers.isNotEmpty()) {
            item(key = "not_coming_hdr", span = { GridItemSpan(gridColumns) }, contentType = "section_header") {
                Text(
                    text = stringResource(R.string.worker_not_coming_section, uiState.notComingWorkers.size),
                    style = MaterialTheme.typography.titleSmall,
                    color = NaaleduColors.InkMuted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(
                items = uiState.notComingWorkers,
                key = { "nc_${it.worker.id}" },
                contentType = { "not_coming_worker_tile" },
            ) { item ->
                WorkerGridCard(
                    item = item,
                    faded = true,
                    onClick = { onOpenWorker(item.worker.id) },
                    modifier = Modifier.animateItem(
                        placementSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ItemPlacementSpring),
                    ),
                )
            }
        }
    }
}

@Composable
private fun WorkerGridCard(
    item: WorkerCardItem,
    faded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minWidth = 88.dp)
            .clip(NaaleduShape.Tile)
            .background(if (faded) NaaleduColors.AbsentSurface else androidx.compose.ui.graphics.Color.Transparent)
            .border(1.dp, NaaleduColors.BorderHairline, NaaleduShape.Tile)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        ) {
            WorkerAvatar(
                name = item.worker.name,
                groupColor = NaaleduColors.groupOrNeutral(item.groupColor),
                contentDescription = stringResource(R.string.worker_photo_cd, item.worker.name),
                photoFile = item.photoFile,
                size = maxWidth,
                faded = faded,
                square = true,
            )
        }
        Text(
            text = item.worker.name,
            style = MaterialTheme.typography.labelLarge,
            color = NaaleduColors.InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        item.currentDailyWagePaise?.let { wage ->
            Text(
                text = RupeeFormatter.format(wage),
                style = NaaleduTheme.type.numericLabel,
                color = NaaleduColors.InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GroupsTabContent(
    uiState: WorkersGroupsUiState,
    onOpenGroup: (String) -> Unit,
) {
    val reduceMotion = LocalReducedMotion.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (uiState.groups.isEmpty()) {
            item(key = "empty_groups", contentType = "empty") {
                Surface(
                    color = NaaleduColors.CardSurface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                ) {
                    Text(
                        text = stringResource(R.string.wg_no_groups),
                        style = MaterialTheme.typography.bodyLarge,
                        color = NaaleduColors.InkSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                    )
                }
            }
        } else {
            items(
                items = uiState.groups,
                key = { it.group.id },
                contentType = { "group_card" },
            ) { item ->
                val accent = NaaleduColors.group(item.group.color)
                Surface(
                    color = NaaleduColors.PaperCanvas,
                    modifier = Modifier
                        .animateItem(placementSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ItemPlacementSpring))
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 72.dp)
                        .clip(NaaleduShape.Key)
                        .clickable(role = Role.Button) { onOpenGroup(item.group.id) }
                        .drawBehind {
                            drawLine(
                                NaaleduColors.BorderHairline,
                                Offset(0f, size.height),
                                Offset(size.width, size.height),
                                1.dp.toPx(),
                            )
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(accent.copy(alpha = 0.12f))
                                .border(2.dp, accent, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                NaaleduIcons.People,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = item.group.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = NaaleduColors.InkPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = pluralStringResource(
                                    R.plurals.group_workers_count_plural,
                                    item.workerCount,
                                    item.workerCount,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = NaaleduColors.InkMuted,
                            )
                        }
                        Icon(
                            imageVector = NaaleduIcons.ChevronRight,
                            contentDescription = null,
                            tint = NaaleduColors.InkMuted,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FamilyPhonesTabContent(
    uiState: WorkersGroupsUiState,
    onRemoveMember: (Member) -> Unit,
) {
    val reduceMotion = LocalReducedMotion.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(
            items = uiState.members,
            key = { it.uid },
            contentType = { "family_member" },
        ) { member ->
            val isSelf = member.uid == uiState.currentUid
            val syncText = formatLastSync(member.lastSyncAtEpochMs)
            Surface(
                color = NaaleduColors.CardSurface,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                modifier = Modifier.animateItem(
                    placementSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ItemPlacementSpring),
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (member.role == MemberRole.OWNER) {
                                    NaaleduColors.PresentSurface
                                } else {
                                    NaaleduColors.AdvanceSurface
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = NaaleduIcons.Phone,
                            contentDescription = null,
                            tint = if (member.role == MemberRole.OWNER) {
                                NaaleduColors.PresentInk
                            } else {
                                NaaleduColors.AdvanceInk
                            },
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = member.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = NaaleduColors.InkPrimary,
                            )
                            if (isSelf) {
                                Surface(
                                    color = NaaleduColors.PaperSubtle,
                                    shape = RoundedCornerShape(50),
                                ) {
                                    Text(
                                        text = stringResource(R.string.family_you_tag),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NaaleduColors.InkSecondary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            text = stringResource(
                                if (member.role == MemberRole.OWNER) {
                                    R.string.family_role_owner
                                } else {
                                    R.string.family_role_member
                                },
                            ) + " · " + syncText,
                            style = MaterialTheme.typography.bodySmall,
                            color = NaaleduColors.InkSecondary,
                        )
                    }
                    if (uiState.isOwner && !isSelf && member.role != MemberRole.OWNER) {
                        OutlinedButton(
                            onClick = { onRemoveMember(member) },
                            modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                            border = BorderStroke(1.dp, NaaleduColors.CutInk),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NaaleduColors.CutInk),
                        ) {
                            Text(stringResource(R.string.family_remove_member))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun formatLastSync(lastSyncAtEpochMs: Long?): String {
    if (lastSyncAtEpochMs == null) return stringResource(R.string.family_synced_never)
    val diffMs = (System.currentTimeMillis() - lastSyncAtEpochMs).coerceAtLeast(0L)
    val mins = diffMs / 60_000L
    return when {
        mins < 2L -> stringResource(R.string.family_synced_just_now)
        mins < 60L -> stringResource(R.string.family_synced_minutes_ago, mins)
        mins < 24 * 60L -> stringResource(R.string.family_synced_hours_ago, mins / 60L)
        else -> stringResource(R.string.family_synced_days_ago, mins / (24 * 60L))
    }
}

@Composable
private fun AddWorkerWizardView(
    wizard: AddWorkerWizardState,
    groups: List<GroupListItem>,
    onBack: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickGallery: () -> Unit,
    onNext: () -> Unit,
    onNameChange: (String) -> Unit,
    onSelectGender: (Gender) -> Unit,
    onSelectGroup: (String?) -> Unit,
    onWageChange: (String) -> Unit,
    onSave: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val reduceMotion = LocalReducedMotion.current
    val animatedProgress by animateFloatAsState(
        targetValue = (wizard.step.toFloat() / WIZARD_STEP_COUNT.toFloat()).coerceIn(0f, 1f),
        animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.SpatialDefault),
        label = "wizard_progress",
    )

    Scaffold(
        containerColor = NaaleduColors.PaperCanvas,
        topBar = {
            NaaleduTopBar(
                title = stringResource(R.string.worker_add),
                subtitle = stringResource(R.string.worker_wizard_step, wizard.step),
                onBack = onBack,
                backContentDescription = stringResource(R.string.common_back),
            )
        },
        bottomBar = {
            Surface(
                color = NaaleduColors.CardSurface,
                modifier = Modifier.topHairline(NaaleduColors.BorderHairline),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        // Ride above the keyboard on Step 2 (Name) & Step 5 (Daily wage).
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                        .padding(16.dp),
                ) {
                    if (wizard.step < WIZARD_STEP_COUNT) {
                        PrimaryBottomButton(
                            text = if (wizard.step == 1 && wizard.photoBytes == null) {
                                stringResource(R.string.worker_photo_skip)
                            } else {
                                stringResource(R.string.common_next)
                            },
                            enabled = !wizard.isBusy,
                            onClick = onNext,
                        )
                    } else {
                        PrimaryBottomButton(
                            text = stringResource(R.string.common_save),
                            icon = NaaleduIcons.Check,
                            enabled = !wizard.isBusy && wizard.wageDigits.isNotEmpty(),
                            onClick = onSave,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 5-step smooth animated progress rail (draw-phase fill, zero per-frame recomposition)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .drawBehind {
                        val r = 3.dp.toPx()
                        drawRoundRect(
                            color = NaaleduColors.BorderHairline,
                            cornerRadius = CornerRadius(r, r),
                        )
                        drawRoundRect(
                            color = NaaleduColors.PresentInk,
                            size = Size(size.width * animatedProgress, size.height),
                            cornerRadius = CornerRadius(r, r),
                        )
                        // Subtle segment notches at 1/5..4/5
                        val notchW = 3.dp.toPx()
                        for (i in 1 until WIZARD_STEP_COUNT) {
                            val x = size.width * (i.toFloat() / WIZARD_STEP_COUNT) - notchW / 2f
                            drawRect(
                                color = NaaleduColors.PaperCanvas,
                                topLeft = Offset(x, 0f),
                                size = Size(notchW, size.height),
                            )
                        }
                    },
            )
            AnimatedContent(
                targetState = wizard.step,
                transitionSpec = {
                    NaaleduMotion.wizardStepTransform(
                        forward = targetState > initialState,
                        reduceMotion = reduceMotion,
                    )
                },
                contentKey = { it },
                label = "wizard_step_content",
            ) { targetStep ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (targetStep) {
                1 -> {
                    Text(
                        text = stringResource(R.string.worker_step_photo),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = NaaleduColors.InkPrimary,
                    )
                    wizard.photoBytes?.let { bytes ->
                        val previewBitmap = remember(bytes) {
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }
                        if (previewBitmap != null) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Image(
                                    bitmap = previewBitmap.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(144.dp)
                                        .clip(NaaleduShape.Photo)
                                        .border(3.dp, NaaleduColors.PresentInk, NaaleduShape.Photo),
                                )
                                StateBadge(
                                    state = SemanticState.PRESENT,
                                    text = stringResource(
                                        R.string.worker_photo_selected,
                                        (bytes.size / 1024).coerceAtLeast(1),
                                    ),
                                )
                            }
                        }
                    }
                    Button(
                        onClick = onTakePhoto,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 60.dp),
                        shape = NaaleduShape.Key,
                        colors = ButtonDefaults.buttonColors(containerColor = NaaleduColors.PresentInk),
                    ) {
                        Icon(NaaleduIcons.Camera, contentDescription = null)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.worker_step_photo), style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onPickGallery,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 60.dp),
                        shape = NaaleduShape.Key,
                        border = BorderStroke(1.5.dp, NaaleduColors.BorderStrong),
                    ) {
                        Icon(NaaleduIcons.PhotoLibrary, contentDescription = null)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.worker_photo_gallery), style = MaterialTheme.typography.labelLarge)
                    }
                }
                2 -> {
                    Text(
                        text = stringResource(R.string.worker_step_name),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = NaaleduColors.InkPrimary,
                    )
                    OutlinedTextField(
                        value = wizard.name,
                        onValueChange = onNameChange,
                        placeholder = { Text(stringResource(R.string.worker_name_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                3 -> {
                    Text(
                        text = stringResource(R.string.worker_step_gender),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = NaaleduColors.InkPrimary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        GenderBigChoice(
                            label = stringResource(R.string.gender_man),
                            selected = wizard.gender == Gender.MAN,
                            onClick = { onSelectGender(Gender.MAN) },
                            modifier = Modifier.weight(1f),
                        )
                        GenderBigChoice(
                            label = stringResource(R.string.gender_woman),
                            selected = wizard.gender == Gender.WOMAN,
                            onClick = { onSelectGender(Gender.WOMAN) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                4 -> {
                    Text(
                        text = stringResource(R.string.worker_step_group),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = NaaleduColors.InkPrimary,
                    )
                    Text(
                        text = stringResource(R.string.worker_step_group_hint),
                        style = MaterialTheme.typography.bodyLarge,
                        color = NaaleduColors.InkSecondary,
                    )
                    val noGroupSelected = wizard.selectedGroupId == null
                    Surface(
                        onClick = { onSelectGroup(null) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 68.dp),
                        shape = MaterialTheme.shapes.large,
                        color = if (noGroupSelected) NaaleduColors.PresentSurface else NaaleduColors.CardSurface,
                        border = BorderStroke(
                            if (noGroupSelected) 2.dp else 1.dp,
                            if (noGroupSelected) NaaleduColors.PresentInk else NaaleduColors.BorderHairline,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            GroupColorDot(color = null)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.group_none),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = NaaleduColors.InkPrimary,
                                )
                                Text(
                                    text = stringResource(R.string.group_none_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NaaleduColors.InkMuted,
                                )
                            }
                            if (noGroupSelected) {
                                Icon(
                                    imageVector = NaaleduIcons.Check,
                                    contentDescription = null,
                                    tint = NaaleduColors.PresentInk,
                                )
                            }
                        }
                    }
                    groups.forEach { groupItem ->
                        val selected = wizard.selectedGroupId == groupItem.group.id
                        Surface(
                            onClick = { onSelectGroup(groupItem.group.id) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 68.dp),
                            shape = MaterialTheme.shapes.large,
                            color = if (selected) NaaleduColors.PresentSurface else NaaleduColors.CardSurface,
                            border = BorderStroke(
                                if (selected) 2.dp else 1.dp,
                                if (selected) NaaleduColors.PresentInk else NaaleduColors.BorderHairline,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                GroupColorDot(color = groupItem.group.color)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = groupItem.group.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = NaaleduColors.InkPrimary,
                                    )
                                    Text(
                                        text = pluralStringResource(
                                            R.plurals.group_workers_count_plural,
                                            groupItem.workerCount,
                                            groupItem.workerCount,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NaaleduColors.InkMuted,
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = NaaleduIcons.Check,
                                        contentDescription = null,
                                        tint = NaaleduColors.PresentInk,
                                    )
                                }
                            }
                        }
                    }
                }
                else -> {
                    Text(
                        text = stringResource(R.string.worker_step_wage),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = NaaleduColors.InkPrimary,
                    )
                    Text(
                        text = stringResource(R.string.worker_wage_hint),
                        style = MaterialTheme.typography.bodyLarge,
                        color = NaaleduColors.InkSecondary,
                    )
                    RupeeWageField(
                        digits = wizard.wageDigits,
                        onDigitsChange = onWageChange,
                        contentDescription = stringResource(R.string.worker_wage_label),
                        autoFocus = true,
                    )
                }
                    }
                }
            }

            wizard.errorRes?.let { res ->
                Surface(
                    color = NaaleduColors.CutSurface,
                    shape = NaaleduShape.Key,
                    border = BorderStroke(1.dp, NaaleduColors.CutInk),
                ) {
                    Text(
                        text = stringResource(res),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NaaleduColors.CutInk,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GenderBigChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 80.dp),
        shape = MaterialTheme.shapes.large,
        color = if (selected) NaaleduColors.PresentSurface else NaaleduColors.CardSurface,
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) NaaleduColors.PresentInk else NaaleduColors.BorderStrong,
        ),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(16.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleLarge,
                color = if (selected) NaaleduColors.PresentInk else NaaleduColors.InkPrimary,
            )
        }
    }
}

@Composable
private fun WorkerDetailView(
    detail: WorkerDetailState,
    groups: List<GroupListItem>,
    isOwner: Boolean,
    today: LocalDate,
    weekStart: LocalDate,
    language: AppLanguage,
    onBack: () -> Unit,
    onGiveMoney: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickGallery: () -> Unit,
    onUpdateWorker: (String, Gender, String?, LocalDate) -> Unit,
    onChangeWage: (Long, LocalDate) -> Unit,
    onToggleStatus: () -> Unit,
    onRequestDeleteWorker: () -> Unit,
    onDeleteMoneyEntry: (MoneyEntry) -> Unit,
) {
    BackHandler(onBack = onBack)

    var showEditDialog by remember { mutableStateOf(false) }
    var showWageDialog by remember { mutableStateOf(false) }
    var showPhotoDialog by remember { mutableStateOf(false) }

    val worker = detail.item.worker
    val groupLabel = detail.item.groupName ?: stringResource(R.string.group_none)

    Scaffold(
        containerColor = NaaleduColors.PaperCanvas,
        topBar = {
            NaaleduTopBar(
                title = worker.name,
                subtitle = groupLabel,
                onBack = onBack,
                backContentDescription = stringResource(R.string.common_back),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 14.dp,
                bottom = safeBottomPadding(innerPadding, extra = 28.dp),
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "profile_card", contentType = "profile") {
                Surface(
                    color = NaaleduColors.CardSurface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            WorkerAvatar(
                                name = worker.name,
                                groupColor = NaaleduColors.groupOrNeutral(detail.item.groupColor),
                                contentDescription = stringResource(R.string.worker_photo_cd, worker.name),
                                photoFile = detail.item.photoFile,
                                size = 72.dp,
                                faded = worker.status == WorkerStatus.NOT_COMING,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = worker.name,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = NaaleduColors.InkPrimary,
                                )
                                Text(
                                    text = "$groupLabel · " + stringResource(
                                        if (worker.gender == Gender.MAN) R.string.gender_man else R.string.gender_woman,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = NaaleduColors.InkSecondary,
                                )
                                detail.item.currentDailyWagePaise?.let { wage ->
                                    Text(
                                        text = stringResource(R.string.worker_daily_wage, RupeeFormatter.format(wage)),
                                        style = NaaleduTheme.type.amount,
                                        color = NaaleduColors.PresentInk,
                                    )
                                }
                                if (worker.status == WorkerStatus.NOT_COMING) {
                                    StateBadge(SemanticState.ABSENT, stringResource(R.string.state_not_coming))
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { showPhotoDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .defaultMinSize(minHeight = MinTouchTarget),
                            ) {
                                Text(stringResource(R.string.worker_photo_short), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showEditDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .defaultMinSize(minHeight = MinTouchTarget),
                            ) {
                                Text(stringResource(R.string.common_edit), maxLines = 1)
                            }
                        }

                        Button(
                            onClick = onGiveMoney,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp),
                            shape = NaaleduShape.Key,
                            colors = ButtonDefaults.buttonColors(containerColor = NaaleduColors.HalfFill),
                        ) {
                            Icon(NaaleduIcons.Cash, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.pay_add_money), style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedButton(
                            onClick = { showWageDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = MinTouchTarget),
                            border = BorderStroke(1.dp, NaaleduColors.AdvanceInk),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NaaleduColors.AdvanceInk),
                        ) {
                            Icon(NaaleduIcons.Rupee, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.worker_wage_change))
                        }

                        OutlinedButton(
                            onClick = onToggleStatus,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = MinTouchTarget),
                            border = BorderStroke(
                                1.dp,
                                if (worker.status == WorkerStatus.ACTIVE) NaaleduColors.CutInk else NaaleduColors.PresentInk,
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (worker.status == WorkerStatus.ACTIVE) {
                                    NaaleduColors.CutInk
                                } else {
                                    NaaleduColors.PresentInk
                                },
                            ),
                        ) {
                            Text(
                                text = stringResource(
                                    if (worker.status == WorkerStatus.ACTIVE) {
                                        R.string.worker_stop
                                    } else {
                                        R.string.worker_reactivate
                                    },
                                ),
                            )
                        }

                        TextButton(
                            onClick = onRequestDeleteWorker,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = MinTouchTarget),
                            colors = ButtonDefaults.textButtonColors(contentColor = NaaleduColors.CutInk),
                        ) {
                            Icon(NaaleduIcons.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.worker_delete), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // This week summary
            item(key = "this_week", contentType = "week_summary") {
                Surface(
                    color = NaaleduColors.CardSurface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.worker_this_week),
                                style = MaterialTheme.typography.labelMedium,
                                color = NaaleduColors.InkSecondary,
                            )
                            Text(
                                text = pluralStringResource(
                                    R.plurals.pay_days_worked_plural,
                                    DayCountFormatter.pluralQuantity(detail.thisWeekBreakdown.halfDayUnits),
                                    DayCountFormatter.fraction(detail.thisWeekBreakdown.halfDayUnits),
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                color = NaaleduColors.InkPrimary,
                            )
                        }
                        Text(
                            text = RupeeFormatter.format(detail.thisWeekBreakdown.toPayPaise),
                            style = NaaleduTheme.type.amount,
                            color = NaaleduColors.AdvanceInk,
                        )
                    }
                }
            }

            // Past money entries
            item(key = "money_hdr", contentType = "header") {
                Text(
                    text = stringResource(R.string.worker_money_history),
                    style = MaterialTheme.typography.titleMedium,
                    color = NaaleduColors.InkPrimary,
                )
            }

            if (detail.moneyHistory.isEmpty()) {
                item(key = "no_money", contentType = "empty") {
                    Text(
                        text = stringResource(R.string.worker_no_money_history),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NaaleduColors.InkMuted,
                    )
                }
            } else {
                items(
                    items = detail.moneyHistory,
                    key = { it.id },
                    contentType = { "money_history_row" },
                ) { entry ->
                    val isLocked = entry.date in detail.lockedDates
                    val state = when (entry.type) {
                        MoneyType.EXTRA -> SemanticState.PRESENT
                        MoneyType.CUT -> SemanticState.CUT
                        MoneyType.ADVANCE -> SemanticState.ADVANCE
                    }
                    val typeLabel = when (entry.type) {
                        MoneyType.EXTRA -> stringResource(R.string.state_extra)
                        MoneyType.CUT -> stringResource(R.string.state_cut)
                        MoneyType.ADVANCE -> stringResource(R.string.state_advance)
                    }
                    Surface(
                        color = NaaleduColors.CardSurface,
                        shape = NaaleduShape.Key,
                        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    StateBadge(state = state, text = typeLabel)
                                    Text(
                                        text = DateFormatter.shortDate(entry.date, language),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NaaleduColors.InkSecondary,
                                    )
                                }
                                val noteText = buildList {
                                    entry.reason?.let { add(stringResource(DateFormatter.reasonRes(it))) }
                                    entry.note?.takeIf { it.isNotBlank() }?.let { add(it) }
                                }.joinToString(" · ")
                                if (noteText.isNotEmpty()) {
                                    Text(
                                        text = noteText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NaaleduColors.InkSecondary,
                                    )
                                }
                            }
                            Text(
                                text = RupeeFormatter.format(entry.amountPaise),
                                style = NaaleduTheme.type.numericLabel,
                                color = state.ink,
                            )
                            if (!isLocked) {
                                IconButton(
                                    onClick = { onDeleteMoneyEntry(entry) },
                                    modifier = Modifier.defaultMinSize(minWidth = MinTouchTarget, minHeight = MinTouchTarget),
                                ) {
                                    Icon(
                                        imageVector = NaaleduIcons.Delete,
                                        contentDescription = stringResource(R.string.common_delete),
                                        tint = NaaleduColors.CutInk,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPhotoDialog) {
        AlertDialog(
            onDismissRequest = { showPhotoDialog = false },
            containerColor = NaaleduColors.CardSurface,
            title = { Text(stringResource(R.string.worker_photo_update)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            showPhotoDialog = false
                            onTakePhoto()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = MinTouchTarget),
                        colors = ButtonDefaults.buttonColors(containerColor = NaaleduColors.PresentInk),
                    ) {
                        Text(stringResource(R.string.worker_step_photo))
                    }
                    OutlinedButton(
                        onClick = {
                            showPhotoDialog = false
                            onPickGallery()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = MinTouchTarget),
                    ) {
                        Text(stringResource(R.string.worker_photo_gallery))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPhotoDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    if (showEditDialog) {
        var name by remember(worker.id) { mutableStateOf(worker.name) }
        var gender by remember(worker.id) { mutableStateOf(worker.gender) }
        var groupId by remember(worker.id) { mutableStateOf(worker.groupId) }
        var fromDate by remember(worker.id) { mutableStateOf(today) }

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            containerColor = NaaleduColors.CardSurface,
            title = { Text(stringResource(R.string.worker_edit_title)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.worker_step_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GenderBigChoice(
                            label = stringResource(R.string.gender_man),
                            selected = gender == Gender.MAN,
                            onClick = { gender = Gender.MAN },
                            modifier = Modifier.weight(1f),
                        )
                        GenderBigChoice(
                            label = stringResource(R.string.gender_woman),
                            selected = gender == Gender.WOMAN,
                            onClick = { gender = Gender.WOMAN },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(stringResource(R.string.worker_step_group), style = MaterialTheme.typography.labelLarge)
                    val noGroupChosen = groupId == null
                    Surface(
                        onClick = { groupId = null },
                        shape = NaaleduShape.Key,
                        color = if (noGroupChosen) NaaleduColors.PresentSurface else NaaleduColors.PaperSubtle,
                        border = BorderStroke(
                            1.dp,
                            if (noGroupChosen) NaaleduColors.PresentInk else NaaleduColors.BorderHairline,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = MinTouchTarget),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GroupColorDot(null)
                            Text(
                                text = stringResource(R.string.group_none),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            if (noGroupChosen) {
                                Icon(
                                    imageVector = NaaleduIcons.Check,
                                    contentDescription = null,
                                    tint = NaaleduColors.PresentInk,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    groups.forEach { g ->
                        val selected = g.group.id == groupId
                        Surface(
                            onClick = { groupId = g.group.id },
                            shape = NaaleduShape.Key,
                            color = if (selected) NaaleduColors.PresentSurface else NaaleduColors.PaperSubtle,
                            border = BorderStroke(
                                1.dp,
                                if (selected) NaaleduColors.PresentInk else NaaleduColors.BorderHairline,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = MinTouchTarget),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                GroupColorDot(g.group.color)
                                Text(
                                    text = g.group.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f),
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = NaaleduIcons.Check,
                                        contentDescription = null,
                                        tint = NaaleduColors.PresentInk,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (groupId != worker.groupId || gender != worker.gender) {
                        Text(
                            text = stringResource(R.string.worker_change_from_date),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        EffectiveDateChoiceRow(
                            selectedDate = fromDate,
                            today = today,
                            weekStart = weekStart,
                            language = language,
                            onSelectDate = { fromDate = it },
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateWorker(name, gender, groupId, fromDate)
                        showEditDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NaaleduColors.PresentInk),
                ) {
                    Text(stringResource(R.string.common_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    if (showWageDialog) {
        var digits by remember(worker.id) {
            mutableStateOf(detail.item.currentDailyWagePaise?.let { (it / 100L).toString() }.orEmpty())
        }
        var fromDate by remember(worker.id) { mutableStateOf(today) }
        AlertDialog(
            onDismissRequest = { showWageDialog = false },
            containerColor = NaaleduColors.CardSurface,
            title = { Text(stringResource(R.string.worker_wage_change)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RupeeWageField(
                        digits = digits,
                        onDigitsChange = { typed ->
                            digits = typed.filter(Char::isDigit).trimStart('0').take(MAX_WAGE_DIGITS)
                        },
                        contentDescription = stringResource(R.string.worker_wage_label),
                    )
                    Text(
                        text = stringResource(R.string.worker_change_from_date),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    EffectiveDateChoiceRow(
                        selectedDate = fromDate,
                        today = today,
                        weekStart = weekStart,
                        language = language,
                        onSelectDate = { fromDate = it },
                    )
                    Text(
                        text = stringResource(R.string.worker_wage_change_note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NaaleduColors.InkMuted,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onChangeWage(digits.toLongOrNull() ?: 0L, fromDate)
                        showWageDialog = false
                    },
                    enabled = (digits.toLongOrNull() ?: 0L) > 0L,
                    colors = ButtonDefaults.buttonColors(containerColor = NaaleduColors.PresentInk),
                ) {
                    Text(stringResource(R.string.common_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showWageDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Composable
private fun GroupEditorDialog(
    existing: GroupListItem?,
    onDismiss: () -> Unit,
    onSave: (String, GroupColor) -> Unit,
    onRequestDelete: (() -> Unit)? = null,
) {
    var name by remember(existing?.group?.id) { mutableStateOf(existing?.group?.name.orEmpty()) }
    var color by remember(existing?.group?.id) { mutableStateOf(existing?.group?.color ?: GroupColor.VIOLET) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NaaleduColors.CardSurface,
        title = {
            Text(stringResource(if (existing == null) R.string.group_add else R.string.group_edit))
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.group_name_label)) },
                    placeholder = { Text(stringResource(R.string.group_name_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.group_color_label), style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GroupColor.entries.chunked(3).forEach { rowSwatches ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowSwatches.forEach { swatch ->
                                val selected = color == swatch
                                val swatchColor = NaaleduColors.group(swatch)
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 52.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) swatchColor else swatchColor.copy(alpha = 0.1f))
                                        .border(
                                            width = if (selected) 2.dp else 1.5.dp,
                                            color = if (selected) NaaleduColors.InkPrimary else swatchColor.copy(alpha = 0.5f),
                                            shape = RoundedCornerShape(12.dp),
                                        )
                                        .selectable(selected = selected, role = Role.RadioButton) { color = swatch }
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = NaaleduIcons.Check,
                                            contentDescription = null,
                                            tint = NaaleduColors.CardSurface,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = stringResource(DateFormatter.groupColorRes(swatch)),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) NaaleduColors.CardSurface else swatchColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
                if (existing != null) {
                    Text(
                        text = pluralStringResource(
                            R.plurals.group_workers_count_plural,
                            existing.workerCount,
                            existing.workerCount,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NaaleduColors.InkMuted,
                    )
                    if (onRequestDelete != null) {
                        HorizontalDivider(color = NaaleduColors.BorderHairline)
                        OutlinedButton(
                            onClick = onRequestDelete,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = MinTouchTarget),
                            shape = NaaleduShape.Key,
                            border = BorderStroke(1.5.dp, NaaleduColors.CutInk),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NaaleduColors.CutInk),
                        ) {
                            Icon(NaaleduIcons.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.group_delete), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, color) },
                colors = ButtonDefaults.buttonColors(containerColor = NaaleduColors.PresentInk),
            ) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}
