package com.naaledu.app.ui.register

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.naaledu.app.core.designsystem.rememberFarmHaptics
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.DateFormatter
import com.naaledu.app.core.i18n.DayCountFormatter
import com.naaledu.app.ui.common.NaaleduTopBar
import java.time.LocalDate

private val WORKER_COL_WIDTH = 104.dp
private val DAY_COL_WIDTH = 34.dp
private val DAYS_TOTAL_COL_WIDTH = 52.dp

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
    viewModel: WeekRegisterViewModel = hiltViewModel(),
) {
    LaunchedEffect(initialWeekStartIso) {
        viewModel.initialize(initialWeekStartIso)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = rememberFarmHaptics()
    val horizontalScroll = rememberScrollState()

    Scaffold(
        containerColor = NaaleduColors.PaperCanvas,
        topBar = {
            NaaleduTopBar(
                title = stringResource(R.string.reg_title),
                subtitle = stringResource(R.string.reg_view_only_note),
                onBack = onBackHome,
            )
        },
        bottomBar = {
            // Link card to Weekly Pay
            Surface(
                color = NaaleduColors.AdvanceSurface,
                border = BorderStroke(1.dp, NaaleduColors.AdvanceInk),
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
                start = 12.dp,
                end = 12.dp,
                top = innerPadding.calculateTopPadding() + 12.dp,
                bottom = innerPadding.calculateBottomPadding() + 20.dp,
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
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(stringResource(R.string.reg_last_week), style = MaterialTheme.typography.labelMedium)
                    }
                    Text(
                        text = DateFormatter.weekRange(uiState.week.start, uiState.week.end, language),
                        style = MaterialTheme.typography.titleSmall,
                        color = NaaleduColors.InkPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = {
                            haptics.segmentTick()
                            viewModel.nextWeek()
                        },
                        enabled = uiState.canGoNext,
                        modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(stringResource(R.string.reg_next_week), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // Legend
            item(key = "legend", contentType = "legend") {
                Text(
                    text = stringResource(R.string.reg_legend),
                    style = MaterialTheme.typography.bodySmall,
                    color = NaaleduColors.InkSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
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
                // Paper notebook grid container
                item(key = "notebook_card", contentType = "notebook_table") {
                    Surface(
                        color = NaaleduColors.CardSurface,
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, NaaleduColors.BorderStrong),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(horizontalScroll),
                        ) {
                            // Header row
                            Row(
                                modifier = Modifier
                                    .background(NaaleduColors.PaperSubtle)
                                    .padding(vertical = 10.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.reg_worker_col),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NaaleduColors.InkSecondary,
                                    modifier = Modifier.width(WORKER_COL_WIDTH),
                                )
                                uiState.days.forEach { day ->
                                    val isToday = day == uiState.today
                                    Box(
                                        modifier = Modifier
                                            .width(DAY_COL_WIDTH)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(
                                                if (isToday) NaaleduColors.PresentSurface else Color.Transparent,
                                            )
                                            .padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = stringResource(DateFormatter.registerDayHeaderRes(day.dayOfWeek)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isToday) NaaleduColors.PresentInk else NaaleduColors.InkPrimary,
                                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.reg_col_days),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NaaleduColors.InkSecondary,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(DAYS_TOTAL_COL_WIDTH),
                                )
                            }

                            HorizontalDivider(color = NaaleduColors.BorderStrong)

                            // Grouped worker rows (strictly non-interactive cells!)
                            uiState.sections.forEach { section ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(NaaleduColors.PaperCanvas)
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(5.dp)
                                            .height(18.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(NaaleduColors.group(section.groupColor)),
                                    )
                                    Text(
                                        text = section.groupName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = NaaleduColors.InkPrimary,
                                    )
                                }
                                HorizontalDivider(color = NaaleduColors.BorderHairline)

                                section.rows.forEach { row ->
                                    Row(
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = row.workerName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = NaaleduColors.InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .width(WORKER_COL_WIDTH)
                                                .padding(end = 6.dp),
                                        )
                                        row.cells.forEachIndexed { idx, cell ->
                                            val isToday = uiState.days.getOrNull(idx) == uiState.today
                                            RegisterCellBox(cell = cell, isToday = isToday)
                                        }
                                        Text(
                                            text = DayCountFormatter.register(row.halfDayUnits),
                                            style = NaaleduTheme.type.numericLabel,
                                            color = NaaleduColors.InkPrimary,
                                            textAlign = TextAlign.End,
                                            modifier = Modifier.width(DAYS_TOTAL_COL_WIDTH),
                                        )
                                    }
                                    HorizontalDivider(color = NaaleduColors.BorderHairline)
                                }
                            }

                            // Bottom "People came" daily totals row
                            Row(
                                modifier = Modifier
                                    .background(NaaleduColors.PaperSubtle)
                                    .padding(vertical = 10.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.reg_people_came),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NaaleduColors.InkPrimary,
                                    modifier = Modifier.width(WORKER_COL_WIDTH),
                                )
                                uiState.dailyTotalHalfUnits.forEachIndexed { idx, units ->
                                    val isToday = uiState.days.getOrNull(idx) == uiState.today
                                    val day = uiState.days.getOrNull(idx)
                                    val display = if (day != null && day.isAfter(uiState.today)) {
                                        ""
                                    } else {
                                        DayCountFormatter.fraction(units)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .width(DAY_COL_WIDTH)
                                            .background(
                                                if (isToday) NaaleduColors.PresentSurface else Color.Transparent,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = display,
                                            style = NaaleduTheme.type.numericLabel,
                                            color = NaaleduColors.InkPrimary,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                Spacer(Modifier.width(DAYS_TOTAL_COL_WIDTH))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RegisterCellBox(
    cell: RegisterCellState,
    isToday: Boolean,
) {
    val symbol = when (cell) {
        RegisterCellState.PRESENT -> "X"
        RegisterCellState.HALF -> "1/2"
        RegisterCellState.ABSENT -> "–"
        RegisterCellState.FUTURE -> ""
    }
    val textColor = when (cell) {
        RegisterCellState.PRESENT -> NaaleduColors.PresentInk
        RegisterCellState.HALF -> NaaleduColors.HalfInk
        RegisterCellState.ABSENT -> NaaleduColors.InkMuted
        RegisterCellState.FUTURE -> Color.Transparent
    }
    Box(
        modifier = Modifier
            .width(DAY_COL_WIDTH)
            .height(28.dp)
            .background(if (isToday) NaaleduColors.PresentSurface.copy(alpha = 0.55f) else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            style = NaaleduTheme.type.numericLabel,
            color = textColor,
            maxLines = 1,
        )
    }
}
