package com.naaledu.app.ui.money

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.text.BasicTextField
import com.naaledu.app.ui.common.IndianGroupingTransformation
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
import com.naaledu.app.core.designsystem.LedgerRule
import com.naaledu.app.core.designsystem.NaaleduShape
import com.naaledu.app.core.designsystem.SectionLabel
import com.naaledu.app.core.designsystem.SemanticState
import com.naaledu.app.core.designsystem.StateBadge
import com.naaledu.app.core.designsystem.TactileSurface
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.naaledu.app.core.designsystem.PrimaryBottomButton
import com.naaledu.app.core.designsystem.WorkerAvatar
import com.naaledu.app.core.designsystem.rememberFarmHaptics
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.DateFormatter
import com.naaledu.app.core.i18n.RupeeFormatter
import com.naaledu.app.domain.model.MoneyReason
import com.naaledu.app.domain.model.MoneyType
import com.naaledu.app.ui.common.GroupSectionHeader
import com.naaledu.app.ui.common.NaaleduTopBar
import com.naaledu.app.ui.common.rememberWorkerGridColumns
import com.naaledu.app.ui.common.safeBottomPadding
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoneyScreen(
    language: AppLanguage,
    preselectedWorkerId: String?,
    initialDateIso: String?,
    onBackHome: () -> Unit,
    viewModel: MoneyViewModel = hiltViewModel(),
) {
    LaunchedEffect(preselectedWorkerId, initialDateIso) {
        viewModel.initialize(preselectedWorkerId, initialDateIso)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = rememberFarmHaptics()
    val reduceMotion = LocalReducedMotion.current
    val focusManager = LocalFocusManager.current
    val gridColumns = rememberWorkerGridColumns()

    Scaffold(
        containerColor = NaaleduColors.PaperCanvas,
        topBar = {
            NaaleduTopBar(
                title = stringResource(R.string.money_title),
                onBack = onBackHome,
            )
        },
        bottomBar = {
            if (uiState.selectedWorker != null) {
                val formattedAmount = RupeeFormatter.format(uiState.amountPaise)
                val ctaText = when (uiState.selectedType) {
                    MoneyType.EXTRA -> stringResource(R.string.money_save_extra, formattedAmount)
                    MoneyType.CUT -> stringResource(R.string.money_save_cut, formattedAmount)
                    MoneyType.ADVANCE -> stringResource(R.string.money_save_advance, formattedAmount)
                }
                val ctaColor by animateColorAsState(
                    targetValue = when (uiState.selectedType) {
                        MoneyType.EXTRA -> NaaleduColors.PresentInk
                        MoneyType.CUT -> NaaleduColors.CutInk
                        MoneyType.ADVANCE -> NaaleduColors.AdvanceInk
                    },
                    animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffect),
                    label = "money_cta_color",
                )
                Surface(
                    color = NaaleduColors.CardSurface,
                    modifier = Modifier.topHairline(NaaleduColors.BorderHairline),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            // Ride above the number keyboard so "Add extra · ₹250" stays tappable
                            // while typing (it used to sit hidden behind the IME).
                            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                            .padding(16.dp),
                    ) {
                        PrimaryBottomButton(
                            text = ctaText,
                            enabled = !uiState.isSaving,
                            containerColor = ctaColor,
                            onClick = {
                                val ok = viewModel.attemptSave {
                                    haptics.confirm()
                                    onBackHome()
                                }
                                if (!ok) haptics.reject()
                            },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        if (uiState.selectedWorker == null) {
            // Worker photo picker first
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .consumeWindowInsets(innerPadding)
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = innerPadding.calculateTopPadding() + 14.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.money_pick_worker),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = NaaleduColors.InkPrimary,
                )
                if (uiState.workers.isEmpty()) {
                    Text(
                        text = stringResource(R.string.att_no_workers),
                        style = MaterialTheme.typography.bodyLarge,
                        color = NaaleduColors.InkSecondary,
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(gridColumns),
                        contentPadding = PaddingValues(
                            bottom = safeBottomPadding(innerPadding, extra = 24.dp),
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (uiState.hasGroups) {
                            uiState.workerSections.forEach { section ->
                                item(
                                    key = "money_grp_${section.groupId ?: "ungrouped"}",
                                    span = { GridItemSpan(gridColumns) },
                                    contentType = "group_header",
                                ) {
                                    GroupSectionHeader(
                                        groupName = section.groupName,
                                        groupColor = section.groupColor,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                                items(
                                    items = section.workers,
                                    key = { it.worker.id },
                                    contentType = { "money_worker_tile" },
                                ) { choice ->
                                    MoneyWorkerGridTile(
                                        choice = choice,
                                        onClick = {
                                            haptics.segmentTick()
                                            viewModel.selectWorker(choice.worker.id)
                                        },
                                    )
                                }
                            }
                        } else {
                            items(
                                items = uiState.workers,
                                key = { it.worker.id },
                                contentType = { "money_worker_tile" },
                            ) { choice ->
                                MoneyWorkerGridTile(
                                    choice = choice,
                                    onClick = {
                                        haptics.segmentTick()
                                        viewModel.selectWorker(choice.worker.id)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        } else {
            val workerChoice = uiState.selectedWorker!!
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Selected worker header strip with visible "Change" button
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        WorkerAvatar(
                            name = workerChoice.worker.name,
                            groupColor = NaaleduColors.groupOrNeutral(workerChoice.groupColor),
                            contentDescription = null,
                            photoFile = workerChoice.photoFile,
                            size = 56.dp,
                            square = true,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = workerChoice.worker.name,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = NaaleduColors.InkPrimary,
                            )
                            Text(
                                text = workerChoice.groupName ?: stringResource(R.string.group_none),
                                style = MaterialTheme.typography.bodySmall,
                                color = NaaleduColors.InkSecondary,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                haptics.segmentTick()
                                viewModel.clearWorkerSelection()
                            },
                            modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                            shape = NaaleduShape.Key,
                            border = BorderStroke(1.5.dp, NaaleduColors.BorderHairline),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NaaleduColors.InkPrimary),
                        ) {
                            Text(stringResource(R.string.money_change_worker), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    LedgerRule()
                }

                // Date picker within this week
                WeekDateChipRow(
                    dates = uiState.weekDates,
                    selectedDate = uiState.selectedDate,
                    today = uiState.today,
                    language = language,
                    onSelectDate = {
                        haptics.segmentTick()
                        viewModel.selectDate(it)
                    },
                )

                // 3 Type buttons (+Extra Green, -Cut Red, Advance Blue) + plain-language explainer
                MoneyTypeSelector(
                    selectedType = uiState.selectedType,
                    onSelectType = {
                        haptics.segmentTick()
                        viewModel.selectType(it)
                    },
                )

                // Non-blocking soft yellow notice if Extra/Cut on Absent day (zero friction for Advance)
                AnimatedVisibility(
                    visible = uiState.showAbsentNotice,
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
                    Surface(
                        color = NaaleduColors.HalfSurface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, NaaleduColors.HalfFill),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = NaaleduIcons.Warning,
                                contentDescription = null,
                                tint = NaaleduColors.HalfInk,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.money_absent_notice, workerChoice.worker.name),
                                style = MaterialTheme.typography.bodyMedium,
                                color = NaaleduColors.HalfInk,
                            )
                        }
                    }
                }

                // Validation / locked week error
                uiState.errorRes?.let { res ->
                    Surface(
                        color = NaaleduColors.CutSurface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, NaaleduColors.CutInk),
                    ) {
                        Text(
                            text = stringResource(res),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NaaleduColors.CutInk,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                        )
                    }
                }

                // Hero amount display with smooth Effect color transitions when switching Extra/Cut/Advance
                val heroInk by animateColorAsState(
                    targetValue = when (uiState.selectedType) {
                        MoneyType.EXTRA -> NaaleduColors.PresentInk
                        MoneyType.CUT -> NaaleduColors.CutInk
                        MoneyType.ADVANCE -> NaaleduColors.AdvanceInk
                    },
                    animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffect),
                    label = "money_hero_ink",
                )
                val heroSurface by animateColorAsState(
                    targetValue = when (uiState.selectedType) {
                        MoneyType.EXTRA -> NaaleduColors.PresentSurface
                        MoneyType.CUT -> NaaleduColors.CutSurface
                        MoneyType.ADVANCE -> NaaleduColors.AdvanceSurface
                    },
                    animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffect),
                    label = "money_hero_surface",
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .clip(NaaleduShape.Key)
                        .background(heroSurface),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .width(6.dp)
                            .fillMaxHeight()
                            .background(heroInk),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AnimatedContent(
                            targetState = uiState.selectedType,
                            transitionSpec = { NaaleduMotion.localeFadeTransform(reduceMotion) },
                            contentKey = { it },
                            label = "money_hero_icon",
                        ) { targetType ->
                            val icon = when (targetType) {
                                MoneyType.EXTRA -> NaaleduIcons.Extra
                                MoneyType.CUT -> NaaleduIcons.Minus
                                MoneyType.ADVANCE -> NaaleduIcons.Cash
                            }
                            Icon(icon, contentDescription = null, tint = heroInk, modifier = Modifier.size(26.dp))
                        }
                        Text(
                            text = stringResource(R.string.money_amount_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = heroInk,
                            maxLines = 1,
                        )
                    }
                    AmountInputField(
                        digits = uiState.amountDigits,
                        ink = heroInk,
                        onDigitsChange = { typed ->
                            // Drive the existing ViewModel API: rebuild the amount digit by digit.
                            val clean = typed.filter(Char::isDigit).trimStart('0')
                            viewModel.onClear()
                            var accepted = true
                            clean.take(MAX_AMOUNT_DIGITS + 1).forEach { ch ->
                                if (!viewModel.onDigit(ch - '0')) accepted = false
                            }
                            if (!accepted) haptics.reject()
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .padding(end = 16.dp, top = 10.dp, bottom = 10.dp),
                    )
                }

                // Quick amount chips: ₹50 / ₹100 / ₹200 / ₹500 with animated selection feedback
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(50, 100, 200, 500).forEach { rupees ->
                        val isMatch = uiState.amountPaise == rupees * 100L
                        val chipBg by animateColorAsState(
                            targetValue = if (isMatch) heroSurface else NaaleduColors.PaperSubtle,
                            animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffectFast),
                            label = "quick_chip_bg",
                        )
                        val chipBorder by animateColorAsState(
                            targetValue = if (isMatch) heroInk else NaaleduColors.BorderHairline,
                            animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffectFast),
                            label = "quick_chip_border",
                        )
                        Surface(
                            onClick = {
                                haptics.keyPress()
                                focusManager.clearFocus()
                                viewModel.onQuickAmount(rupees)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = MinTouchTarget),
                            shape = RoundedCornerShape(12.dp),
                            color = chipBg,
                            border = BorderStroke(if (isMatch) 1.5.dp else 1.dp, chipBorder),
                        ) {
                            AnimatedContent(
                                targetState = isMatch,
                                transitionSpec = { NaaleduMotion.localeFadeTransform(reduceMotion) },
                                contentKey = { it },
                                label = "quick_chip_content",
                            ) { matched ->
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                                    Text(
                                        text = RupeeFormatter.format(rupees * 100L),
                                        style = NaaleduTheme.type.numericLabel,
                                        color = if (matched) heroInk else NaaleduColors.InkPrimary,
                                    )
                                }
                            }
                        }
                    }
                }


                // Context-aware Reason chips
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(stringResource(R.string.money_reason_label))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        uiState.availableReasons.forEach { reason ->
                            val selected = uiState.selectedReason == reason
                            val chipBg by animateColorAsState(
                                targetValue = if (selected) NaaleduColors.InkPrimary else NaaleduColors.CardSurface,
                                animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffectFast),
                                label = "reason_bg",
                            )
                            val chipBorder by animateColorAsState(
                                targetValue = if (selected) NaaleduColors.InkPrimary else NaaleduColors.BorderStrong,
                                animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffectFast),
                                label = "reason_border",
                            )
                            val chipText by animateColorAsState(
                                targetValue = if (selected) NaaleduColors.CardSurface else NaaleduColors.InkPrimary,
                                animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffectFast),
                                label = "reason_text",
                            )
                            Surface(
                                onClick = {
                                    haptics.segmentTick()
                                    viewModel.selectReason(reason)
                                },
                                modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                                shape = RoundedCornerShape(12.dp),
                                color = chipBg,
                                border = BorderStroke(1.dp, chipBorder),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = stringResource(DateFormatter.reasonRes(reason)),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = chipText,
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.selectedReason == MoneyReason.OTHER || uiState.note.isNotEmpty()) {
                        OutlinedTextField(
                            value = uiState.note,
                            onValueChange = viewModel::updateNote,
                            placeholder = { Text(stringResource(R.string.money_note_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                // This week's entries for this worker (visible Delete button on unlocked entries)
                if (uiState.recentWeekEntries.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel(stringResource(R.string.money_recent_this_week, workerChoice.worker.name))
                        uiState.recentWeekEntries.forEach { entry ->
                            val isEntryLocked = entry.date in uiState.lockedDates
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
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                        val desc = buildList {
                                            entry.reason?.let { add(stringResource(DateFormatter.reasonRes(it))) }
                                            entry.note?.takeIf { it.isNotBlank() }?.let { add(it) }
                                        }.joinToString(" · ")
                                        if (desc.isNotEmpty()) {
                                            Text(
                                                text = desc,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = NaaleduColors.InkSecondary,
                                            )
                                        }
                                    }
                                    Text(
                                        text = RupeeFormatter.format(entry.amountPaise),
                                        style = NaaleduTheme.type.numericLabel,
                                        color = state.ink,
                                    )
                                    if (isEntryLocked) {
                                        Icon(
                                            imageVector = NaaleduIcons.Lock,
                                            contentDescription = stringResource(R.string.state_locked),
                                            tint = NaaleduColors.AbsentInk,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    } else {
                                        IconButton(
                                            onClick = {
                                                haptics.segmentTick()
                                                viewModel.requestDeleteEntry(entry)
                                            },
                                            modifier = Modifier.defaultMinSize(
                                                minWidth = MinTouchTarget,
                                                minHeight = MinTouchTarget,
                                            ),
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
        }
    }

    // Confirm deleting a mistaken money entry
    uiState.pendingDeleteEntry?.let { entry ->
        val typeLabel = when (entry.type) {
            MoneyType.EXTRA -> stringResource(R.string.money_type_extra)
            MoneyType.CUT -> stringResource(R.string.money_type_cut)
            MoneyType.ADVANCE -> stringResource(R.string.money_type_advance)
        }
        AlertDialog(
            onDismissRequest = viewModel::dismissDeleteEntry,
            containerColor = NaaleduColors.CardSurface,
            title = { Text(stringResource(R.string.common_delete), color = NaaleduColors.CutInk) },
            text = {
                Text(
                    text = stringResource(
                        R.string.money_delete_confirm,
                        typeLabel,
                        RupeeFormatter.format(entry.amountPaise),
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = NaaleduColors.InkPrimary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.confirm()
                        viewModel.confirmDeleteEntry()
                    },
                    modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                    colors = ButtonDefaults.buttonColors(containerColor = NaaleduColors.CutInk),
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissDeleteEntry,
                    modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    // 1-hour duplicate prompt ("Is this the same?")
    uiState.duplicatePrompt?.let { dup ->
        val typeLabel = when (dup.existing.type) {
            MoneyType.EXTRA -> stringResource(R.string.money_type_extra)
            MoneyType.CUT -> stringResource(R.string.money_type_cut)
            MoneyType.ADVANCE -> stringResource(R.string.money_type_advance)
        }
        AlertDialog(
            onDismissRequest = viewModel::dismissDuplicatePrompt,
            containerColor = NaaleduColors.CardSurface,
            title = {
                Text(
                    text = stringResource(R.string.money_dup_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = NaaleduColors.WarningInk,
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.money_dup_body,
                        dup.addedByName,
                        typeLabel,
                        RupeeFormatter.format(dup.existing.amountPaise),
                        dup.minutesAgo,
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = NaaleduColors.InkPrimary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.confirmSaveDespiteDuplicate {
                            haptics.confirm()
                            onBackHome()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NaaleduColors.PresentInk),
                ) {
                    Text(stringResource(R.string.money_dup_new))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = viewModel::dismissDuplicatePrompt) {
                    Text(stringResource(R.string.money_dup_same))
                }
            },
        )
    }
}

@Composable
private fun MoneyWorkerGridTile(
    choice: MoneyWorkerChoice,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minWidth = 88.dp, minHeight = 112.dp)
            .clip(NaaleduShape.Tile)
            .clickable(role = Role.Button, onClick = onClick),
        shape = NaaleduShape.Tile,
        color = NaaleduColors.PaperCanvas,
        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f)) {
                WorkerAvatar(
                    name = choice.worker.name,
                    groupColor = NaaleduColors.groupOrNeutral(choice.groupColor),
                    contentDescription = null,
                    photoFile = choice.photoFile,
                    size = maxWidth,
                    square = true,
                )
            }
            Text(
                text = choice.worker.name,
                style = MaterialTheme.typography.labelLarge,
                color = NaaleduColors.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun WeekDateChipRow(
    dates: List<LocalDate>,
    selectedDate: LocalDate,
    today: LocalDate,
    language: AppLanguage,
    onSelectDate: (LocalDate) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 2.dp),
    ) {
        items(items = dates, key = { it.toString() }, contentType = { "week_date_chip" }) { date ->
            val selected = date == selectedDate
            val label = if (date == today) {
                stringResource(R.string.common_today)
            } else {
                DateFormatter.shortDate(date, language)
            }
            Surface(
                onClick = { onSelectDate(date) },
                modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                shape = RoundedCornerShape(12.dp),
                color = if (selected) NaaleduColors.InkPrimary else NaaleduColors.CardSurface,
                border = BorderStroke(
                    1.dp,
                    if (selected) NaaleduColors.InkPrimary else NaaleduColors.BorderHairline,
                ),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) NaaleduColors.CardSurface else NaaleduColors.InkPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun MoneyTypeSelector(
    selectedType: MoneyType,
    onSelectType: (MoneyType) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MoneyTypeButton(
                label = stringResource(R.string.money_type_extra),
                icon = NaaleduIcons.Extra,
                selected = selectedType == MoneyType.EXTRA,
                ink = NaaleduColors.PresentInk,
                surface = NaaleduColors.PresentSurface,
                onClick = { onSelectType(MoneyType.EXTRA) },
                modifier = Modifier.weight(1f),
            )
            MoneyTypeButton(
                label = stringResource(R.string.money_type_cut),
                icon = NaaleduIcons.Minus,
                selected = selectedType == MoneyType.CUT,
                ink = NaaleduColors.CutInk,
                surface = NaaleduColors.CutSurface,
                onClick = { onSelectType(MoneyType.CUT) },
                modifier = Modifier.weight(1f),
            )
            MoneyTypeButton(
                label = stringResource(R.string.money_type_advance),
                icon = NaaleduIcons.Cash,
                selected = selectedType == MoneyType.ADVANCE,
                ink = NaaleduColors.AdvanceInk,
                surface = NaaleduColors.AdvanceSurface,
                onClick = { onSelectType(MoneyType.ADVANCE) },
                modifier = Modifier.weight(1f),
            )
        }
        val reduceMotion = LocalReducedMotion.current
        AnimatedContent(
            targetState = selectedType,
            transitionSpec = { NaaleduMotion.localeFadeTransform(reduceMotion) },
            contentKey = { it },
            modifier = Modifier.animateContentSize(NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ExpandSpring)),
            label = "money_explainer",
        ) { targetType ->
            val explainer = when (targetType) {
                MoneyType.EXTRA -> stringResource(R.string.money_explain_extra)
                MoneyType.CUT -> stringResource(R.string.money_explain_cut)
                MoneyType.ADVANCE -> stringResource(R.string.money_explain_advance)
            }
            Text(
                text = explainer,
                style = MaterialTheme.typography.bodySmall,
                color = NaaleduColors.InkSecondary,
            )
        }
    }
}

@Composable
private fun MoneyTypeButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    ink: Color,
    surface: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TactileSurface(
        onClick = onClick,
        modifier = modifier
            .fillMaxHeight()
            .defaultMinSize(minHeight = 64.dp),
        color = if (selected) ink else NaaleduColors.CardSurface,
        edgeColor = if (selected) ink else ink.copy(alpha = 0.4f),
        lipColor = ink.copy(alpha = if (selected) 0.55f else 0.22f),
        shape = NaaleduShape.Key,
        cornerRadius = 14.dp,
        role = Role.RadioButton,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) NaaleduColors.CardSurface else ink,
                modifier = Modifier.size(24.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) NaaleduColors.CardSurface else ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!selected) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(surface),
            )
        }
    }
}

private const val MAX_AMOUNT_DIGITS = 5

/**
 * Amount entry using the phone's own number keyboard. Shows "₹" and Indian digit grouping
 * (₹12,500) while typing; the underlying value stays plain rupee digits.
 */
@Composable
private fun AmountInputField(
    digits: String,
    ink: androidx.compose.ui.graphics.Color,
    onDigitsChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val amountCd = stringResource(R.string.money_amount_label)
    // Keep the caret at the end: amounts are typed and deleted from the right.
    val fieldValue = TextFieldValue(text = digits, selection = TextRange(digits.length))
    val heroStyle = NaaleduTheme.type.amountHero.copy(color = ink, textAlign = TextAlign.End)
    BasicTextField(
        value = fieldValue,
        onValueChange = { onDigitsChange(it.text) },
        singleLine = true,
        textStyle = heroStyle,
        cursorBrush = SolidColor(ink),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        visualTransformation = IndianGroupingTransformation,
        modifier = modifier
            .defaultMinSize(minHeight = MinTouchTarget)
            .semantics { contentDescription = amountCd },
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.fillMaxWidth()) {
                if (digits.isEmpty()) {
                    Text(text = "₹0", style = heroStyle.copy(color = ink.copy(alpha = 0.35f)))
                }
                inner()
            }
        },
    )
}
