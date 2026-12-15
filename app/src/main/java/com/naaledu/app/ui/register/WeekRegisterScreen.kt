package com.naaledu.app.ui.register

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naaledu.app.R
import com.naaledu.app.core.designsystem.topHairline
import com.naaledu.app.core.designsystem.LocalReducedMotion
import com.naaledu.app.core.designsystem.MinTouchTarget
import com.naaledu.app.core.designsystem.NaaleduColors
import com.naaledu.app.core.designsystem.NaaleduIcons
import com.naaledu.app.core.designsystem.NaaleduMotion
import com.naaledu.app.core.designsystem.NaaleduTheme
import com.naaledu.app.core.designsystem.rememberFarmHaptics
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.DateFormatter
import com.naaledu.app.core.i18n.DayCountFormatter
import com.naaledu.app.domain.model.WeekPeriod
import com.naaledu.app.ui.common.NaaleduTopBar
import com.naaledu.app.ui.common.safeBottomPadding
import java.time.LocalDate

private val MIN_WORKER_COL_WIDTH = 108.dp
private val MIN_DAY_COL_WIDTH = 28.dp
private val MAX_DAY_COL_WIDTH = 34.dp
private val DAYS_TOTAL_COL_WIDTH = 38.dp

/**
 * Dynamic column widths for the Week Register notebook table.
 * Day columns stay compact (~28dp–34dp for single-character X / ½ / – marks) and the Days total
 * column takes 38dp, giving the remaining width (at least 108dp) to the Worker Name column so
 * similar Tamil names render cleanly across up to 2 lines without colliding.
 */
private val LocalWorkerColWidth = staticCompositionLocalOf { MIN_WORKER_COL_WIDTH }
private val LocalDayColWidth = staticCompositionLocalOf { MIN_DAY_COL_WIDTH }

@Composable
private fun tableWidth(): Dp =
    LocalWorkerColWidth.current + LocalDayColWidth.current * 7 + DAYS_TOTAL_COL_WIDTH

/**
 * Screen 5 — Week Register (STRICTLY VIEW-ONLY paper notebook mirror).
 * Zero clickable cells; attendance is edited exclusively on Screen 2 (Daily Attendance).
 */
@Composable
fun WeekRegisterScreen(
    language: AppLanguage,
    initialWeekStartIso: String?,
    onBackHome: () -> Unit,
    onOpenWeeklyPay: (LocalDate) -> Unit,
    onOpenAttendanceForDate: (LocalDate) -> Unit = {},
    isExportingPdf: Boolean = false,
    onExportPdf: (WeekPeriod) -> Unit = {},
    viewModel: WeekRegisterViewModel = hiltViewModel(),
) {
    LaunchedEffect(initialWeekStartIso) {
        viewModel.initialize(initialWeekStartIso)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = rememberFarmHaptics()
    val reduceMotion = LocalReducedMotion.current
    val horizontalScroll = rememberScrollState()

    Scaffold(
        containerColor = NaaleduColors.PaperCanvas,
        topBar = {
            NaaleduTopBar(
                title = stringResource(R.string.reg_title),
                subtitle = stringResource(R.string.reg_view_only_note),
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
                            .testTag("register_export_pdf"),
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
        bottomBar = {
            // Link card to Weekly Pay
            Surface(
                color = NaaleduColors.AdvanceSurface,
                modifier = Modifier.topHairline(NaaleduColors.AdvanceInk),
                onClick = {
                    haptics.segmentTick()
                    onOpenWeeklyPay(uiState.week.start)
                },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .defaultMinSize(minHeight = MinTouchTarget)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = NaaleduIcons.Book,
                        contentDescription = null,
                        tint = NaaleduColors.AdvanceInk,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = stringResource(
                            R.string.reg_pay_link,
                            stringResource(DateFormatter.dayOfWeekRes(uiState.settleDay)),
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        color = NaaleduColors.AdvanceInk,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = NaaleduIcons.ChevronRight,
                        contentDescription = null,
                        tint = NaaleduColors.AdvanceInk,
                    )
                }
            }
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Week arrows: ‹ Last week | Range | Next ›
            item(key = "nav_row", contentType = "nav_row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.segmentTick()
                            viewModel.prevWeek()
                        },
                        modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, NaaleduColors.BorderHairline),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = NaaleduColors.CardSurface, contentColor = NaaleduColors.InkPrimary),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Icon(NaaleduIcons.ChevronLeft, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.reg_last_week), style = MaterialTheme.typography.labelMedium)
                    }
                    AnimatedContent(
                        targetState = DateFormatter.weekRange(uiState.week.start, uiState.week.end, language)
                            .replace(' ', '\u00A0')
                            .replace("\u00A0–\u00A0", " – "),
                        transitionSpec = { NaaleduMotion.localeFadeTransform(reduceMotion) },
                        contentKey = { it },
                        modifier = Modifier
                            .weight(1f)
                            .animateContentSize(NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ExpandSpring)),
                        label = "reg_week_range",
                    ) { targetRange ->
                        Text(
                            // Keep each date whole ("12 டிச"); only break around the dash.
                            text = targetRange,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = NaaleduColors.InkPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.segmentTick()
                            viewModel.nextWeek()
                        },
                        enabled = uiState.canGoNext,
                        modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, NaaleduColors.BorderHairline),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = NaaleduColors.CardSurface, contentColor = NaaleduColors.InkPrimary),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(stringResource(R.string.reg_next_week), style = MaterialTheme.typography.labelMedium)
                        Icon(NaaleduIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Quick jump strip to mark or edit any non-future day in Daily Attendance
            // (placed above the table so 28+ worker farms can jump to any past day without scrolling,
            // while keeping all notebook attendance cells strictly view-only)
            val editableDays = uiState.days.filter { !it.isAfter(uiState.today) }
            if (editableDays.isNotEmpty()) {
                item(key = "mark_edit_day_strip", contentType = "mark_edit_day") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 2.dp),
                        ) {
                            Icon(
                                imageVector = NaaleduIcons.Edit,
                                contentDescription = null,
                                tint = NaaleduColors.PresentInk,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.reg_mark_edit_day_label),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = NaaleduColors.InkSecondary,
                            )
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(items = editableDays, key = { it.toString() }) { day ->
                                val isToday = day == uiState.today
                                val cd = stringResource(
                                    R.string.reg_mark_edit_day_cd,
                                    DateFormatter.dayAndShortDate(day, language),
                                )
                                OutlinedButton(
                                    onClick = {
                                        haptics.segmentTick()
                                        onOpenAttendanceForDate(day)
                                    },
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = MinTouchTarget, minHeight = MinTouchTarget)
                                        .testTag("reg_edit_day_$day")
                                        .semantics { contentDescription = cd },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        width = if (isToday) 1.5.dp else 1.dp,
                                        color = if (isToday) NaaleduColors.PresentInk else NaaleduColors.BorderHairline,
                                    ),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (isToday) NaaleduColors.PresentSurface else NaaleduColors.CardSurface,
                                        contentColor = if (isToday) NaaleduColors.PresentInk else NaaleduColors.InkPrimary,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = "${DateFormatter.compactWeekday(day.dayOfWeek, language)}, ${DateFormatter.shortDate(day, language)}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Legend (clean spaced semantic chips instead of middot chains)
            item(key = "legend", contentType = "legend") {
                RegisterLegendStrip(modifier = Modifier.padding(horizontal = 4.dp))
            }

            if (uiState.sections.isEmpty()) {
                item(key = "empty_reg", contentType = "empty") {
                    Surface(
                        color = NaaleduColors.CardSurface,
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                    ) {
                        Text(
                            text = stringResource(R.string.reg_empty),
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
                // Ruled paper ledger page (view-only; zero clickable cells)
                item(key = "notebook_card", contentType = "notebook_table") {
                  BoxWithConstraints(Modifier.fillMaxWidth()) {
                   val available = (maxWidth - 2.dp).coerceAtLeast(0.dp)
                   val baseMinWidth = MIN_WORKER_COL_WIDTH + MIN_DAY_COL_WIDTH * 7 + DAYS_TOTAL_COL_WIDTH
                   val dayCol = if (available > baseMinWidth) {
                       val extra = available - baseMinWidth
                       (MIN_DAY_COL_WIDTH + (extra * 0.35f) / 7).coerceAtMost(MAX_DAY_COL_WIDTH)
                   } else {
                       MIN_DAY_COL_WIDTH
                   }
                   val workerCol = (available - dayCol * 7 - DAYS_TOTAL_COL_WIDTH)
                       .coerceAtLeast(MIN_WORKER_COL_WIDTH)
                   CompositionLocalProvider(
                       LocalWorkerColWidth provides workerCol,
                       LocalDayColWidth provides dayCol,
                   ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(NaaleduColors.CardSurface)
                            .border(1.dp, NaaleduColors.BorderHairline, RoundedCornerShape(6.dp))
                            .horizontalScroll(horizontalScroll),
                    ) {
                        // Header row
                        LedgerRow(background = NaaleduColors.PaperSubtle, minHeight = 40.dp) {
                            NameCell {
                                Text(
                                    text = stringResource(R.string.reg_worker_col),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NaaleduColors.InkSecondary,
                                )
                            }
                            uiState.days.forEach { day ->
                                val isToday = day == uiState.today
                                DayCell(isToday = isToday) {
                                    Text(
                                        text = stringResource(DateFormatter.registerDayHeaderRes(day.dayOfWeek)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isToday) NaaleduColors.PresentInk else NaaleduColors.InkPrimary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            TotalCell {
                                Text(
                                    text = stringResource(R.string.reg_col_days),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NaaleduColors.InkSecondary,
                                )
                            }
                        }
                        // Ledger double rule under the header
                        RuleLine(NaaleduColors.BorderStrong)
                        Spacer(Modifier.height(2.dp))
                        RuleLine(NaaleduColors.BorderStrong)

                        uiState.sections.forEach { section ->
                            if (section.groupId != null || uiState.hasGroups) {
                                val sectionAccent = NaaleduColors.groupOrNeutral(section.groupColor)
                                Row(
                                    modifier = Modifier
                                        .width(tableWidth())
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(sectionAccent),
                                    )
                                    Text(
                                        text = section.groupName ?: stringResource(R.string.group_ungrouped),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = sectionAccent,
                                    )
                                }
                                RuleLine(NaaleduColors.BorderHairline)
                            }

                            section.rows.forEach { row ->
                                LedgerRow(minHeight = 48.dp) {
                                    NameCell {
                                        Text(
                                            text = row.workerName,
                                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 18.sp),
                                            color = NaaleduColors.InkPrimary,
                                            maxLines = 2,
                                            softWrap = true,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    row.cells.forEachIndexed { idx, cell ->
                                        val isToday = uiState.days.getOrNull(idx) == uiState.today
                                        DayCell(isToday = isToday) { RegisterMark(cell) }
                                    }
                                    TotalCell {
                                        Text(
                                            text = DayCountFormatter.fraction(row.halfDayUnits),
                                            style = NaaleduTheme.type.numericLabel,
                                            fontWeight = FontWeight.Bold,
                                            color = NaaleduColors.InkPrimary,
                                        )
                                    }
                                }
                                RuleLine(NaaleduColors.BorderHairline)
                            }
                        }

                        // "People came" daily totals, under a strong rule like a ledger footing
                        RuleLine(NaaleduColors.BorderStrong)
                        LedgerRow(background = NaaleduColors.PaperSubtle, minHeight = 56.dp) {
                            NameCell {
                                Text(
                                    text = stringResource(R.string.reg_people_came),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NaaleduColors.InkPrimary,
                                    maxLines = 2,
                                )
                            }
                            uiState.dailyTotalHalfUnits.forEachIndexed { idx, units ->
                                val day = uiState.days.getOrNull(idx)
                                val isToday = day == uiState.today
                                val display = if (day != null && day.isAfter(uiState.today)) "" else DayCountFormatter.fraction(units)
                                DayCell(isToday = isToday) {
                                    Text(
                                        text = display,
                                        style = NaaleduTheme.type.numericLabel,
                                        color = NaaleduColors.InkPrimary,
                                        maxLines = 1,
                                    )
                                }
                            }
                            TotalCell {}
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
private fun LedgerRow(
    minHeight: Dp,
    background: Color = Color.Transparent,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Row(
        modifier = Modifier
            .background(background)
            .defaultMinSize(minHeight = minHeight)
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun RuleLine(color: Color) {
    Box(
        Modifier
            .width(tableWidth())
            .height(1.dp)
            .background(color),
    )
}

/** Worker-name column with the notebook's red margin line on its right edge. */
@Composable
private fun NameCell(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .width(LocalWorkerColWidth.current)
            .fillMaxHeight()
            .drawBehind {
                val x = size.width - 2.dp.toPx()
                drawLine(NaaleduColors.CutInk.copy(alpha = 0.45f), Offset(x, 0f), Offset(x, size.height), 1.5.dp.toPx())
            }
            .padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        contentAlignment = Alignment.CenterStart,
    ) { content() }
}

@Composable
private fun DayCell(isToday: Boolean, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .width(LocalDayColWidth.current)
            .fillMaxHeight()
            .background(if (isToday) NaaleduColors.PresentSurface.copy(alpha = 0.6f) else Color.Transparent)
            .drawBehind {
                drawLine(NaaleduColors.BorderHairline, Offset(size.width, 0f), Offset(size.width, size.height), 1.dp.toPx())
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun TotalCell(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .width(DAYS_TOTAL_COL_WIDTH)
            .fillMaxHeight()
            .padding(end = 6.dp),
        contentAlignment = Alignment.CenterEnd,
    ) { content() }
}

@Composable
private fun RegisterMark(cell: RegisterCellState) {
    val symbol = when (cell) {
        RegisterCellState.PRESENT -> "X"
        RegisterCellState.HALF -> "½"
        RegisterCellState.ABSENT -> "–"
        RegisterCellState.FUTURE -> ""
    }
    val textColor = when (cell) {
        RegisterCellState.PRESENT -> NaaleduColors.InkPrimary
        RegisterCellState.HALF -> NaaleduColors.HalfInk
        RegisterCellState.ABSENT -> NaaleduColors.InkMuted
        RegisterCellState.FUTURE -> Color.Transparent
    }
    Text(
        text = symbol,
        style = if (cell == RegisterCellState.PRESENT) NaaleduTheme.type.count.copy(fontSize = NaaleduTheme.type.numericLabel.fontSize * 1.25f) else NaaleduTheme.type.numericLabel,
        fontWeight = if (cell == RegisterCellState.ABSENT) FontWeight.Medium else FontWeight.ExtraBold,
        color = textColor,
        maxLines = 1,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RegisterLegendStrip(modifier: Modifier = Modifier) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LegendKeyItem(
            symbol = "X",
            symbolColor = NaaleduColors.PresentInk,
            label = stringResource(R.string.state_present),
        )
        LegendKeyItem(
            symbol = "½",
            symbolColor = NaaleduColors.HalfInk,
            label = stringResource(R.string.state_half),
        )
        LegendKeyItem(
            symbol = "–",
            symbolColor = NaaleduColors.InkMuted,
            label = stringResource(R.string.state_absent),
        )
    }
}

@Composable
private fun LegendKeyItem(
    symbol: String,
    symbolColor: Color,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = symbol,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            color = symbolColor,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = NaaleduColors.InkSecondary,
        )
    }
}
