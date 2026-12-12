package com.naaledu.app.ui.workers

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.naaledu.app.R
import com.naaledu.app.core.designsystem.LocalReducedMotion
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
import com.naaledu.app.core.designsystem.topHairline
import com.naaledu.app.core.i18n.RupeeFormatter
import com.naaledu.app.domain.model.WorkerStatus
import com.naaledu.app.ui.common.GroupColorDot
import com.naaledu.app.ui.common.GroupSectionHeader
import com.naaledu.app.ui.common.NaaleduTopBar

/**
 * Group Detail view opened when tapping any group in Workers & Groups -> Groups tab.
 * Shows group header (name, colour badge, worker count, Owner Edit group button),
 * assigned workers with a >=48dp Remove button (clears groupId only, with 5s Undo),
 * and a >=56dp Add workers bottom CTA opening a multi-select picker.
 */
@Composable
internal fun GroupDetailView(
    detail: GroupDetailState,
    isOwner: Boolean,
    onBack: () -> Unit,
    onEditGroup: (GroupListItem) -> Unit,
    onRemoveWorker: (String) -> Unit,
    onAssignWorkers: (List<String>) -> Unit,
    onOpenWorker: (String) -> Unit = {},
) {
    var showAddWorkersPicker by remember(detail.group.id) { mutableStateOf(false) }
    val reduceMotion = LocalReducedMotion.current
    val haptics = rememberFarmHaptics()
    val density = LocalDensity.current
    val enterOffsetPx = remember(density) { with(density) { 28.dp.roundToPx() } }
    val exitOffsetPx = remember(density) { with(density) { 16.dp.roundToPx() } }

    AnimatedContent(
        targetState = showAddWorkersPicker,
        transitionSpec = {
            if (targetState) {
                NaaleduMotion.navForwardTransform(reduceMotion, enterOffsetPx, exitOffsetPx)
            } else {
                NaaleduMotion.navPopTransform(reduceMotion, enterOffsetPx, exitOffsetPx)
            }
        },
        contentKey = { it },
        label = "group_detail_picker",
    ) { showingPicker ->
        if (showingPicker) {
            AddWorkersToGroupView(
                groupName = detail.group.name,
                ungroupedCandidates = detail.pickerUngroupedCandidates,
                otherGroupCandidates = detail.pickerOtherGroupCandidates,
                onBack = {
                    haptics.segmentTick()
                    showAddWorkersPicker = false
                },
                onConfirmAdd = { selectedIds ->
                    onAssignWorkers(selectedIds)
                    showAddWorkersPicker = false
                },
            )
        } else {
            GroupDetailMainContent(
                detail = detail,
                isOwner = isOwner,
                reduceMotion = reduceMotion,
                onBack = onBack,
                onEditGroup = onEditGroup,
                onRemoveWorker = onRemoveWorker,
                onOpenWorker = onOpenWorker,
                onOpenAddWorkers = {
                    haptics.segmentTick()
                    showAddWorkersPicker = true
                },
            )
        }
    }
}

@Composable
private fun GroupDetailMainContent(
    detail: GroupDetailState,
    isOwner: Boolean,
    reduceMotion: Boolean,
    onBack: () -> Unit,
    onEditGroup: (GroupListItem) -> Unit,
    onRemoveWorker: (String) -> Unit,
    onOpenWorker: (String) -> Unit,
    onOpenAddWorkers: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val groupAccent = NaaleduColors.group(detail.group.color)

    Scaffold(
        containerColor = NaaleduColors.PaperCanvas,
        topBar = {
            NaaleduTopBar(
                title = detail.group.name,
                subtitle = stringResource(R.string.group_workers_count, detail.workerCount),
                onBack = onBack,
                backContentDescription = stringResource(R.string.common_back),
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
                    PrimaryBottomButton(
                        text = stringResource(R.string.group_add_workers),
                        icon = NaaleduIcons.PersonAdd,
                        containerColor = NaaleduColors.PresentInk,
                        onClick = onOpenAddWorkers,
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
                top = innerPadding.calculateTopPadding() + 14.dp,
                bottom = innerPadding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Group header card
            item(key = "group_header_card", contentType = "group_header_card") {
                Surface(
                    color = NaaleduColors.CardSurface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                    modifier = Modifier.animateContentSize(NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ExpandSpring)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(groupAccent.copy(alpha = 0.12f))
                                    .border(2.dp, groupAccent, RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = NaaleduIcons.People,
                                    contentDescription = null,
                                    tint = groupAccent,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = detail.group.name,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = NaaleduColors.InkPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(R.string.group_workers_count, detail.workerCount),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = NaaleduColors.InkSecondary,
                                )
                            }
                        }

                        if (isOwner) {
                            OutlinedButton(
                                onClick = {
                                    onEditGroup(GroupListItem(detail.group, detail.workerCount))
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = MinTouchTarget),
                                shape = NaaleduShape.Key,
                                border = BorderStroke(1.5.dp, NaaleduColors.BorderStrong),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = NaaleduColors.InkPrimary),
                            ) {
                                Icon(NaaleduIcons.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.group_edit), style = MaterialTheme.typography.labelLarge)
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.group_owner_only_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = NaaleduColors.InkMuted,
                            )
                        }
                    }
                }
            }

            // Assigned workers section header
            item(key = "members_header", contentType = "section_header") {
                Text(
                    text = stringResource(R.string.group_detail_workers_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = NaaleduColors.InkPrimary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            if (detail.workers.isEmpty()) {
                item(key = "empty_group_workers", contentType = "empty") {
                    Surface(
                        color = NaaleduColors.CardSurface,
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                    ) {
                        Text(
                            text = stringResource(R.string.group_detail_empty),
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
                    items = detail.workers,
                    key = { it.worker.id },
                    contentType = { "group_member_row" },
                ) { item ->
                    val isInactive = item.worker.status == WorkerStatus.NOT_COMING
                    Surface(
                        color = if (isInactive) NaaleduColors.AbsentSurface else NaaleduColors.CardSurface,
                        shape = NaaleduShape.Key,
                        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                        modifier = Modifier.animateItem(
                            placementSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ItemPlacementSpring),
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = MinTouchTarget)
                                    .clip(NaaleduShape.Key)
                                    .clickable(role = Role.Button) { onOpenWorker(item.worker.id) }
                                    .padding(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                WorkerAvatar(
                                    name = item.worker.name,
                                    groupColor = groupAccent,
                                    contentDescription = stringResource(R.string.worker_photo_cd, item.worker.name),
                                    photoFile = item.photoFile,
                                    size = 52.dp,
                                    faded = isInactive,
                                    square = true,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = item.worker.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = NaaleduColors.InkPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    item.currentDailyWagePaise?.let { wage ->
                                        Text(
                                            text = RupeeFormatter.format(wage),
                                            style = NaaleduTheme.type.numericLabel,
                                            color = NaaleduColors.InkSecondary,
                                        )
                                    }
                                    if (isInactive) {
                                        StateBadge(SemanticState.ABSENT, stringResource(R.string.state_not_coming))
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = { onRemoveWorker(item.worker.id) },
                                modifier = Modifier.defaultMinSize(minWidth = MinTouchTarget, minHeight = MinTouchTarget),
                                shape = NaaleduShape.Key,
                                border = BorderStroke(1.dp, NaaleduColors.CutInk),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = NaaleduColors.CutInk),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.group_remove_worker),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Multi-select worker picker for adding active workers to a group in one tap.
 * Lists ungrouped workers FIRST, followed by workers currently in other groups (with a clear group tag).
 */
@Composable
private fun AddWorkersToGroupView(
    groupName: String,
    ungroupedCandidates: List<WorkerCardItem>,
    otherGroupCandidates: List<WorkerCardItem>,
    onBack: () -> Unit,
    onConfirmAdd: (List<String>) -> Unit,
) {
    BackHandler(onBack = onBack)
    val reduceMotion = LocalReducedMotion.current
    val haptics = rememberFarmHaptics()

    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    val selectedCount = selectedIds.size

    fun toggle(workerId: String) {
        val adding = workerId !in selectedIds
        if (adding) haptics.markOn() else haptics.markOff()
        selectedIds = if (adding) selectedIds + workerId else selectedIds - workerId
    }

    Scaffold(
        containerColor = NaaleduColors.PaperCanvas,
        topBar = {
            NaaleduTopBar(
                title = stringResource(R.string.group_add_workers_title, groupName),
                onBack = onBack,
                backContentDescription = stringResource(R.string.common_back),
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
                    PrimaryBottomButton(
                        text = if (selectedCount > 0) {
                            pluralStringResource(R.plurals.group_picker_add_cta, selectedCount, selectedCount)
                        } else {
                            stringResource(R.string.group_picker_select_hint)
                        },
                        icon = if (selectedCount > 0) NaaleduIcons.Check else null,
                        enabled = selectedCount > 0,
                        containerColor = NaaleduColors.PresentInk,
                        onClick = { onConfirmAdd(selectedIds.toList()) },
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
                top = innerPadding.calculateTopPadding() + 14.dp,
                bottom = innerPadding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (ungroupedCandidates.isEmpty() && otherGroupCandidates.isEmpty()) {
                item(key = "picker_empty", contentType = "empty") {
                    Surface(
                        color = NaaleduColors.CardSurface,
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
                    ) {
                        Text(
                            text = stringResource(R.string.group_picker_empty),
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
                if (ungroupedCandidates.isNotEmpty()) {
                    item(key = "hdr_ungrouped", contentType = "section_header") {
                        GroupSectionHeader(
                            groupName = null,
                            groupColor = null,
                            count = ungroupedCandidates.size,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    items(
                        items = ungroupedCandidates,
                        key = { "u_${it.worker.id}" },
                        contentType = { "picker_worker_row" },
                    ) { item ->
                        WorkerPickerRow(
                            item = item,
                            selected = item.worker.id in selectedIds,
                            showCurrentGroupTag = false,
                            onToggle = { toggle(item.worker.id) },
                            modifier = Modifier.animateItem(
                                placementSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ItemPlacementSpring),
                            ),
                        )
                    }
                }

                if (otherGroupCandidates.isNotEmpty()) {
                    item(key = "hdr_other_groups", contentType = "section_header") {
                        Text(
                            text = stringResource(R.string.group_picker_other_groups),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = NaaleduColors.InkSecondary,
                            modifier = Modifier.padding(top = if (ungroupedCandidates.isNotEmpty()) 10.dp else 4.dp),
                        )
                    }
                    items(
                        items = otherGroupCandidates,
                        key = { "o_${it.worker.id}" },
                        contentType = { "picker_worker_row" },
                    ) { item ->
                        WorkerPickerRow(
                            item = item,
                            selected = item.worker.id in selectedIds,
                            showCurrentGroupTag = true,
                            onToggle = { toggle(item.worker.id) },
                            modifier = Modifier.animateItem(
                                placementSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ItemPlacementSpring),
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkerPickerRow(
    item: WorkerCardItem,
    selected: Boolean,
    showCurrentGroupTag: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReducedMotion.current
    val accent = NaaleduColors.groupOrNeutral(item.groupColor)
    val bgColor by animateColorAsState(
        targetValue = if (selected) NaaleduColors.PresentSurface else NaaleduColors.CardSurface,
        animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffectFast),
        label = "picker_row_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) NaaleduColors.PresentInk else NaaleduColors.BorderHairline,
        animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffectFast),
        label = "picker_row_border",
    )
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clip(NaaleduShape.Key)
            .toggleable(
                value = selected,
                role = Role.Checkbox,
                onValueChange = { onToggle() },
            ),
        shape = NaaleduShape.Key,
        color = bgColor,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = borderColor,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WorkerAvatar(
                name = item.worker.name,
                groupColor = accent,
                contentDescription = null,
                photoFile = item.photoFile,
                size = 48.dp,
                square = true,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = item.worker.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = NaaleduColors.InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                item.currentDailyWagePaise?.let { wage ->
                    Text(
                        text = RupeeFormatter.format(wage),
                        style = NaaleduTheme.type.numericLabel,
                        color = NaaleduColors.InkSecondary,
                    )
                }
                if (showCurrentGroupTag && !item.groupName.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(NaaleduShape.Tag)
                            .background(accent.copy(alpha = 0.12f))
                            .border(1.dp, accent.copy(alpha = 0.4f), NaaleduShape.Tag)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GroupColorDot(color = item.groupColor, modifier = Modifier.size(10.dp))
                        Text(
                            text = stringResource(R.string.group_picker_current_tag, item.groupName),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) NaaleduColors.PresentInk else NaaleduColors.PaperSubtle)
                    .border(
                        width = 1.5.dp,
                        color = if (selected) NaaleduColors.PresentInk else NaaleduColors.BorderStrong,
                        shape = RoundedCornerShape(8.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = NaaleduIcons.Check,
                        contentDescription = null,
                        tint = NaaleduColors.CardSurface,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
