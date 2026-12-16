package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BrickType

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrickEditorDialog(
    isEdit: Boolean,
    initialTitle: String,
    initialLearningGoal: String,
    initialDifficulty: Int,
    initialBrickType: BrickType,
    initialTaskContext: String?,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        learningGoal: String,
        difficulty: Int,
        brickType: BrickType,
        taskContext: String?
    ) -> Unit
) {
    var title by rememberSaveable { mutableStateOf(initialTitle) }
    var goal by rememberSaveable { mutableStateOf(initialLearningGoal) }
    var difficulty by rememberSaveable { mutableIntStateOf(initialDifficulty.coerceIn(1, 3)) }
    var brickType by rememberSaveable { mutableStateOf(initialBrickType) }
    var taskContext by rememberSaveable { mutableStateOf(initialTaskContext.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEdit) {
                    stringResource(R.string.teacher_edit_brick_title)
                } else {
                    stringResource(R.string.teacher_add_brick_title)
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.teacher_brick_title_label)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("brick_editor_title_input")
                )
                OutlinedTextField(
                    value = goal,
                    onValueChange = { goal = it },
                    label = { Text(stringResource(R.string.teacher_brick_goal_label)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("brick_editor_goal_input")
                )
                Text(
                    text = stringResource(R.string.teacher_brick_difficulty_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        1 to stringResource(R.string.difficulty_foundation),
                        2 to stringResource(R.string.difficulty_intermediate),
                        3 to stringResource(R.string.difficulty_advanced)
                    ).forEach { (level, label) ->
                        FilterChip(
                            selected = difficulty == level,
                            onClick = { difficulty = level },
                            label = {
                                Text(
                                    text = label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = brickType == BrickType.THEORY,
                        onClick = { brickType = BrickType.THEORY },
                        label = { Text(stringResource(R.string.material_type_theory)) }
                    )
                    FilterChip(
                        selected = brickType == BrickType.WORKSHEET,
                        onClick = { brickType = BrickType.WORKSHEET },
                        label = { Text(stringResource(R.string.brick_badge_worksheet)) }
                    )
                }
                if (brickType == BrickType.WORKSHEET || taskContext.isNotBlank()) {
                    OutlinedTextField(
                        value = taskContext,
                        onValueChange = { taskContext = it },
                        label = { Text(stringResource(R.string.teacher_brick_task_label)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank(),
                onClick = {
                    onSave(
                        title,
                        goal,
                        difficulty,
                        brickType,
                        taskContext.trim().takeIf { it.isNotBlank() }
                    )
                },
                modifier = Modifier.testTag("brick_editor_save_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
