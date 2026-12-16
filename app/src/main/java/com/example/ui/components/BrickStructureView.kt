package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BrickLayoutMode
import com.example.data.BrickStatus
import com.example.data.BrickType
import com.example.data.LearningBrickEntity
import com.example.data.TeacherBrickReview
import com.example.ui.theme.LocalBrickColors

@Composable
fun BrickStructureView(
    bricks: List<LearningBrickEntity>,
    layoutMode: BrickLayoutMode,
    selectedBrickId: Long?,
    onBrickClick: (LearningBrickEntity) -> Unit,
    onStatusCycle: (LearningBrickEntity) -> Unit,
    onHelpClick: (LearningBrickEntity) -> Unit,
    onSpeakClick: ((LearningBrickEntity) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val brickColors = LocalBrickColors.current

    when (layoutMode) {
        BrickLayoutMode.WALL -> {
            // Masonry wall grows from foundation (bottom) to crown (top)
            val rows = remember(bricks) { buildMasonryRows(bricks).reversed() }
            LazyColumn(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(brickColors.mortarBackground.copy(alpha = 0.28f))
                    .testTag("brick_wall_list"),
                contentPadding = PaddingValues(start = 10.dp, top = 10.dp, end = 10.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(
                    items = rows,
                    key = { index, row -> "row_${index}_${row.first().id}" }
                ) { rowIdx, row ->
                    val staggerFraction = if (row.size == 1) 0f else if (rowIdx % 2 == 1) 0.04f else 0f
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = if (staggerFraction > 0f) 8.dp else 0.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEachIndexed { colIdx, brick ->
                            val weight = if (row.size == 2 && rowIdx % 2 == 1) {
                                if (colIdx == 0) 0.85f else 1.15f
                            } else {
                                1f
                            }
                            AnimatedBrickEntry(
                                index = rowIdx * 2 + colIdx,
                                modifier = Modifier.weight(weight)
                            ) {
                                LearningBrickCard(
                                    brick = brick,
                                    isSelected = brick.id == selectedBrickId,
                                    compact = row.size > 1,
                                    onClick = { onBrickClick(brick) },
                                    onStatusCycle = { onStatusCycle(brick) },
                                    onHelpClick = { onHelpClick(brick) },
                                    onSpeakClick = onSpeakClick?.let { cb -> { cb(brick) } }
                                )
                            }
                        }
                    }
                }
            }
        }

        BrickLayoutMode.TOWER -> {
            // Tower stacks from bottom foundation (wide) to top capstone (narrower)
            val bottomUpBricks = remember(bricks) { bricks.sortedByDescending { it.orderIndex } }
            val total = bottomUpBricks.size.coerceAtLeast(1)
            LazyColumn(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(brickColors.mortarBackground.copy(alpha = 0.22f))
                    .testTag("brick_tower_list"),
                contentPadding = PaddingValues(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                itemsIndexed(
                    items = bottomUpBricks,
                    key = { _, item -> "tower_${item.id}" }
                ) { idx, brick ->
                    val widthFraction = (0.76f + 0.24f * (idx.toFloat() / total.toFloat()))
                        .coerceIn(0.76f, 1f)
                    AnimatedBrickEntry(
                        index = idx,
                        modifier = Modifier.fillMaxWidth(widthFraction)
                    ) {
                        LearningBrickCard(
                            brick = brick,
                            isSelected = brick.id == selectedBrickId,
                            compact = false,
                            onClick = { onBrickClick(brick) },
                            onStatusCycle = { onStatusCycle(brick) },
                            onHelpClick = { onHelpClick(brick) },
                            onSpeakClick = onSpeakClick?.let { cb -> { cb(brick) } }
                        )
                    }
                }
            }
        }

        BrickLayoutMode.PATH -> {
            // Sequential learning path from step 1 to N
            val ordered = remember(bricks) { bricks.sortedBy { it.orderIndex } }
            LazyColumn(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("brick_path_list"),
                contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                itemsIndexed(
                    items = ordered,
                    key = { _, item -> "path_${item.id}" }
                ) { idx, brick ->
                    val isLast = idx == ordered.lastIndex
                    val connectorColor = if (brick.status == BrickStatus.MASTERED) {
                        brickColors.masteredBevel
                    } else {
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    }
                    AnimatedBrickEntry(index = idx) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            verticalAlignment = Alignment.Top
                        ) {
                            // Step number & vertical path connector
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(34.dp)
                                    .fillMaxHeight()
                                    .padding(top = 12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when (brick.status) {
                                                BrickStatus.MASTERED -> brickColors.masteredAccent
                                                BrickStatus.IN_PROGRESS -> brickColors.inProgressAccent
                                                BrickStatus.NOT_LEARNED -> MaterialTheme.colorScheme.surfaceVariant
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${brick.orderIndex}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (brick.status == BrickStatus.NOT_LEARNED) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            Color.White
                                        }
                                    )
                                }
                                if (!isLast) {
                                    Canvas(
                                        modifier = Modifier
                                            .width(2.dp)
                                            .weight(1f)
                                    ) {
                                        drawLine(
                                            color = connectorColor,
                                            start = Offset(size.width / 2f, 4.dp.toPx()),
                                            end = Offset(size.width / 2f, (size.height - 4.dp.toPx()).coerceAtLeast(4.dp.toPx())),
                                            strokeWidth = 2.dp.toPx(),
                                            pathEffect = if (brick.status == BrickStatus.MASTERED) {
                                                null
                                            } else {
                                                PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                                            }
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            LearningBrickCard(
                                brick = brick,
                                isSelected = brick.id == selectedBrickId,
                                compact = false,
                                onClick = { onBrickClick(brick) },
                                onStatusCycle = { onStatusCycle(brick) },
                                onHelpClick = { onHelpClick(brick) },
                                onSpeakClick = onSpeakClick?.let { cb -> { cb(brick) } },
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(bottom = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimatedBrickEntry(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        visible = true
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(animationSpec = tween(durationMillis = 220, delayMillis = (index * 30).coerceAtMost(240))) +
            slideInVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                initialOffsetY = { it / 4 }
            )
    ) {
        content()
    }
}

@Composable
fun LearningBrickCard(
    brick: LearningBrickEntity,
    isSelected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    onStatusCycle: () -> Unit,
    onHelpClick: () -> Unit,
    onSpeakClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val brickColors = LocalBrickColors.current

    val targetFill = when (brick.status) {
        BrickStatus.NOT_LEARNED -> brickColors.notLearnedFill
        BrickStatus.IN_PROGRESS -> brickColors.inProgressFill
        BrickStatus.MASTERED -> brickColors.masteredFill
    }
    val targetBevel = when (brick.status) {
        BrickStatus.NOT_LEARNED -> brickColors.notLearnedBevel
        BrickStatus.IN_PROGRESS -> brickColors.inProgressBevel
        BrickStatus.MASTERED -> brickColors.masteredBevel
    }
    val targetAccent = when (brick.status) {
        BrickStatus.NOT_LEARNED -> brickColors.notLearnedAccent
        BrickStatus.IN_PROGRESS -> brickColors.inProgressAccent
        BrickStatus.MASTERED -> brickColors.masteredAccent
    }
    val targetText = when (brick.status) {
        BrickStatus.NOT_LEARNED -> brickColors.notLearnedText
        BrickStatus.IN_PROGRESS -> brickColors.inProgressText
        BrickStatus.MASTERED -> brickColors.masteredText
    }

    val fillColor by animateColorAsState(targetFill, tween(280), label = "brickFill")
    val bevelColor by animateColorAsState(targetBevel, tween(280), label = "brickBevel")
    val accentColor by animateColorAsState(targetAccent, tween(280), label = "brickAccent")
    val textColor by animateColorAsState(targetText, tween(280), label = "brickText")

    val scale by animateFloatAsState(
        targetValue = if (brick.status == BrickStatus.MASTERED) 1.01f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "brickScale"
    )

    val statusIcon = when (brick.status) {
        BrickStatus.NOT_LEARNED -> Icons.Rounded.RadioButtonUnchecked
        BrickStatus.IN_PROGRESS -> Icons.Rounded.Construction
        BrickStatus.MASTERED -> Icons.Rounded.CheckCircle
    }
    val statusLabel = when (brick.status) {
        BrickStatus.NOT_LEARNED -> stringResource(R.string.status_not_learned)
        BrickStatus.IN_PROGRESS -> stringResource(R.string.status_in_progress)
        BrickStatus.MASTERED -> stringResource(R.string.status_mastered)
    }

    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .scale(scale)
            .padding(bottom = 2.dp)
            .testTag("brick_card_${brick.id}")
            .drawBehind {
                // Subtle tactile brick lip underneath
                drawRoundRect(
                    color = bevelColor.copy(alpha = 0.6f),
                    topLeft = Offset(0f, 2.dp.toPx()),
                    size = Size(size.width, size.height),
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                )
            }
            .clip(shape)
            .background(fillColor)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else bevelColor.copy(alpha = 0.5f),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onStatusCycle,
                    modifier = Modifier.testTag("brick_status_toggle_${brick.id}")
                ) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = statusLabel,
                        tint = accentColor,
                        modifier = Modifier.size(19.dp)
                    )
                }

                if (!compact) {
                    Text(
                        text = brick.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = textColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                if (brick.isLanguageBrick && onSpeakClick != null) {
                    IconButton(
                        onClick = onSpeakClick,
                        modifier = Modifier.testTag("brick_speak_button_${brick.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VolumeUp,
                            contentDescription = stringResource(R.string.language_speak_phrase),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onHelpClick,
                    modifier = Modifier.testTag("brick_help_button_${brick.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = stringResource(R.string.action_help_me),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.padding(
                    start = if (compact) 8.dp else 12.dp,
                    end = if (compact) 8.dp else 12.dp
                ),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (compact) {
                    Text(
                        text = brick.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = textColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (brick.isLanguageBrick) {
                    val pronunciationText = brick.pronunciation?.takeIf { it.isNotBlank() }
                    if (pronunciationText != null && !compact) {
                        Text(
                            text = pronunciationText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = brick.nativeTranslation?.takeIf { it.isNotBlank() } ?: brick.learningGoal,
                        style = MaterialTheme.typography.bodySmall,
                        color = textColor.copy(alpha = 0.8f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = brick.learningGoal,
                        style = MaterialTheme.typography.bodySmall,
                        color = textColor.copy(alpha = 0.78f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (brick.teacherReview != TeacherBrickReview.NONE || brick.brickType == BrickType.WORKSHEET) {
                    Row(
                        modifier = Modifier.padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (brick.brickType == BrickType.WORKSHEET) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier.testTag("brick_worksheet_badge_${brick.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Assignment,
                                        contentDescription = stringResource(R.string.brick_badge_worksheet),
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.brick_badge_worksheet),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (brick.teacherReview != TeacherBrickReview.NONE) {
                            val isConfirmed = brick.teacherReview == TeacherBrickReview.CONFIRMED
                            val badgeBg = if (isConfirmed) {
                                brickColors.masteredAccent.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.errorContainer
                            }
                            val badgeFg = if (isConfirmed) {
                                brickColors.masteredAccent
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = badgeBg,
                                modifier = Modifier.testTag("brick_teacher_review_badge_${brick.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isConfirmed) Icons.Rounded.Verified else Icons.Rounded.Cancel,
                                        contentDescription = null,
                                        tint = badgeFg,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = stringResource(
                                            if (isConfirmed) R.string.brick_review_confirmed else R.string.brick_review_rejected
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = badgeFg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

private fun buildMasonryRows(bricks: List<LearningBrickEntity>): List<List<LearningBrickEntity>> {
    val ordered = bricks.sortedBy { it.orderIndex }
    val rows = mutableListOf<List<LearningBrickEntity>>()
    var idx = 0
    var rowCounter = 0
    while (idx < ordered.size) {
        val wantSingle = rowCounter % 3 == 2 || idx == ordered.lastIndex
        if (wantSingle) {
            rows.add(listOf(ordered[idx]))
            idx += 1
        } else {
            rows.add(listOf(ordered[idx], ordered[idx + 1]))
            idx += 2
        }
        rowCounter += 1
    }
    return rows
}
