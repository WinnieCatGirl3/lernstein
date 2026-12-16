package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Comment
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BrickStatus
import com.example.data.BrickType
import com.example.data.ClassRoomWithDetails
import com.example.data.ClassStudentEntity
import com.example.data.DeckWithBricks
import com.example.data.LearningBrickEntity
import com.example.data.TeacherBrickReview
import com.example.data.decodeStudentBrickStates
import com.example.data.resolveStudentBrickState
import com.example.ui.theme.LocalBrickColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentBrickMonitorSheet(
    classRoomDetails: ClassRoomWithDetails,
    student: ClassStudentEntity,
    classDecks: List<DeckWithBricks>,
    onReviewBrick: (deck: DeckWithBricks, brick: LearningBrickEntity, approve: Boolean, feedback: String?) -> Unit,
    onOpenOverallEvaluation: () -> Unit,
    onDismiss: () -> Unit
) {
    val brickColors = LocalBrickColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedDeckId by rememberSaveable(classRoomDetails.classRoom.id) { mutableStateOf<Long?>(null) }
    var feedbackDialogTarget by remember {
        mutableStateOf<Triple<DeckWithBricks, LearningBrickEntity, String>?>(null)
    }

    val brickStates = remember(student.brickStatesJson) {
        decodeStudentBrickStates(student.brickStatesJson)
    }

    val visibleDecks = remember(classDecks, selectedDeckId) {
        if (selectedDeckId == null) {
            classDecks
        } else {
            classDecks.filter { it.deck.id == selectedDeckId }
        }
    }

    val allBricks = remember(classDecks) { classDecks.flatMap { it.bricks } }
    val masteredCount = remember(classDecks, brickStates) {
        classDecks.sumOf { deckWithBricks ->
            val deckCloudId = deckWithBricks.deck.cloudId
            deckWithBricks.bricks.count { brick ->
                val key = brick.cloudKey.ifBlank { "b_${brick.orderIndex}_${brick.id}" }
                resolveStudentBrickState(brickStates, key, deckCloudId)?.status == BrickStatus.MASTERED
            }
        }
    }
    val progressFraction = if (allBricks.isEmpty()) {
        student.progressPercent / 100f
    } else {
        masteredCount.toFloat() / allBricks.size.toFloat()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding()
                .testTag("student_brick_monitor_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.student_monitor_title, student.name),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${classRoomDetails.classRoom.name} · ${student.progressPercent}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(
                    onClick = onOpenOverallEvaluation,
                    modifier = Modifier.testTag("monitor_open_overall_eval_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.student_monitor_overall_eval),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progressFraction.coerceIn(0f, 1f) },
                color = brickColors.masteredAccent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
            )

            Text(
                text = stringResource(R.string.student_monitor_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (classDecks.isEmpty()) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.student_monitor_no_decks),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                if (classDecks.size > 1) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedDeckId == null,
                                onClick = { selectedDeckId = null },
                                label = { Text(stringResource(R.string.student_monitor_filter_all, allBricks.size)) }
                            )
                        }
                        items(classDecks, key = { it.deck.id }) { deckItem ->
                            FilterChip(
                                selected = selectedDeckId == deckItem.deck.id,
                                onClick = { selectedDeckId = deckItem.deck.id },
                                label = {
                                    Text(
                                        text = deckItem.deck.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 460.dp)
                        .testTag("student_monitor_brick_list"),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    visibleDecks.forEach { deckItem ->
                        item(key = "header_${deckItem.deck.id}") {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "${deckItem.deck.subject} · ${deckItem.deck.title}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            }
                        }

                        items(
                            items = deckItem.bricks.sortedBy { it.orderIndex },
                            key = { "brick_${deckItem.deck.id}_${it.id}" }
                        ) { brick ->
                            val bKey = brick.cloudKey.ifBlank { "b_${brick.orderIndex}_${brick.id}" }
                            val studentState = com.example.data.resolveStudentBrickState(
                                states = brickStates,
                                brickKey = bKey,
                                deckCloudId = deckItem.deck.cloudId
                            )
                            val effectiveStatus = studentState?.status ?: BrickStatus.NOT_LEARNED
                            val review = studentState?.teacherReview ?: TeacherBrickReview.NONE
                            val feedback = studentState?.teacherFeedback

                            MonitorStudentBrickCard(
                                brick = brick,
                                studentStatus = effectiveStatus,
                                teacherReview = review,
                                teacherFeedback = feedback,
                                onConfirm = {
                                    onReviewBrick(deckItem, brick, true, null)
                                },
                                onRevoke = {
                                    onReviewBrick(deckItem, brick, false, feedback)
                                },
                                onOpenFeedbackDialog = {
                                    feedbackDialogTarget = Triple(deckItem, brick, feedback.orEmpty())
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    feedbackDialogTarget?.let { (targetDeck, targetBrick, initialNote) ->
        var noteText by rememberSaveable(targetBrick.id) { mutableStateOf(initialNote) }
        AlertDialog(
            onDismissRequest = { feedbackDialogTarget = null },
            title = { Text(targetBrick.title) },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text(stringResource(R.string.student_monitor_feedback_label)) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        feedbackDialogTarget = null
                        onReviewBrick(targetDeck, targetBrick, false, noteText.trim().ifBlank { null })
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.brick_review_revoke_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { feedbackDialogTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun MonitorStudentBrickCard(
    brick: LearningBrickEntity,
    studentStatus: BrickStatus,
    teacherReview: TeacherBrickReview,
    teacherFeedback: String?,
    onConfirm: () -> Unit,
    onRevoke: () -> Unit,
    onOpenFeedbackDialog: () -> Unit
) {
    val brickColors = LocalBrickColors.current
    val fillColor = when (studentStatus) {
        BrickStatus.NOT_LEARNED -> brickColors.notLearnedFill
        BrickStatus.IN_PROGRESS -> brickColors.inProgressFill
        BrickStatus.MASTERED -> brickColors.masteredFill
    }
    val bevelColor = when (studentStatus) {
        BrickStatus.NOT_LEARNED -> brickColors.notLearnedBevel
        BrickStatus.IN_PROGRESS -> brickColors.inProgressBevel
        BrickStatus.MASTERED -> brickColors.masteredBevel
    }
    val accentColor = when (studentStatus) {
        BrickStatus.NOT_LEARNED -> brickColors.notLearnedAccent
        BrickStatus.IN_PROGRESS -> brickColors.inProgressAccent
        BrickStatus.MASTERED -> brickColors.masteredAccent
    }
    val textColor = when (studentStatus) {
        BrickStatus.NOT_LEARNED -> brickColors.notLearnedText
        BrickStatus.IN_PROGRESS -> brickColors.inProgressText
        BrickStatus.MASTERED -> brickColors.masteredText
    }
    val statusIcon = when (studentStatus) {
        BrickStatus.NOT_LEARNED -> Icons.Rounded.RadioButtonUnchecked
        BrickStatus.IN_PROGRESS -> Icons.Rounded.Construction
        BrickStatus.MASTERED -> Icons.Rounded.CheckCircle
    }
    val statusLabel = when (studentStatus) {
        BrickStatus.NOT_LEARNED -> stringResource(R.string.status_not_learned)
        BrickStatus.IN_PROGRESS -> stringResource(R.string.status_in_progress)
        BrickStatus.MASTERED -> stringResource(R.string.status_mastered)
    }

    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp)
            .testTag("monitor_brick_card_${brick.id}")
            .drawBehind {
                drawRoundRect(
                    color = bevelColor,
                    topLeft = Offset(0f, 4.dp.toPx()),
                    size = Size(size.width, size.height),
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                )
            }
            .clip(shape)
            .background(fillColor)
            .border(width = 1.dp, color = bevelColor, shape = shape)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = accentColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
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
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "#${brick.orderIndex} · $statusLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                            maxLines = 1
                        )
                    }
                }

                if (brick.brickType == BrickType.WORKSHEET) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.9f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Assignment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = stringResource(R.string.brick_badge_worksheet),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }

            if (teacherReview != TeacherBrickReview.NONE) {
                val isConfirmed = teacherReview == TeacherBrickReview.CONFIRMED
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isConfirmed) {
                        brickColors.masteredAccent.copy(alpha = 0.18f)
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isConfirmed) Icons.Rounded.Verified else Icons.Rounded.Cancel,
                            contentDescription = null,
                            tint = if (isConfirmed) brickColors.masteredAccent else MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(
                                if (isConfirmed) R.string.brick_review_confirmed else R.string.brick_review_rejected
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isConfirmed) brickColors.masteredAccent else MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Text(
                text = brick.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = textColor
            )

            Text(
                text = brick.learningGoal,
                style = MaterialTheme.typography.bodySmall,
                color = textColor.copy(alpha = 0.85f)
            )

            if (!teacherFeedback.isNullOrBlank()) {
                Text(
                    text = teacherFeedback,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (teacherReview == TeacherBrickReview.CONFIRMED) {
                            brickColors.masteredAccent.copy(alpha = 0.78f)
                        } else {
                            brickColors.masteredAccent
                        },
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("monitor_confirm_brick_${brick.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.brick_review_confirm_btn),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onRevoke,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("monitor_revoke_brick_${brick.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.brick_review_revoke_btn),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onOpenFeedbackDialog,
                    modifier = Modifier.testTag("monitor_feedback_brick_${brick.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Comment,
                        contentDescription = stringResource(R.string.student_monitor_feedback_label),
                        tint = textColor.copy(alpha = 0.75f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
