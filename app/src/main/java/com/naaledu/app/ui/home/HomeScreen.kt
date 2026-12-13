package com.naaledu.app.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.graphicsLayer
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
import com.naaledu.app.core.designsystem.SemanticState
import com.naaledu.app.core.designsystem.StateBadge
import com.naaledu.app.core.designsystem.TactileSurface
import com.naaledu.app.core.designsystem.rememberFarmHaptics
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.DateFormatter
import com.naaledu.app.core.i18n.RupeeFormatter
import com.naaledu.app.domain.model.MemberRole
import com.naaledu.app.domain.repository.FarmMembership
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
    onAddOrJoinFarm: () -> Unit = {},
    onOpenFarmSummary: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = rememberFarmHaptics()
    val reduceMotion = LocalReducedMotion.current
    var showFarmSheet by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = NaaleduColors.PaperCanvas,
        topBar = {
            HomeHeader(
                uiState = uiState,
                language = language,
                isFarmSheetOpen = showFarmSheet,
                onOpenFarmSheet = {
                    haptics.segmentTick()
                    showFarmSheet = true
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
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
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

            // 2x2 tactile tile grid (4 main choices max, AGENTS.md §3)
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

            // Quiet 1-tap Farm Summary ledger strip below the 4 main tiles
            FarmSummaryHomeStrip(
                onClick = {
                    haptics.segmentTick()
                    onOpenFarmSummary()
                },
            )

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

    if (showFarmSheet) {
        MyFarmsBottomSheet(
            memberships = uiState.memberships,
            activeFarmId = uiState.activeFarmId,
            activeFarmName = uiState.farmName,
            onDismiss = { showFarmSheet = false },
            onSelectFarm = { farmId ->
                showFarmSheet = false
                if (farmId != uiState.activeFarmId) {
                    haptics.confirm()
                    viewModel.switchFarm(farmId)
                } else {
                    haptics.segmentTick()
                }
            },
            onAddOrJoinFarm = {
                showFarmSheet = false
                haptics.segmentTick()
                onAddOrJoinFarm()
            },
        )
    }
}

@Composable
private fun HomeHeader(
    uiState: HomeUiState,
    language: AppLanguage,
    isFarmSheetOpen: Boolean,
    onOpenFarmSheet: () -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
) {
    val reduceMotion = LocalReducedMotion.current
    val switcherCd = stringResource(R.string.farm_switcher_open_cd)
    val chevronRotation by animateFloatAsState(
        targetValue = if (isFarmSheetOpen) 180f else 0f,
        animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.SpatialFast),
        label = "farm_switcher_chevron",
    )

    Column(
        modifier = Modifier
            .background(NaaleduColors.PaperCanvas)
            .windowInsetsPadding(WindowInsets.statusBars)
            .animateContentSize(NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ExpandSpring)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Left cluster: [Leaf-Ledger Logo] [Farm Name ▾] — always tappable (>=48dp) even with 1 farm.
            Row(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = MinTouchTarget)
                    .clip(NaaleduShape.Key)
                    .clickable(role = Role.DropdownList, onClick = onOpenFarmSheet)
                    .semantics { contentDescription = switcherCd }
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NaaleduLogo(size = 40.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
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
                        Icon(
                            imageVector = NaaleduIcons.ExpandMore,
                            contentDescription = null,
                            tint = NaaleduColors.InkSecondary,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer { rotationZ = chevronRotation },
                        )
                    }
                    SyncStatusLine(syncStatus = uiState.syncStatus)
                }
            }
            LanguagePill(language = language, onToggle = onLanguageChange)
        }
        LedgerRule()
    }
}

/**
 * Cohesive Sunlit Field Ledger "My Farms" switcher sheet replacing the stock white DropdownMenu.
 * Surfaces all farms with Owner/Member pills + a direct 1-tap entry to Start or join another farm.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MyFarmsBottomSheet(
    memberships: List<FarmMembership>,
    activeFarmId: String?,
    activeFarmName: String,
    onDismiss: () -> Unit,
    onSelectFarm: (String) -> Unit,
    onAddOrJoinFarm: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val items = remember(memberships, activeFarmId, activeFarmName) {
        if (memberships.isNotEmpty()) {
            memberships
        } else if (!activeFarmId.isNullOrBlank()) {
            listOf(FarmMembership(activeFarmId, activeFarmName, MemberRole.OWNER, 0L))
        } else {
            emptyList()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NaaleduColors.PaperCanvas,
        contentColor = NaaleduColors.InkPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(NaaleduColors.BorderHairline),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.farm_switcher_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = NaaleduColors.InkPrimary,
                )
                if (items.isNotEmpty()) {
                    Surface(
                        color = NaaleduColors.PaperSubtle,
                        shape = NaaleduShape.Tag,
                        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                    ) {
                        Text(
                            text = pluralStringResource(R.plurals.farm_switcher_count, items.size, items.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = NaaleduColors.InkSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            LedgerRule()

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items.forEach { membership ->
                    val isActive = membership.farmId == activeFarmId
                    val isOwner = membership.role == MemberRole.OWNER
                    TactileSurface(
                        onClick = { onSelectFarm(membership.farmId) },
                        modifier = Modifier.fillMaxWidth(),
                        color = if (isActive) NaaleduColors.PresentSurface else NaaleduColors.CardSurface,
                        edgeColor = if (isActive) NaaleduColors.PresentInk else NaaleduColors.BorderHairline,
                        lipColor = if (isActive) {
                            NaaleduColors.PresentInk.copy(alpha = 0.25f)
                        } else {
                            NaaleduColors.BorderHairline
                        },
                        shape = NaaleduShape.Key,
                        cornerRadius = 14.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 64.dp)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            IconWell(
                                icon = NaaleduIcons.Farm,
                                ink = if (isActive) NaaleduColors.PresentInk else NaaleduColors.InkSecondary,
                                surface = if (isActive) NaaleduColors.CardSurface else NaaleduColors.PaperSubtle,
                                size = 42.dp,
                                iconSize = 22.dp,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = membership.farmName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = NaaleduColors.InkPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Surface(
                                    color = if (isOwner) NaaleduColors.CardSurface else NaaleduColors.AdvanceSurface,
                                    shape = NaaleduShape.Tag,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isOwner) {
                                            NaaleduColors.PresentInk.copy(alpha = 0.3f)
                                        } else {
                                            NaaleduColors.AdvanceInk.copy(alpha = 0.3f)
                                        },
                                    ),
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (isOwner) R.string.family_role_owner else R.string.family_role_member,
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isOwner) NaaleduColors.PresentInk else NaaleduColors.AdvanceInk,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            if (isActive) {
                                StateBadge(
                                    state = SemanticState.PRESENT,
                                    text = stringResource(R.string.farm_switcher_active),
                                )
                            } else {
                                Icon(
                                    imageVector = NaaleduIcons.ChevronRight,
                                    contentDescription = null,
                                    tint = NaaleduColors.InkMuted,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            LedgerRule()

            // Direct 1-tap entry to the existing Start / Join another farm flow
            TactileSurface(
                onClick = onAddOrJoinFarm,
                modifier = Modifier.fillMaxWidth(),
                color = NaaleduColors.CardSurface,
                edgeColor = NaaleduColors.PresentInk.copy(alpha = 0.55f),
                lipColor = NaaleduColors.PresentInk.copy(alpha = 0.22f),
                shape = NaaleduShape.Key,
                cornerRadius = 14.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IconWell(
                        icon = NaaleduIcons.Plus,
                        ink = NaaleduColors.PresentInk,
                        surface = NaaleduColors.PresentSurface,
                        size = 38.dp,
                        iconSize = 20.dp,
                    )
                    Text(
                        text = stringResource(R.string.farm_switcher_add_or_join),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = NaaleduColors.PresentInk,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        imageVector = NaaleduIcons.ChevronRight,
                        contentDescription = null,
                        tint = NaaleduColors.PresentInk,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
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
 * Physical home tile: warm white face, refined 48dp soft-tinted squircle badge housing our studio
 * duotone icon, subtle corner tint wash, and bold title bottom-left.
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
        lipColor = ink.copy(alpha = 0.24f),
    ) {
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    drawCircle(
                        color = accent.copy(alpha = 0.55f),
                        radius = 56.dp.toPx(),
                        center = Offset(size.width, 0f),
                    )
                },
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 148.dp)
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent)
                    .border(1.dp, ink.copy(alpha = 0.18f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = ink,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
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

/** Tactile 1-tap entry to the offline-first Farm Summary screen below the 4 main tiles. */
@Composable
private fun FarmSummaryHomeStrip(
    onClick: () -> Unit,
) {
    val reduceMotion = LocalReducedMotion.current
    TactileSurface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ExpandSpring)),
        color = NaaleduColors.CardSurface,
        edgeColor = NaaleduColors.BorderHairline,
        lipColor = NaaleduColors.BorderHairline,
        shape = NaaleduShape.Key,
        cornerRadius = 14.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 60.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(NaaleduColors.PresentSurface)
                    .border(1.dp, NaaleduColors.PresentInk.copy(alpha = 0.18f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = NaaleduIcons.Summary,
                    contentDescription = null,
                    tint = NaaleduColors.PresentInk,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.summary_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = NaaleduColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.summary_home_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = NaaleduColors.InkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = NaaleduIcons.ChevronRight,
                contentDescription = null,
                tint = NaaleduColors.InkMuted,
                modifier = Modifier.size(20.dp),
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
