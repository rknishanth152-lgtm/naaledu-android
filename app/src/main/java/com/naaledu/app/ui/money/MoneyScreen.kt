package com.naaledu.app.ui.money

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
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
import com.naaledu.app.core.designsystem.PrimaryBottomButton
import com.naaledu.app.core.designsystem.WorkerAvatar
import com.naaledu.app.core.designsystem.rememberFarmHaptics
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.DateFormatter
import com.naaledu.app.core.i18n.RupeeFormatter
import com.naaledu.app.domain.model.MoneyReason
import com.naaledu.app.domain.model.MoneyType
import com.naaledu.app.ui.common.NaaleduTopBar
import com.naaledu.app.ui.common.rememberWorkerGridColumns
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
                val ctaColor = when (uiState.selectedType) {
                    MoneyType.EXTRA -> NaaleduColors.PresentInk
                    MoneyType.CUT -> NaaleduColors.CutInk
                    MoneyType.ADVANCE -> NaaleduColors.AdvanceInk
                }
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
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.money_pick_worker),
                    style = MaterialTheme.typography.titleLarge,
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
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(
                            items = uiState.workers,
                            key = { it.worker.id },
                            contentType = { "money_worker_tile" },
                        ) { choice ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minWidth = 88.dp, minHeight = 112.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable(role = Role.Button) {
                                        haptics.segmentTick()
                                        viewModel.selectWorker(choice.worker.id)
                                    },
                                shape = MaterialTheme.shapes.medium,
                                color = NaaleduColors.CardSurface,
                                border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                            ) {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    WorkerAvatar(
                                        name = choice.worker.name,
                                        groupColor = NaaleduColors.group(choice.groupColor),
                                        contentDescription = null,
                                        photoFile = choice.photoFile,
                                        size = 56.dp,
                                    )
                                    Text(
                                        text = choice.worker.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = NaaleduColors.InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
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
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Selected worker header strip with visible "Change" button
                Surface(
                    color = NaaleduColors.CardSurface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        WorkerAvatar(
                            name = workerChoice.worker.name,
                            groupColor = NaaleduColors.group(workerChoice.groupColor),
                            contentDescription = null,
                            photoFile = workerChoice.photoFile,
                            size = 48.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = workerChoice.worker.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = NaaleduColors.InkPrimary,
                            )
                            Text(
                                text = workerChoice.groupName,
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
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Text(stringResource(R.string.money_change_worker))
                        }
                    }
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
                if (uiState.showAbsentNotice) {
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

                // Hero amount display
                Surface(
                    color = NaaleduColors.CardSurface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.5.dp, NaaleduColors.BorderStrong),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(R.string.money_amount_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = NaaleduColors.InkSecondary,
                        )
                        Text(
                            text = RupeeFormatter.format(uiState.amountPaise),
                            style = NaaleduTheme.type.amountHero,
                            color = when (uiState.selectedType) {
                                MoneyType.EXTRA -> NaaleduColors.PresentInk
                                MoneyType.CUT -> NaaleduColors.CutInk
                                MoneyType.ADVANCE -> NaaleduColors.AdvanceInk
                            },
                        )
                    }
                }

                // Quick amount chips: ₹50 / ₹100 / ₹200 / ₹500
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(50, 100, 200, 500).forEach { rupees ->
                        Surface(
                            onClick = {
                                haptics.keyPress()
                                viewModel.onQuickAmount(rupees)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = MinTouchTarget),
                            shape = MaterialTheme.shapes.medium,
                            color = NaaleduColors.PaperSubtle,
                            border = BorderStroke(1.dp, NaaleduColors.BorderStrong),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                                Text(
                                    text = RupeeFormatter.format(rupees * 100L),
                                    style = NaaleduTheme.type.numericLabel,
                                    color = NaaleduColors.InkPrimary,
                                )
                            }
                        }
                    }
                }

                // Big custom 0–9 numpad with C & ⌫
                CustomRupeeNumpad(
                    onDigit = { digit ->
                        if (viewModel.onDigit(digit)) haptics.keyPress() else haptics.reject()
                    },
                    onClear = {
                        haptics.keyPress()
                        viewModel.onClear()
                    },
                    onBackspace = {
                        haptics.keyPress()
                        viewModel.onBackspace()
                    },
                )

                // Context-aware Reason chips
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.money_reason_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = NaaleduColors.InkSecondary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        uiState.availableReasons.forEach { reason ->
                            val selected = uiState.selectedReason == reason
                            Surface(
                                onClick = {
                                    haptics.segmentTick()
                                    viewModel.selectReason(reason)
                                },
                                modifier = Modifier.defaultMinSize(minHeight = MinTouchTarget),
                                shape = RoundedCornerShape(50),
                                color = if (selected) NaaleduColors.InkPrimary else NaaleduColors.CardSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) NaaleduColors.InkPrimary else NaaleduColors.BorderStrong,
                                ),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = stringResource(DateFormatter.reasonRes(reason)),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) NaaleduColors.CardSurface else NaaleduColors.InkPrimary,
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
            }
        }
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
                shape = RoundedCornerShape(50),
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
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MoneyTypeButton(
                label = stringResource(R.string.money_type_extra),
                icon = NaaleduIcons.Plus,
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
        val explainer = when (selectedType) {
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
    Surface(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 56.dp),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) ink else surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, ink),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) NaaleduColors.CardSurface else ink,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) NaaleduColors.CardSurface else ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CustomRupeeNumpad(
    onDigit: (Int) -> Unit,
    onClear: () -> Unit,
    onBackspace: () -> Unit,
) {
    val rows = listOf(
        listOf(1, 2, 3),
        listOf(4, 5, 6),
        listOf(7, 8, 9),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { rowDigits ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowDigits.forEach { digit ->
                    NumpadKey(
                        onClick = { onDigit(digit) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = digit.toString(),
                            style = NaaleduTheme.type.count,
                            color = NaaleduColors.InkPrimary,
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NumpadKey(
                onClick = onClear,
                containerColor = NaaleduColors.PaperSubtle,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = stringResource(R.string.money_key_clear),
                    style = MaterialTheme.typography.titleLarge,
                    color = NaaleduColors.CutInk,
                )
            }
            NumpadKey(
                onClick = { onDigit(0) },
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = "0",
                    style = NaaleduTheme.type.count,
                    color = NaaleduColors.InkPrimary,
                )
            }
            NumpadKey(
                onClick = onBackspace,
                containerColor = NaaleduColors.PaperSubtle,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = NaaleduIcons.Backspace,
                    contentDescription = stringResource(R.string.money_key_backspace_cd),
                    tint = NaaleduColors.InkPrimary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun NumpadKey(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = NaaleduColors.CardSurface,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 56.dp),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
            content()
        }
    }
}
