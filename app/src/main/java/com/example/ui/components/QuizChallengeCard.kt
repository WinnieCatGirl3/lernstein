package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Reorder
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.ViewModule
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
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
    var orderModeIsTyping by remember(question, attemptKey) { mutableStateOf(false) }
    var showWordBankInTypedMode by remember(question, attemptKey) { mutableStateOf(false) }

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
            // Header Row: Type badge + Hint Button. The mode switcher sits on its
            // own row below so the two chips can never squeeze the badge label
            // into an ellipsis.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.weight(1f, fill = false)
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
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (question.hint.isNotBlank() && question.type != QuizQuestionType.MULTIPLE_CHOICE && !isAnswered) {
                    TextButton(
                        onClick = { showHint = !showHint },
                        contentPadding = PaddingValues(horizontal = 8.dp),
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

            // Mode switcher for ORDER_TILES: Box-assembly vs Direct Typing
            if (question.type == QuizQuestionType.ORDER_TILES && !isAnswered) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = !orderModeIsTyping,
                        onClick = { orderModeIsTyping = false },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.ViewModule,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.quiz_mode_boxes), style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("${testTagPrefix}_mode_boxes")
                    )
                    FilterChip(
                        selected = orderModeIsTyping,
                        onClick = { orderModeIsTyping = true },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Keyboard,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.quiz_mode_typing), style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("${testTagPrefix}_mode_typing")
                    )
                }
            }

            // Question Prompt
            Text(
                text = "$questionNumber. ${question.prompt}",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            // Hint Callout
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
                    val totalSlots = question.orderedTokens.size

                    if (orderModeIsTyping) {
                        // Sentence Typing Mode
                        Text(
                            text = stringResource(R.string.quiz_type_sentence_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val submitSentenceTyped = {
                            if (!isAnswered && typedInput.isNotBlank()) {
                                onSubmitOutcome(isSentenceMatch(typedInput, question.orderedTokens, question.acceptedAnswers))
                            }
                        }
                        OutlinedTextField(
                            value = typedInput,
                            onValueChange = { if (!isAnswered) typedInput = it },
                            enabled = !isAnswered,
                            singleLine = false,
                            maxLines = 3,
                            shape = RoundedCornerShape(12.dp),
                            placeholder = { Text(stringResource(R.string.quiz_typed_placeholder)) },
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { submitSentenceTyped() }),
                            supportingText = {
                                val wordCount = typedInput.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.size
                                Text(stringResource(R.string.quiz_words_counted, wordCount, totalSlots))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("${testTagPrefix}_sentence_typing_input")
                        )
                        if (!isAnswered) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                Button(
                                    onClick = submitSentenceTyped,
                                    enabled = typedInput.isNotBlank(),
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .height(40.dp)
                                        .testTag("${testTagPrefix}_submit_sentence_typing_button")
                                ) {
                                    Text(stringResource(R.string.quiz_check_answer))
                                }
                            }
                        }
                    } else {
                        // Drag & Drop / Slot Boxes Mode
                        Surface(
                            shape = RoundedCornerShape(14.dp),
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
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Designate Slot Boxes (1 to totalSlots)
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    for (slotIdx in 0 until totalSlots) {
                                        val isFilled = slotIdx < selectedTiles.size
                                        if (isFilled) {
                                            val tile = selectedTiles[slotIdx]
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                                modifier = Modifier.testTag("${testTagPrefix}_slot_box_$slotIdx")
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Surface(
                                                            shape = RoundedCornerShape(4.dp),
                                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                                        ) {
                                                            Text(
                                                                text = "${slotIdx + 1}",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                        Text(
                                                            text = tile.text,
                                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                                        )
                                                    }

                                                    if (!isAnswered) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                        ) {
                                                            if (slotIdx > 0) {
                                                                IconButton(
                                                                    onClick = {
                                                                        val mutable = selectedTileIds.toMutableList()
                                                                        val temp = mutable[slotIdx]
                                                                        mutable[slotIdx] = mutable[slotIdx - 1]
                                                                        mutable[slotIdx - 1] = temp
                                                                        selectedTileIds = mutable
                                                                    },
                                                                    modifier = Modifier
                                                                        .size(32.dp)
                                                                        .minimumInteractiveComponentSize()
                                                                ) {
                                                                    Icon(
                                                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                                                        contentDescription = stringResource(R.string.quiz_slot_move_left),
                                                                        tint = MaterialTheme.colorScheme.primary,
                                                                        modifier = Modifier.size(16.dp)
                                                                    )
                                                                }
                                                            }
                                                            IconButton(
                                                                onClick = {
                                                                    selectedTileIds = selectedTileIds.filterNot { it == tile.id }
                                                                },
                                                                modifier = Modifier
                                                                    .size(32.dp)
                                                                    .minimumInteractiveComponentSize()
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.Close,
                                                                    contentDescription = stringResource(R.string.quiz_slot_remove),
                                                                    tint = MaterialTheme.colorScheme.error,
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                            }
                                                            if (slotIdx < selectedTiles.lastIndex) {
                                                                IconButton(
                                                                    onClick = {
                                                                        val mutable = selectedTileIds.toMutableList()
                                                                        val temp = mutable[slotIdx]
                                                                        mutable[slotIdx] = mutable[slotIdx + 1]
                                                                        mutable[slotIdx + 1] = temp
                                                                        selectedTileIds = mutable
                                                                    },
                                                                    modifier = Modifier
                                                                        .size(32.dp)
                                                                        .minimumInteractiveComponentSize()
                                                                ) {
                                                                    Icon(
                                                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                                                        contentDescription = stringResource(R.string.quiz_slot_move_right),
                                                                        tint = MaterialTheme.colorScheme.primary,
                                                                        modifier = Modifier.size(16.dp)
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            // Empty target slot box
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                                                modifier = Modifier.testTag("${testTagPrefix}_empty_slot_$slotIdx")
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.quiz_slot_empty, slotIdx + 1),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Live sentence preview
                                if (selectedTiles.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.quiz_sentence_preview,
                                                selectedTiles.joinToString(" ") { it.text }
                                            ),
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Available word bank tiles
                        if (!isAnswered) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = if (availableTiles.isNotEmpty()) {
                                        stringResource(R.string.quiz_available_boxes_title, availableTiles.size)
                                    } else {
                                        stringResource(R.string.quiz_all_boxes_placed)
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = if (availableTiles.isEmpty()) brickColors.masteredAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (availableTiles.isNotEmpty()) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        availableTiles.forEach { tile ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        if (selectedTileIds.size < totalSlots) {
                                                            selectedTileIds = selectedTileIds + tile.id
                                                        }
                                                    }
                                                    .testTag("${testTagPrefix}_tile_${tile.id}")
                                            ) {
                                                Text(
                                                    text = tile.text,
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Bottom Actions for Boxes mode
                        if (!isAnswered) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (selectedTileIds.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = {
                                            selectedTileIds = selectedTileIds.dropLast(1)
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Undo,
                                            contentDescription = stringResource(R.string.quiz_order_undo),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(stringResource(R.string.quiz_order_undo))
                                    }
                                    OutlinedButton(
                                        onClick = { selectedTileIds = emptyList() },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = stringResource(R.string.quiz_order_clear),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(stringResource(R.string.quiz_order_clear))
                                    }
                                }
                                Spacer(modifier = Modifier.weight(1f))
                                Button(
                                    onClick = {
                                        val assembled = selectedTiles.map { it.text }
                                        onSubmitOutcome(assembled == question.orderedTokens)
                                    },
                                    enabled = selectedTileIds.size == totalSlots,
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .height(40.dp)
                                        .testTag("${testTagPrefix}_submit_order_button")
                                ) {
                                    Text(stringResource(R.string.quiz_check_answer))
                                }
                            }
                        }
                    }
                }

                QuizQuestionType.TYPED_ANSWER -> {
                    val submitTyped = {
                        if (!isAnswered && typedInput.isNotBlank()) {
                            onSubmitOutcome(isSentenceMatch(typedInput, question.orderedTokens, question.acceptedAnswers))
                        }
                    }

                    // Word pool hint toggle for learners who need spelling help
                    if (!isAnswered && question.acceptedAnswers.isNotEmpty()) {
                        val wordTokens = remember(question) {
                            question.acceptedAnswers
                                .flatMap { it.split(Regex("\\s+")) }
                                .map { it.trim(',', '.', '!', '?', ';', ':', '¿', '¡') }
                                .filter { it.isNotBlank() }
                                .distinct()
                                .shuffled()
                        }
                        if (wordTokens.size >= 2) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.quiz_type_sentence_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(
                                    onClick = { showWordBankInTypedMode = !showWordBankInTypedMode },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text(
                                        text = stringResource(R.string.quiz_word_bank_toggle),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                            AnimatedVisibility(visible = showWordBankInTypedMode) {
                                FlowRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    wordTokens.forEach { token ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    typedInput = if (typedInput.isBlank()) token else "$typedInput $token"
                                                }
                                        ) {
                                            Text(
                                                text = token,
                                                style = MaterialTheme.typography.bodySmall,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = typedInput,
                        onValueChange = { if (!isAnswered) typedInput = it },
                        enabled = !isAnswered,
                        singleLine = false,
                        maxLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        placeholder = { Text(stringResource(R.string.quiz_typed_placeholder)) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done
                        ),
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
