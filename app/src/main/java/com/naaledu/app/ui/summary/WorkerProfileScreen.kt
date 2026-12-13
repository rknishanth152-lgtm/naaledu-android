package com.naaledu.app.ui.summary

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naaledu.app.R
import com.naaledu.app.core.designsystem.LedgerRule
import com.naaledu.app.core.designsystem.LocalReducedMotion
import com.naaledu.app.core.designsystem.MinTouchTarget
import com.naaledu.app.core.designsystem.NaaleduColors
import com.naaledu.app.core.designsystem.NaaleduIcons
import com.naaledu.app.core.designsystem.NaaleduMotion
import com.naaledu.app.core.designsystem.NaaleduShape
import com.naaledu.app.core.designsystem.NaaleduTheme
import com.naaledu.app.core.designsystem.SectionLabel
import com.naaledu.app.core.designsystem.SegmentOption
import com.naaledu.app.core.designsystem.SegmentedToggle
import com.naaledu.app.core.designsystem.SemanticState
import com.naaledu.app.core.designsystem.StateBadge
import com.naaledu.app.core.designsystem.WorkerAvatar
import com.naaledu.app.core.designsystem.rememberFarmHaptics
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.DateFormatter
import com.naaledu.app.core.i18n.DayCountFormatter
import com.naaledu.app.core.i18n.RupeeFormatter
import com.naaledu.app.domain.engine.SummaryPeriod
import com.naaledu.app.domain.engine.WorkerAttendanceMonthGroup
import com.naaledu.app.domain.engine.WorkerCompleteSummary
import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.domain.model.Gender
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.MoneyType
import com.naaledu.app.domain.model.Settlement
import com.naaledu.app.domain.model.SettlementStatus
import com.naaledu.app.domain.model.WorkerStatus
import com.naaledu.app.domain.model.WorkerWageHistory
import com.naaledu.app.ui.common.EffectiveDateChoiceRow
import com.naaledu.app.ui.common.GroupColorDot
import com.naaledu.app.ui.common.NaaleduTopBar
import com.naaledu.app.ui.common.RupeeWageField
import com.naaledu.app.ui.common.safeBottomPadding
import com.naaledu.app.ui.workers.GroupListItem
import java.io.File
import java.time.LocalDate

private const val MAX_WAGE_DIGITS_PROFILE = 5

@Composable
fun WorkerProfileScreen(
    workerId: String,
    initialPeriodName: String?,
    language: AppLanguage,
    onBack: () -> Unit,
    onOpenMoneyForWorker: (String) -> Unit,
    viewModel: WorkerProfileViewModel = hiltViewModel(),
) {
    LaunchedEffect(workerId, initialPeriodName) {
        viewModel.initialize(workerId, initialPeriodName)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = rememberFarmHaptics()
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.updatePhoto(uri)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            viewModel.updatePhoto(uri)
        }
    }

    WorkerProfileContent(
        uiState = uiState,
        language = language,
        onBack = onBack,
        onSelectPeriod = viewModel::selectPeriod,
        onSelectTab = viewModel::selectTab,
        onGiveMoney = {
            uiState.summary?.worker?.id?.let(onOpenMoneyForWorker)
        },
        onTakePhoto = {
            runCatching {
                val uri = viewModel.createTempCameraUri()
                pendingCameraUri = uri
                cameraLauncher.launch(uri)
            }.onFailure { haptics.reject() }
        },
        onPickGallery = {
            galleryLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        },
        onUpdateWorker = { name, gender, groupId, fromDate, wageRupees ->
            viewModel.updateWorkerDetails(name, gender, groupId, fromDate, wageRupees)
        },
        onSetDailyWage = viewModel::setDailyWage,
        onToggleStatus = viewModel::toggleStatus,
        onRequestDeleteWorker = viewModel::requestDeleteWorker,
        onDismissDeletePrompt = viewModel::dismissDeletePrompt,
        onConfirmDeleteWorker = { viewModel.confirmDeleteWorker(onDeleted = onBack) },
        onDeleteMoneyEntry = viewModel::softDeleteMoneyEntry,
        onDismissMessage = viewModel::dismissMessage,
    )
}

@Composable
internal fun WorkerProfileContent(
    uiState: WorkerProfileUiState,
    language: AppLanguage,
    onBack: () -> Unit,
    onSelectPeriod: (SummaryPeriod) -> Unit,
    onSelectTab: (WorkerProfileTab) -> Unit,
    onGiveMoney: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickGallery: () -> Unit,
    onUpdateWorker: (String, Gender, String?, LocalDate, Long?) -> Unit,
    onSetDailyWage: (Long, LocalDate) -> Unit,
    onToggleStatus: () -> Unit,
    onDeleteMoneyEntry: (MoneyEntry) -> Unit,
    onDismissMessage: () -> Unit,
    onRequestDeleteWorker: () -> Unit = {},
    onDismissDeletePrompt: () -> Unit = {},
    onConfirmDeleteWorker: () -> Unit = {},
) {
    val haptics = rememberFarmHaptics()
    val reduceMotion = LocalReducedMotion.current
    val summary = uiState.summary

    var showEditDialog by remember(uiState.activeFarmId, summary?.worker?.id) { mutableStateOf(false) }
    var showWageDialog by remember(uiState.activeFarmId, summary?.worker?.id) { mutableStateOf(false) }
    var showPhotoDialog by remember(uiState.activeFarmId, summary?.worker?.id) { mutableStateOf(false) }

    val weekLabel = stringResource(R.string.summary_period_week)
    val monthLabel = stringResource(R.string.summary_period_month)
    val allLabel = stringResource(R.string.summary_period_all)
    val periodOptions = remember(weekLabel, monthLabel, allLabel) {
        listOf(
            SegmentOption(SummaryPeriod.THIS_WEEK, weekLabel, null, NaaleduColors.InkPrimary, NaaleduColors.InkSecondary),
            SegmentOption(SummaryPeriod.THIS_MONTH, monthLabel, null, NaaleduColors.InkPrimary, NaaleduColors.InkSecondary),
            SegmentOption(SummaryPeriod.ALL_TIME, allLabel, null, NaaleduColors.InkPrimary, NaaleduColors.InkSecondary),
        )
    }

    val tabAttLabel = stringResource(R.string.profile_tab_attendance)
    val tabMoneyLabel = stringResource(R.string.profile_tab_money_pay)
    val tabWageLabel = stringResource(R.string.profile_tab_wage_history)
    val tabOptions = remember(tabAttLabel, tabMoneyLabel, tabWageLabel) {
        listOf(
            SegmentOption(WorkerProfileTab.ATTENDANCE, tabAttLabel, null, NaaleduColors.InkPrimary, NaaleduColors.InkSecondary),
            SegmentOption(WorkerProfileTab.MONEY_PAY, tabMoneyLabel, null, NaaleduColors.InkPrimary, NaaleduColors.InkSecondary),
            SegmentOption(WorkerProfileTab.WAGE_HISTORY, tabWageLabel, null, NaaleduColors.InkPrimary, NaaleduColors.InkSecondary),
        )
    }

    Scaffold(
        containerColor = NaaleduColors.PaperCanvas,
        topBar = {
            NaaleduTopBar(
                title = summary?.worker?.name ?: stringResource(R.string.wg_tab_workers),
                subtitle = summary?.let { it.groupName ?: stringResource(R.string.group_ungrouped) },
                onBack = onBack,
                backContentDescription = stringResource(R.string.common_back),
                actions = {
                    if (summary != null && !summary.worker.deleted) {
                        IconButton(
                            onClick = {
                                haptics.segmentTick()
                                showEditDialog = true
                            },
                            modifier = Modifier.defaultMinSize(minWidth = MinTouchTarget, minHeight = MinTouchTarget),
                        ) {
                            Icon(
                                imageVector = NaaleduIcons.Edit,
                                contentDescription = stringResource(R.string.worker_edit_title),
                                tint = NaaleduColors.InkPrimary,
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        if (summary == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.summary_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = NaaleduColors.InkSecondary,
                )
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 12.dp,
                bottom = safeBottomPadding(innerPadding, extra = 28.dp),
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            uiState.messageRes?.let { res ->
                item(key = "error_banner", contentType = "error_banner") {
                    Surface(
                        color = NaaleduColors.WarningSurface,
                        shape = NaaleduShape.Key,
                        border = BorderStroke(1.dp, NaaleduColors.WarningInk),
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
                            TextButton(
                                onClick = onDismissMessage,
                                modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                            ) {
                                Text(stringResource(R.string.common_close), color = NaaleduColors.WarningInk)
                            }
                        }
                    }
                }
            }

            item(key = "profile_header", contentType = "profile_header") {
                WorkerProfileHeaderCard(
                    summary = summary,
                    photoFile = uiState.photoFile,
                    language = language,
                    reduceMotion = reduceMotion,
                    onChangePhoto = {
                        haptics.segmentTick()
                        showPhotoDialog = true
                    },
                    onGiveMoney = {
                        haptics.segmentTick()
                        onGiveMoney()
                    },
                    onChangeWage = {
                        haptics.segmentTick()
                        showWageDialog = true
                    },
                    onToggleStatus = {
                        haptics.confirm()
                        onToggleStatus()
                    },
                    onDeleteWorker = {
                        haptics.segmentTick()
                        onRequestDeleteWorker()
                    },
                )
            }

            item(key = "period_toggle", contentType = "period_toggle") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SegmentedToggle(
                        options = periodOptions,
                        selected = uiState.period,
                        onSelect = { period ->
                            haptics.segmentTick()
                            onSelectPeriod(period)
                        },
                        labelMaxLines = 1,
                    )
                    if (uiState.isLoadingHistory) {
                        LinearProgressIndicator(
                            color = NaaleduColors.PresentInk,
                            trackColor = NaaleduColors.PaperSubtle,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(NaaleduShape.Tag),
                        )
                    }
                }
            }

            item(key = "scorecard", contentType = "scorecard") {
                WorkerScorecardCard(summary = summary, reduceMotion = reduceMotion)
            }

            item(key = "money_strip", contentType = "money_strip") {
                MoneyBreakdownStrip(
                    wagesPaise = summary.totalWagesEarnedPaise,
                    extraPaise = summary.totalExtraPaise,
                    cutPaise = summary.totalCutPaise,
                    advancePaise = summary.totalAdvancePaise,
                    reduceMotion = reduceMotion,
                )
            }

            item(key = "detail_tabs", contentType = "detail_tabs") {
                SegmentedToggle(
                    options = tabOptions,
                    selected = uiState.selectedTab,
                    onSelect = { tab ->
                        haptics.segmentTick()
                        onSelectTab(tab)
                    },
                    labelMaxLines = 1,
                )
            }

            item(key = "tab_content", contentType = "tab_content") {
                AnimatedContent(
                    targetState = uiState.selectedTab,
                    transitionSpec = { NaaleduMotion.localeFadeTransform(reduceMotion) },
                    contentKey = { it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ExpandSpring)),
                    label = "worker_profile_tab",
                ) { targetTab ->
                    when (targetTab) {
                        WorkerProfileTab.ATTENDANCE -> AttendanceTimelineTab(
                            monthGroups = summary.attendanceByMonth,
                            language = language,
                        )
                        WorkerProfileTab.MONEY_PAY -> MoneyAndPayTab(
                            settlements = summary.settlementsLog,
                            moneyEntries = summary.moneyLog,
                            lockedDates = uiState.lockedDates,
                            language = language,
                            onDeleteMoneyEntry = { entry ->
                                haptics.confirm()
                                onDeleteMoneyEntry(entry)
                            },
                        )
                        WorkerProfileTab.WAGE_HISTORY -> WageHistoryTab(
                            wageHistory = summary.wageHistory,
                            canChangeWage = !summary.worker.deleted,
                            language = language,
                            onChangeWage = {
                                haptics.segmentTick()
                                showWageDialog = true
                            },
                        )
                    }
                }
            }
        }
    }

    if (showPhotoDialog && summary != null) {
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
                TextButton(
                    onClick = { showPhotoDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    if (showEditDialog && summary != null) {
        WorkerProfileEditDialog(
            summary = summary,
            groups = uiState.groups,
            today = uiState.today,
            weekStart = uiState.weekStart,
            language = language,
            onDismiss = { showEditDialog = false },
            onSave = { name, gender, groupId, fromDate, wageRupees ->
                haptics.confirm()
                onUpdateWorker(name, gender, groupId, fromDate, wageRupees)
                showEditDialog = false
            },
            onDeleteWorker = {
                showEditDialog = false
                haptics.segmentTick()
                onRequestDeleteWorker()
            },
        )
    }

    uiState.deletePrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = onDismissDeletePrompt,
            containerColor = NaaleduColors.CardSurface,
            title = {
                Text(
                    text = stringResource(R.string.worker_delete_confirm_title, prompt.workerName),
                    style = MaterialTheme.typography.titleLarge,
                    color = NaaleduColors.CutInk,
                )
            },
            text = {
                Text(
                    text = stringResource(
                        if (prompt.hasHistory) R.string.worker_delete_confirm_soft else R.string.worker_delete_confirm_hard,
                        prompt.workerName,
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = NaaleduColors.InkPrimary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.confirm()
                        onConfirmDeleteWorker()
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
                    onClick = onDismissDeletePrompt,
                    modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    if (showWageDialog && summary != null) {
        WorkerProfileWageDialog(
            currentDailyWagePaise = summary.currentDailyWagePaise,
            today = uiState.today,
            weekStart = uiState.weekStart,
            language = language,
            onDismiss = { showWageDialog = false },
            onSave = { rupees, fromDate ->
                haptics.confirm()
                onSetDailyWage(rupees, fromDate)
                showWageDialog = false
            },
        )
    }
}

@Composable
private fun WorkerProfileHeaderCard(
    summary: WorkerCompleteSummary,
    photoFile: File?,
    language: AppLanguage,
    reduceMotion: Boolean,
    onChangePhoto: () -> Unit,
    onGiveMoney: () -> Unit,
    onChangeWage: () -> Unit,
    onToggleStatus: () -> Unit,
    onDeleteWorker: () -> Unit,
) {
    val worker = summary.worker
    val isDeleted = worker.deleted
    val isActive = !isDeleted && worker.status == WorkerStatus.ACTIVE
    val groupLabel = summary.groupName ?: stringResource(R.string.group_ungrouped)
    val accent = NaaleduColors.groupOrNeutral(summary.groupColor)

    Surface(
        color = NaaleduColors.CardSurface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ExpandSpring)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                WorkerAvatar(
                    name = worker.name,
                    groupColor = accent,
                    contentDescription = stringResource(R.string.worker_photo_cd, worker.name),
                    photoFile = photoFile,
                    size = 72.dp,
                    faded = !isActive,
                    square = true,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = worker.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = NaaleduColors.InkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GroupColorDot(color = summary.groupColor, modifier = Modifier.size(12.dp))
                        Text(
                            text = "$groupLabel · " + stringResource(
                                if (worker.gender == Gender.MAN) R.string.gender_man else R.string.gender_woman,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = NaaleduColors.InkSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.profile_daily_rate,
                                RupeeFormatter.format(summary.currentDailyWagePaise),
                            ),
                            style = NaaleduTheme.type.numericLabel,
                            fontWeight = FontWeight.Bold,
                            color = NaaleduColors.PresentInk,
                        )
                        StateBadge(
                            state = if (isActive) SemanticState.PRESENT else SemanticState.ABSENT,
                            text = stringResource(
                                when {
                                    isDeleted -> R.string.worker_archived_badge
                                    isActive -> R.string.profile_active_pill
                                    else -> R.string.state_not_coming
                                },
                            ),
                        )
                    }
                }
            }

            // First worked & last worked strip
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(NaaleduShape.Tag)
                    .background(NaaleduColors.PaperSubtle)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val first = summary.allTimeFirstWorkedDate
                val last = summary.allTimeLastWorkedDate
                if (first != null && last != null) {
                    Text(
                        text = stringResource(
                            R.string.profile_first_worked,
                            DateFormatter.shortDateWithYear(first, language),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = NaaleduColors.InkSecondary,
                    )
                    Text(
                        text = stringResource(
                            R.string.profile_last_worked,
                            DateFormatter.shortDateWithYear(last, language),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = NaaleduColors.InkSecondary,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.profile_not_worked_yet),
                        style = MaterialTheme.typography.bodySmall,
                        color = NaaleduColors.InkMuted,
                    )
                }
            }

            // Unified, compact action hierarchy (top-right Edit pencil handles name/gender/group/wage editing)
            if (!isDeleted) {
                // Primary action row: Give / Cut money + Change daily wage (equal height, unified shape & type)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onGiveMoney,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .defaultMinSize(minHeight = MinTouchTarget),
                        shape = NaaleduShape.Key,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NaaleduColors.HalfFill,
                            contentColor = NaaleduColors.CardSurface,
                        ),
                    ) {
                        Icon(NaaleduIcons.Cash, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.pay_add_money),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    OutlinedButton(
                        onClick = onChangeWage,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .defaultMinSize(minHeight = MinTouchTarget),
                        shape = NaaleduShape.Key,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        border = BorderStroke(1.5.dp, NaaleduColors.AdvanceInk),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = NaaleduColors.AdvanceSurface,
                            contentColor = NaaleduColors.AdvanceInk,
                        ),
                    ) {
                        Icon(NaaleduIcons.Rupee, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.worker_wage_change),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Secondary compact row: Photo + Not coming / Coming again (identical heights, single-line labels)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onChangePhoto,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .defaultMinSize(minHeight = MinTouchTarget),
                        shape = NaaleduShape.Key,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NaaleduColors.InkPrimary),
                    ) {
                        Icon(NaaleduIcons.Camera, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.worker_photo_short),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    OutlinedButton(
                        onClick = onToggleStatus,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .defaultMinSize(minHeight = MinTouchTarget),
                        shape = NaaleduShape.Key,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isActive) NaaleduColors.BorderHairline else NaaleduColors.PresentInk,
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (isActive) NaaleduColors.InkSecondary else NaaleduColors.PresentInk,
                        ),
                    ) {
                        Text(
                            text = stringResource(
                                if (isActive) R.string.worker_stop_short else R.string.worker_reactivate_short,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Quiet danger footer so destructive deletion does not dominate the screen
                LedgerRule()
                TextButton(
                    onClick = onDeleteWorker,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = MinTouchTarget),
                    colors = ButtonDefaults.textButtonColors(contentColor = NaaleduColors.CutInk),
                ) {
                    Icon(NaaleduIcons.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.worker_delete),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkerScorecardCard(
    summary: WorkerCompleteSummary,
    reduceMotion: Boolean,
) {
    Surface(
        color = NaaleduColors.CardSurface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ExpandSpring)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.profile_total_days_worked),
                        style = MaterialTheme.typography.titleMedium,
                        color = NaaleduColors.InkPrimary,
                    )
                    Text(
                        text = stringResource(
                            R.string.summary_days_detail,
                            summary.fullDaysCount,
                            summary.halfDaysCount,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = NaaleduColors.InkSecondary,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = pluralStringResource(
                        R.plurals.summary_days_short_plural,
                        DayCountFormatter.pluralQuantity(summary.totalEquivalentHalfUnits),
                        DayCountFormatter.fraction(summary.totalEquivalentHalfUnits),
                    ),
                    style = NaaleduTheme.type.count,
                    color = NaaleduColors.InkPrimary,
                )
            }

            if (summary.conflictDaysCount > 0) {
                StateBadge(
                    state = SemanticState.CONFLICT,
                    text = pluralStringResource(
                        R.plurals.summary_conflicts_badge_plural,
                        summary.conflictDaysCount,
                        summary.conflictDaysCount,
                    ),
                )
            }

            LedgerRule()

            ScorecardFigureRow(
                label = stringResource(R.string.profile_total_earned),
                amount = RupeeFormatter.format(summary.totalWagesEarnedPaise),
                amountColor = NaaleduColors.InkPrimary,
            )
            LedgerRule()
            ScorecardFigureRow(
                label = stringResource(R.string.profile_total_paid),
                amount = RupeeFormatter.format(summary.totalSettledPaidPaise),
                amountColor = if (summary.totalSettledPaidPaise > 0L) {
                    NaaleduColors.PresentInk
                } else {
                    NaaleduColors.InkSecondary
                },
            )
            LedgerRule()
            ScorecardFigureRow(
                label = stringResource(R.string.profile_pending_unpaid),
                amount = RupeeFormatter.format(summary.pendingUnpaidPaise),
                amountColor = if (summary.pendingUnpaidPaise > 0L) {
                    NaaleduColors.AdvanceInk
                } else {
                    NaaleduColors.InkSecondary
                },
            )
        }
    }
}

@Composable
private fun ScorecardFigureRow(
    label: String,
    amount: String,
    amountColor: androidx.compose.ui.graphics.Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = NaaleduColors.InkSecondary,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = amount,
            style = NaaleduTheme.type.count,
            color = amountColor,
        )
    }
}

@Composable
private fun AttendanceTimelineTab(
    monthGroups: List<WorkerAttendanceMonthGroup>,
    language: AppLanguage,
) {
    if (monthGroups.isEmpty()) {
        ProfileEmptyCard(text = stringResource(R.string.profile_empty_attendance))
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        monthGroups.forEach { group ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionLabel(text = DateFormatter.monthYear(group.month, language))
                    Text(
                        text = pluralStringResource(
                            R.plurals.summary_days_short_plural,
                            DayCountFormatter.pluralQuantity(group.totalHalfUnits),
                            DayCountFormatter.fraction(group.totalHalfUnits),
                        ),
                        style = NaaleduTheme.type.numericLabel,
                        fontWeight = FontWeight.Bold,
                        color = NaaleduColors.InkSecondary,
                    )
                }
                Surface(
                    color = NaaleduColors.CardSurface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        group.items.forEachIndexed { idx, item ->
                            if (idx > 0) {
                                LedgerRule(modifier = Modifier.padding(horizontal = 12.dp))
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = DateFormatter.dayAndShortDate(item.date, language),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = NaaleduColors.InkPrimary,
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        val state = if (item.mark == AttendanceMark.HALF) {
                                            SemanticState.HALF
                                        } else {
                                            SemanticState.PRESENT
                                        }
                                        val markLabel = stringResource(
                                            if (item.mark == AttendanceMark.HALF) {
                                                R.string.state_half
                                            } else {
                                                R.string.state_present
                                            },
                                        )
                                        StateBadge(state = state, text = markLabel)
                                        if (item.hasConflict) {
                                            StateBadge(
                                                state = SemanticState.CONFLICT,
                                                text = stringResource(R.string.state_conflict),
                                            )
                                        }
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = RupeeFormatter.format(item.dayEarnedPaise),
                                        style = NaaleduTheme.type.numericLabel,
                                        fontWeight = FontWeight.Bold,
                                        color = NaaleduColors.InkPrimary,
                                    )
                                    if (item.mark == AttendanceMark.HALF) {
                                        Text(
                                            text = stringResource(
                                                R.string.profile_daily_rate,
                                                RupeeFormatter.format(item.dailyWageAppliedPaise),
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = NaaleduColors.InkMuted,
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
}

@Composable
private fun MoneyAndPayTab(
    settlements: List<Settlement>,
    moneyEntries: List<MoneyEntry>,
    lockedDates: Set<LocalDate>,
    language: AppLanguage,
    onDeleteMoneyEntry: (MoneyEntry) -> Unit,
) {
    if (settlements.isEmpty() && moneyEntries.isEmpty()) {
        ProfileEmptyCard(text = stringResource(R.string.profile_empty_money_pay))
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (settlements.isNotEmpty()) {
            SectionLabel(text = stringResource(R.string.profile_settlements_section))
            settlements.forEach { s ->
                val isPaid = s.status == SettlementStatus.PAID
                Surface(
                    color = if (isPaid) NaaleduColors.CardSurface else NaaleduColors.AbsentSurface,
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
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = DateFormatter.weekRange(s.weekStart, s.weekEnd, language),
                                style = MaterialTheme.typography.titleSmall,
                                color = NaaleduColors.InkPrimary,
                            )
                            StateBadge(
                                state = if (isPaid) SemanticState.PRESENT else SemanticState.ABSENT,
                                text = stringResource(
                                    if (isPaid) R.string.state_paid else R.string.profile_settlement_voided,
                                ),
                            )
                        }
                        Text(
                            text = RupeeFormatter.format(s.paidAmountPaise),
                            style = NaaleduTheme.type.numericLabel,
                            fontWeight = FontWeight.Bold,
                            color = if (isPaid) NaaleduColors.PresentInk else NaaleduColors.InkMuted,
                        )
                    }
                }
            }
        }

        if (moneyEntries.isNotEmpty()) {
            SectionLabel(
                text = stringResource(R.string.profile_money_entries_section),
                modifier = Modifier.padding(top = if (settlements.isNotEmpty()) 4.dp else 0.dp),
            )
            moneyEntries.forEach { entry ->
                val isLocked = entry.date in lockedDates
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
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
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
                            fontWeight = FontWeight.Bold,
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

@Composable
private fun WageHistoryTab(
    wageHistory: List<WorkerWageHistory>,
    canChangeWage: Boolean,
    language: AppLanguage,
    onChangeWage: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (canChangeWage) {
            OutlinedButton(
                onClick = onChangeWage,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = MinTouchTarget),
                shape = NaaleduShape.Key,
                border = BorderStroke(1.5.dp, NaaleduColors.AdvanceInk),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = NaaleduColors.AdvanceInk),
            ) {
                Icon(NaaleduIcons.Rupee, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.worker_wage_change), style = MaterialTheme.typography.labelLarge)
            }
        }

        if (wageHistory.isEmpty()) {
            ProfileEmptyCard(text = stringResource(R.string.profile_empty_wage_history))
        } else {
            Surface(
                color = NaaleduColors.CardSurface,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    wageHistory.forEachIndexed { idx, row ->
                        if (idx > 0) {
                            LedgerRule(modifier = Modifier.padding(horizontal = 14.dp))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.profile_effective_from,
                                    DateFormatter.shortDateWithYear(row.validFrom, language),
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = NaaleduColors.InkSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(
                                    R.string.profile_daily_rate,
                                    RupeeFormatter.format(row.dailyWagePaise),
                                ),
                                style = NaaleduTheme.type.numericLabel,
                                fontWeight = FontWeight.Bold,
                                color = if (idx == 0) NaaleduColors.PresentInk else NaaleduColors.InkPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileEmptyCard(text: String) {
    Surface(
        color = NaaleduColors.CardSurface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = NaaleduColors.InkSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
        )
    }
}

@Composable
private fun WorkerProfileEditDialog(
    summary: WorkerCompleteSummary,
    groups: List<GroupListItem>,
    today: LocalDate,
    weekStart: LocalDate,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onSave: (String, Gender, String?, LocalDate, Long?) -> Unit,
    onDeleteWorker: () -> Unit,
) {
    val worker = summary.worker
    val initialWageRupees = (summary.currentDailyWagePaise / 100L).takeIf { it > 0L }
    var name by remember(worker.id) { mutableStateOf(worker.name) }
    var gender by remember(worker.id) { mutableStateOf(worker.gender) }
    var groupId by remember(worker.id) { mutableStateOf(worker.groupId) }
    var wageDigits by remember(worker.id, summary.currentDailyWagePaise) {
        mutableStateOf(initialWageRupees?.toString().orEmpty())
    }
    var fromDate by remember(worker.id) { mutableStateOf(today) }
    val parsedWage = wageDigits.toLongOrNull()
    val wageChanged = parsedWage != null && parsedWage > 0L && parsedWage != initialWageRupees

    AlertDialog(
        onDismissRequest = onDismiss,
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
                    GenderDialogChoice(
                        label = stringResource(R.string.gender_man),
                        selected = gender == Gender.MAN,
                        onClick = { gender = Gender.MAN },
                        modifier = Modifier.weight(1f),
                    )
                    GenderDialogChoice(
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
                Text(stringResource(R.string.worker_wage_label), style = MaterialTheme.typography.labelLarge)
                RupeeWageField(
                    digits = wageDigits,
                    onDigitsChange = { typed ->
                        wageDigits = typed.filter(Char::isDigit).trimStart('0').take(MAX_WAGE_DIGITS_PROFILE)
                    },
                    contentDescription = stringResource(R.string.worker_wage_label),
                )
                if (groupId != worker.groupId || gender != worker.gender || wageChanged) {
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
                    if (wageChanged) {
                        Text(
                            text = stringResource(R.string.worker_wage_change_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = NaaleduColors.InkMuted,
                        )
                    }
                }
                LedgerRule()
                TextButton(
                    onClick = onDeleteWorker,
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
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, gender, groupId, fromDate, if (wageChanged) parsedWage else null) },
                enabled = name.isNotBlank() && (parsedWage ?: 0L) > 0L,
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

@Composable
private fun GenderDialogChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = MinTouchTarget)
            .clip(NaaleduShape.Key)
            .clickable(role = Role.RadioButton, onClick = onClick),
        shape = NaaleduShape.Key,
        color = if (selected) NaaleduColors.PresentSurface else NaaleduColors.PaperSubtle,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) NaaleduColors.PresentInk else NaaleduColors.BorderHairline,
        ),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) NaaleduColors.PresentInk else NaaleduColors.InkPrimary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun WorkerProfileWageDialog(
    currentDailyWagePaise: Long,
    today: LocalDate,
    weekStart: LocalDate,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onSave: (Long, LocalDate) -> Unit,
) {
    var digits by remember(currentDailyWagePaise) {
        mutableStateOf((currentDailyWagePaise / 100L).takeIf { it > 0L }?.toString().orEmpty())
    }
    var fromDate by remember(today) { mutableStateOf(today) }

    AlertDialog(
        onDismissRequest = onDismiss,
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
                        digits = typed.filter(Char::isDigit).trimStart('0').take(MAX_WAGE_DIGITS_PROFILE)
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
                onClick = { onSave(digits.toLongOrNull() ?: 0L, fromDate) },
                enabled = (digits.toLongOrNull() ?: 0L) > 0L,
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
