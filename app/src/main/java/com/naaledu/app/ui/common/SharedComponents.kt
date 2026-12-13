package com.naaledu.app.ui.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.naaledu.app.R
import com.naaledu.app.core.designsystem.LocalReducedMotion
import com.naaledu.app.core.designsystem.MinTouchTarget
import com.naaledu.app.core.designsystem.NaaleduColors
import com.naaledu.app.core.designsystem.NaaleduIcons
import com.naaledu.app.core.designsystem.NaaleduMotion
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.DateFormatter
import com.naaledu.app.domain.model.GroupColor
import com.naaledu.app.domain.repository.SyncStatus
import java.time.LocalDate

/** 3-across on <480dp phones, 4-across on >=480dp displays (CLAUDE.md §3). */
@Composable
fun rememberWorkerGridColumns(): Int {
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    return if (screenWidthDp >= 480) 4 else 3
}

/**
 * Guarantees scrollable lists never sit hidden behind Android's 3-button or gesture navigation bar,
 * even on screens without a Scaffold bottomBar.
 */
@Composable
fun safeBottomPadding(innerPadding: PaddingValues, extra: Dp = 24.dp): Dp {
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return maxOf(innerPadding.calculateBottomPadding(), navBarBottom) + extra
}

/** High-contrast paper ledger top bar with 48dp+ back button and edge-to-edge status bar inset. */
@Composable
fun NaaleduTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    backContentDescription: String = stringResource(R.string.common_back_home),
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val reduceMotion = LocalReducedMotion.current
    Surface(
        color = NaaleduColors.PaperCanvas,
        contentColor = NaaleduColors.InkPrimary,
    ) {
        Column(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.statusBars)
                .animateContentSize(NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ExpandSpring)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.defaultMinSize(minWidth = MinTouchTarget, minHeight = MinTouchTarget),
                    ) {
                        Icon(
                            imageVector = NaaleduIcons.ArrowBack,
                            contentDescription = backContentDescription,
                            tint = NaaleduColors.InkPrimary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                } else {
                    Spacer(Modifier.width(8.dp))
                }
                AnimatedContent(
                    targetState = title to subtitle,
                    transitionSpec = { NaaleduMotion.localeFadeTransform(reduceMotion) },
                    contentKey = { it },
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    label = "topbar_title",
                ) { (targetTitle, targetSubtitle) ->
                    Column {
                        Text(
                            text = targetTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = NaaleduColors.InkPrimary,
                            // Two lines: Tamil titles ("உங்கள் பண்ணையை அமைக்கவும்", "இன்று யார் வந்தார்கள்?")
                            // ellipsized after one word next to an action.
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (targetSubtitle != null) {
                            Text(
                                text = targetSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = NaaleduColors.InkSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    content = actions,
                )
            }
            HorizontalDivider(color = NaaleduColors.BorderHairline, thickness = 1.dp)
        }
    }
}

/**
 * 1-tap EN | தமிழ் pill (48dp touch height, instant in-place switch).
 * Active thumb slides smoothly in the draw phase (zero per-frame recomposition).
 */
@Composable
fun LanguagePill(
    language: AppLanguage,
    onToggle: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReducedMotion.current
    val switchCd = stringResource(R.string.lang_switch_cd)
    val nextLanguage = if (language == AppLanguage.ENGLISH) AppLanguage.TAMIL else AppLanguage.ENGLISH
    val slideFraction by animateFloatAsState(
        targetValue = if (language == AppLanguage.TAMIL) 1f else 0f,
        animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.SpatialFast),
        label = "lang_thumb_slide",
    )
    var enLeft by remember { mutableFloatStateOf(0f) }
    var enWidth by remember { mutableFloatStateOf(0f) }
    var taLeft by remember { mutableFloatStateOf(0f) }
    var taWidth by remember { mutableFloatStateOf(0f) }

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = MinTouchTarget)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button) { onToggle(nextLanguage) }
            .semantics { contentDescription = switchCd },
        shape = RoundedCornerShape(12.dp),
        color = NaaleduColors.PaperSubtle,
        border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
    ) {
        Row(
            modifier = Modifier
                .padding(3.dp)
                .drawBehind {
                    val hasBounds = enWidth > 0f && taWidth > 0f
                    val thumbLeft = if (hasBounds) {
                        lerp(enLeft, taLeft, slideFraction)
                    } else {
                        lerp(0f, size.width / 2f, slideFraction)
                    }
                    val thumbWidth = if (hasBounds) {
                        lerp(enWidth, taWidth, slideFraction)
                    } else {
                        size.width / 2f
                    }
                    val r = 9.dp.toPx()
                    drawRoundRect(
                        color = NaaleduColors.InkPrimary,
                        topLeft = Offset(thumbLeft, 0f),
                        size = Size(thumbWidth, size.height),
                        cornerRadius = CornerRadius(r, r),
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            LanguageChipSegment(
                label = stringResource(R.string.lang_english),
                selected = language == AppLanguage.ENGLISH,
                reduceMotion = reduceMotion,
                modifier = Modifier.onPlaced { coords ->
                    enLeft = coords.positionInParent().x
                    enWidth = coords.size.width.toFloat()
                },
            )
            LanguageChipSegment(
                label = stringResource(R.string.lang_tamil),
                selected = language == AppLanguage.TAMIL,
                reduceMotion = reduceMotion,
                modifier = Modifier.onPlaced { coords ->
                    taLeft = coords.positionInParent().x
                    taWidth = coords.size.width.toFloat()
                },
            )
        }
    }
}

@Composable
private fun LanguageChipSegment(
    label: String,
    selected: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val labelColor by animateColorAsState(
        targetValue = if (selected) NaaleduColors.CardSurface else NaaleduColors.InkSecondary,
        animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffectFast),
        label = "lang_label_color",
    )
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = labelColor,
        )
    }
}

@Composable
fun SyncStatusLine(
    syncStatus: SyncStatus,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReducedMotion.current
    val isPending = syncStatus is SyncStatus.Pending
    val text = when (syncStatus) {
        is SyncStatus.Pending -> stringResource(R.string.home_sync_pending)
        is SyncStatus.Synced -> if (syncStatus.otherMemberNames.isEmpty()) {
            stringResource(R.string.home_sync_this_phone)
        } else {
            stringResource(R.string.home_sync_ok, syncStatus.otherMemberNames.joinToString(", "))
        }
    }
    val tint by animateColorAsState(
        targetValue = if (isPending) NaaleduColors.WarningInk else NaaleduColors.PresentInk,
        animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffectFast),
        label = "sync_tint",
    )
    val bg by animateColorAsState(
        targetValue = if (isPending) NaaleduColors.WarningSurface else Color.Transparent,
        animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffectFast),
        label = "sync_bg",
    )

    Row(
        modifier = modifier
            .animateContentSize(NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ExpandSpring))
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = if (isPending) 8.dp else 0.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = if (isPending) NaaleduIcons.SyncPending else NaaleduIcons.SyncOk,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (isPending) NaaleduColors.WarningInk else NaaleduColors.InkSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun GroupColorDot(
    color: GroupColor?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(14.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(NaaleduColors.groupOrNeutral(color)),
    )
}

/** Section header for a named group or the Ungrouped fallback (warm stone bar). */
@Composable
fun GroupSectionHeader(
    groupName: String?,
    groupColor: GroupColor?,
    modifier: Modifier = Modifier,
    count: Int? = null,
    trailingBadge: String? = null,
) {
    val label = groupName ?: stringResource(R.string.group_ungrouped)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .width(6.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(NaaleduColors.groupOrNeutral(groupColor)),
        )
        Text(
            text = if (count != null) "$label ($count)" else label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (groupName == null) NaaleduColors.InkSecondary else NaaleduColors.InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailingBadge != null) {
            Surface(
                color = NaaleduColors.PaperSubtle,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, NaaleduColors.BorderHairline),
            ) {
                Text(
                    text = trailingBadge,
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = NaaleduColors.InkSecondary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}

/**
 * "From which date?" picker with quick presets (Today / Start of this week / Tomorrow)
 * plus individual mid-week day chips (`weekStart..today`) for effortless in-between wage edits.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EffectiveDateChoiceRow(
    selectedDate: LocalDate,
    today: LocalDate,
    weekStart: LocalDate,
    language: AppLanguage,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReducedMotion.current
    val options = listOf(
        today to stringResource(R.string.date_today_option, DateFormatter.shortDate(today, language)),
        weekStart to stringResource(R.string.date_week_start_option, DateFormatter.shortDate(weekStart, language)),
        today.plusDays(1) to stringResource(R.string.date_tomorrow_option, DateFormatter.shortDate(today.plusDays(1), language)),
    ).distinctBy { it.first }

    // Mid-week days strictly between weekStart and today so users can pick e.g. Wednesday cleanly.
    val midWeekDays = remember(weekStart, today) {
        buildList {
            var d = weekStart.plusDays(1)
            while (d.isBefore(today) && size < 7) {
                add(d)
                d = d.plusDays(1)
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (date, label) ->
            val selected = date == selectedDate
            val bgColor by animateColorAsState(
                targetValue = if (selected) NaaleduColors.PresentSurface else NaaleduColors.CardSurface,
                animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffectFast),
                label = "date_bg",
            )
            val borderColor by animateColorAsState(
                targetValue = if (selected) NaaleduColors.PresentInk else NaaleduColors.BorderHairline,
                animationSpec = NaaleduMotion.orSnap(reduceMotion, NaaleduMotion.ColorEffectFast),
                label = "date_border",
            )
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = MinTouchTarget)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(role = Role.RadioButton) { onSelectDate(date) },
                shape = MaterialTheme.shapes.medium,
                color = bgColor,
                border = BorderStroke(
                    width = if (selected) 2.dp else 1.dp,
                    color = borderColor,
                ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = if (selected) NaaleduIcons.Check else NaaleduIcons.EmptyCircle,
                        contentDescription = null,
                        tint = if (selected) NaaleduColors.PresentInk else NaaleduColors.InkMuted,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (selected) NaaleduColors.PresentInk else NaaleduColors.InkPrimary,
                    )
                }
            }
        }

        if (midWeekDays.isNotEmpty()) {
            Text(
                text = stringResource(R.string.date_pick_day_in_week),
                style = MaterialTheme.typography.labelMedium,
                color = NaaleduColors.InkSecondary,
                modifier = Modifier.padding(top = 4.dp),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                midWeekDays.forEach { day ->
                    val selected = day == selectedDate
                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minWidth = MinTouchTarget, minHeight = MinTouchTarget)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable(role = Role.RadioButton) { onSelectDate(day) },
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) NaaleduColors.PresentSurface else NaaleduColors.PaperSubtle,
                        border = BorderStroke(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) NaaleduColors.PresentInk else NaaleduColors.BorderHairline,
                        ),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = DateFormatter.dayAndShortDate(day, language),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) NaaleduColors.PresentInk else NaaleduColors.InkPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}
