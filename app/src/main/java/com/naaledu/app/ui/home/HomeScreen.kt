package com.naaledu.app.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naaledu.app.R
import com.naaledu.app.core.designsystem.IconWell
import com.naaledu.app.core.designsystem.LedgerRule
import com.naaledu.app.core.designsystem.LedgerStat
import com.naaledu.app.core.designsystem.LocalReducedMotion
import com.naaledu.app.core.designsystem.MinTouchTarget
import com.naaledu.app.core.designsystem.NaaleduColors
import com.naaledu.app.core.designsystem.NaaleduIcons
import com.naaledu.app.core.designsystem.NaaleduLogo
import com.naaledu.app.core.designsystem.NaaleduMotion
import com.naaledu.app.core.designsystem.NaaleduShape
import com.naaledu.app.core.designsystem.NaaleduTheme
import com.naaledu.app.core.designsystem.TactileSurface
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
    val reduceMotion = LocalReducedMotion.current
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AnimatedVisibility(
                visible = uiState.unresolvedConflictCount > 0,
                enter = if (reduceMotion) {
                    EnterTransition.None
                } else {
                    fadeIn(tween(180, easing = NaaleduMotion.EmphasizedDecelerate)) +
                        expandVertically(NaaleduMotion.ExpandSpring)
                },
                exit = if (reduceMotion) {
                    ExitTransition.None
                } else {
                    fadeOut(tween(140, easing = NaaleduMotion.EmphasizedAccelerate)) +
                        shrinkVertically(NaaleduMotion.ExpandSpring)
                },
            ) {
                HomeConflictBanner(
                    count = uiState.unresolvedConflictCount.coerceAtLeast(1),
                    onCheckClick = {
                        haptics.segmentTick()
                        onOpenAttendance(uiState.firstConflictDate, true)
                    },
                )
            }

            TodayStrip(
                uiState = uiState,
                language = language,
                onClick = {
                    haptics.segmentTick()
                    onOpenAttendance(uiState.today, false)
                },
            )

            // 2x2 tactile tile grid (4 main choices max, CLAUDE.md §3)
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HomeTile(
                        label = stringResource(R.string.home_btn_attendance),
                        icon = NaaleduIcons.Stamp,
                        ink = NaaleduColors.PresentInk,
                        accent = NaaleduColors.PresentSurface,
                        onClick = {
                            haptics.segmentTick()
                            onOpenAttendance(uiState.today, false)
                        },
                        modifier = Modifier.weight(1f),
                    )
                    HomeTile(
                        label = stringResource(R.string.home_btn_money),
                        icon = NaaleduIcons.Rupee,
                        ink = NaaleduColors.HalfInk,
                        accent = NaaleduColors.HalfSurface,
                        onClick = {
                            haptics.segmentTick()
                            onOpenMoney()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HomeTile(
                        label = stringResource(R.string.home_btn_weekly_pay),
                        icon = NaaleduIcons.WeeklyPay,
                        ink = NaaleduColors.AdvanceInk,
                        accent = NaaleduColors.AdvanceSurface,
                        onClick = {
                            haptics.segmentTick()
                            onOpenWeeklyPay()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    HomeTile(
                        label = stringResource(R.string.home_btn_workers),
                        icon = NaaleduIcons.People,
                        ink = NaaleduColors.InkPrimary,
                        accent = NaaleduColors.PaperSubtle,
                        onClick = {
                            haptics.segmentTick()
                            onOpenWorkers()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (uiState.totalActiveWorkers == 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IconWell(
                        icon = NaaleduIcons.PersonAdd,
                        ink = NaaleduColors.InkSecondary,
                        surface = NaaleduColors.PaperSubtle,
                    )
                    Text(
                        text = stringResource(R.string.home_no_workers_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NaaleduColors.InkSecondary,
                        modifier = Modifier.weight(1f),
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
    val reduceMotion = LocalReducedMotion.current
    Column(
        modifier = Modifier
            .background(NaaleduColors.PaperCanvas)
            .windowInsetsPadding(WindowInsets.statusBars)
            .animateContentSize(NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ExpandSpring)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NaaleduLogo(size = 40.dp)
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
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = NaaleduColors.InkPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (uiState.showFarmSwitcher) {
                            Spacer(Modifier.width(2.dp))
                            Icon(
                                imageVector = NaaleduIcons.ExpandMore,
                                contentDescription = stringResource(R.string.home_switch_farm),
                                tint = NaaleduColors.InkSecondary,
                                modifier = Modifier.size(22.dp),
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
                                val active = membership.farmId == uiState.activeFarmId
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = membership.farmName,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = if (active) NaaleduColors.PresentInk else NaaleduColors.InkPrimary,
                                        )
                                    },
                                    leadingIcon = if (active) {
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
            LanguagePill(language = language, onToggle = onLanguageChange)
        }
        LedgerRule()
    }
}

@Composable
private fun HomeConflictBanner(
    count: Int,
    onCheckClick: () -> Unit,
) {
    TactileSurface(
        onClick = onCheckClick,
        color = NaaleduColors.WarningSurface,
        edgeColor = NaaleduColors.WarningInk,
        lipColor = NaaleduColors.WarningInk.copy(alpha = 0.35f),
        shape = NaaleduShape.Key,
        cornerRadius = 14.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = NaaleduIcons.Warning,
                contentDescription = null,
                tint = NaaleduColors.WarningInk,
                modifier = Modifier.size(26.dp),
            )
            // Message gets the full width; the action sits on its own line below it. In a single Row
            // the Tamil action label took most of the width and broke the message mid-syllable.
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = pluralStringResource(R.plurals.home_conflict_banner, count, count),
                    style = MaterialTheme.typography.titleSmall,
                    color = NaaleduColors.WarningInk,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.home_conflict_action),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = NaaleduColors.WarningInk,
                    )
                    Icon(
                        imageVector = NaaleduIcons.ChevronRight,
                        contentDescription = null,
                        tint = NaaleduColors.WarningInk,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/**
 * Today strip: sits directly on the paper as a ruled ledger line (no card), whole strip tappable.
 */
@Composable
private fun TodayStrip(
    uiState: HomeUiState,
    language: AppLanguage,
    onClick: () -> Unit,
) {
    val reduceMotion = LocalReducedMotion.current
    val cardCd = stringResource(R.string.home_today_card_cd)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ExpandSpring))
            .clip(NaaleduShape.Key)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = cardCd },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.common_today),
                    style = MaterialTheme.typography.labelMedium,
                    color = NaaleduColors.InkMuted,
                )
                Text(
                    text = DateFormatter.dayAndShortDate(uiState.today, language),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = NaaleduColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier
                    .clip(NaaleduShape.Tag)
                    .background(NaaleduColors.AdvanceSurface)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    NaaleduIcons.Calendar,
                    contentDescription = null,
                    tint = NaaleduColors.AdvanceInk,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(
                        R.string.home_payday,
                        stringResource(DateFormatter.dayOfWeekRes(uiState.settleDay)),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = NaaleduColors.AdvanceInk,
                    maxLines = 1,
                )
            }
        }
        LedgerRule(color = NaaleduColors.BorderStrong.copy(alpha = 0.5f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LedgerStat(
                count = uiState.presentToday.toString(),
                label = stringResource(R.string.home_count_present),
                icon = NaaleduIcons.Check,
                ink = NaaleduColors.PresentInk,
                modifier = Modifier.weight(1f),
            )
            VerticalHairline()
            LedgerStat(
                count = uiState.halfToday.toString(),
                label = stringResource(R.string.home_count_half),
                icon = NaaleduIcons.Half,
                ink = NaaleduColors.HalfInk,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            )
            VerticalHairline()
            LedgerStat(
                count = uiState.notMarkedToday.toString(),
                label = stringResource(R.string.home_count_not_marked),
                icon = NaaleduIcons.EmptyCircle,
                ink = NaaleduColors.AbsentInk,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            )
            Icon(
                imageVector = NaaleduIcons.ChevronRight,
                contentDescription = null,
                tint = NaaleduColors.InkMuted,
                modifier = Modifier.size(18.dp),
            )
        }
        LedgerRule()
    }
}

@Composable
private fun VerticalHairline() {
    Box(
        Modifier
            .width(1.dp)
            .fillMaxHeight()
            .background(NaaleduColors.BorderHairline),
    )
}

/**
 * Physical home tile: white face, 20dp padding, 36dp glyph top-left, bold title bottom-left and a soft
 * tonal quarter-disc in the top-right corner that carries the tile's semantic colour.
 */
@Composable
private fun HomeTile(
    label: String,
    icon: ImageVector,
    ink: Color,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TactileSurface(
        onClick = onClick,
        modifier = modifier
            .fillMaxHeight()
            .defaultMinSize(minHeight = 148.dp),
        edgeColor = NaaleduColors.BorderHairline,
        lipColor = ink.copy(alpha = 0.28f),
    ) {
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    drawCircle(
                        color = accent,
                        radius = 68.dp.toPx(),
                        center = Offset(size.width, 0f),
                    )
                },
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 148.dp)
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ink,
                modifier = Modifier.size(36.dp),
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = NaaleduColors.InkPrimary,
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
    val reduceMotion = LocalReducedMotion.current
    Column(
        Modifier
            .background(NaaleduColors.CardSurface)
            .animateContentSize(NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ExpandSpring)),
    ) {
        LedgerRule()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconWell(
                icon = NaaleduIcons.WeeklyPay,
                ink = NaaleduColors.AdvanceInk,
                surface = NaaleduColors.AdvanceSurface,
                size = 44.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_week_so_far),
                    style = MaterialTheme.typography.bodySmall,
                    color = NaaleduColors.InkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = RupeeFormatter.format(amountPaise),
                    style = NaaleduTheme.type.amount,
                    color = NaaleduColors.InkPrimary,
                )
            }
            Button(
                onClick = onSeeClick,
                modifier = Modifier.defaultMinSize(minWidth = 88.dp, minHeight = MinTouchTarget),
                shape = NaaleduShape.Key,
                colors = ButtonDefaults.buttonColors(
                    containerColor = NaaleduColors.AdvanceInk,
                    contentColor = NaaleduColors.CardSurface,
                ),
            ) {
                Text(stringResource(R.string.common_see), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(4.dp))
                Icon(NaaleduIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}
