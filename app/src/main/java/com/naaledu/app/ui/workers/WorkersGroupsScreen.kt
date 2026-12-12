package com.naaledu.app.ui.workers

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import com.naaledu.app.core.designsystem.MinTouchTarget
import com.naaledu.app.core.designsystem.NaaleduColors
import com.naaledu.app.core.designsystem.NaaleduIcons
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
import com.naaledu.app.ui.common.LanguagePill
import com.naaledu.app.ui.common.NaaleduTopBar
import com.naaledu.app.ui.common.rememberWorkerGridColumns
import java.time.LocalDate

@Composable
fun WorkersGroupsScreen(
    language: AppLanguage,
    initialTab: Int,
    onLanguageChange: (AppLanguage) -> Unit,
    onBackHome: () -> Unit,
    onOpenMoneyForWorker: (String) -> Unit,
    onAddOrJoinFarm: () -> Unit,
    onSignOut: () -> Unit,
    viewModel: WorkersGroupsViewModel = hiltViewModel(),
) {
    LaunchedEffect(initialTab) {
        viewModel.initialize(initialTab)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = rememberFarmHaptics()
    val context = LocalContext.current

    var showSettingsDialog by remember { mutableStateOf(false) }
    var showAddGroupDialog by remember { mutableStateOf(false) }
    var editGroupTarget by remember { mutableStateOf<GroupListItem?>(null) }
    var deleteGroupTarget by remember { mutableStateOf<GroupListItem?>(null) }
    var removeMemberTarget by remember { mutableStateOf<Member?>(null) }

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

    // Sub-view 1: 4-step Add Worker Wizard
    uiState.wizard?.let { wizard ->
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
            onSave = {
                haptics.confirm()
                viewModel.wizardSaveWorker()
            },
        )
        return
    }

    // Sub-view 2: Worker Detail
    uiState.workerDetail?.let { detail ->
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
            onSetSpecialWage = { rupees ->
                haptics.confirm()
                viewModel.setSpecialWage(detail.item.worker.id, rupees)
            },
            onToggleStatus = {
                haptics.confirm()
                viewModel.toggleWorkerStatus(detail.item.worker)
            },
            onDeleteMoneyEntry = { entry ->
                haptics.confirm()
                viewModel.softDeleteMoneyEntry(entry)
            },
        )
        return
    }

    // Main Screen 6: Workers | Groups | Family phones + Settings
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
            val showBottomBar = uiState.selectedTab == 0 ||
                (uiState.selectedTab == 1 && uiState.isOwner) ||
                uiState.selectedTab == 2
            if (showBottomBar) {
                Surface(
                    color = NaaleduColors.CardSurface,
                    border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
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
            // 3-segment tab bar: Workers | Groups | Family phones
            val tabs = listOf(
                stringResource(R.string.wg_tab_workers),
                stringResource(R.string.wg_tab_groups),
                stringResource(R.string.wg_tab_family),
            )
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                tabs.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = uiState.selectedTab == idx,
                        onClick = {
                            haptics.segmentTick()
                            viewModel.selectTab(idx)
                        },
                        shape = SegmentedButtonDefaults.itemShape(idx, tabs.size),
                        modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                    ) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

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

            when (uiState.selectedTab) {
                0 -> WorkersTabContent(
                    uiState = uiState,
                    onSearchChange = viewModel::updateSearch,
                    onOpenWorker = { workerId ->
                        haptics.segmentTick()
                        viewModel.openWorkerDetail(workerId)
                    },
                )
                1 -> GroupsTabContent(
                    uiState = uiState,
                    onEditGroup = {
                        haptics.segmentTick()
                        editGroupTarget = it
                    },
                    onDeleteGroup = {
                        if (it.workerCount > 0) {
                            haptics.reject()
                            viewModel.deleteGroup(it)
                        } else {
                            haptics.segmentTick()
                            deleteGroupTarget = it
                        }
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

    // Add Group Dialog (Owner-only)
    if (showAddGroupDialog) {
        GroupEditorDialog(
            existing = null,
            today = uiState.today,
            weekStart = uiState.weekStart,
            language = language,
            onDismiss = { showAddGroupDialog = false },
            onSave = { name, color, men, women, fromDate ->
                haptics.confirm()
                viewModel.addGroup(name, color, men, women, fromDate)
                showAddGroupDialog = false
            },
        )
    }

    // Edit Group Dialog (Owner-only)
    editGroupTarget?.let { target ->
        GroupEditorDialog(
            existing = target,
            today = uiState.today,
            weekStart = uiState.weekStart,
            language = language,
            onDismiss = { editGroupTarget = null },
            onSave = { name, color, men, women, fromDate ->
                haptics.confirm()
                viewModel.updateGroup(target, name, color, men, women, fromDate)
                editGroupTarget = null
            },
        )
    }

    // Delete Group confirmation
    deleteGroupTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteGroupTarget = null },
            containerColor = NaaleduColors.CardSurface,
            title = { Text(stringResource(R.string.group_delete)) },
            text = { Text(target.group.name) },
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
                    ) {
                        Text(stringResource(R.string.onb_add_another_farm))
                    }
                    OutlinedButton(
                        onClick = {
                            showSettingsDialog = false
                            onSignOut()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = MinTouchTarget),
                        border = BorderStroke(1.dp, NaaleduColors.CutInk),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NaaleduColors.CutInk),
                    ) {
                        Text(stringResource(R.string.onb_sign_out))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettingsDialog = false }) {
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

    LazyVerticalGrid(
        columns = GridCells.Fixed(gridColumns),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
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

        items(
            items = uiState.activeWorkers,
            key = { it.worker.id },
            contentType = { "active_worker_tile" },
        ) { item ->
            WorkerGridCard(item = item, faded = false, onClick = { onOpenWorker(item.worker.id) })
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
                WorkerGridCard(item = item, faded = true, onClick = { onOpenWorker(item.worker.id) })
            }
        }
    }
}

@Composable
private fun WorkerGridCard(
    item: WorkerCardItem,
    faded: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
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
                groupColor = NaaleduColors.group(item.groupColor),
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
                text = if (item.worker.specialWagePaise != null) {
                    "${RupeeFormatter.format(wage)} · ${stringResource(R.string.worker_special_tag)}"
                } else {
                    RupeeFormatter.format(wage)
                },
                style = NaaleduTheme.type.numericLabel,
                color = if (item.worker.specialWagePaise != null) NaaleduColors.AdvanceInk else NaaleduColors.InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GroupsTabContent(
    uiState: WorkersGroupsUiState,
    onEditGroup: (GroupListItem) -> Unit,
    onDeleteGroup: (GroupListItem) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!uiState.isOwner) {
            item(key = "owner_note", contentType = "note") {
                Surface(
                    color = NaaleduColors.PaperSubtle,
                    shape = NaaleduShape.Key,
                    border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                ) {
                    Text(
                        text = stringResource(R.string.group_owner_only_note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NaaleduColors.InkSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                    )
                }
            }
        }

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
                Surface(
                    color = NaaleduColors.PaperCanvas,
                    modifier = Modifier.drawBehind {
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
                            .padding(vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(NaaleduColors.group(item.group.color).copy(alpha = 0.12f))
                                .border(2.dp, NaaleduColors.group(item.group.color), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                NaaleduIcons.People,
                                contentDescription = null,
                                tint = NaaleduColors.group(item.group.color),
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
                            )
                            Text(
                                text = stringResource(
                                    R.string.worker_group_wage_pair,
                                    item.menWagePaise?.let(RupeeFormatter::format) ?: "—",
                                    item.womenWagePaise?.let(RupeeFormatter::format) ?: "—",
                                ),
                                style = NaaleduTheme.type.numericLabel,
                                color = NaaleduColors.InkSecondary,
                            )
                            Text(
                                text = stringResource(R.string.group_workers_count, item.workerCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = NaaleduColors.InkMuted,
                            )
                        }
                        if (uiState.isOwner) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedButton(
                                    onClick = { onEditGroup(item) },
                                    modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                                    shape = NaaleduShape.Key,
                                    border = BorderStroke(1.5.dp, NaaleduColors.BorderHairline),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NaaleduColors.InkPrimary),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Icon(NaaleduIcons.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.common_edit))
                                }
                                TextButton(
                                    onClick = { onDeleteGroup(item) },
                                    modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                                ) {
                                    Text(
                                        text = stringResource(R.string.common_delete),
                                        color = if (item.workerCount > 0) NaaleduColors.InkMuted else NaaleduColors.CutInk,
                                    )
                                }
                            }
                        }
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
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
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
    onSelectGroup: (String) -> Unit,
    onSave: () -> Unit,
) {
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
                border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp),
                ) {
                    if (wizard.step < 4) {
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
                            enabled = !wizard.isBusy && wizard.selectedGroupId != null,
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
            // 4-step progress rail (visible, non-interactive)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                (1..4).forEach { step ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (step <= wizard.step) NaaleduColors.PresentInk else NaaleduColors.BorderHairline),
                    )
                }
            }
            when (wizard.step) {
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
                else -> {
                    Text(
                        text = stringResource(R.string.worker_step_group),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = NaaleduColors.InkPrimary,
                    )
                    groups.forEach { groupItem ->
                        val selected = wizard.selectedGroupId == groupItem.group.id
                        val dailyWage = if (wizard.gender == Gender.MAN) {
                            groupItem.menWagePaise
                        } else {
                            groupItem.womenWagePaise
                        }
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
                                    dailyWage?.let { w ->
                                        Text(
                                            text = stringResource(R.string.worker_daily_wage, RupeeFormatter.format(w)),
                                            style = NaaleduTheme.type.numericLabel,
                                            color = NaaleduColors.PresentInk,
                                        )
                                    }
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
    onUpdateWorker: (String, Gender, String, LocalDate) -> Unit,
    onSetSpecialWage: (Long?) -> Unit,
    onToggleStatus: () -> Unit,
    onDeleteMoneyEntry: (MoneyEntry) -> Unit,
) {
    var showEditDialog by remember { mutableStateOf(false) }
    var showSpecialWageDialog by remember { mutableStateOf(false) }
    var showPhotoDialog by remember { mutableStateOf(false) }

    val worker = detail.item.worker

    Scaffold(
        containerColor = NaaleduColors.PaperCanvas,
        topBar = {
            NaaleduTopBar(
                title = worker.name,
                subtitle = detail.item.groupName,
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
                bottom = innerPadding.calculateBottomPadding() + 24.dp,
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
                                groupColor = NaaleduColors.group(detail.item.groupColor),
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
                                    text = "${detail.item.groupName} · " + stringResource(
                                        if (worker.gender == Gender.MAN) R.string.gender_man else R.string.gender_woman,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = NaaleduColors.InkSecondary,
                                )
                                detail.item.currentDailyWagePaise?.let { wage ->
                                    Text(
                                        text = stringResource(R.string.worker_daily_wage, RupeeFormatter.format(wage)) +
                                            if (worker.specialWagePaise != null) {
                                                " (${stringResource(R.string.worker_special_tag)})"
                                            } else {
                                                ""
                                            },
                                        style = NaaleduTheme.type.numericLabel,
                                        color = NaaleduColors.PresentInk,
                                    )
                                }
                                if (worker.status == WorkerStatus.NOT_COMING) {
                                    StateBadge(SemanticState.ABSENT, stringResource(R.string.state_not_coming))
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { showPhotoDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = MinTouchTarget),
                            ) {
                                Text(stringResource(R.string.worker_photo_update), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showEditDialog = true },
                                modifier = Modifier
                                    .weight(1f)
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

                        if (isOwner) {
                            OutlinedButton(
                                onClick = { showSpecialWageDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = MinTouchTarget),
                                border = BorderStroke(1.dp, NaaleduColors.AdvanceInk),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = NaaleduColors.AdvanceInk),
                            ) {
                                Text(stringResource(R.string.worker_special_wage))
                            }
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
                                text = stringResource(
                                    R.string.pay_days_worked,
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
                                Text(g.group.name, style = MaterialTheme.typography.bodyLarge)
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

    if (showSpecialWageDialog) {
        var digits by remember(worker.id) {
            mutableStateOf(worker.specialWagePaise?.let { (it / 100L).toString() }.orEmpty())
        }
        AlertDialog(
            onDismissRequest = { showSpecialWageDialog = false },
            containerColor = NaaleduColors.CardSurface,
            title = { Text(stringResource(R.string.worker_special_wage)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = digits,
                        onValueChange = { digits = it.filter { ch -> ch.isDigit() }.take(5) },
                        placeholder = { Text(stringResource(R.string.worker_special_wage_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (worker.specialWagePaise != null) {
                        OutlinedButton(
                            onClick = {
                                onSetSpecialWage(null)
                                showSpecialWageDialog = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.worker_special_wage_clear))
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val rupees = digits.toLongOrNull()?.takeIf { it > 0L }
                        onSetSpecialWage(rupees)
                        showSpecialWageDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NaaleduColors.PresentInk),
                ) {
                    Text(stringResource(R.string.common_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSpecialWageDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Composable
private fun GroupEditorDialog(
    existing: GroupListItem?,
    today: LocalDate,
    weekStart: LocalDate,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onSave: (String, GroupColor, Long, Long, LocalDate) -> Unit,
) {
    var name by remember(existing?.group?.id) { mutableStateOf(existing?.group?.name.orEmpty()) }
    var color by remember(existing?.group?.id) { mutableStateOf(existing?.group?.color ?: GroupColor.VIOLET) }
    var menDigits by remember(existing?.group?.id) {
        mutableStateOf(existing?.menWagePaise?.let { (it / 100L).toString() }.orEmpty())
    }
    var womenDigits by remember(existing?.group?.id) {
        mutableStateOf(existing?.womenWagePaise?.let { (it / 100L).toString() }.orEmpty())
    }
    var fromDate by remember(existing?.group?.id) { mutableStateOf(if (existing == null) weekStart else today) }

    val wageChanged = existing != null && (
        menDigits.toLongOrNull()?.times(100L) != existing.menWagePaise ||
            womenDigits.toLongOrNull()?.times(100L) != existing.womenWagePaise
        )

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
                OutlinedTextField(
                    value = menDigits,
                    onValueChange = { menDigits = it.filter(Char::isDigit).take(5) },
                    label = { Text(stringResource(R.string.group_men_wage)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = womenDigits,
                    onValueChange = { womenDigits = it.filter(Char::isDigit).take(5) },
                    label = { Text(stringResource(R.string.group_women_wage)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (existing == null || wageChanged) {
                    Text(
                        text = stringResource(R.string.group_wage_from_date),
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
                    val men = menDigits.toLongOrNull() ?: 0L
                    val women = womenDigits.toLongOrNull() ?: 0L
                    onSave(name, color, men, women, fromDate)
                },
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
