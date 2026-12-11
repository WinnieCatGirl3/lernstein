package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LearningFocusMode
import com.example.data.UserProfileConfig
import com.example.data.UserRole

@Composable
fun RoleProfileSheetContent(
    profile: UserProfileConfig,
    onSelectRole: (UserRole) -> Unit,
    onProfileNameChange: (String) -> Unit,
    onGradeLevelChange: (String) -> Unit,
    onSelectFocusMode: (LearningFocusMode) -> Unit,
    onOpenClassManagement: () -> Unit,
    onJoinClass: (code: String, name: String) -> Unit,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showJoinDialog by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.role_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.role_sheet_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (onClose != null) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("close_role_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close)
                    )
                }
            }
        }

        // Role Selection Cards: Student vs Teacher
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RoleChoiceCard(
                title = stringResource(R.string.role_student),
                description = stringResource(R.string.role_student_desc),
                icon = Icons.Rounded.School,
                selected = profile.role == UserRole.STUDENT,
                onClick = { onSelectRole(UserRole.STUDENT) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("role_card_student")
            )
            RoleChoiceCard(
                title = stringResource(R.string.role_teacher),
                description = stringResource(R.string.role_teacher_desc),
                icon = Icons.Rounded.Groups,
                selected = profile.role == UserRole.TEACHER,
                onClick = { onSelectRole(UserRole.TEACHER) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("role_card_teacher")
            )
        }

        OutlinedTextField(
            value = profile.profileName,
            onValueChange = onProfileNameChange,
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            label = { Text(stringResource(R.string.role_profile_name_label)) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_name_input")
        )

        OutlinedTextField(
            value = profile.gradeLevel,
            onValueChange = onGradeLevelChange,
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            label = { Text(stringResource(R.string.role_grade_level_label)) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_grade_input")
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.role_focus_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = profile.focusMode == LearningFocusMode.BALANCED,
                    onClick = { onSelectFocusMode(LearningFocusMode.BALANCED) },
                    label = {
                        Text(
                            text = stringResource(R.string.focus_balanced),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("focus_chip_balanced")
                )
                FilterChip(
                    selected = profile.focusMode == LearningFocusMode.EXAM_PREP,
                    onClick = { onSelectFocusMode(LearningFocusMode.EXAM_PREP) },
                    label = {
                        Text(
                            text = stringResource(R.string.focus_exam_prep),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("focus_chip_exam")
                )
                FilterChip(
                    selected = profile.focusMode == LearningFocusMode.STEP_BY_STEP,
                    onClick = { onSelectFocusMode(LearningFocusMode.STEP_BY_STEP) },
                    label = {
                        Text(
                            text = stringResource(R.string.focus_step_by_step),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("focus_chip_step")
                )
            }
        }

        if (profile.role == UserRole.TEACHER) {
            Button(
                onClick = onOpenClassManagement,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("open_class_management_from_sheet")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Groups,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.teacher_open_classes))
            }
        } else {
            OutlinedButton(
                onClick = { showJoinDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("student_join_class_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PersonAdd,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.teacher_join_class))
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
    }

    if (showJoinDialog) {
        JoinClassCodeDialog(
            initialName = profile.profileName,
            onDismiss = { showJoinDialog = false },
            onJoin = { code, name ->
                showJoinDialog = false
                onJoinClass(code, name)
            }
        )
    }
}

@Composable
private fun JoinClassCodeDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onJoin: (code: String, name: String) -> Unit
) {
    var codeText by rememberSaveable { mutableStateOf("") }
    var nameText by rememberSaveable { mutableStateOf(initialName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.teacher_join_class_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = codeText,
                    onValueChange = { codeText = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.teacher_join_class_code_hint)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("join_class_code_input")
                )
                OutlinedTextField(
                    value = nameText,
                    onValueChange = { nameText = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.role_profile_name_label)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("join_class_name_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = codeText.isNotBlank() && nameText.isNotBlank(),
                onClick = { onJoin(codeText, nameText) },
                modifier = Modifier.testTag("confirm_join_class_button")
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

@Composable
private fun RoleChoiceCard(
    title: String,
    description: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        modifier = modifier.minimumInteractiveComponentSize()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier
                            .padding(7.dp)
                            .size(18.dp)
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
