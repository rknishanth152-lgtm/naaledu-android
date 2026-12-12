package com.naaledu.app.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.naaledu.app.R

/** Shared radii so every tactile surface reads as one family. */
object NaaleduShape {
    val Tile = RoundedCornerShape(18.dp)
    val Key = RoundedCornerShape(14.dp)
    val Photo = RoundedCornerShape(14.dp)
    val Segment = RoundedCornerShape(12.dp)
    val Tag = RoundedCornerShape(8.dp)
}

/** Crisp 1dp warm hairline used for ledger rows instead of boxing everything in cards. */
/**
 * Hairline on the top edge only, drawn over the content. Used for bottom action bars so they read
 * as one ruled strip instead of a bordered box whose side edges show at the screen edges.
 */
fun Modifier.topHairline(color: Color = NaaleduColors.BorderHairline): Modifier = drawWithContent {
    drawContent()
    drawLine(color, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
}

@Composable
fun LedgerRule(modifier: Modifier = Modifier, color: Color = NaaleduColors.BorderHairline, thickness: Dp = 1.dp) {
    Box(
        modifier
            .fillMaxWidth()
            .height(thickness)
            .background(color),
    )
}

/** Quiet section heading that sits directly on the paper (no container). */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, color: Color = NaaleduColors.InkMuted) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = color,
        modifier = modifier,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * A physical, pressable tile: solid face, crisp 1.5dp edge and a 3dp "lip" drawn under the face so it
 * reads like a thick card on a desk. Pressing sinks the face onto the lip (graphicsLayer only; no shadows).
 */
@Composable
fun TactileSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = NaaleduColors.CardSurface,
    edgeColor: Color = NaaleduColors.BorderHairline,
    lipColor: Color = NaaleduColors.BorderHairline,
    shape: RoundedCornerShape = NaaleduShape.Tile,
    cornerRadius: Dp = 18.dp,
    enabled: Boolean = true,
    role: Role = Role.Button,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduceMotion = rememberReduceMotion()
    val sink by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 1f else 0f,
        animationSpec = NaaleduMotion.StampSpring,
        label = "tile_sink",
    )
    val lip = 3.dp
    Box(
        modifier = modifier
            .drawBehind {
                val r = cornerRadius.toPx()
                drawRoundRect(
                    color = lipColor,
                    topLeft = Offset(0f, lip.toPx()),
                    size = Size(size.width, size.height),
                    cornerRadius = CornerRadius(r, r),
                )
            }
            .graphicsLayer { translationY = sink * lip.toPx() }
            .clip(shape)
            .background(color)
            .border(BorderStroke(1.5.dp, edgeColor), shape)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(color = NaaleduColors.InkPrimary),
                enabled = enabled,
                role = role,
                onClick = onClick,
            ),
        content = content,
    )
}

@Immutable
data class SegmentOption<T>(
    val value: T,
    val label: String,
    val icon: ImageVector?,
    /** Fill when selected (semantic colour). */
    val fill: Color,
    /** Ink when not selected. */
    val ink: Color,
)

/**
 * Physical segmented toggle: a recessed paper track with a raised, filled selected segment.
 * Every segment is >=48dp tall, shows icon + text, and exposes radio semantics.
 */
@Composable
fun <T> SegmentedToggle(
    options: List<SegmentOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    labelMaxLines: Int = 1,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(16.dp))
            .background(NaaleduColors.PaperSubtle)
            .border(1.dp, NaaleduColors.BorderHairline, RoundedCornerShape(16.dp))
            .padding(4.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option ->
            val isSelected = option.value == selected
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .defaultMinSize(minHeight = 52.dp)
                    .clip(NaaleduShape.Segment)
                    .then(
                        if (isSelected) {
                            Modifier
                                .background(option.fill)
                                .border(1.dp, option.fill, NaaleduShape.Segment)
                        } else {
                            Modifier
                        },
                    )
                    .selectable(selected = isSelected, role = Role.RadioButton) { onSelect(option.value) }
                    .padding(horizontal = if (option.icon != null) 10.dp else 6.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                val tint = if (isSelected) NaaleduColors.CardSurface else option.ink
                if (option.icon != null) {
                    Icon(option.icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = tint,
                    textAlign = TextAlign.Center,
                    maxLines = labelMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Round rubber-stamp badge (state fill + white glyph + paper ring) pinned to a photo corner. */
@Composable
fun CornerStampBadge(
    fill: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(NaaleduColors.CardSurface)
            .padding(2.5.dp)
            .clip(CircleShape)
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = NaaleduColors.CardSurface, modifier = Modifier.size(size * 0.58f))
    }
}

/** Untinted brand mark (`ic_naaledu_logo`). */
@Composable
fun NaaleduLogo(modifier: Modifier = Modifier, size: Dp = 48.dp) {
    Image(
        painter = painterResource(R.drawable.ic_naaledu_logo),
        contentDescription = null,
        modifier = modifier.size(size),
    )
}

/** Small square icon "well" in a tonal surface — used to anchor ledger rows and tiles. */
@Composable
fun IconWell(
    icon: ImageVector,
    ink: Color,
    surface: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 22.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(surface),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(iconSize))
    }
}

/** Two-line stat for summary strips: big tabular number over a short label, sitting on paper. */
@Composable
fun LedgerStat(
    count: String,
    label: String,
    icon: ImageVector,
    ink: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
            Text(count, style = NaaleduTheme.type.count, color = ink)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = NaaleduColors.InkSecondary,
            maxLines = 2, // Tamil "குறிக்கவில்லை" needs a second line in a third of a 360dp row
            overflow = TextOverflow.Ellipsis,
        )
    }
}
