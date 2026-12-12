package com.naaledu.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.naaledu.app.core.i18n.RupeeFormatter
import com.naaledu.app.ui.common.LanguagePill
import com.naaledu.app.ui.common.SyncStatusLine
import java.time.LocalDate

@Composable
fun HomeScreen(
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onOpenAttendance: (LocalDate?, Boolean) -> Unit,
    onOpenMoney: () -> Unit,
    onOpenWeeklyPay: () -> Unit,
    onOpenWorkers: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = rememberFarmHaptics()
    var showFarmMenu by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = NaaleduColors.PaperCanvas,
        topBar = {
            HomeHeader(
                uiState = uiState,
                language = language,
                showFarmMenu = showFarmMenu,
                onToggleFarmMenu = { showFarmMenu = it },
                onSelectFarm = { farmId ->
                    showFarmMenu = false
                    haptics.segmentTick()
                    viewModel.switchFarm(farmId)
                },
                onLanguageChange = {
                    haptics.segmentTick()
                    onLanguageChange(it)
                },
            )
        },
        bottomBar = {
            WeekSoFarBottomStrip(
                amountPaise = uiState.weekSoFarToPayPaise,
                onSeeClick = {
                    haptics.segmentTick()
                    onOpenWeeklyPay()
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (uiState.unresolvedConflictCount > 0) {
                HomeConflictBanner(
                    count = uiState.unresolvedConflictCount,
                    onCheckClick = {
                        haptics.segmentTick()
                        onOpenAttendance(uiState.firstConflictDate, true)
                    },
                )
            }

            TodaySummaryCard(
                uiState = uiState,
                language = language,
                onClick = {
                    haptics.segmentTick()
                    onOpenAttendance(uiState.today, false)
                },
            )

            // 2x2 Big Button Grid (4 main choices max, CLAUDE.md §3)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HomeBigTileButton(
                        label = stringResource(R.string.home_btn_attendance),
                        icon = NaaleduIcons.Check,
                        containerColor = NaaleduColors.PresentInk,
                        contentColor = NaaleduColors.CardSurface,
                        border = null,
                        onClick = {
                            haptics.segmentTick()
                            onOpenAttendance(uiState.today, false)
                        },
                        modifier = Modifier.weight(1f),
                    )
                    HomeBigTileButton(
                        label = stringResource(R.string.home_btn_money),
                        icon = NaaleduIcons.Cash,
                        containerColor = NaaleduColors.HalfFill,
                        contentColor = NaaleduColors.CardSurface,
                        border = null,
                        onClick = {
                            haptics.segmentTick()
                            onOpenMoney()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HomeBigTileButton(
                        label = stringResource(R.string.home_btn_weekly_pay),
                        icon = NaaleduIcons.Book,
                        containerColor = NaaleduColors.AdvanceInk,
                        contentColor = NaaleduColors.CardSurface,
                        border = null,
                        onClick = {
                            haptics.segmentTick()
                            onOpenWeeklyPay()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    HomeBigTileButton(
                        label = stringResource(R.string.home_btn_workers),
                        icon = NaaleduIcons.People,
                        containerColor = NaaleduColors.CardSurface,
                        contentColor = NaaleduColors.InkPrimary,
                        border = BorderStroke(1.5.dp, NaaleduColors.BorderStrong),
                        onClick = {
                            haptics.segmentTick()
                            onOpenWorkers()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (uiState.totalActiveWorkers == 0) {
                Surface(
                    color = NaaleduColors.PaperSubtle,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                ) {
                    Text(
                        text = stringResource(R.string.home_no_workers_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NaaleduColors.InkSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(
    uiState: HomeUiState,
    language: AppLanguage,
    showFarmMenu: Boolean,
    onToggleFarmMenu: (Boolean) -> Unit,
    onSelectFarm: (String) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
) {
    Surface(color = NaaleduColors.CardSurface) {
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Box {
                        Row(
                            modifier = if (uiState.showFarmSwitcher) {
                                Modifier
                                    .defaultMinSize(minHeight = MinTouchTarget)
                                    .clickable(role = Role.DropdownList) { onToggleFarmMenu(true) }
                            } else {
                                Modifier
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = uiState.farmName.ifBlank { stringResource(R.string.app_name) },
                                style = MaterialTheme.typography.headlineMedium,
                                color = NaaleduColors.InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (uiState.showFarmSwitcher) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = NaaleduIcons.ExpandMore,
                                    contentDescription = stringResource(R.string.home_switch_farm),
                                    tint = NaaleduColors.InkSecondary,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }

                        if (uiState.showFarmSwitcher) {
                            DropdownMenu(
                                expanded = showFarmMenu,
                                onDismissRequest = { onToggleFarmMenu(false) },
                                containerColor = NaaleduColors.CardSurface,
                            ) {
                                uiState.memberships.forEach { membership ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = membership.farmName,
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = if (membership.farmId == uiState.activeFarmId) {
                                                    NaaleduColors.PresentInk
                                                } else {
                                                    NaaleduColors.InkPrimary
                                                },
                                            )
                                        },
                                        leadingIcon = if (membership.farmId == uiState.activeFarmId) {
                                            {
                                                Icon(
                                                    NaaleduIcons.Check,
                                                    contentDescription = null,
                                                    tint = NaaleduColors.PresentInk,
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        onClick = { onSelectFarm(membership.farmId) },
                                    )
                                }
                            }
                        }
                    }

                    SyncStatusLine(syncStatus = uiState.syncStatus)
                }

                LanguagePill(
                    language = language,
                    onToggle = onLanguageChange,
                )
            }
            HorizontalDivider(color = NaaleduColors.BorderHairline, thickness = 1.dp)
        }
    }
}

@Composable
private fun HomeConflictBanner(
    count: Int,
    onCheckClick: () -> Unit,
) {
    Surface(
        onClick = onCheckClick,
        color = NaaleduColors.WarningSurface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.5.dp, NaaleduColors.WarningInk),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = MinTouchTarget)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = NaaleduIcons.Warning,
                contentDescription = null,
                tint = NaaleduColors.WarningInk,
                modifier = Modifier.size(26.dp),
            )
            Text(
                text = stringResource(R.string.home_conflict_banner, count),
                style = MaterialTheme.typography.titleSmall,
                color = NaaleduColors.WarningInk,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.home_conflict_action),
                style = MaterialTheme.typography.labelLarge,
                color = NaaleduColors.WarningInk,
            )
        }
    }
}

@Composable
private fun TodaySummaryCard(
    uiState: HomeUiState,
    language: AppLanguage,
    onClick: () -> Unit,
) {
    val cardCd = stringResource(R.string.home_today_card_cd)
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = cardCd },
        shape = MaterialTheme.shapes.large,
        color = NaaleduColors.CardSurface,
        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.common_today),
                        style = MaterialTheme.typography.labelMedium,
                        color = NaaleduColors.InkSecondary,
                    )
                    Text(
                        text = DateFormatter.dayAndShortDate(uiState.today, language),
                        style = MaterialTheme.typography.titleLarge,
                        color = NaaleduColors.InkPrimary,
                    )
                }
                Surface(
                    color = NaaleduColors.PaperSubtle,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        text = stringResource(
                            R.string.home_payday,
                            stringResource(DateFormatter.dayOfWeekRes(uiState.settleDay)),
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = NaaleduColors.InkSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TodayCountPill(
                    count = uiState.presentToday,
                    label = stringResource(R.string.home_count_present),
                    icon = NaaleduIcons.Check,
                    ink = NaaleduColors.PresentInk,
                    surface = NaaleduColors.PresentSurface,
                    modifier = Modifier.weight(1f),
                )
                TodayCountPill(
                    count = uiState.halfToday,
                    label = stringResource(R.string.home_count_half),
                    icon = NaaleduIcons.Half,
                    ink = NaaleduColors.HalfInk,
                    surface = NaaleduColors.HalfSurface,
                    modifier = Modifier.weight(1f),
                )
                TodayCountPill(
                    count = uiState.notMarkedToday,
                    label = stringResource(R.string.home_count_not_marked),
                    icon = NaaleduIcons.EmptyCircle,
                    ink = NaaleduColors.AbsentInk,
                    surface = NaaleduColors.AbsentSurface,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun TodayCountPill(
    count: Int,
    label: String,
    icon: ImageVector,
    ink: Color,
    surface: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = surface,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
                Text(text = count.toString(), style = NaaleduTheme.type.count, color = ink)
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HomeBigTileButton(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    border: BorderStroke?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 116.dp),
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        contentColor = contentColor,
        border = border,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(30.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = contentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun WeekSoFarBottomStrip(
    amountPaise: Long,
    onSeeClick: () -> Unit,
) {
    Surface(
        color = NaaleduColors.CardSurface,
        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_week_so_far),
                    style = MaterialTheme.typography.bodySmall,
                    color = NaaleduColors.InkSecondary,
                )
                Text(
                    text = RupeeFormatter.format(amountPaise),
                    style = NaaleduTheme.type.amount,
                    color = NaaleduColors.AdvanceInk,
                )
            }
            Button(
                onClick = onSeeClick,
                modifier = Modifier.defaultMinSize(minWidth = 84.dp, minHeight = MinTouchTarget),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = NaaleduColors.AdvanceInk,
                    contentColor = NaaleduColors.CardSurface,
                ),
            ) {
                Text(stringResource(R.string.common_see), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
