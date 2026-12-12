package com.naaledu.app.ui.attendance

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naaledu.app.R
import com.naaledu.app.core.designsystem.ConflictWarningCard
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
import com.naaledu.app.core.designsystem.rememberReduceMotion
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.DateFormatter
import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.ui.common.NaaleduTopBar
import com.naaledu.app.ui.common.rememberWorkerGridColumns
import java.time.LocalDate

@Composable
fun DailyAttendanceScreen(
    language: AppLanguage,
    initialDateIso: String?,
    startAtCheckStep: Boolean,
    onBackHome: () -> Unit,
    onOpenWeekRegister: (LocalDate) -> Unit,
    onOpenWeeklyPay: (LocalDate) -> Unit,
    viewModel: DailyAttendanceViewModel = hiltViewModel(),
) {
    LaunchedEffect(initialDateIso, startAtCheckStep) {
        viewModel.initialize(initialDateIso, startAtCheckStep)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = rememberFarmHaptics()
    val reduceMotion = rememberReduceMotion()
    val gridColumns = rememberWorkerGridColumns()

    Scaffold(
        containerColor = NaaleduColors.PaperCanvas,
        topBar = {
            NaaleduTopBar(
                title = stringResource(
                    if (uiState.step == AttendanceStep.MARK) R.string.att_step1_title else R.string.att_step2_title,
                ),
                subtitle = DateFormatter.dayAndShortDate(uiState.selectedDate, language),
                onBack = {
                    if (uiState.step == AttendanceStep.CHECK) {
                        haptics.segmentTick()
                        viewModel.backToMarkStep()
                    } else {
                        onBackHome()
                    }
                },
                backContentDescription = stringResource(
                    if (uiState.step == AttendanceStep.CHECK) R.string.common_back else R.string.common_back_home,
                ),
                actions = {
                    if (uiState.step == AttendanceStep.MARK) {
                        TextButton(
                            onClick = {
                                haptics.segmentTick()
                                onOpenWeekRegister(uiState.selectedDate)
                            },
                            modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                        ) {
                            Text(
                                text = stringResource(R.string.att_week_register),
                                style = MaterialTheme.typography.labelMedium,
                                color = NaaleduColors.AdvanceInk,
                            )
                        }
                    }
                },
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
                    if (uiState.step == AttendanceStep.MARK) {
                        PrimaryBottomButton(
                            text = stringResource(
                                R.string.att_next_with_counts,
                                uiState.presentCount,
                                uiState.halfCount,
                            ),
                            onClick = {
                                haptics.segmentTick()
                                viewModel.goToCheckStep()
                            },
                            containerColor = NaaleduColors.PresentInk,
                        )
                    } else {
                        PrimaryBottomButton(
                            text = stringResource(R.string.att_save),
                            enabled = !uiState.isSaving,
                            icon = NaaleduIcons.Check,
                            containerColor = NaaleduColors.PresentInk,
                            onClick = {
                                viewModel.saveAttendance {
                                    haptics.confirm()
                                    onBackHome()
                                }
                            },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        if (uiState.step == AttendanceStep.MARK) {
            AttendanceStep1Content(
                uiState = uiState,
                language = language,
                gridColumns = gridColumns,
                reduceMotion = reduceMotion,
                contentPadding = innerPadding,
                onPrevDay = {
                    haptics.segmentTick()
                    viewModel.prevDay()
                },
                onNextDay = {
                    if (viewModel.nextDay()) haptics.segmentTick() else haptics.reject()
                },
                onSameAsLastDay = {
                    if (viewModel.applySameAsLastWorkingDay()) haptics.confirm() else haptics.reject()
                },
                onEveryoneCame = {
                    haptics.confirm()
                    viewModel.markEveryoneCame()
                },
                onModeChange = { mode ->
                    haptics.segmentTick()
                    viewModel.setMode(mode)
                },
                onTapWorker = { workerId ->
                    when (viewModel.tapWorker(workerId)) {
                        TapWorkerOutcome.MARKED -> haptics.markOn()
                        TapWorkerOutcome.CLEARED -> haptics.markOff()
                        TapWorkerOutcome.LOCKED -> haptics.reject()
                    }
                },
            )
        } else {
            AttendanceStep2Content(
                uiState = uiState,
                contentPadding = innerPadding,
                onResolveConflict = { item, mark ->
                    haptics.confirm()
                    viewModel.resolveConflict(item, mark)
                },
            )
        }
    }

    if (uiState.lockedWorkerAlertName != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissNotice,
            containerColor = NaaleduColors.CardSurface,
            title = {
                Text(
                    text = uiState.lockedWorkerAlertName.orEmpty(),
                    style = MaterialTheme.typography.titleLarge,
                    color = NaaleduColors.InkPrimary,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.error_week_locked),
                    style = MaterialTheme.typography.bodyLarge,
                    color = NaaleduColors.InkSecondary,
                )
            },
            confirmButton = {
                if (uiState.isOwner) {
                    Button(
                        onClick = {
                            viewModel.dismissNotice()
                            onOpenWeeklyPay(uiState.selectedDate)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NaaleduColors.AdvanceInk),
                    ) {
                        Text(stringResource(R.string.att_open_weekly_pay))
                    }
                } else {
                    TextButton(onClick = viewModel::dismissNotice) {
                        Text(stringResource(R.string.common_close))
                    }
                }
            },
            dismissButton = if (uiState.isOwner) {
                {
                    TextButton(onClick = viewModel::dismissNotice) {
                        Text(stringResource(R.string.common_close))
                    }
                }
            } else {
                null
            },
        )
    }
}

@Composable
private fun AttendanceStep1Content(
    uiState: DailyAttendanceUiState,
    language: AppLanguage,
    gridColumns: Int,
    reduceMotion: Boolean,
    contentPadding: PaddingValues,
    onPrevDay: () -> Unit,
    onNextDay: () -> Unit,
    onSameAsLastDay: () -> Unit,
    onEveryoneCame: () -> Unit,
    onModeChange: (AttendanceMark) -> Unit,
    onTapWorker: (String) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(gridColumns),
        modifier = Modifier
            .fillMaxSize()
            .consumeWindowInsets(contentPadding),
        contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Date selector row
        item(key = "date_bar", span = { GridItemSpan(gridColumns) }, contentType = "header") {
            DateSelectorBar(
                selectedDate = uiState.selectedDate,
                today = uiState.today,
                canGoNext = uiState.canGoNextDay,
                language = language,
                onPrevDay = onPrevDay,
                onNextDay = onNextDay,
            )
        }

        // Shortcut buttons: "Same as [last working day]" + "Everyone came"
        item(key = "shortcuts", span = { GridItemSpan(gridColumns) }, contentType = "shortcuts") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val lastDay = uiState.lastWorkingDay
                OutlinedButton(
                    onClick = onSameAsLastDay,
                    enabled = lastDay != null,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = MinTouchTarget),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, NaaleduColors.BorderStrong),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = if (lastDay != null) {
                            stringResource(R.string.att_same_as_last, DateFormatter.shortDate(lastDay.date, language))
                        } else {
                            stringResource(R.string.att_same_as_last, "—")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onEveryoneCame,
                    enabled = uiState.tiles.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = MinTouchTarget),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, NaaleduColors.PresentInk),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = NaaleduColors.PresentSurface,
                        contentColor = NaaleduColors.PresentInk,
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.att_everyone_came),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Mode bar: ✓ Present / ½ Half day
        item(key = "mode_bar", span = { GridItemSpan(gridColumns) }, contentType = "mode_bar") {
            ModeSelectorBar(
                activeMode = uiState.activeMode,
                onModeChange = onModeChange,
            )
        }

        // Inline notice (e.g. future date / no working day)
        uiState.noticeRes?.let { res ->
            if (uiState.lockedWorkerAlertName == null) {
                item(key = "notice", span = { GridItemSpan(gridColumns) }, contentType = "notice") {
                    Surface(
                        color = NaaleduColors.WarningSurface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, NaaleduColors.WarningInk),
                    ) {
                        Text(
                            text = stringResource(res),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NaaleduColors.WarningInk,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                        )
                    }
                }
            }
        }

        if (uiState.tiles.isEmpty()) {
            item(key = "empty", span = { GridItemSpan(gridColumns) }, contentType = "empty") {
                Surface(
                    color = NaaleduColors.CardSurface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                ) {
                    Text(
                        text = stringResource(R.string.att_no_workers),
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
                items = uiState.tiles,
                key = { it.worker.id },
                contentType = { "worker_tile" },
            ) { tile ->
                AttendanceWorkerGridTile(
                    tile = tile,
                    reduceMotion = reduceMotion,
                    onClick = { onTapWorker(tile.worker.id) },
                )
            }
        }
    }
}

@Composable
private fun DateSelectorBar(
    selectedDate: LocalDate,
    today: LocalDate,
    canGoNext: Boolean,
    language: AppLanguage,
    onPrevDay: () -> Unit,
    onNextDay: () -> Unit,
) {
    Surface(
        color = NaaleduColors.CardSurface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onPrevDay,
                modifier = Modifier.defaultMinSize(minWidth = MinTouchTarget, minHeight = MinTouchTarget),
            ) {
                Icon(
                    imageVector = NaaleduIcons.ChevronLeft,
                    contentDescription = stringResource(R.string.att_prev_day),
                    tint = NaaleduColors.InkPrimary,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = DateFormatter.dayAndShortDate(selectedDate, language),
                    style = MaterialTheme.typography.titleMedium,
                    color = NaaleduColors.InkPrimary,
                )
                if (selectedDate == today) {
                    Text(
                        text = stringResource(R.string.common_today),
                        style = MaterialTheme.typography.labelSmall,
                        color = NaaleduColors.PresentInk,
                    )
                }
            }
            IconButton(
                onClick = onNextDay,
                enabled = canGoNext,
                modifier = Modifier.defaultMinSize(minWidth = MinTouchTarget, minHeight = MinTouchTarget),
            ) {
                Icon(
                    imageVector = NaaleduIcons.ChevronRight,
                    contentDescription = stringResource(R.string.att_next_day),
                    tint = if (canGoNext) NaaleduColors.InkPrimary else NaaleduColors.BorderHairline,
                )
            }
        }
    }
}

@Composable
private fun ModeSelectorBar(
    activeMode: AttendanceMark,
    onModeChange: (AttendanceMark) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.att_mode_label),
            style = MaterialTheme.typography.labelMedium,
            color = NaaleduColors.InkSecondary,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ModeButton(
                label = stringResource(R.string.att_mode_present),
                icon = NaaleduIcons.Check,
                selected = activeMode == AttendanceMark.PRESENT,
                selectedContainer = NaaleduColors.PresentInk,
                unselectedSurface = NaaleduColors.PresentSurface,
                unselectedInk = NaaleduColors.PresentInk,
                onClick = { onModeChange(AttendanceMark.PRESENT) },
                modifier = Modifier.weight(1f),
            )
            ModeButton(
                label = stringResource(R.string.att_mode_half),
                icon = NaaleduIcons.Half,
                selected = activeMode == AttendanceMark.HALF,
                selectedContainer = NaaleduColors.HalfFill,
                unselectedSurface = NaaleduColors.HalfSurface,
                unselectedInk = NaaleduColors.HalfInk,
                onClick = { onModeChange(AttendanceMark.HALF) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ModeButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    selectedContainer: Color,
    unselectedSurface: Color,
    unselectedInk: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = MinTouchTarget),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) selectedContainer else unselectedSurface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, selectedContainer),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) NaaleduColors.CardSurface else unselectedInk,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) NaaleduColors.CardSurface else unselectedInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AttendanceWorkerGridTile(
    tile: AttendanceWorkerTile,
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    val scale = remember(tile.worker.id) { Animatable(1f) }
    LaunchedEffect(tile.mark) {
        if (!reduceMotion && tile.mark != AttendanceMark.ABSENT) {
            scale.snapTo(0.93f)
            scale.animateTo(1f, animationSpec = NaaleduMotion.StampSpring)
        } else {
            scale.snapTo(1f)
        }
    }

    val state = when {
        tile.hasConflict -> SemanticState.CONFLICT
        tile.mark == AttendanceMark.PRESENT -> SemanticState.PRESENT
        tile.mark == AttendanceMark.HALF -> SemanticState.HALF
        else -> SemanticState.ABSENT
    }
    val stateLabel = when {
        tile.isLocked -> stringResource(R.string.state_locked)
        tile.hasConflict -> stringResource(R.string.state_conflict)
        tile.mark == AttendanceMark.PRESENT -> stringResource(R.string.state_present)
        tile.mark == AttendanceMark.HALF -> stringResource(R.string.state_half)
        else -> stringResource(R.string.state_absent)
    }
    val tileCd = stringResource(R.string.att_tile_cd, tile.worker.name, stateLabel)

    val cardBg = when {
        tile.hasConflict -> NaaleduColors.WarningSurface
        tile.mark == AttendanceMark.PRESENT -> NaaleduColors.PresentSurface
        tile.mark == AttendanceMark.HALF -> NaaleduColors.HalfSurface
        else -> NaaleduColors.CardSurface
    }
    val borderColor = when {
        tile.hasConflict -> NaaleduColors.WarningInk
        tile.mark == AttendanceMark.PRESENT -> NaaleduColors.PresentInk
        tile.mark == AttendanceMark.HALF -> NaaleduColors.HalfFill
        else -> NaaleduColors.BorderHairline
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minWidth = 88.dp, minHeight = 128.dp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = tileCd },
        shape = MaterialTheme.shapes.medium,
        color = cardBg,
        border = BorderStroke(if (tile.mark != AttendanceMark.ABSENT || tile.hasConflict) 2.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            WorkerAvatar(
                name = tile.worker.name,
                groupColor = NaaleduColors.group(tile.groupColor),
                contentDescription = null,
                photoFile = tile.photoFile,
                size = 56.dp,
                faded = tile.mark == AttendanceMark.ABSENT && !tile.hasConflict,
            )
            Text(
                text = tile.worker.name,
                style = MaterialTheme.typography.labelMedium,
                color = NaaleduColors.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            // Colour + Icon + Text badge on every tile
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (tile.isLocked) NaaleduColors.AbsentSurface else state.surface)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    imageVector = if (tile.isLocked) NaaleduIcons.Lock else NaaleduIcons.forState(state),
                    contentDescription = null,
                    tint = if (tile.isLocked) NaaleduColors.AbsentInk else state.ink,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (tile.isLocked) NaaleduColors.AbsentInk else state.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AttendanceStep2Content(
    uiState: DailyAttendanceUiState,
    contentPadding: PaddingValues,
    onResolveConflict: (AttendanceConflictItem, AttendanceMark) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .consumeWindowInsets(contentPadding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 3 big counts: Present / Half day / Absent
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Step2CountCard(
                count = uiState.presentCount,
                label = stringResource(R.string.state_present),
                state = SemanticState.PRESENT,
                modifier = Modifier.weight(1f),
            )
            Step2CountCard(
                count = uiState.halfCount,
                label = stringResource(R.string.state_half),
                state = SemanticState.HALF,
                modifier = Modifier.weight(1f),
            )
            Step2CountCard(
                count = uiState.absentCount,
                label = stringResource(R.string.att_count_absent),
                state = SemanticState.ABSENT,
                modifier = Modifier.weight(1f),
            )
        }

        // Orange Conflict Cards ("Keep Appa's" / "Keep mine")
        uiState.conflicts.forEach { conflict ->
            val theirMarkLabel = markLabel(conflict.otherMark)
            val myMarkLabel = markLabel(conflict.myMark)
            val timeStr = DateFormatter.shortTime(conflict.otherAtEpochMs)
            ConflictWarningCard(
                title = stringResource(R.string.conflict_title),
                message = stringResource(
                    R.string.conflict_body,
                    conflict.otherName,
                    conflict.workerName,
                    theirMarkLabel,
                    timeStr,
                    myMarkLabel,
                ),
                keepTheirsLabel = stringResource(R.string.conflict_keep_theirs, conflict.otherName),
                keepMineLabel = stringResource(R.string.conflict_keep_mine),
                onKeepTheirs = { onResolveConflict(conflict, conflict.otherMark) },
                onKeepMine = { onResolveConflict(conflict, conflict.myMark) },
            )
        }

        // Half day photo + name chips
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.att_half_today),
                    style = MaterialTheme.typography.titleMedium,
                    color = NaaleduColors.InkPrimary,
                )
                StateBadge(SemanticState.HALF, uiState.halfCount.toString())
            }
            if (uiState.halfTiles.isEmpty()) {
                Text(
                    text = stringResource(R.string.att_none_half),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NaaleduColors.InkMuted,
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    uiState.halfTiles.forEach { tile ->
                        WorkerSummaryChip(tile = tile, state = SemanticState.HALF)
                    }
                }
            }
        }

        // Absent photo + name chips
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.att_absent_today),
                    style = MaterialTheme.typography.titleMedium,
                    color = NaaleduColors.InkPrimary,
                )
                StateBadge(SemanticState.ABSENT, uiState.absentCount.toString())
            }
            if (uiState.absentTiles.isEmpty()) {
                Text(
                    text = stringResource(R.string.att_none_absent),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NaaleduColors.PresentInk,
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    uiState.absentTiles.forEach { tile ->
                        WorkerSummaryChip(tile = tile, state = SemanticState.ABSENT)
                    }
                }
            }
        }
    }
}

@Composable
private fun Step2CountCard(
    count: Int,
    label: String,
    state: SemanticState,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = state.surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, state.ink.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = NaaleduIcons.forState(state),
                contentDescription = null,
                tint = state.ink,
                modifier = Modifier.size(22.dp),
            )
            Text(text = count.toString(), style = NaaleduTheme.type.amount, color = state.ink)
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = state.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun WorkerSummaryChip(
    tile: AttendanceWorkerTile,
    state: SemanticState,
) {
    Surface(
        color = state.surface,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, state.ink.copy(alpha = 0.3f)),
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WorkerAvatar(
                name = tile.worker.name,
                groupColor = NaaleduColors.group(tile.groupColor),
                contentDescription = null,
                photoFile = tile.photoFile,
                size = 34.dp,
            )
            Text(
                text = tile.worker.name,
                style = MaterialTheme.typography.bodyMedium,
                color = NaaleduColors.InkPrimary,
            )
        }
    }
}

@Composable
private fun markLabel(mark: AttendanceMark): String = when (mark) {
    AttendanceMark.PRESENT -> stringResource(R.string.state_present)
    AttendanceMark.HALF -> stringResource(R.string.state_half)
    AttendanceMark.ABSENT -> stringResource(R.string.state_absent)
}
