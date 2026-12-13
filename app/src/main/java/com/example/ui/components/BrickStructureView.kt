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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
                    .clip(RoundedCornerShape(22.dp))
                    .background(brickColors.mortarBackground.copy(alpha = 0.55f))
                    .testTag("brick_wall_list"),
                contentPadding = PaddingValues(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 76.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(
                    items = rows,
                    key = { index, row -> "row_${index}_${row.first().id}" }
                ) { rowIdx, row ->
                    val staggerFraction = if (row.size == 1) 0f else if (rowIdx % 2 == 1) 0.04f else 0f
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = if (staggerFraction > 0f) 10.dp else 0.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                                    onHelpClick = { onHelpClick(brick) }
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
                    .clip(RoundedCornerShape(22.dp))
                    .background(brickColors.mortarBackground.copy(alpha = 0.45f))
                    .testTag("brick_tower_list"),
                contentPadding = PaddingValues(start = 14.dp, top = 14.dp, end = 14.dp, bottom = 76.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                itemsIndexed(
                    items = bottomUpBricks,
                    key = { _, item -> "tower_${item.id}" }
                ) { idx, brick ->
                    val widthFraction = (0.74f + 0.26f * (idx.toFloat() / total.toFloat()))
                        .coerceIn(0.74f, 1f)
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
                            onHelpClick = { onHelpClick(brick) }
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
                contentPadding = PaddingValues(top = 8.dp, bottom = 76.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(
                    items = ordered,
                    key = { _, item -> "path_${item.id}" }
                ) { idx, brick ->
                    val isLast = idx == ordered.lastIndex
                    val connectorColor = if (brick.status == BrickStatus.MASTERED) {
                        brickColors.masteredBevel
                    } else {
                        MaterialTheme.colorScheme.outline
                    }
                    AnimatedBrickEntry(index = idx) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            // Step number & vertical path connector
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(40.dp)
                                    .padding(top = 10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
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
                                        style = MaterialTheme.typography.labelMedium,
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
                                            .width(4.dp)
                                            .height(78.dp)
                                    ) {
                                        drawLine(
                                            color = connectorColor,
                                            start = Offset(size.width / 2f, 4.dp.toPx()),
                                            end = Offset(size.width / 2f, size.height - 4.dp.toPx()),
                                            strokeWidth = 3.dp.toPx(),
                                            pathEffect = if (brick.status == BrickStatus.MASTERED) {
                                                null
                                            } else {
                                                PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                                            }
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            LearningBrickCard(
                                brick = brick,
                                isSelected = brick.id == selectedBrickId,
                                compact = false,
                                onClick = { onBrickClick(brick) },
                                onStatusCycle = { onStatusCycle(brick) },
                                onHelpClick = { onHelpClick(brick) },
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(bottom = 10.dp)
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
        enter = fadeIn(animationSpec = tween(durationMillis = 220, delayMillis = (index * 35).coerceAtMost(260))) +
            slideInVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                initialOffsetY = { it / 3 }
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
        targetValue = if (brick.status == BrickStatus.MASTERED) 1.015f else 1f,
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
            .testTag("brick_card_${brick.id}")
            .drawBehind {
                // Tactile 3D stone bevel underneath the brick
                drawRoundRect(
                    color = bevelColor,
                    topLeft = Offset(0f, 4.dp.toPx()),
                    size = Size(size.width, size.height),
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                )
            }
            .clip(shape)
            .background(fillColor)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else bevelColor,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Tactile status pill — tapping cycles status immediately
                Surface(
                    shape = RoundedCornerShape(50),
                    color = accentColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onStatusCycle)
                        .testTag("brick_status_toggle_${brick.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = statusLabel,
                            tint = accentColor,
                            modifier = Modifier.size(15.dp)
                        )
                        if (!compact) {
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Quick "Hilf mir" button
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onHelpClick)
                        .testTag("brick_help_button_${brick.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = stringResource(R.string.action_help_me),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        if (!compact) {
                            Text(
                                text = stringResource(R.string.action_help_me),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (brick.teacherReview != TeacherBrickReview.NONE) {
                val isConfirmed = brick.teacherReview == TeacherBrickReview.CONFIRMED
                val badgeBg = if (isConfirmed) {
                    brickColors.masteredAccent.copy(alpha = 0.16f)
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
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isConfirmed) Icons.Rounded.Verified else Icons.Rounded.Cancel,
                            contentDescription = null,
                            tint = badgeFg,
                            modifier = Modifier.size(12.dp)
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

            if (brick.brickType == BrickType.WORKSHEET) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.9f),
                    modifier = Modifier.testTag("brick_worksheet_badge_${brick.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Assignment,
                            contentDescription = stringResource(R.string.brick_badge_worksheet),
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = stringResource(R.string.brick_badge_worksheet),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1
                        )
                    }
                }
            }

            Text(
                text = brick.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = textColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = brick.learningGoal,
                style = MaterialTheme.typography.bodySmall,
                color = textColor.copy(alpha = 0.84f),
                maxLines = if (compact) 2 else 3,
                overflow = TextOverflow.Ellipsis
            )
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
