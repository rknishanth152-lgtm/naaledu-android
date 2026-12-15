package com.naaledu.app.ui.attendance

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naaledu.app.R
import com.naaledu.app.core.designsystem.ConflictWarningCard
import com.naaledu.app.core.designsystem.MinTouchTarget
import com.naaledu.app.core.designsystem.NaaleduColors
import com.naaledu.app.core.designsystem.NaaleduIcons
import com.naaledu.app.core.designsystem.NaaleduMotion
import com.naaledu.app.core.designsystem.NaaleduShape
import com.naaledu.app.core.designsystem.NaaleduTheme
import com.naaledu.app.core.designsystem.PrimaryBottomButton
import com.naaledu.app.core.designsystem.SemanticState
import com.naaledu.app.core.designsystem.StateBadge
import com.naaledu.app.core.designsystem.WorkerAvatar
import com.naaledu.app.core.designsystem.rememberFarmHaptics
import com.naaledu.app.core.designsystem.rememberReduceMotion
import com.naaledu.app.core.designsystem.topHairline
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.DateFormatter
import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.ui.common.GroupSectionHeader
import com.naaledu.app.ui.common.NaaleduTopBar
import com.naaledu.app.ui.common.safeBottomPadding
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
                modifier = Modifier.topHairline(NaaleduColors.BorderHairline),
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
                            text = stringResource(
                                if (uiState.isSaving) R.string.att_saving else R.string.att_save,
                            ),
                            enabled = !uiState.isSaving,
                            icon = NaaleduIcons.Check,
                            containerColor = NaaleduColors.PresentInk,
                            onClick = {
                                viewModel.saveAttendance(
                                    onSaved = {
                                        haptics.confirm()
                                        onBackHome()
                                    },
                                    onError = {
                                        haptics.reject()
                                    },
                                )
                            },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        AnimatedContent(
            targetState = uiState.step,
            transitionSpec = {
                NaaleduMotion.wizardStepTransform(
                    forward = targetState == AttendanceStep.CHECK,
                    reduceMotion = reduceMotion,
                )
            },
            contentKey = { it },
            label = "attendance_step",
        ) { targetStep ->
            if (targetStep == AttendanceStep.MARK) {
                AttendanceStep1Content(
                    uiState = uiState,
                    language = language,
                    reduceMotion = reduceMotion,
                    contentPadding = innerPadding,
                    onPrevDay = {
                        haptics.segmentTick()
                        viewModel.prevDay()
                    },
                    onNextDay = {
                        if (viewModel.nextDay()) haptics.segmentTick() else haptics.reject()
                    },
                    onSelectDate = { date ->
                        if (viewModel.selectDate(date)) haptics.segmentTick() else haptics.reject()
                    },
                    onSameAsLastDay = {
                        if (viewModel.applySameAsLastWorkingDay()) haptics.confirm() else haptics.reject()
                    },
                    onEveryoneCame = {
                        haptics.confirm()
                        viewModel.markEveryoneCame()
                    },
                    onToggleMark = { workerId, targetMark ->
                        when (viewModel.toggleWorkerMark(workerId, targetMark)) {
                            TapWorkerOutcome.MARKED -> haptics.markOn()
                            TapWorkerOutcome.CLEARED -> haptics.markOff()
                            TapWorkerOutcome.LOCKED -> haptics.reject()
                        }
                    },
                )
            } else {
                AttendanceStep2Content(
                    uiState = uiState,
                    language = language,
                    contentPadding = innerPadding,
                    onResolveConflict = { item, mark ->
                        haptics.confirm()
                        viewModel.resolveConflict(item, mark)
                    },
                )
            }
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
                Button(
                    onClick = {
                        viewModel.dismissNotice()
                        onOpenWeeklyPay(uiState.selectedDate)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NaaleduColors.AdvanceInk),
                ) {
                    Text(stringResource(R.string.att_open_weekly_pay))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissNotice) {
                    Text(stringResource(R.string.common_close))
                }
            },
        )
    }
}

@Composable
private fun AttendanceStep1Content(
    uiState: DailyAttendanceUiState,
    language: AppLanguage,
    reduceMotion: Boolean,
    contentPadding: PaddingValues,
    onPrevDay: () -> Unit,
    onNextDay: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onSameAsLastDay: () -> Unit,
    onEveryoneCame: () -> Unit,
    onToggleMark: (String, AttendanceMark) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .consumeWindowInsets(contentPadding),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = safeBottomPadding(contentPadding, extra = 24.dp),
        ),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        // Thumb-friendly 3-day date switcher (< Sun 13 Dec | Mon 14 Dec | Tue 15 Dec >)
        item(key = "date_bar", contentType = "header") {
            Box(modifier = Modifier.padding(bottom = 10.dp)) {
                DateSelectorBar(
                    selectedDate = uiState.selectedDate,
                    today = uiState.today,
                    canGoNext = uiState.canGoNextDay,
                    language = language,
                    onPrevDay = onPrevDay,
                    onNextDay = onNextDay,
                    onSelectDate = onSelectDate,
                )
            }
        }

        // Shortcut buttons: "Same as [last working day]" + "Everyone came"
        item(key = "shortcuts", contentType = "shortcuts") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val lastDay = uiState.lastWorkingDay
                OutlinedButton(
                    onClick = onSameAsLastDay,
                    enabled = lastDay != null,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .defaultMinSize(minHeight = MinTouchTarget),
                    shape = NaaleduShape.Key,
                    border = BorderStroke(1.5.dp, NaaleduColors.BorderHairline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = NaaleduColors.CardSurface,
                        contentColor = NaaleduColors.InkPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = if (lastDay != null) {
                            stringResource(R.string.att_same_as_last, DateFormatter.shortDate(lastDay.date, language))
                        } else {
                            stringResource(R.string.att_same_as_last, "—")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onEveryoneCame,
                    enabled = uiState.tiles.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .defaultMinSize(minHeight = MinTouchTarget),
                    shape = NaaleduShape.Key,
                    border = BorderStroke(1.5.dp, NaaleduColors.PresentInk),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = NaaleduColors.PresentSurface,
                        contentColor = NaaleduColors.PresentInk,
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.att_everyone_came),
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Inline notice (e.g. future date / no working day)
        uiState.noticeRes?.let { res ->
            if (uiState.lockedWorkerAlertName == null) {
                item(key = "notice", contentType = "notice") {
                    Surface(
                        color = NaaleduColors.WarningSurface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, NaaleduColors.WarningInk),
                        modifier = Modifier.padding(bottom = 10.dp),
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
            item(key = "empty", contentType = "empty") {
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
        } else if (uiState.hasGroups) {
            uiState.sections.forEachIndexed { sectionIndex, section ->
                item(
                    key = "att_grp_${section.groupId ?: "ungrouped"}",
                    contentType = "group_header",
                ) {
                    GroupSectionHeader(
                        groupName = section.groupName,
                        groupColor = section.groupColor,
                        trailingBadge = "${section.markedCount} / ${section.totalCount}",
                        modifier = Modifier.padding(
                            top = if (sectionIndex == 0) 2.dp else 14.dp,
                            bottom = 6.dp,
                        ),
                    )
                }
                itemsIndexed(
                    items = section.tiles,
                    key = { _, it -> it.worker.id },
                    contentType = { _, _ -> "worker_roll_row" },
                ) { idx, tile ->
                    AttendanceRollCallRow(
                        tile = tile,
                        isFirst = idx == 0,
                        isLast = idx == section.tiles.lastIndex,
                        reduceMotion = reduceMotion,
                        onToggleMark = { targetMark -> onToggleMark(tile.worker.id, targetMark) },
                        modifier = Modifier.animateItem(
                            placementSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ItemPlacementSpring),
                        ),
                    )
                }
            }
        } else {
            itemsIndexed(
                items = uiState.tiles,
                key = { _, it -> it.worker.id },
                contentType = { _, _ -> "worker_roll_row" },
            ) { idx, tile ->
                AttendanceRollCallRow(
                    tile = tile,
                    isFirst = idx == 0,
                    isLast = idx == uiState.tiles.lastIndex,
                    reduceMotion = reduceMotion,
                    onToggleMark = { targetMark -> onToggleMark(tile.worker.id, targetMark) },
                    modifier = Modifier.animateItem(
                        placementSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ItemPlacementSpring),
                    ),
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
    onSelectDate: (LocalDate) -> Unit,
) {
    val reduceMotion = rememberReduceMotion()
    // Sliding 3-day window anchored at `today` when viewing today/yesterday, or centered around older dates.
    val windowEnd = remember(selectedDate, today) {
        val candidate = selectedDate.plusDays(1)
        if (candidate.isAfter(today)) today else candidate
    }
    val visibleDays = remember(windowEnd) {
        listOf(windowEnd.minusDays(2), windowEnd.minusDays(1), windowEnd)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.animateContentSize(NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ExpandSpring)),
    ) {
        Surface(
            color = NaaleduColors.PaperSubtle,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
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

                visibleDays.forEach { day ->
                    val isSelected = day == selectedDate
                    val isDayToday = day == today
                    val bg by animateColorAsState(
                        targetValue = if (isSelected) NaaleduColors.PresentInk else NaaleduColors.CardSurface,
                        animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffectFast),
                        label = "date_pill_bg",
                    )
                    val border by animateColorAsState(
                        targetValue = when {
                            isSelected -> NaaleduColors.PresentInk
                            isDayToday -> NaaleduColors.PresentInk.copy(alpha = 0.4f)
                            else -> NaaleduColors.BorderHairline
                        },
                        animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffectFast),
                        label = "date_pill_border",
                    )
                    val primaryInk = if (isSelected) NaaleduColors.CardSurface else NaaleduColors.InkPrimary
                    val secondaryInk = when {
                        isSelected -> NaaleduColors.PresentSurface
                        isDayToday -> NaaleduColors.PresentInk
                        else -> NaaleduColors.InkMuted
                    }
                    val pillCd = DateFormatter.dayAndShortDate(day, language)

                    Surface(
                        color = bg,
                        shape = NaaleduShape.Segment,
                        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, border),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = MinTouchTarget)
                            .testTag("att_date_pill_$day")
                            .clip(NaaleduShape.Segment)
                            .clickable(role = Role.Tab) { onSelectDate(day) }
                            .semantics {
                                contentDescription = pillCd
                                selected = isSelected
                            },
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            BasicText(
                                text = DateFormatter.compactWeekday(day.dayOfWeek, language),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = secondaryInk,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                ),
                                maxLines = 1,
                                softWrap = false,
                                autoSize = TextAutoSize.StepBased(
                                    minFontSize = 10.sp,
                                    maxFontSize = 12.sp,
                                    stepSize = 0.5.sp,
                                ),
                            )
                            BasicText(
                                text = DateFormatter.shortDate(day, language),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = primaryInk,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                    textAlign = TextAlign.Center,
                                ),
                                maxLines = 1,
                                softWrap = false,
                                autoSize = TextAutoSize.StepBased(
                                    minFontSize = 10.sp,
                                    maxFontSize = 13.sp,
                                    stepSize = 0.5.sp,
                                ),
                            )
                        }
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

        if (selectedDate != today) {
            Surface(
                color = NaaleduColors.AdvanceSurface,
                shape = NaaleduShape.Segment,
                border = BorderStroke(1.dp, NaaleduColors.AdvanceInk.copy(alpha = 0.35f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = NaaleduIcons.Calendar,
                        contentDescription = null,
                        tint = NaaleduColors.AdvanceInk,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(
                            R.string.att_past_date_banner,
                            DateFormatter.dayAndShortDate(selectedDate, language),
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = NaaleduColors.AdvanceInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { onSelectDate(today) },
                        modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                    ) {
                        Text(
                            text = stringResource(R.string.att_jump_today),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = NaaleduColors.AdvanceInk,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AttendanceRollCallRow(
    tile: AttendanceWorkerTile,
    isFirst: Boolean,
    isLast: Boolean,
    reduceMotion: Boolean,
    onToggleMark: (AttendanceMark) -> Unit,
    modifier: Modifier = Modifier,
) {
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
    val marked = tile.mark != AttendanceMark.ABSENT
    val stateIcon = if (tile.isLocked) NaaleduIcons.Lock else NaaleduIcons.forState(state)

    val rowBg by animateColorAsState(
        targetValue = when {
            tile.hasConflict -> NaaleduColors.WarningSurface
            tile.mark == AttendanceMark.PRESENT -> NaaleduColors.PresentSurface
            tile.mark == AttendanceMark.HALF -> NaaleduColors.HalfSurface
            else -> NaaleduColors.CardSurface
        },
        animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffectFast),
        label = "roll_row_bg",
    )
    val statusInk by animateColorAsState(
        targetValue = if (tile.isLocked) NaaleduColors.AbsentInk else state.ink,
        animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffectFast),
        label = "roll_row_status_ink",
    )
    val rowShape = remember(isFirst, isLast) {
        when {
            isFirst && isLast -> RoundedCornerShape(16.dp)
            isFirst -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
            isLast -> RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
            else -> RectangleShape
        }
    }
    val sheetBorderColor = NaaleduColors.BorderHairline
    val rowDividerColor = NaaleduColors.BorderHairline.copy(alpha = 0.7f)

    // Unified ruled ledger sheet row (virtualized per worker, soft full-row semantic wash, no colored left stripe)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 68.dp)
            .testTag("att_row_${tile.worker.id}")
            .clip(rowShape)
            .drawBehind {
                drawRect(color = rowBg)
                val stroke = 1.dp.toPx()
                val half = stroke / 2f
                val w = size.width
                val h = size.height
                val r = (16.dp.toPx() - half).coerceAtLeast(0f)

                if (!isFirst) {
                    val inset = 12.dp.toPx()
                    drawLine(
                        color = rowDividerColor,
                        start = Offset(inset, half),
                        end = Offset(w - inset, half),
                        strokeWidth = stroke,
                    )
                }

                when {
                    isFirst && isLast -> {
                        drawRoundRect(
                            color = sheetBorderColor,
                            topLeft = Offset(half, half),
                            size = Size(w - stroke, h - stroke),
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = stroke),
                        )
                    }
                    isFirst -> {
                        val path = Path().apply {
                            moveTo(half, h)
                            lineTo(half, half + r)
                            arcTo(Rect(half, half, half + 2f * r, half + 2f * r), 180f, 90f, false)
                            lineTo(w - half - r, half)
                            arcTo(Rect(w - half - 2f * r, half, w - half, half + 2f * r), 270f, 90f, false)
                            lineTo(w - half, h)
                        }
                        drawPath(path = path, color = sheetBorderColor, style = Stroke(width = stroke))
                    }
                    isLast -> {
                        val path = Path().apply {
                            moveTo(half, 0f)
                            lineTo(half, h - half - r)
                            arcTo(Rect(half, h - half - 2f * r, half + 2f * r, h - half), 180f, -90f, false)
                            lineTo(w - half - r, h - half)
                            arcTo(Rect(w - half - 2f * r, h - half - 2f * r, w - half, h - half), 90f, -90f, false)
                            lineTo(w - half, 0f)
                        }
                        drawPath(path = path, color = sheetBorderColor, style = Stroke(width = stroke))
                    }
                    else -> {
                        drawLine(sheetBorderColor, Offset(half, 0f), Offset(half, h), stroke)
                        drawLine(sheetBorderColor, Offset(w - half, 0f), Offset(w - half, h), stroke)
                    }
                }
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        WorkerAvatar(
            name = tile.worker.name,
            groupColor = NaaleduColors.groupOrNeutral(tile.groupColor),
            contentDescription = null,
            photoFile = tile.photoFile,
            size = 44.dp,
            faded = false,
            square = true,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            BasicText(
                text = tile.worker.name,
                style = MaterialTheme.typography.titleSmall.copy(color = NaaleduColors.InkPrimary),
                maxLines = 2,
                softWrap = true,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 14.sp,
                    maxFontSize = 16.sp,
                    stepSize = 0.5.sp,
                ),
            )
            // Colour + Icon + Text on every row (never colour alone)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = stateIcon,
                    contentDescription = null,
                    tint = statusInk,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (marked || tile.hasConflict) FontWeight.SemiBold else FontWeight.Medium,
                    color = statusInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val presentSelected = tile.mark == AttendanceMark.PRESENT
            val halfSelected = tile.mark == AttendanceMark.HALF
            RollCallMarkKey(
                selected = presentSelected,
                isLocked = tile.isLocked,
                selectedFill = NaaleduColors.PresentInk,
                unselectedInk = NaaleduColors.PresentInk,
                reduceMotion = reduceMotion,
                contentDescription = stringResource(R.string.att_mark_present_cd, tile.worker.name),
                onClick = { onToggleMark(AttendanceMark.PRESENT) },
                modifier = Modifier.testTag("att_present_${tile.worker.id}"),
            ) { tint ->
                Icon(
                    imageVector = NaaleduIcons.Check,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(22.dp),
                )
            }
            RollCallMarkKey(
                selected = halfSelected,
                isLocked = tile.isLocked,
                selectedFill = NaaleduColors.HalfFill,
                unselectedInk = NaaleduColors.HalfInk,
                reduceMotion = reduceMotion,
                contentDescription = stringResource(R.string.att_mark_half_cd, tile.worker.name),
                onClick = { onToggleMark(AttendanceMark.HALF) },
                modifier = Modifier.testTag("att_half_${tile.worker.id}"),
            ) { tint ->
                Text(
                    text = stringResource(R.string.att_half_symbol),
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                    fontWeight = FontWeight.Bold,
                    color = tint,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun RollCallMarkKey(
    selected: Boolean,
    isLocked: Boolean,
    selectedFill: Color,
    unselectedInk: Color,
    reduceMotion: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (tint: Color) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val stampScale = remember { Animatable(1f) }
    LaunchedEffect(selected) {
        if (!reduceMotion && selected) {
            stampScale.snapTo(0.84f)
            stampScale.animateTo(1f, animationSpec = NaaleduMotion.StampSpring)
        } else {
            stampScale.snapTo(1f)
        }
    }
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 0.93f else 1f,
        animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.SpatialFast),
        label = "roll_key_press",
    )
    val bg by animateColorAsState(
        targetValue = when {
            isLocked && selected -> NaaleduColors.AbsentInk
            isLocked -> NaaleduColors.AbsentSurface
            selected -> selectedFill
            else -> NaaleduColors.CardSurface
        },
        animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffectFast),
        label = "roll_key_bg",
    )
    val border by animateColorAsState(
        targetValue = when {
            isLocked -> NaaleduColors.BorderHairline
            selected -> selectedFill
            else -> NaaleduColors.BorderHairline
        },
        animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffectFast),
        label = "roll_key_border",
    )
    val tint by animateColorAsState(
        targetValue = when {
            isLocked && selected -> NaaleduColors.CardSurface
            isLocked -> NaaleduColors.AbsentInk
            selected -> NaaleduColors.CardSurface
            else -> unselectedInk
        },
        animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffectFast),
        label = "roll_key_tint",
    )

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = MinTouchTarget, minHeight = MinTouchTarget)
            .graphicsLayer {
                val s = stampScale.value * pressScale
                scaleX = s
                scaleY = s
            }
            .clip(NaaleduShape.Segment)
            .drawBehind {
                val r = 12.dp.toPx()
                drawRoundRect(color = bg, cornerRadius = CornerRadius(r, r))
                val strokePx = 1.5.dp.toPx()
                drawRoundRect(
                    color = border,
                    topLeft = Offset(strokePx / 2f, strokePx / 2f),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius((r - strokePx / 2f).coerceAtLeast(0f)),
                    style = Stroke(width = strokePx),
                )
            }
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = selectedFill),
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                this.contentDescription = contentDescription
                this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) {
        content(tint)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AttendanceStep2Content(
    uiState: DailyAttendanceUiState,
    language: AppLanguage,
    contentPadding: PaddingValues,
    onResolveConflict: (AttendanceConflictItem, AttendanceMark) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .consumeWindowInsets(contentPadding)
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Prominent error banner — saveAttendance NEVER fails silently
        uiState.noticeRes?.let { res ->
            if (uiState.lockedWorkerAlertName == null) {
                Surface(
                    color = NaaleduColors.CutSurface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.5.dp, NaaleduColors.CutInk),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("att_step2_error_banner")
                        .semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = NaaleduIcons.Warning,
                            contentDescription = null,
                            tint = NaaleduColors.CutInk,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = stringResource(res),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = NaaleduColors.CutInk,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Clear date confirmation pill when saving a past unlocked date
        if (uiState.selectedDate != uiState.today) {
            Surface(
                color = NaaleduColors.AdvanceSurface,
                shape = NaaleduShape.Segment,
                border = BorderStroke(1.dp, NaaleduColors.AdvanceInk.copy(alpha = 0.35f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = NaaleduIcons.Calendar,
                        contentDescription = null,
                        tint = NaaleduColors.AdvanceInk,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(
                            R.string.att_past_date_banner,
                            DateFormatter.dayAndShortDate(uiState.selectedDate, language),
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = NaaleduColors.AdvanceInk,
                    )
                }
            }
        }
        // 3 big counts: Present / Half day / Absent
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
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
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(NaaleduShape.Key)
            .background(state.surface)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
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
            maxLines = 2, // "வரவில்லை" is wider than a third of a 360dp row
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun WorkerSummaryChip(
    tile: AttendanceWorkerTile,
    state: SemanticState,
) {
    Row(
        modifier = Modifier
            .clip(NaaleduShape.Key)
            .background(NaaleduColors.CardSurface)
            .border(1.dp, NaaleduColors.BorderHairline, NaaleduShape.Key)
            .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box {
            WorkerAvatar(
                name = tile.worker.name,
                groupColor = NaaleduColors.groupOrNeutral(tile.groupColor),
                contentDescription = null,
                photoFile = tile.photoFile,
                size = 44.dp,
                square = true,
            )
        }
        Icon(NaaleduIcons.forState(state), contentDescription = null, tint = state.ink, modifier = Modifier.size(16.dp))
        Text(
            text = tile.worker.name,
            style = MaterialTheme.typography.bodyMedium,
            color = NaaleduColors.InkPrimary,
        )
    }
}

@Composable
private fun markLabel(mark: AttendanceMark): String = when (mark) {
    AttendanceMark.PRESENT -> stringResource(R.string.state_present)
    AttendanceMark.HALF -> stringResource(R.string.state_half)
    AttendanceMark.ABSENT -> stringResource(R.string.state_absent)
}
