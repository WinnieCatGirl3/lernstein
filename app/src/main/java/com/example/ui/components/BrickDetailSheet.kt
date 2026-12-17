package com.example.ui.components

import android.speech.tts.TextToSpeech
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.util.Locale
import com.example.R
import com.example.ai.BrickHelpContent
import com.example.ai.BrickQuizSet
import com.example.data.BrickStatus
import com.example.data.BrickType
import com.example.data.CefrLevels
import com.example.data.ClassRoomWithDetails
import com.example.data.LearningBrickEntity
import com.example.data.TeacherBrickReview
import com.example.data.decodeStudentBrickStates
import com.example.data.resolveStudentBrickState
import com.example.ui.HelpUiState
import com.example.ui.QuizUiState
import com.example.ui.courseStepLabel
import com.example.ui.theme.LocalBrickColors
import com.example.util.LocaleHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrickDetailContent(
    brick: LearningBrickEntity,
    helpState: HelpUiState,
    quizState: QuizUiState,
    onStatusSelected: (BrickStatus) -> Unit,
    onRequestHelp: (forceRefresh: Boolean) -> Unit,
    onRetryQuiz: () -> Unit,
    onClose: () -> Unit,
    showCloseButton: Boolean,
    isTeacherMode: Boolean = false,
    classRooms: List<ClassRoomWithDetails> = emptyList(),
    deckCloudId: String = "",
    deckClassRoomId: Long? = null,
    appLanguage: String = "de",
    targetLanguage: String = "",
    languageLevel: String = "",
    onEditBrickClick: (() -> Unit)? = null,
    onMarkMasteredFromQuiz: () -> Unit = { onStatusSelected(BrickStatus.MASTERED) },
    modifier: Modifier = Modifier
) {
    val brickColors = LocalBrickColors.current
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var isSpeaking by remember { mutableStateOf(false) }
    val appTtsLocale = remember(appLanguage) { LocaleHelper.ttsLocaleFor(appLanguage) }
    val targetTtsLocale = remember(targetLanguage, appTtsLocale) {
        if (targetLanguage.isNotBlank()) LocaleHelper.ttsLocaleFor(targetLanguage) else appTtsLocale
    }

    DisposableEffect(context) {
        var localTts: TextToSpeech? = null
        localTts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                localTts?.language = appTtsLocale
                tts = localTts
            }
        }
        onDispose {
            localTts?.stop()
            localTts?.shutdown()
        }
    }

    fun speakText(textToRead: String, locale: Locale) {
        val engine = tts ?: return
        engine.stop()
        engine.language = locale
        engine.speak(textToRead, TextToSpeech.QUEUE_FLUSH, null, "brick_tts_${brick.id}")
        isSpeaking = true
    }

    fun toggleSpeak(textToRead: String, locale: Locale = appTtsLocale) {
        val engine = tts ?: return
        if (isSpeaking) {
            engine.stop()
            isSpeaking = false
        } else {
            speakText(textToRead, locale)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "#${brick.orderIndex}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        val diffLabel = when (brick.difficulty) {
                            1 -> stringResource(R.string.difficulty_foundation)
                            2 -> stringResource(R.string.difficulty_intermediate)
                            else -> stringResource(R.string.difficulty_advanced)
                        }
                        Text(
                            text = diffLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (brick.brickType == BrickType.WORKSHEET) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.testTag("detail_worksheet_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Assignment,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.brick_badge_worksheet),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }

                Text(
                    text = brick.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = brick.learningGoal,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val taskContext = brick.taskContext
                if (!taskContext.isNullOrBlank()) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)
                        ),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.24f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .testTag("brick_task_context_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.brick_task_context_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = taskContext,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        if (brick.isLanguageBrick) {
                            val phraseSpeech = listOfNotNull(
                                brick.targetPhrase?.takeIf { it.isNotBlank() },
                                brick.exampleSentence?.takeIf { it.isNotBlank() }
                            ).joinToString(". ")
                            toggleSpeak(phraseSpeech, targetTtsLocale)
                        } else {
                            val toSpeak = buildString {
                                append(brick.title)
                                append(". ")
                                append(brick.learningGoal)
                                if (!brick.taskContext.isNullOrBlank()) {
                                    append(". ")
                                    append(brick.taskContext)
                                }
                            }
                            toggleSpeak(toSpeak, appTtsLocale)
                        }
                    },
                    modifier = Modifier.testTag("speak_brick_button")
                ) {
                    Icon(
                        imageVector = if (isSpeaking) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                        contentDescription = stringResource(if (isSpeaking) R.string.action_stop_speak else R.string.action_speak),
                        tint = if (isSpeaking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isTeacherMode && onEditBrickClick != null) {
                    IconButton(
                        onClick = onEditBrickClick,
                        modifier = Modifier.testTag("edit_brick_detail_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.teacher_edit_brick)
                        )
                    }
                }
                if (showCloseButton) {
                    IconButton(
                        onClick = {
                            tts?.stop()
                            onClose()
                        },
                        modifier = Modifier.testTag("close_brick_detail_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_close)
                        )
                    }
                }
            }
        }

        if (brick.isLanguageBrick) {
            LanguageFocusCard(
                brick = brick,
                targetLanguage = targetLanguage,
                languageLevel = languageLevel,
                onSpeakTarget = { phrase -> speakText(phrase, targetTtsLocale) }
            )
        }

        if (brick.teacherReview != TeacherBrickReview.NONE) {
            val isConfirmed = brick.teacherReview == TeacherBrickReview.CONFIRMED
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isConfirmed) brickColors.masteredFill else MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(
                    1.dp,
                    if (isConfirmed) brickColors.masteredBevel else MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("detail_teacher_review_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (isConfirmed) Icons.Rounded.Verified else Icons.Rounded.Cancel,
                        contentDescription = null,
                        tint = if (isConfirmed) brickColors.masteredAccent else MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(
                                if (isConfirmed) R.string.brick_review_confirmed else R.string.brick_review_rejected
                            ),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (isConfirmed) brickColors.masteredAccent else MaterialTheme.colorScheme.onErrorContainer
                        )
                        val feedback = brick.teacherFeedback
                        if (!feedback.isNullOrBlank()) {
                            Text(
                                text = feedback,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isConfirmed) brickColors.masteredText else MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }

        if (isTeacherMode) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            TeacherBrickStudentStatusList(
                brick = brick,
                classRooms = classRooms,
                deckCloudId = deckCloudId,
                deckClassRoomId = deckClassRoomId
            )
        } else {
            // 3-Way Mastery Status Selector (Students cannot manually select MASTERED without passing the quiz)
            val isManualMasteryLocked = !isTeacherMode && brick.status != BrickStatus.MASTERED
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusChoiceChip(
                    label = stringResource(R.string.status_not_learned),
                    selected = brick.status == BrickStatus.NOT_LEARNED,
                    accentColor = brickColors.notLearnedAccent,
                    containerColor = brickColors.notLearnedFill,
                    icon = Icons.Rounded.RadioButtonUnchecked,
                    onClick = { onStatusSelected(BrickStatus.NOT_LEARNED) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("status_chip_not_learned")
                )
                StatusChoiceChip(
                    label = stringResource(R.string.status_in_progress),
                    selected = brick.status == BrickStatus.IN_PROGRESS,
                    accentColor = brickColors.inProgressAccent,
                    containerColor = brickColors.inProgressFill,
                    icon = Icons.Rounded.Construction,
                    onClick = { onStatusSelected(BrickStatus.IN_PROGRESS) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("status_chip_in_progress")
                )
                StatusChoiceChip(
                    label = stringResource(R.string.status_mastered),
                    selected = brick.status == BrickStatus.MASTERED,
                    accentColor = brickColors.masteredAccent,
                    containerColor = brickColors.masteredFill,
                    icon = if (isManualMasteryLocked) Icons.Rounded.Lock else Icons.Rounded.CheckCircle,
                    locked = isManualMasteryLocked,
                    onClick = {
                        if (!isManualMasteryLocked) {
                            onStatusSelected(BrickStatus.MASTERED)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("status_chip_mastered")
                )
            }
            if (isManualMasteryLocked) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("student_mastery_locked_hint"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.student_mastery_requires_quiz),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            // 1. "Hilf mir dabei" — dedicated explanation & mnemonic help (no quiz mixed in)
            when (helpState) {
                HelpUiState.Idle -> {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.help_prompt_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Button(
                                onClick = { onRequestHelp(false) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("generate_study_aid_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.action_help_me))
                            }
                        }
                    }
                }

                HelpUiState.Loading -> {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 3.dp
                            )
                            Text(
                                text = stringResource(R.string.help_loading),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                is HelpUiState.Error -> {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = helpState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            OutlinedButton(
                                onClick = { onRequestHelp(true) },
                                modifier = Modifier.testTag("retry_study_aid_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_retry))
                            }
                        }
                    }
                }

                is HelpUiState.Ready -> {
                    BrickHelpSection(
                        help = helpState.help,
                        onRegenerate = { onRequestHelp(true) }
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            // 2. Interactive Quiz — automatically loaded / pre-generated for every brick
            when (quizState) {
                QuizUiState.Idle,
                QuizUiState.Loading -> {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quiz_loading_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 3.dp
                            )
                            Text(
                                text = stringResource(R.string.quiz_loading),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                is QuizUiState.Error -> {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = quizState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            OutlinedButton(
                                onClick = onRetryQuiz,
                                modifier = Modifier.testTag("retry_quiz_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.quiz_retry))
                            }
                        }
                    }
                }

                is QuizUiState.Ready -> {
                    BrickQuizSection(
                        brickId = brick.id,
                        quiz = quizState.quiz,
                        isMastered = brick.status == BrickStatus.MASTERED,
                        onMarkMastered = onMarkMasteredFromQuiz,
                        onRegenerateQuiz = onRetryQuiz
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun StatusChoiceChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    containerColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    locked: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) containerColor else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outline.copy(alpha = if (locked) 0.16f else 0.25f)
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .alpha(if (locked) 0.58f else 1f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = !locked, onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
    }
}

@Composable
private fun BrickHelpSection(
    help: BrickHelpContent,
    onRegenerate: () -> Unit
) {
    val brickColors = LocalBrickColors.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Explanation Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.School,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.help_section_explanation),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = help.explanation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // 2. Concrete Example Card
        if (help.concreteExample.isNotBlank()) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.24f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("help_concrete_example_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MenuBook,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.help_section_example),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Text(
                        text = help.concreteExample,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // 3. Common Mistake / Pitfall Card
        if (help.commonMistake.isNotBlank()) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("help_common_mistake_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.help_section_pitfall),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    Text(
                        text = help.commonMistake,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // 4. Mnemonic ("Eselsbrücke") Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = brickColors.inProgressFill),
            border = BorderStroke(1.dp, brickColors.inProgressBevel.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lightbulb,
                        contentDescription = null,
                        tint = brickColors.inProgressAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.help_section_mnemonic),
                        style = MaterialTheme.typography.titleMedium,
                        color = brickColors.inProgressText
                    )
                }
                Text(
                    text = help.mnemonic,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = brickColors.inProgressText
                )
            }
        }

        FilledTonalButton(
            onClick = onRegenerate,
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("regenerate_study_aid_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.action_regenerate_help))
        }
    }
}

@Composable
private fun BrickQuizSection(
    brickId: Long,
    quiz: BrickQuizSet,
    isMastered: Boolean,
    onMarkMastered: () -> Unit,
    onRegenerateQuiz: () -> Unit
) {
    val brickColors = LocalBrickColors.current
    var attemptSeed by remember(brickId, quiz) { mutableIntStateOf(0) }
    val shuffledQuestions = remember(brickId, quiz, attemptSeed) {
        quiz.questions.map { it.shuffled() }
    }
    val selectedOptions = remember(brickId, quiz, attemptSeed) { mutableStateMapOf<Int, Int>() }
    val questionResults = remember(brickId, quiz, attemptSeed) { mutableStateMapOf<Int, Boolean>() }

    val answeredCount = questionResults.size
    val allAnswered = shuffledQuestions.isNotEmpty() && answeredCount == shuffledQuestions.size
    val correctCount = questionResults.values.count { it }
    val allCorrect = allAnswered && correctCount == shuffledQuestions.size
    val progress = if (shuffledQuestions.isEmpty()) 0f else answeredCount.toFloat() / shuffledQuestions.size.toFloat()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Quiz,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = stringResource(R.string.help_section_quiz),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(
                            R.string.quiz_challenge_progress,
                            answeredCount,
                            shuffledQuestions.size,
                            correctCount
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (allCorrect) brickColors.masteredAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            TextButton(
                onClick = onRegenerateQuiz,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("regenerate_quiz_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.quiz_new_challenge),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        LinearProgressIndicator(
            progress = { progress },
            color = if (allCorrect) brickColors.masteredAccent else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
        )

        shuffledQuestions.forEachIndexed { qIdx, question ->
            val isQAnswered = questionResults.containsKey(qIdx)
            val isQSolved = questionResults[qIdx] == true
            QuizChallengeCard(
                questionNumber = qIdx + 1,
                question = question,
                attemptKey = attemptSeed,
                isAnswered = isQAnswered,
                isSolvedCorrectly = isQSolved,
                selectedOption = selectedOptions[qIdx],
                onSelectMultipleChoice = { optIdx ->
                    if (!questionResults.containsKey(qIdx)) {
                        selectedOptions[qIdx] = optIdx
                        questionResults[qIdx] = (optIdx == question.correctIndex)
                    }
                },
                onSubmitOutcome = { isCorrect ->
                    if (!questionResults.containsKey(qIdx)) {
                        questionResults[qIdx] = isCorrect
                    }
                },
                testTagPrefix = "quiz_$qIdx"
            )
        }

        if (allCorrect && !isMastered) {
            Text(
                text = stringResource(R.string.quiz_passed_ready),
                style = MaterialTheme.typography.bodySmall,
                color = brickColors.masteredAccent
            )
            Button(
                onClick = onMarkMastered,
                colors = ButtonDefaults.buttonColors(
                    containerColor = brickColors.masteredAccent,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("quiz_mark_mastered_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.action_mark_mastered_now))
            }
        } else if (allAnswered && !allCorrect) {
            OutlinedButton(
                onClick = {
                    selectedOptions.clear()
                    questionResults.clear()
                    attemptSeed += 1
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("quiz_retry_attempt_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.quiz_retry_attempt))
            }
        }
    }
}

@Composable
private fun LanguageFocusCard(
    brick: LearningBrickEntity,
    targetLanguage: String,
    languageLevel: String,
    onSpeakTarget: (String) -> Unit
) {
    val phrase = brick.targetPhrase?.takeIf { it.isNotBlank() } ?: return
    val isAbsoluteBeginner = languageLevel.equals("A0", ignoreCase = true)
    var showTranslation by remember(brick.id, isAbsoluteBeginner) { mutableStateOf(isAbsoluteBeginner) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("language_focus_card")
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
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        val badgeLabel = buildString {
                            if (targetLanguage.isNotBlank()) append(targetLanguage.uppercase())
                            if (CefrLevels.stepOf(languageLevel) > 0) {
                                if (isNotEmpty()) append(" · ")
                                append(courseStepLabel(languageLevel).uppercase())
                            }
                        }.ifBlank { stringResource(R.string.language_course_chip) }
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = phrase,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val pronunciation = brick.pronunciation?.takeIf { it.isNotBlank() }
                    if (pronunciation != null) {
                        Text(
                            text = stringResource(R.string.language_pronunciation_value, pronunciation),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                        )
                    }
                }

                IconButton(
                    onClick = { onSpeakTarget(phrase) },
                    modifier = Modifier.testTag("speak_target_phrase_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = stringResource(R.string.language_speak_phrase),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            val nativeTranslation = brick.nativeTranslation?.takeIf { it.isNotBlank() }
            if (nativeTranslation != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
                    onClick = { showTranslation = !showTranslation },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("reveal_translation_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (showTranslation) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (showTranslation) {
                                nativeTranslation
                            } else {
                                stringResource(R.string.language_reveal_translation)
                            },
                            style = if (showTranslation) {
                                MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                            } else {
                                MaterialTheme.typography.labelMedium
                            },
                            color = if (showTranslation) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (showTranslation) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.language_hide_translation),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            val example = brick.exampleSentence?.takeIf { it.isNotBlank() }
            if (example != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.language_example_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = example,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val exTranslation = brick.exampleTranslation?.takeIf { it.isNotBlank() }
                        if (showTranslation && exTranslation != null) {
                            Text(
                                text = exTranslation,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = { onSpeakTarget(example) },
                        modifier = Modifier.testTag("speak_example_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VolumeUp,
                            contentDescription = stringResource(R.string.language_speak_example),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TeacherBrickStudentStatusList(
    brick: LearningBrickEntity,
    classRooms: List<ClassRoomWithDetails>,
    deckCloudId: String,
    deckClassRoomId: Long?
) {
    val brickColors = LocalBrickColors.current
    val relevantClassRooms = remember(classRooms, deckClassRoomId) {
        val scoped = if (deckClassRoomId != null) {
            classRooms.filter { it.classRoom.id == deckClassRoomId }
        } else {
            classRooms
        }
        scoped.filter { it.students.isNotEmpty() }
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Groups,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stringResource(R.string.teacher_brick_student_status_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        if (relevantClassRooms.isEmpty()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(
                        if (deckClassRoomId == null) {
                            R.string.student_monitor_no_decks
                        } else {
                            R.string.teacher_no_students
                        }
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            val bKey = brick.cloudKey.ifBlank { "b_${brick.orderIndex}_${brick.id}" }
            relevantClassRooms.forEach { roomDetails ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = roomDetails.classRoom.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                        roomDetails.students.forEach { student ->
                            val brickStates = remember(student.brickStatesJson) {
                                decodeStudentBrickStates(student.brickStatesJson)
                            }
                            val studentState = resolveStudentBrickState(
                                states = brickStates,
                                brickKey = bKey,
                                deckCloudId = deckCloudId
                            )
                                val status = studentState?.status ?: BrickStatus.NOT_LEARNED
                                val review = studentState?.teacherReview ?: TeacherBrickReview.NONE

                                val statusLabel = when (status) {
                                    BrickStatus.NOT_LEARNED -> stringResource(R.string.status_not_learned)
                                    BrickStatus.IN_PROGRESS -> stringResource(R.string.status_in_progress)
                                    BrickStatus.MASTERED -> stringResource(R.string.status_mastered)
                                }
                                val statusAccent = when (status) {
                                    BrickStatus.NOT_LEARNED -> brickColors.notLearnedAccent
                                    BrickStatus.IN_PROGRESS -> brickColors.inProgressAccent
                                    BrickStatus.MASTERED -> brickColors.masteredAccent
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = student.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (review != TeacherBrickReview.NONE) {
                                            Text(
                                                text = if (review == TeacherBrickReview.CONFIRMED) stringResource(R.string.brick_review_confirmed) else stringResource(R.string.brick_review_rejected),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (review == TeacherBrickReview.CONFIRMED) brickColors.masteredAccent else MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = statusAccent.copy(alpha = 0.15f),
                                        border = BorderStroke(1.dp, statusAccent.copy(alpha = 0.4f))
                                    ) {
                                        Text(
                                            text = statusLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                            color = statusAccent,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
