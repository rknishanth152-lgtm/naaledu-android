package com.naaledu.app.ui.pay

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.naaledu.app.core.designsystem.LedgerRule
import com.naaledu.app.core.designsystem.NaaleduShape
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import com.naaledu.app.core.i18n.DayCountFormatter
import com.naaledu.app.core.i18n.RupeeFormatter
import com.naaledu.app.domain.model.WeekPeriod
import com.naaledu.app.ui.common.GroupSectionHeader
import com.naaledu.app.ui.common.NaaleduTopBar
import com.naaledu.app.ui.common.safeBottomPadding
import java.time.LocalDate

@Composable
fun WeeklyPayScreen(
    language: AppLanguage,
    initialWeekStartIso: String?,
    onBackHome: () -> Unit,
    onOpenMoneyForWorker: (String) -> Unit,
    onOpenConflictCheck: (LocalDate) -> Unit,
    isExportingPdf: Boolean = false,
    onExportPdf: (WeekPeriod) -> Unit = {},
    viewModel: WeeklyPayViewModel = hiltViewModel(),
) {
    LaunchedEffect(initialWeekStartIso) {
        viewModel.initialize(initialWeekStartIso)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = rememberFarmHaptics()
    val reduceMotion = rememberReduceMotion()

    var expandedWorkerIds by remember(uiState.activeFarmId) { mutableStateOf(emptySet<String>()) }
    var showSettleTodayConfirm by remember(uiState.activeFarmId) { mutableStateOf(false) }
    var changeFinalTarget by remember(uiState.activeFarmId) { mutableStateOf<WeeklyPayWorkerItem?>(null) }
    var writeOffTarget by remember(uiState.activeFarmId) { mutableStateOf<WeeklyPayWorkerItem?>(null) }

    Scaffold(
        containerColor = NaaleduColors.PaperCanvas,
        topBar = {
            NaaleduTopBar(
                title = stringResource(R.string.pay_title),
                subtitle = DateFormatter.weekRange(uiState.week.start, uiState.week.end, language),
                onBack = onBackHome,
                actions = {
                    IconButton(
                        onClick = {
                            haptics.segmentTick()
                            onExportPdf(uiState.week)
                        },
                        enabled = !isExportingPdf,
                        modifier = Modifier
                            .defaultMinSize(minWidth = MinTouchTarget, minHeight = MinTouchTarget)
                            .testTag("pay_export_pdf"),
                    ) {
                        if (isExportingPdf) {
                            CircularProgressIndicator(
                                color = NaaleduColors.PresentInk,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            Icon(
                                imageVector = NaaleduIcons.Share,
                                contentDescription = stringResource(R.string.pdf_export_cd),
                                tint = NaaleduColors.PresentInk,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                },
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Week Header Card
            item(key = "week_header", contentType = "week_header") {
                WeeklyPayHeaderCard(
                    uiState = uiState,
                    language = language,
                    onPrevWeek = {
                        haptics.segmentTick()
                        viewModel.prevWeek()
                    },
                    onNextWeek = {
                        haptics.segmentTick()
                        viewModel.nextWeek()
                    },
                    onSettleToday = {
                        haptics.segmentTick()
                        showSettleTodayConfirm = true
                    },
                )
            }

            // Toast / status banner if any
            uiState.messageRes?.let { res ->
                item(key = "status_msg", contentType = "status_msg") {
                    val text = if (uiState.messageArg != null) {
                        stringResource(res, uiState.messageArg!!)
                    } else {
                        stringResource(res)
                    }
                    Surface(
                        color = NaaleduColors.AdvanceSurface,
                        shape = NaaleduShape.Key,
                        border = BorderStroke(1.dp, NaaleduColors.AdvanceInk),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = NaaleduColors.InkPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = viewModel::dismissMessage,
                                modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                            ) {
                                Text(stringResource(R.string.common_close), color = NaaleduColors.AdvanceInk)
                            }
                        }
                    }
                }
            }

            if (uiState.sections.isEmpty()) {
                item(key = "empty_week", contentType = "empty") {
                    Surface(
                        color = NaaleduColors.CardSurface,
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                    ) {
                        Text(
                            text = stringResource(R.string.pay_empty_week),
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
                uiState.sections.forEach { section ->
                    if (section.groupId != null || uiState.hasGroups) {
                        item(
                            key = "grp_${section.groupId ?: "ungrouped"}",
                            contentType = "group_header",
                        ) {
                            GroupSectionHeader(
                                groupName = section.groupName,
                                groupColor = section.groupColor,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }

                    items(
                        items = section.workers,
                        key = { "${uiState.week.start}_${it.worker.id}" },
                        contentType = { "pay_worker_card" },
                    ) { item ->
                        val isExpanded = item.worker.id in expandedWorkerIds
                        WeeklyPayWorkerCard(
                            item = item,
                            isOwner = uiState.isOwner,
                            isExpanded = isExpanded,
                            isBusy = uiState.busyWorkerId == item.worker.id,
                            reduceMotion = reduceMotion,
                            modifier = Modifier.animateItem(
                                placementSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ItemPlacementSpring),
                            ),
                            onToggleExpand = {
                                haptics.segmentTick()
                                expandedWorkerIds = if (isExpanded) {
                                    expandedWorkerIds - item.worker.id
                                } else {
                                    expandedWorkerIds + item.worker.id
                                }
                            },
                            onAddMoney = {
                                haptics.segmentTick()
                                onOpenMoneyForWorker(item.worker.id)
                            },
                            onChangeFinalAmount = {
                                haptics.segmentTick()
                                changeFinalTarget = item
                            },
                            onWriteOff = {
                                haptics.segmentTick()
                                writeOffTarget = item
                            },
                            onFixConflict = {
                                haptics.segmentTick()
                                onOpenConflictCheck(item.firstConflictDate ?: uiState.week.end)
                            },
                            onMarkPaid = {
                                if (item.hasOpenConflict) {
                                    haptics.reject()
                                } else {
                                    haptics.confirm()
                                }
                                viewModel.markAsPaid(item.worker.id)
                            },
                            onUnmarkPaid = {
                                haptics.segmentTick()
                                viewModel.requestUnmarkPaidPreview(item.worker.id)
                            },
                        )
                    }
                }

                // Bottom Weekly Summary Card
                item(key = "weekly_summary", contentType = "weekly_summary") {
                    WeeklySummaryCard(summary = uiState.summary)
                }
            }
        }
    }

    // Settle Today confirmation dialog
    if (showSettleTodayConfirm) {
        AlertDialog(
            onDismissRequest = { showSettleTodayConfirm = false },
            containerColor = NaaleduColors.CardSurface,
            title = { Text(stringResource(R.string.pay_settle_today)) },
            text = { Text(stringResource(R.string.pay_settle_today_confirm)) },
            confirmButton = {
                Button(
                    onClick = {
                        showSettleTodayConfirm = false
                        haptics.confirm()
                        viewModel.settleToday()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NaaleduColors.AdvanceInk),
                ) {
                    Text(stringResource(R.string.common_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSettleTodayConfirm = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    // "Change final amount" dialog
    changeFinalTarget?.let { target ->
        ChangeFinalAmountDialog(
            item = target,
            onDismiss = { changeFinalTarget = null },
            onSave = { desiredRupees ->
                haptics.confirm()
                viewModel.setFinalAmount(target.worker.id, desiredRupees)
                changeFinalTarget = null
            },
        )
    }

    // Owner-only "Write off" confirmation dialog
    writeOffTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { writeOffTarget = null },
            containerColor = NaaleduColors.CardSurface,
            title = { Text(stringResource(R.string.pay_write_off)) },
            text = {
                Text(
                    stringResource(
                        R.string.pay_write_off_confirm,
                        RupeeFormatter.format(target.breakdown.carriedInPaise),
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.confirm()
                        viewModel.writeOffCarried(target.worker.id)
                        writeOffTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NaaleduColors.PresentInk),
                ) {
                    Text(stringResource(R.string.common_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { writeOffTarget = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    // Owner-only "Un-mark paid" confirmation dialog with pay-difference preview
    uiState.unmarkPreview?.let { preview ->
        val diffSign = if (preview.diff.differencePaise >= 0) "+" else "−"
        val diffFormatted = "$diffSign ${RupeeFormatter.format(kotlin.math.abs(preview.diff.differencePaise))}"
        AlertDialog(
            onDismissRequest = viewModel::dismissUnmarkPreview,
            containerColor = NaaleduColors.CardSurface,
            title = { Text(stringResource(R.string.pay_unmark_paid)) },
            text = {
                Text(
                    stringResource(
                        R.string.pay_unmark_confirm,
                        preview.item.worker.name,
                        RupeeFormatter.format(preview.diff.previousPaidPaise),
                        RupeeFormatter.format(preview.diff.newToPayPaise),
                        diffFormatted,
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.confirm()
                        viewModel.confirmUnmarkPaid()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NaaleduColors.CutInk),
                ) {
                    Text(stringResource(R.string.pay_unmark_paid))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissUnmarkPreview) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeeklyPayHeaderCard(
    uiState: WeeklyPayUiState,
    language: AppLanguage,
    onPrevWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onSettleToday: () -> Unit,
) {
    val reduceMotion = rememberReduceMotion()
    Surface(
        color = Color.Transparent,
        modifier = Modifier.animateContentSize(NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ExpandSpring)),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(NaaleduColors.PaperSubtle)
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onPrevWeek,
                    modifier = Modifier.defaultMinSize(minWidth = MinTouchTarget, minHeight = MinTouchTarget),
                ) {
                    Icon(
                        imageVector = NaaleduIcons.ChevronLeft,
                        contentDescription = stringResource(R.string.pay_prev_week),
                        tint = NaaleduColors.InkPrimary,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = DateFormatter.weekRange(uiState.week.start, uiState.week.end, language),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = NaaleduColors.InkPrimary,
                    )
                    Text(
                        text = stringResource(
                            R.string.pay_settle_day,
                            stringResource(DateFormatter.dayOfWeekRes(uiState.settleDay)),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = NaaleduColors.InkSecondary,
                    )
                }
                IconButton(
                    onClick = onNextWeek,
                    enabled = uiState.canGoNextWeek,
                    modifier = Modifier.defaultMinSize(minWidth = MinTouchTarget, minHeight = MinTouchTarget),
                ) {
                    Icon(
                        imageVector = NaaleduIcons.ChevronRight,
                        contentDescription = stringResource(R.string.pay_next_week),
                        tint = if (uiState.canGoNextWeek) NaaleduColors.InkPrimary else NaaleduColors.BorderHairline,
                    )
                }
            }

            // FlowRow (not Row): at Tamil + large font the label column fills the width, and a Row
            // squeezed the paid-progress badge to 0dp (text wrapped one glyph per line). The badge
            // now wraps below the total instead.
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                itemVerticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.pay_total_to_pay),
                        style = MaterialTheme.typography.labelMedium,
                        color = NaaleduColors.InkSecondary,
                    )
                    Text(
                        text = RupeeFormatter.format(uiState.summary.totalRemainingToPayPaise),
                        style = NaaleduTheme.type.amountHero,
                        color = NaaleduColors.InkPrimary,
                    )
                }
                StateBadge(
                    state = if (uiState.summary.totalCount > 0 && uiState.summary.paidCount == uiState.summary.totalCount) {
                        SemanticState.PRESENT
                    } else {
                        SemanticState.ADVANCE
                    },
                    text = stringResource(
                        R.string.pay_paid_progress,
                        uiState.summary.paidCount,
                        uiState.summary.totalCount,
                    ),
                )
            }

            if (uiState.canSettleToday) {
                OutlinedButton(
                    onClick = onSettleToday,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = MinTouchTarget),
                    shape = NaaleduShape.Key,
                    border = BorderStroke(1.5.dp, NaaleduColors.AdvanceInk),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NaaleduColors.AdvanceInk),
                ) {
                    Text(
                        text = stringResource(R.string.pay_settle_today),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeeklyPayWorkerCard(
    item: WeeklyPayWorkerItem,
    isOwner: Boolean,
    isExpanded: Boolean,
    isBusy: Boolean,
    reduceMotion: Boolean,
    onToggleExpand: () -> Unit,
    onAddMoney: () -> Unit,
    onChangeFinalAmount: () -> Unit,
    onWriteOff: () -> Unit,
    onFixConflict: () -> Unit,
    onMarkPaid: () -> Unit,
    onUnmarkPaid: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Three unmistakable looks: Unpaid (white, blue spine), Conflict-blocked (orange edge + spine),
    // Paid/Locked (receded paper, green spine + lock). Smooth Effect transitions on state change.
    val spine by animateColorAsState(
        targetValue = when {
            item.hasOpenConflict -> NaaleduColors.WarningInk
            item.isPaid -> NaaleduColors.PresentInk
            else -> NaaleduColors.AdvanceInk
        },
        animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffect),
        label = "pay_card_spine",
    )
    val cardColor by animateColorAsState(
        targetValue = if (item.isPaid) NaaleduColors.PaperSubtle else NaaleduColors.CardSurface,
        animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffect),
        label = "pay_card_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (item.hasOpenConflict) NaaleduColors.WarningInk else NaaleduColors.BorderHairline,
        animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffect),
        label = "pay_card_border",
    )
    val border = BorderStroke(if (item.isPaid) 1.dp else 1.5.dp, borderColor)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ExpandSpring)),
        shape = NaaleduShape.Tile,
        color = cardColor,
        border = border,
    ) {
      // Spine is drawn, not measured: IntrinsicSize.Min under-reported the wrapping FlowRow and
      // clipped the "to pay" amount at the bottom of the card.
      Row(
          modifier = Modifier.drawBehind {
              drawRect(spine, size = Size(6.dp.toPx(), size.height))
          },
      ) {
        Spacer(Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)) {
            // Card summary header — tap to expand/collapse
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = MinTouchTarget)
                    .clickable(role = Role.Button, onClick = onToggleExpand),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                WorkerAvatar(
                    name = item.worker.name,
                    groupColor = NaaleduColors.groupOrNeutral(item.groupColor),
                    contentDescription = null,
                    photoFile = item.photoFile,
                    size = 52.dp,
                    square = true,
                )
                // Three stacked lines (name / days + tags / to-pay + amount). The old single Row gave the
                // unweighted "to pay" column priority, so in Tamil names collapsed to "Ka…" and the
                // "changes" tag was squeezed to 0dp (one glyph per line, ~290dp tall card).
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = item.worker.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = NaaleduColors.InkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FlowRow(
                        itemVerticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = pluralStringResource(
                                R.plurals.pay_days_worked_plural,
                                DayCountFormatter.pluralQuantity(item.breakdown.halfDayUnits),
                                DayCountFormatter.fraction(item.breakdown.halfDayUnits),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = NaaleduColors.InkSecondary,
                        )
                        if (item.hasChanges) {
                            Surface(
                                color = NaaleduColors.HalfSurface,
                                shape = NaaleduShape.Tag,
                            ) {
                                Text(
                                    text = stringResource(R.string.pay_has_changes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NaaleduColors.HalfInk,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    if (item.isPaid) {
                        StateBadge(
                            state = SemanticState.PRESENT,
                            text = if (!item.paidByName.isNullOrBlank()) {
                                stringResource(R.string.pay_paid_by, item.paidByName)
                            } else {
                                stringResource(R.string.pay_paid)
                            },
                            icon = NaaleduIcons.Lock,
                        )
                    } else if (item.hasOpenConflict) {
                        StateBadge(
                            state = SemanticState.CONFLICT,
                            text = stringResource(R.string.state_conflict),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(
                                if (item.isPaid) R.string.pay_paid_amount_label else R.string.pay_to_pay,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.isPaid) NaaleduColors.PresentInk else NaaleduColors.InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (item.isPaid) {
                            Icon(NaaleduIcons.Lock, contentDescription = null, tint = NaaleduColors.PresentInk, modifier = Modifier.size(18.dp))
                        }
                        Text(
                            text = RupeeFormatter.format(item.displayToPayPaise),
                            style = NaaleduTheme.type.amount,
                            color = when {
                                item.isPaid -> NaaleduColors.PresentInk
                                item.hasOpenConflict -> NaaleduColors.WarningInk
                                else -> NaaleduColors.InkPrimary
                            },
                            maxLines = 1,
                        )
                    }
                }

                Icon(
                    imageVector = if (isExpanded) NaaleduIcons.ExpandLess else NaaleduIcons.ExpandMore,
                    contentDescription = null,
                    tint = NaaleduColors.InkSecondary,
                    modifier = Modifier.size(24.dp),
                )
            }

            if (isExpanded) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = NaaleduColors.BorderHairline)
                Spacer(Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Split wage lines
                    item.breakdown.wageLines.forEach { line ->
                        val parts = buildList {
                            if (line.fullDays > 0) {
                                add(
                                    stringResource(
                                        R.string.pay_wage_full,
                                        line.fullDays,
                                        RupeeFormatter.format(line.dayWagePaise),
                                    ),
                                )
                            }
                            if (line.halfDays > 0) {
                                add(
                                    stringResource(
                                        R.string.pay_wage_half,
                                        line.halfDays,
                                        RupeeFormatter.format(line.halfDayWagePaise),
                                    ),
                                )
                            }
                        }.joinToString(" + ")

                        BreakdownRow(
                            label = parts.ifEmpty { stringResource(R.string.pay_line_wages) },
                            amount = RupeeFormatter.format(line.totalPaise),
                            amountColor = NaaleduColors.InkPrimary,
                        )
                    }

                    if (item.breakdown.extrasPaise > 0L) {
                        BreakdownRow(
                            label = stringResource(R.string.pay_line_extras),
                            amount = RupeeFormatter.formatSigned(item.breakdown.extrasPaise, isCredit = true),
                            amountColor = NaaleduColors.PresentInk,
                        )
                    }
                    if (item.breakdown.cutsPaise > 0L) {
                        BreakdownRow(
                            label = stringResource(R.string.pay_line_cuts),
                            amount = RupeeFormatter.formatSigned(item.breakdown.cutsPaise, isCredit = false),
                            amountColor = NaaleduColors.CutInk,
                        )
                    }
                    if (item.breakdown.advancesPaise > 0L) {
                        BreakdownRow(
                            label = stringResource(R.string.pay_line_advances),
                            amount = RupeeFormatter.formatSigned(item.breakdown.advancesPaise, isCredit = false),
                            amountColor = NaaleduColors.AdvanceInk,
                        )
                    }
                    if (item.breakdown.carriedInPaise > 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.pay_line_carried),
                                style = MaterialTheme.typography.bodyMedium,
                                color = NaaleduColors.InkSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = RupeeFormatter.formatSigned(item.breakdown.carriedInPaise, isCredit = false),
                                style = NaaleduTheme.type.numericLabel,
                                color = NaaleduColors.AdvanceInk,
                            )
                            if (isOwner && !item.isPaid) {
                                Spacer(Modifier.width(8.dp))
                                TextButton(
                                    onClick = onWriteOff,
                                    modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                                ) {
                                    Text(
                                        text = stringResource(R.string.pay_write_off),
                                        color = NaaleduColors.CutInk,
                                    )
                                }
                            }
                        }
                    }
                    if (item.breakdown.adjustmentPaise != 0L) {
                        BreakdownRow(
                            label = stringResource(R.string.pay_line_adjustment),
                            amount = RupeeFormatter.formatSigned(
                                kotlin.math.abs(item.breakdown.adjustmentPaise),
                                isCredit = item.breakdown.adjustmentPaise > 0L,
                            ),
                            amountColor = NaaleduColors.InkPrimary,
                        )
                    }

                    if (item.displayCarriedOutPaise > 0L) {
                        Surface(
                            color = NaaleduColors.AdvanceSurface,
                            shape = NaaleduShape.Key,
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.pay_still_to_recover,
                                    RupeeFormatter.format(item.displayCarriedOutPaise),
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = NaaleduColors.AdvanceInk,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                            )
                        }
                    }

                    if (item.breakdown.missingWageDates.isNotEmpty()) {
                        Surface(
                            color = NaaleduColors.WarningSurface,
                            shape = NaaleduShape.Key,
                            border = BorderStroke(1.dp, NaaleduColors.WarningInk),
                        ) {
                            Text(
                                text = stringResource(R.string.pay_missing_wage),
                                style = MaterialTheme.typography.bodyMedium,
                                color = NaaleduColors.WarningInk,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                            )
                        }
                    }

                    if (item.hasOpenConflict) {
                        Surface(
                            color = NaaleduColors.WarningSurface,
                            shape = NaaleduShape.Key,
                            border = BorderStroke(1.5.dp, NaaleduColors.WarningInk),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = NaaleduIcons.Warning,
                                    contentDescription = null,
                                    tint = NaaleduColors.WarningInk,
                                    modifier = Modifier.size(22.dp),
                                )
                                Text(
                                    text = stringResource(R.string.pay_blocked_conflict),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = NaaleduColors.WarningInk,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = onFixConflict,
                                    modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                                ) {
                                    Text(
                                        text = stringResource(R.string.pay_fix_conflict),
                                        color = NaaleduColors.WarningInk,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    if (!item.isPaid) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onChangeFinalAmount,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .defaultMinSize(minHeight = MinTouchTarget),
                                shape = NaaleduShape.Key,
                            ) {
                                Text(
                                    text = stringResource(R.string.pay_change_final),
                                    style = MaterialTheme.typography.labelMedium,
                                    textAlign = TextAlign.Center,
                                )
                            }
                            OutlinedButton(
                                onClick = onAddMoney,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .defaultMinSize(minHeight = MinTouchTarget),
                                shape = NaaleduShape.Key,
                            ) {
                                Text(
                                    text = stringResource(R.string.pay_add_money),
                                    style = MaterialTheme.typography.labelMedium,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }

                        PrimaryBottomButton(
                            text = stringResource(R.string.pay_mark_paid),
                            icon = NaaleduIcons.Lock,
                            containerColor = NaaleduColors.PresentInk,
                            enabled = !isBusy && !item.hasOpenConflict,
                            onClick = onMarkPaid,
                        )
                    } else {
                        OutlinedButton(
                            onClick = onUnmarkPaid,
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = MinTouchTarget),
                            shape = NaaleduShape.Key,
                            border = BorderStroke(1.5.dp, NaaleduColors.CutInk),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NaaleduColors.CutInk),
                        ) {
                            Icon(NaaleduIcons.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.pay_unmark_paid),
                                style = MaterialTheme.typography.labelLarge,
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
private fun BreakdownRow(
    label: String,
    amount: String,
    amountColor: Color,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = NaaleduColors.InkSecondary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = amount,
                style = NaaleduTheme.type.numericLabel,
                fontWeight = FontWeight.Bold,
                color = amountColor,
            )
        }
        LedgerRule(color = NaaleduColors.BorderHairline.copy(alpha = 0.7f))
    }
}

@Composable
private fun WeeklySummaryCard(summary: WeeklyPaySummary) {
    Surface(
        color = NaaleduColors.CardSurface,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(NaaleduIcons.Book, contentDescription = null, tint = NaaleduColors.InkSecondary, modifier = Modifier.size(22.dp))
                Text(
                    text = stringResource(R.string.pay_summary_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = NaaleduColors.InkPrimary,
                )
            }
            BreakdownRow(
                label = stringResource(R.string.pay_summary_wages),
                amount = RupeeFormatter.format(summary.totalWagesPaise),
                amountColor = NaaleduColors.InkPrimary,
            )
            if (summary.totalExtrasPaise > 0L) {
                BreakdownRow(
                    label = stringResource(R.string.pay_line_extras),
                    amount = RupeeFormatter.formatSigned(summary.totalExtrasPaise, isCredit = true),
                    amountColor = NaaleduColors.PresentInk,
                )
            }
            if (summary.totalCutsPaise > 0L) {
                BreakdownRow(
                    label = stringResource(R.string.pay_line_cuts),
                    amount = RupeeFormatter.formatSigned(summary.totalCutsPaise, isCredit = false),
                    amountColor = NaaleduColors.CutInk,
                )
            }
            if (summary.totalAdvancesPaise > 0L) {
                BreakdownRow(
                    label = stringResource(R.string.pay_line_advances),
                    amount = RupeeFormatter.formatSigned(summary.totalAdvancesPaise, isCredit = false),
                    amountColor = NaaleduColors.AdvanceInk,
                )
            }
            LedgerRule(color = NaaleduColors.BorderStrong)
            Spacer(Modifier.height(2.dp))
            LedgerRule(color = NaaleduColors.BorderStrong)
            BreakdownRow(
                label = stringResource(R.string.pay_summary_paid),
                amount = RupeeFormatter.format(summary.totalPaidPaise),
                amountColor = NaaleduColors.PresentInk,
            )
            BreakdownRow(
                label = stringResource(R.string.pay_summary_remaining),
                amount = RupeeFormatter.format(summary.totalRemainingToPayPaise),
                amountColor = NaaleduColors.AdvanceInk,
            )
        }
    }
}

@Composable
private fun ChangeFinalAmountDialog(
    item: WeeklyPayWorkerItem,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit,
) {
    var digits by remember(item.worker.id) {
        mutableStateOf((item.breakdown.toPayPaise / 100L).toString())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NaaleduColors.CardSurface,
        title = { Text(stringResource(R.string.pay_change_final)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = item.worker.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = NaaleduColors.InkPrimary,
                )
                OutlinedTextField(
                    value = digits,
                    onValueChange = { value -> digits = value.filter { it.isDigit() }.take(6) },
                    label = { Text(stringResource(R.string.pay_new_final_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val rupees = digits.toLongOrNull() ?: 0L
                    onSave(rupees)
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
