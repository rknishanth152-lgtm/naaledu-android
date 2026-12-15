package com.naaledu.app.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import java.io.File
import java.text.BreakIterator

val MinTouchTarget: Dp = 48.dp
val PrimaryButtonMinHeight: Dp = 56.dp

/**
 * Full-width primary bottom CTA. Grows with font scale (defaultMinSize, never fixed height).
 */
@Composable
fun PrimaryBottomButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = NaaleduColors.PresentInk,
    contentColor: Color = NaaleduColors.CardSurface,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = PrimaryButtonMinHeight),
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = NaaleduColors.AbsentSurface,
            disabledContentColor = NaaleduColors.AbsentInk,
        ),
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

/** Colour + icon + text, always together (colour is never the only signal). */
@Composable
fun StateBadge(
    state: SemanticState,
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = NaaleduIcons.forState(state),
) {
    Row(
        modifier = modifier
            .clip(NaaleduShape.Tag)
            .background(state.surface)
            .border(1.dp, state.ink.copy(alpha = 0.3f), NaaleduShape.Tag)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = state.ink, modifier = Modifier.size(16.dp))
        Text(
            text = text,
            color = state.ink,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Worker photo (local cached WebP via Coil 3) or a coloured group-initial circle, with a 3dp
 * group-colour ring so families can tell groups apart without reading.
 */
@Composable
fun WorkerAvatar(
    name: String,
    groupColor: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    photoFile: File? = null,
    size: Dp = 60.dp,
    faded: Boolean = false,
    square: Boolean = false,
) {
    val initial = remember(name) { firstGrapheme(name) }
    val compactSquare = square && size <= 52.dp
    val outer = when {
        compactSquare -> RoundedCornerShape(12.dp)
        square -> NaaleduShape.Photo
        else -> CircleShape
    }
    val inner = when {
        compactSquare -> RoundedCornerShape(8.dp)
        square -> RoundedCornerShape(10.dp)
        else -> CircleShape
    }
    val borderWidth = if (compactSquare) 2.dp else 3.dp
    val innerPad = when {
        compactSquare -> 3.dp
        square -> 4.dp
        else -> 5.dp
    }
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { alpha = if (faded) 0.5f else 1f }
            .clip(outer)
            .background(NaaleduColors.CardSurface)
            .border(borderWidth, groupColor, outer)
            .padding(innerPad)
            .clip(inner)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        if (photoFile != null) {
            AsyncImage(
                model = photoFile,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val maxInitialSp = when {
                compactSquare -> 17.sp
                square && size >= 64.dp -> 28.sp
                else -> 21.sp
            }
            val minInitialSp = when {
                compactSquare -> 7.sp
                square && size >= 64.dp -> 11.sp
                else -> 9.sp
            }
            val initialColor = if (square) groupColor else NaaleduColors.CardSurface
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (square) groupColor.copy(alpha = 0.12f) else groupColor)
                    .padding(horizontal = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                // Auto-size keeps wide Tamil compound initials (e.g. கோ, கௌ) centered with zero clipping.
                BasicText(
                    text = initial,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = initialColor,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                    softWrap = false,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = minInitialSp,
                        maxFontSize = maxInitialSp,
                        stepSize = 0.5.sp,
                    ),
                )
            }
        }
    }
}

/** First user-perceived character, so Tamil initials keep their vowel signs. */
private fun firstGrapheme(name: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return ""
    val it = BreakIterator.getCharacterInstance()
    it.setText(trimmed)
    val end = it.next()
    return trimmed.substring(0, if (end == BreakIterator.DONE) trimmed.length else end).uppercase()
}

/**
 * Orange conflict card ("Appa marked Velu differently…") with two visible choices.
 * Strings are passed in already localized; this component never picks a winner.
 */
@Composable
fun ConflictWarningCard(
    title: String,
    message: String,
    keepTheirsLabel: String,
    keepMineLabel: String,
    onKeepTheirs: () -> Unit,
    onKeepMine: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        color = NaaleduColors.WarningSurface,
        contentColor = NaaleduColors.WarningInk,
        shape = MaterialTheme.shapes.large,
        border = androidx.compose.foundation.BorderStroke(1.5.dp, NaaleduColors.WarningInk),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(NaaleduIcons.Warning, contentDescription = null, tint = NaaleduColors.WarningInk, modifier = Modifier.size(26.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = NaaleduColors.WarningInk)
            }
            Text(message, style = MaterialTheme.typography.bodyLarge, color = NaaleduColors.InkPrimary)
            // Stacked full-width keys: side by side, the Tamil labels ("Appa குறித்ததை வை") broke
            // into three lines inside pills.
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onKeepMine,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = MinTouchTarget),
                    shape = NaaleduShape.Key,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NaaleduColors.WarningInk,
                        contentColor = NaaleduColors.CardSurface,
                    ),
                ) { Text(keepMineLabel, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
                OutlinedButton(
                    onClick = onKeepTheirs,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = MinTouchTarget),
                    shape = NaaleduShape.Key,
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, NaaleduColors.WarningInk),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NaaleduColors.WarningInk),
                ) { Text(keepTheirsLabel, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
            }
        }
    }
}

/**
 * 5-second Undo bar shown after saving attendance or a money entry. The countdown bar shrinks via
 * graphicsLayer scaleX (draw-phase only, no recomposition per frame). [key] restarts the timer.
 */
@Composable
fun UndoCountdownSnackbar(
    message: String,
    undoLabel: String,
    onUndo: () -> Unit,
    onTimeout: () -> Unit,
    modifier: Modifier = Modifier,
    key: Any = message,
    durationMs: Int = NaaleduMotion.UNDO_WINDOW_MS,
) {
    val progress = remember(key) { Animatable(1f) }
    val currentOnTimeout by rememberUpdatedState(onTimeout)
    LaunchedEffect(key) {
        progress.snapTo(1f)
        progress.animateTo(0f, animationSpec = tween(durationMillis = durationMs, easing = LinearEasing))
        currentOnTimeout()
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        color = NaaleduColors.InkPrimary,
        contentColor = NaaleduColors.CardSurface,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(NaaleduIcons.Check, contentDescription = null, tint = NaaleduColors.PresentSurface, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(message, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                TextButton(
                    onClick = onUndo,
                    modifier = Modifier.defaultMinSize(minWidth = MinTouchTarget, minHeight = MinTouchTarget),
                    colors = ButtonDefaults.textButtonColors(contentColor = NaaleduColors.HalfSurface),
                ) {
                    Icon(NaaleduIcons.Undo, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(undoLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .graphicsLayer {
                        scaleX = progress.value
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .background(NaaleduColors.HalfSurface),
            )
        }
    }
}
