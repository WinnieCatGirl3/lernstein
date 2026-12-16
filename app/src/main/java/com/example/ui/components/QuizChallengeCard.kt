package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Reorder
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.QuizQuestionType
import com.example.ui.theme.LocalBrickColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuizChallengeCard(
    questionNumber: Int,
    question: ShuffledQuizQuestion,
    attemptKey: Any,
    isAnswered: Boolean,
    isSolvedCorrectly: Boolean,
    selectedOption: Int?,
    onSelectMultipleChoice: (Int) -> Unit,
    onSubmitOutcome: (Boolean) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    val brickColors = LocalBrickColors.current
    var selectedTileIds by remember(question, attemptKey) { mutableStateOf<List<Int>>(emptyList()) }
    var typedInput by remember(question, attemptKey) { mutableStateOf("") }
    var showHint by remember(question, attemptKey) { mutableStateOf(false) }

    val typeBadgeLabel = when (question.type) {
        QuizQuestionType.MULTIPLE_CHOICE -> stringResource(R.string.quiz_type_multiple_choice)
        QuizQuestionType.ORDER_TILES -> stringResource(R.string.quiz_type_order_tiles)
        QuizQuestionType.TYPED_ANSWER -> stringResource(R.string.quiz_type_typed_answer)
    }
    val typeBadgeIcon = when (question.type) {
        QuizQuestionType.MULTIPLE_CHOICE -> Icons.Rounded.Checklist
        QuizQuestionType.ORDER_TILES -> Icons.Rounded.Reorder
        QuizQuestionType.TYPED_ANSWER -> Icons.Rounded.EditNote
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                !isAnswered -> MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
                isSolvedCorrectly -> brickColors.masteredBevel
                else -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
            }
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = typeBadgeIcon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = typeBadgeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                if (question.hint.isNotBlank() && question.type != QuizQuestionType.MULTIPLE_CHOICE && !isAnswered) {
                    TextButton(
                        onClick = { showHint = !showHint },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("${testTagPrefix}_hint_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lightbulb,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.quiz_show_hint),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            Text(
                text = "$questionNumber. ${question.prompt}",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            AnimatedVisibility(visible = showHint && question.hint.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = brickColors.inProgressFill,
                    border = BorderStroke(1.dp, brickColors.inProgressBevel.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = question.hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = brickColors.inProgressText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            when (question.type) {
                QuizQuestionType.MULTIPLE_CHOICE -> {
                    question.options.forEachIndexed { optIdx, optionText ->
                        val isCorrectOption = optIdx == question.correctIndex
                        val isChosen = optIdx == selectedOption
                        val showAsCorrect = isSolvedCorrectly && isCorrectOption
                        val showAsWrong = isAnswered && !isSolvedCorrectly && isChosen

                        val bgColor = when {
                            !isAnswered -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            showAsCorrect -> brickColors.masteredFill
                            showAsWrong -> MaterialTheme.colorScheme.errorContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                        }
                        val borderColor = when {
                            !isAnswered -> MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
                            showAsCorrect -> brickColors.masteredBevel
                            showAsWrong -> brickColors.notLearnedAccent
                            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = bgColor,
                            border = BorderStroke(1.dp, borderColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !isAnswered) { onSelectMultipleChoice(optIdx) }
                                .testTag("${testTagPrefix}_option_$optIdx")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = optionText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                if (showAsCorrect) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = stringResource(R.string.quiz_correct),
                                        tint = brickColors.masteredAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else if (showAsWrong) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.Cancel,
                                        contentDescription = stringResource(R.string.quiz_wrong_hidden),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                QuizQuestionType.ORDER_TILES -> {
                    val selectedTiles = selectedTileIds.mapNotNull { id ->
                        question.shuffledTiles.firstOrNull { it.id == id }
                    }
                    val availableTiles = question.shuffledTiles.filter { it.id !in selectedTileIds }

                    // Assembly Dropzone
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            isAnswered && isSolvedCorrectly -> brickColors.masteredFill.copy(alpha = 0.7f)
                            isAnswered && !isSolvedCorrectly -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                isAnswered && isSolvedCorrectly -> brickColors.masteredBevel
                                isAnswered && !isSolvedCorrectly -> MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${testTagPrefix}_order_zone")
                    ) {
                        if (selectedTiles.isEmpty()) {
                            Text(
                                text = stringResource(R.string.quiz_order_placeholder),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        } else {
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                selectedTiles.forEach { tile ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(enabled = !isAnswered) {
                                                selectedTileIds = selectedTileIds.filterNot { it == tile.id }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = tile.text,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            if (!isAnswered) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (!isAnswered && availableTiles.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableTiles.forEach { tile ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            selectedTileIds = selectedTileIds + tile.id
                                        }
                                        .testTag("${testTagPrefix}_tile_${tile.id}")
                                ) {
                                    Text(
                                        text = tile.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (!isAnswered) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (selectedTileIds.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { selectedTileIds = emptyList() },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = stringResource(R.string.quiz_order_clear),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.quiz_order_clear))
                                }
                            }
                            Button(
                                onClick = {
                                    val assembled = selectedTiles.map { it.text }
                                    onSubmitOutcome(assembled == question.orderedTokens)
                                },
                                enabled = selectedTileIds.size == question.orderedTokens.size,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("${testTagPrefix}_submit_order_button")
                            ) {
                                Text(stringResource(R.string.quiz_check_answer))
                            }
                        }
                    }
                }

                QuizQuestionType.TYPED_ANSWER -> {
                    val submitTyped = {
                        if (!isAnswered && typedInput.isNotBlank()) {
                            onSubmitOutcome(isTypedAnswerMatch(typedInput, question.acceptedAnswers))
                        }
                    }
                    OutlinedTextField(
                        value = typedInput,
                        onValueChange = { if (!isAnswered) typedInput = it },
                        enabled = !isAnswered,
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        placeholder = { Text(stringResource(R.string.quiz_typed_placeholder)) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitTyped() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${testTagPrefix}_text_input")
                    )

                    if (!isAnswered) {
                        Button(
                            onClick = submitTyped,
                            enabled = typedInput.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("${testTagPrefix}_submit_typed_button")
                        ) {
                            Text(stringResource(R.string.quiz_check_answer))
                        }
                    }
                }
            }

            AnimatedVisibility(visible = isAnswered) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isSolvedCorrectly) {
                            stringResource(R.string.quiz_correct)
                        } else {
                            stringResource(R.string.quiz_wrong_hidden)
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isSolvedCorrectly) brickColors.masteredAccent else MaterialTheme.colorScheme.error
                    )
                    if (isSolvedCorrectly && question.feedback.isNotBlank()) {
                        Text(
                            text = question.feedback,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
