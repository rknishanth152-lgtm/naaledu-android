package com.naaledu.app.ui.summary

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.naaledu.app.domain.engine.FarmSummary
import com.naaledu.app.domain.engine.GroupSummary
import com.naaledu.app.domain.engine.SummaryPeriod
import com.naaledu.app.domain.engine.WeekPeriodCalculator
import com.naaledu.app.domain.engine.WorkerCompleteSummary
import com.naaledu.app.domain.model.WeekPeriod
import com.naaledu.app.domain.model.WorkerStatus
import com.naaledu.app.ui.common.GroupColorDot
import com.naaledu.app.ui.common.NaaleduTopBar
import com.naaledu.app.ui.common.safeBottomPadding
import java.io.File

@Composable
fun FarmSummaryScreen(
    language: AppLanguage,
    onBackHome: () -> Unit,
    onOpenWorkerProfile: (workerId: String, periodName: String) -> Unit,
    isExportingPdf: Boolean = false,
    onExportWeeklyPdf: (WeekPeriod) -> Unit = {},
    viewModel: FarmSummaryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    FarmSummaryContent(
        uiState = uiState,
        language = language,
        onBackHome = onBackHome,
        onSelectPeriod = viewModel::selectPeriod,
        onOpenWorkerProfile = { workerId ->
            onOpenWorkerProfile(workerId, uiState.period.name)
        },
        isExportingPdf = isExportingPdf,
        onExportWeeklyPdf = onExportWeeklyPdf,
    )
}

@Composable
internal fun FarmSummaryContent(
    uiState: FarmSummaryUiState,
    language: AppLanguage,
    onBackHome: () -> Unit,
    onSelectPeriod: (SummaryPeriod) -> Unit,
    onOpenWorkerProfile: (workerId: String) -> Unit,
    isExportingPdf: Boolean = false,
    onExportWeeklyPdf: (WeekPeriod) -> Unit = {},
) {
    val haptics = rememberFarmHaptics()
    val reduceMotion = LocalReducedMotion.current
    val summary = uiState.summary
    var exportWeek by remember(uiState.activeFarmId, uiState.currentWeek) {
        mutableStateOf(uiState.currentWeek)
    }
    val canAdvanceExportWeek = exportWeek.end.isBefore(uiState.currentWeek.end)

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

    Scaffold(
        containerColor = NaaleduColors.PaperCanvas,
        topBar = {
            NaaleduTopBar(
                title = stringResource(R.string.summary_title),
                subtitle = uiState.farmName.takeIf { it.isNotBlank() },
                onBack = onBackHome,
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
                top = innerPadding.calculateTopPadding() + 12.dp,
                bottom = safeBottomPadding(innerPadding, extra = 28.dp),
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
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

            item(key = "hero_card", contentType = "hero_card") {
                FarmSummaryHeroCard(summary = summary, reduceMotion = reduceMotion)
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

            item(key = "weekly_pdf_card", contentType = "weekly_pdf_card") {
                WeeklyRegisterPdfExportCard(
                    selectedWeek = exportWeek,
                    canGoNext = canAdvanceExportWeek,
                    language = language,
                    isExporting = isExportingPdf,
                    onPrevWeek = {
                        haptics.segmentTick()
                        exportWeek = WeekPeriodCalculator.shift(exportWeek, -1L, uiState.settleDay)
                    },
                    onNextWeek = {
                        if (canAdvanceExportWeek) {
                            haptics.segmentTick()
                            val shifted = WeekPeriodCalculator.shift(exportWeek, 1L, uiState.settleDay)
                            exportWeek = if (shifted.end.isAfter(uiState.currentWeek.end)) uiState.currentWeek else shifted
                        }
                    },
                    onExport = {
                        haptics.confirm()
                        onExportWeeklyPdf(exportWeek)
                    },
                )
            }

            if (summary.groupSummaries.isNotEmpty()) {
                item(key = "groups_header", contentType = "section_header") {
                    SectionLabel(
                        text = stringResource(R.string.summary_groups_title),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                item(key = "groups_card", contentType = "groups_card") {
                    Surface(
                        color = NaaleduColors.CardSurface,
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                        modifier = Modifier.animateContentSize(
                            NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ExpandSpring),
                        ),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            summary.groupSummaries.forEachIndexed { idx, groupSummary ->
                                if (idx > 0) {
                                    LedgerRule(modifier = Modifier.padding(horizontal = 14.dp))
                                }
                                GroupSummaryRow(groupSummary = groupSummary)
                            }
                        }
                    }
                }
            }

            item(key = "workers_header", contentType = "section_header") {
                SectionLabel(
                    text = stringResource(R.string.summary_workers_title),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            if (summary.workerSummaries.isEmpty()) {
                item(key = "empty_summary", contentType = "empty") {
                    Surface(
                        color = NaaleduColors.CardSurface,
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                    ) {
                        Text(
                            text = stringResource(R.string.summary_empty),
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
                    items = summary.workerSummaries,
                    key = { it.worker.id },
                    contentType = { "worker_summary_row" },
                ) { workerSummary ->
                    WorkerSummaryRow(
                        summary = workerSummary,
                        photoFile = uiState.photoFiles[workerSummary.worker.id],
                        onClick = {
                            haptics.segmentTick()
                            onOpenWorkerProfile(workerSummary.worker.id)
                        },
                        modifier = Modifier.animateItem(
                            placementSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ItemPlacementSpring),
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun WeeklyRegisterPdfExportCard(
    selectedWeek: WeekPeriod,
    canGoNext: Boolean,
    language: AppLanguage,
    isExporting: Boolean,
    onPrevWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onExport: () -> Unit,
) {
    Surface(
        color = NaaleduColors.CardSurface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, NaaleduColors.PresentInk.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(NaaleduShape.Segment)
                        .background(NaaleduColors.PresentSurface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = NaaleduIcons.Book,
                        contentDescription = null,
                        tint = NaaleduColors.PresentInk,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.pdf_export_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = NaaleduColors.InkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.pdf_export_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = NaaleduColors.InkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Subtle week picker row (< 13 Dec – 19 Dec >)
            Surface(
                color = NaaleduColors.PaperSubtle,
                shape = NaaleduShape.Segment,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onPrevWeek,
                        enabled = !isExporting,
                        modifier = Modifier.defaultMinSize(minWidth = MinTouchTarget, minHeight = MinTouchTarget),
                    ) {
                        Icon(
                            imageVector = NaaleduIcons.ChevronLeft,
                            contentDescription = stringResource(R.string.pay_prev_week),
                            tint = NaaleduColors.InkPrimary,
                        )
                    }
                    Text(
                        text = DateFormatter.weekRange(selectedWeek.start, selectedWeek.end, language),
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = NaaleduColors.InkPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onNextWeek,
                        enabled = canGoNext && !isExporting,
                        modifier = Modifier.defaultMinSize(minWidth = MinTouchTarget, minHeight = MinTouchTarget),
                    ) {
                        Icon(
                            imageVector = NaaleduIcons.ChevronRight,
                            contentDescription = stringResource(R.string.pay_next_week),
                            tint = if (canGoNext) NaaleduColors.InkPrimary else NaaleduColors.BorderHairline,
                        )
                    }
                }
            }

            Button(
                onClick = onExport,
                enabled = !isExporting,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = MinTouchTarget)
                    .testTag("summary_export_pdf_btn"),
                shape = NaaleduShape.Key,
                colors = ButtonDefaults.buttonColors(
                    containerColor = NaaleduColors.PresentInk,
                    contentColor = NaaleduColors.CardSurface,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            ) {
                if (isExporting) {
                    CircularProgressIndicator(
                        color = NaaleduColors.CardSurface,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.pdf_export_loading),
                        style = MaterialTheme.typography.labelLarge,
                    )
                } else {
                    Icon(
                        imageVector = NaaleduIcons.Share,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.pdf_export_button),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun FarmSummaryHeroCard(
    summary: FarmSummary,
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.summary_cash_paid),
                    style = MaterialTheme.typography.titleMedium,
                    color = NaaleduColors.InkSecondary,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = RupeeFormatter.format(summary.totalSettledPaidPaise),
                    style = NaaleduTheme.type.amount,
                    color = NaaleduColors.PresentInk,
                )
            }

            LedgerRule()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.summary_pending_balance),
                    style = MaterialTheme.typography.titleMedium,
                    color = NaaleduColors.InkSecondary,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = RupeeFormatter.format(summary.totalPendingUnpaidPaise),
                    style = NaaleduTheme.type.count,
                    color = if (summary.totalPendingUnpaidPaise > 0L) {
                        NaaleduColors.AdvanceInk
                    } else {
                        NaaleduColors.InkMuted
                    },
                )
            }

            LedgerRule()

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
                        text = stringResource(R.string.summary_worker_days),
                        style = MaterialTheme.typography.titleSmall,
                        color = NaaleduColors.InkPrimary,
                    )
                    Text(
                        text = stringResource(
                            R.string.summary_days_detail,
                            summary.totalFullDays,
                            summary.totalHalfDays,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = NaaleduColors.InkSecondary,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = DayCountFormatter.fraction(summary.totalEquivalentHalfUnits),
                    style = NaaleduTheme.type.count,
                    color = NaaleduColors.InkPrimary,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(NaaleduShape.Tag)
                    .background(NaaleduColors.PaperSubtle)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val workerCountsLabel = if (summary.inactiveWorkerCount > 0) {
                    stringResource(
                        R.string.summary_workers_active_inactive,
                        summary.activeWorkerCount,
                        summary.inactiveWorkerCount,
                    )
                } else {
                    stringResource(R.string.summary_workers_active_only, summary.activeWorkerCount)
                }
                Text(
                    text = workerCountsLabel,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = NaaleduColors.InkSecondary,
                    modifier = Modifier.weight(1f),
                )
                if (summary.totalConflictDays > 0) {
                    Spacer(Modifier.width(8.dp))
                    StateBadge(
                        state = SemanticState.CONFLICT,
                        text = pluralStringResource(
                            R.plurals.summary_conflicts_badge_plural,
                            summary.totalConflictDays,
                            summary.totalConflictDays,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
internal fun MoneyBreakdownStrip(
    wagesPaise: Long,
    extraPaise: Long,
    cutPaise: Long,
    advancePaise: Long,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = NaaleduColors.CardSurface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
        modifier = modifier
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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MoneyStatCell(
                    label = stringResource(R.string.summary_wages),
                    value = RupeeFormatter.format(wagesPaise),
                    valueColor = NaaleduColors.InkPrimary,
                    modifier = Modifier.weight(1f),
                )
                MoneyStatCell(
                    label = stringResource(R.string.state_extra),
                    value = if (extraPaise > 0L) RupeeFormatter.formatSigned(extraPaise, isCredit = true) else RupeeFormatter.format(0L),
                    valueColor = if (extraPaise > 0L) NaaleduColors.PresentInk else NaaleduColors.InkSecondary,
                    modifier = Modifier.weight(1f),
                )
            }
            LedgerRule()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MoneyStatCell(
                    label = stringResource(R.string.state_cut),
                    value = if (cutPaise > 0L) RupeeFormatter.formatSigned(cutPaise, isCredit = false) else RupeeFormatter.format(0L),
                    valueColor = if (cutPaise > 0L) NaaleduColors.CutInk else NaaleduColors.InkSecondary,
                    modifier = Modifier.weight(1f),
                )
                MoneyStatCell(
                    label = stringResource(R.string.state_advance),
                    value = if (advancePaise > 0L) RupeeFormatter.formatSigned(advancePaise, isCredit = false) else RupeeFormatter.format(0L),
                    valueColor = if (advancePaise > 0L) NaaleduColors.AdvanceInk else NaaleduColors.InkSecondary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun MoneyStatCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = NaaleduColors.InkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = NaaleduTheme.type.numericLabel.copy(
                fontSize = 19.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = valueColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GroupSummaryRow(groupSummary: GroupSummary) {
    val groupTitle = groupSummary.groupName ?: stringResource(R.string.group_ungrouped)
    val daysText = pluralStringResource(
        R.plurals.summary_days_short_plural,
        DayCountFormatter.pluralQuantity(groupSummary.totalEquivalentHalfUnits),
        DayCountFormatter.fraction(groupSummary.totalEquivalentHalfUnits),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GroupColorDot(color = groupSummary.groupColor, modifier = Modifier.size(16.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "$groupTitle (${groupSummary.workerCount})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = NaaleduColors.InkPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = daysText,
                style = MaterialTheme.typography.bodySmall,
                color = NaaleduColors.InkSecondary,
            )
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(
                    R.string.summary_paid_short,
                    RupeeFormatter.format(groupSummary.totalSettledPaidPaise),
                ),
                style = NaaleduTheme.type.numericLabel,
                color = NaaleduColors.PresentInk,
            )
            if (groupSummary.totalPendingUnpaidPaise > 0L) {
                Text(
                    text = stringResource(
                        R.string.summary_pending_short,
                        RupeeFormatter.format(groupSummary.totalPendingUnpaidPaise),
                    ),
                    style = NaaleduTheme.type.numericLabel,
                    color = NaaleduColors.AdvanceInk,
                )
            }
        }
    }
}

@Composable
private fun WorkerSummaryRow(
    summary: WorkerCompleteSummary,
    photoFile: File?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isInactive = summary.worker.status == WorkerStatus.NOT_COMING
    val accent = NaaleduColors.groupOrNeutral(summary.groupColor)
    val groupLabel = summary.groupName ?: stringResource(R.string.group_ungrouped)
    val daysLabel = pluralStringResource(
        R.plurals.summary_days_short_plural,
        DayCountFormatter.pluralQuantity(summary.totalEquivalentHalfUnits),
        DayCountFormatter.fraction(summary.totalEquivalentHalfUnits),
    )

    Surface(
        color = if (isInactive) NaaleduColors.AbsentSurface else NaaleduColors.CardSurface,
        shape = NaaleduShape.Key,
        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = MinTouchTarget)
            .clip(NaaleduShape.Key)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WorkerAvatar(
                name = summary.worker.name,
                groupColor = accent,
                contentDescription = stringResource(R.string.worker_photo_cd, summary.worker.name),
                photoFile = photoFile,
                size = 52.dp,
                faded = isInactive,
                square = true,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = summary.worker.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = NaaleduColors.InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GroupColorDot(color = summary.groupColor, modifier = Modifier.size(10.dp))
                    Text(
                        text = "$groupLabel · $daysLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = NaaleduColors.InkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(
                            R.string.summary_paid_short,
                            RupeeFormatter.format(summary.totalSettledPaidPaise),
                        ),
                        style = NaaleduTheme.type.numericLabel,
                        color = NaaleduColors.PresentInk,
                    )
                    if (summary.pendingUnpaidPaise > 0L) {
                        Box(
                            modifier = Modifier
                                .clip(NaaleduShape.Tag)
                                .background(NaaleduColors.AdvanceSurface)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.summary_pending_short,
                                    RupeeFormatter.format(summary.pendingUnpaidPaise),
                                ),
                                style = NaaleduTheme.type.numericLabel,
                                color = NaaleduColors.AdvanceInk,
                            )
                        }
                    }
                }
                if (isInactive) {
                    StateBadge(SemanticState.ABSENT, stringResource(R.string.state_not_coming))
                }
            }
            Icon(
                imageVector = NaaleduIcons.ChevronRight,
                contentDescription = null,
                tint = NaaleduColors.InkMuted,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
