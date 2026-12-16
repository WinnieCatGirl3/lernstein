package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PostAdd
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ClassRoomWithDetails
import com.example.data.ClassStudentEntity
import com.example.data.DeckWithBricks
import com.example.data.LearningBrickEntity
import com.example.ui.theme.LocalBrickColors

@Composable
fun ClassManagementView(
    classRooms: List<ClassRoomWithDetails>,
    allDecks: List<DeckWithBricks>,
    onCreateClass: (name: String, subject: String, notes: String) -> Unit,
    onDeleteClass: (Long) -> Unit,
    onAssignDeckToClass: (deckId: Long, classRoomId: Long?) -> Unit,
    onUploadChecklistForClass: (classRoomId: Long) -> Unit,
    onAddStudent: (classRoomId: Long, name: String, note: String) -> Unit,
    onUpdateStudentProgress: (studentId: Long, newProgressPercent: Int) -> Unit,
    onDeleteStudent: (Long) -> Unit,
    onOpenDeck: (deckId: Long, subject: String) -> Unit,
    onCodeCopied: (String) -> Unit,
    onReviewStudentBrick: (classRoomId: Long, student: ClassStudentEntity, deck: DeckWithBricks, brick: LearningBrickEntity, approve: Boolean, feedback: String?) -> Unit,
    onUpdateStudentDetails: ((studentId: Long, progressPercent: Int, note: String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showCreateClassDialog by rememberSaveable { mutableStateOf(false) }
    var addStudentTargetClassId by rememberSaveable { mutableStateOf<Long?>(null) }
    var assignTopicsTargetClass by remember { mutableStateOf<ClassRoomWithDetails?>(null) }
    var evaluatingStudent by remember { mutableStateOf<ClassStudentEntity?>(null) }
    var monitoringTargetIds by rememberSaveable { mutableStateOf<Pair<Long, Long>?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("class_management_view"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.teacher_classes_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.teacher_classes_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = { showCreateClassDialog = true },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("create_class_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.teacher_create_class), maxLines = 1)
            }
        }

        if (classRooms.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(bottom = 84.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier.testTag("class_empty_card")
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Groups,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .padding(14.dp)
                                    .size(32.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.teacher_no_classes_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.teacher_no_classes_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = { showCreateClassDialog = true },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text(stringResource(R.string.teacher_create_class))
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("class_room_list"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 88.dp)
            ) {
                items(classRooms, key = { it.classRoom.id }) { details ->
                    ClassRoomCard(
                        details = details,
                        onCopyCode = { code ->
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Klassen-Code", code))
                            onCodeCopied(code)
                        },
                        onAssignTopics = { assignTopicsTargetClass = details },
                        onUploadChecklist = { onUploadChecklistForClass(details.classRoom.id) },
                        onAddStudent = { addStudentTargetClassId = details.classRoom.id },
                        onUpdateStudentProgress = onUpdateStudentProgress,
                        onDeleteStudent = onDeleteStudent,
                        onOpenDeck = { deckId ->
                            onOpenDeck(deckId, details.classRoom.subject)
                        },
                        onDeleteClass = { onDeleteClass(details.classRoom.id) },
                        onInspectStudentBricks = { student ->
                            monitoringTargetIds = details.classRoom.id to student.id
                        },
                        onEvaluateStudent = { evaluatingStudent = it }
                    )
                }
            }
        }
    }

    monitoringTargetIds?.let { (classId, studentId) ->
        val freshClass = classRooms.firstOrNull { it.classRoom.id == classId }
        val freshStudent = freshClass?.students?.firstOrNull { it.id == studentId }
        if (freshClass != null && freshStudent != null) {
            val classDecks = allDecks.filter { it.deck.classRoomId == freshClass.classRoom.id }
            StudentBrickMonitorSheet(
                classRoomDetails = freshClass,
                student = freshStudent,
                classDecks = classDecks,
                onReviewBrick = { deck, brick, approve, feedback ->
                    onReviewStudentBrick(freshClass.classRoom.id, freshStudent, deck, brick, approve, feedback)
                },
                onOpenOverallEvaluation = {
                    monitoringTargetIds = null
                    evaluatingStudent = freshStudent
                },
                onDismiss = { monitoringTargetIds = null }
            )
        } else {
            monitoringTargetIds = null
        }
    }

    evaluatingStudent?.let { student ->
        TeacherEvaluationDialog(
            student = student,
            onDismiss = { evaluatingStudent = null },
            onSave = { progress, note ->
                evaluatingStudent = null
                if (onUpdateStudentDetails != null) {
                    onUpdateStudentDetails(student.id, progress, note)
                } else {
                    onUpdateStudentProgress(student.id, progress)
                }
            }
        )
    }

    if (showCreateClassDialog) {
        CreateClassDialog(
            onDismiss = { showCreateClassDialog = false },
            onCreate = { name, subject, notes ->
                showCreateClassDialog = false
                onCreateClass(name, subject, notes)
            }
        )
    }

    addStudentTargetClassId?.let { targetId ->
        AddStudentDialog(
            onDismiss = { addStudentTargetClassId = null },
            onAdd = { name, note ->
                addStudentTargetClassId = null
                onAddStudent(targetId, name, note)
            }
        )
    }

    assignTopicsTargetClass?.let { targetClass ->
        val freshDetails = classRooms.firstOrNull { it.classRoom.id == targetClass.classRoom.id } ?: targetClass
        AssignTopicsToClassDialog(
            classRoomName = freshDetails.classRoom.name,
            classRoomId = freshDetails.classRoom.id,
            allDecks = allDecks,
            onToggleDeck = { deckId, assign ->
                onAssignDeckToClass(deckId, if (assign) freshDetails.classRoom.id else null)
            },
            onDismiss = { assignTopicsTargetClass = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClassRoomCard(
    details: ClassRoomWithDetails,
    onCopyCode: (String) -> Unit,
    onAssignTopics: () -> Unit,
    onUploadChecklist: () -> Unit,
    onAddStudent: () -> Unit,
    onUpdateStudentProgress: (Long, Int) -> Unit,
    onDeleteStudent: (Long) -> Unit,
    onOpenDeck: (Long) -> Unit,
    onDeleteClass: () -> Unit,
    onInspectStudentBricks: (ClassStudentEntity) -> Unit,
    onEvaluateStudent: (ClassStudentEntity) -> Unit
) {
    val brickColors = LocalBrickColors.current
    val classRoom = details.classRoom

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("class_room_card_${classRoom.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = classRoom.subject.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = classRoom.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                IconButton(
                    onClick = onDeleteClass,
                    modifier = Modifier.testTag("delete_class_button_${classRoom.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.teacher_delete_class),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    onClick = { onCopyCode(classRoom.joinCode) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("copy_class_code_${classRoom.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.teacher_class_code, classRoom.joinCode),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.teacher_copy_code),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Text(
                    text = "${stringResource(R.string.teacher_class_topics_count, details.decks.size)} · " +
                        stringResource(R.string.teacher_class_students_count, details.students.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (classRoom.notes.isNotBlank()) {
                Text(
                    text = classRoom.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Assigned Topics
            if (details.decks.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(details.decks, key = { it.id }) { deck ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            onClick = { onOpenDeck(deck.id) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = deck.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = onUploadChecklist,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("upload_checklist_button_${classRoom.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PostAdd,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.teacher_upload_checklist),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onAssignTopics,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("assign_topics_button_${classRoom.id}")
                ) {
                    Text(
                        text = stringResource(R.string.teacher_assign_topics),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FilledTonalButton(
                    onClick = onAddStudent,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("add_student_button_${classRoom.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PersonAdd,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.teacher_add_student),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            if (details.students.isEmpty()) {
                Text(
                    text = stringResource(R.string.teacher_no_students),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    details.students.forEach { student ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            onClick = { onInspectStudentBricks(student) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("student_row_${student.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = student.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (student.note.isNotBlank()) {
                                        Text(
                                            text = student.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            onUpdateStudentProgress(student.id, (student.progressPercent - 25).coerceAtLeast(0))
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Remove,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = "${student.progressPercent}%",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = if (student.progressPercent >= 75) {
                                            brickColors.masteredAccent
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                    )
                                    IconButton(
                                        onClick = {
                                            onUpdateStudentProgress(student.id, (student.progressPercent + 25).coerceAtMost(100))
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onEvaluateStudent(student) },
                                        modifier = Modifier.testTag("evaluate_student_button_${student.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = stringResource(R.string.teacher_evaluate_student_title),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(onClick = { onDeleteStudent(student.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = stringResource(R.string.confirm_delete),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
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
}

@Composable
private fun CreateClassDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, subject: String, notes: String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var subject by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.teacher_create_class)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.teacher_class_name_label)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_class_name_input")
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.teacher_class_subject_label)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_class_subject_input")
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.teacher_class_notes_label)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onCreate(name, subject, notes) },
                modifier = Modifier.testTag("confirm_create_class_button")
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
private fun AddStudentDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, note: String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.teacher_add_student)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.teacher_student_name_label)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_student_name_input")
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.teacher_student_note_label)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onAdd(name, note) },
                modifier = Modifier.testTag("confirm_add_student_button")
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
private fun AssignTopicsToClassDialog(
    classRoomName: String,
    classRoomId: Long,
    allDecks: List<DeckWithBricks>,
    onToggleDeck: (deckId: Long, assign: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$classRoomName – ${stringResource(R.string.teacher_assign_topics)}") },
        text = {
            if (allDecks.isEmpty()) {
                Text(stringResource(R.string.stats_empty_title))
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.height(260.dp)
                ) {
                    items(allDecks, key = { it.deck.id }) { deckWithBricks ->
                        val assigned = deckWithBricks.deck.classRoomId == classRoomId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = assigned,
                                onCheckedChange = { checked ->
                                    onToggleDeck(deckWithBricks.deck.id, checked)
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = deckWithBricks.deck.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = deckWithBricks.deck.subject,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TeacherEvaluationDialog(
    student: com.example.data.ClassStudentEntity,
    onDismiss: () -> Unit,
    onSave: (progressPercent: Int, note: String) -> Unit
) {
    val context = LocalContext.current
    var progress by rememberSaveable { mutableStateOf(student.progressPercent) }
    var note by rememberSaveable { mutableStateOf(student.note) }
    var outsideAppChecked by rememberSaveable {
        mutableStateOf(
            student.note.contains("Außerhalb der App", ignoreCase = true) ||
                student.note.contains("Outside the app", ignoreCase = true) ||
                student.note.contains("En dehors de l'app", ignoreCase = true) ||
                student.note.contains("Fuera de la app", ignoreCase = true) ||
                student.progressPercent == 100
        )
    }

    val outsideAppTag = stringResource(R.string.teacher_eval_outside_app_tag)
    val shareSubject = stringResource(R.string.teacher_eval_share_subject, student.name)
    val shareChooserTitle = stringResource(R.string.teacher_eval_share_chooser)
    val reportText = buildString {
        appendLine(stringResource(R.string.teacher_report_title, student.name))
        appendLine(stringResource(R.string.teacher_report_progress, progress))
        if (outsideAppChecked) {
            appendLine(stringResource(R.string.teacher_report_outside_app))
        }
        if (note.isNotBlank()) {
            appendLine(stringResource(R.string.teacher_report_note, note))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = stringResource(R.string.teacher_evaluate_student_title),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = student.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.teacher_evaluate_student_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FilterChip(
                    selected = outsideAppChecked,
                    onClick = {
                        outsideAppChecked = !outsideAppChecked
                        if (outsideAppChecked) {
                            progress = 100
                            if (!note.contains(outsideAppTag, ignoreCase = true) &&
                                !note.contains("Außerhalb der App", ignoreCase = true)
                            ) {
                                note = (note + " " + outsideAppTag).trim()
                            }
                        }
                    },
                    leadingIcon = {
                        if (outsideAppChecked) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.teacher_manual_pass_chip),
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    modifier = Modifier.testTag("outside_app_pass_chip")
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.teacher_eval_progress_label, progress),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(0, 25, 50, 75, 100).forEach { p ->
                            FilterChip(
                                selected = progress == p,
                                onClick = { progress = p },
                                label = { Text("$p%") }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.teacher_student_note_label)) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("student_eval_note_input")
                )

                OutlinedButton(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, shareSubject)
                            putExtra(Intent.EXTRA_TEXT, reportText)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, shareChooserTitle))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.teacher_export_report_button))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(progress, note) },
                modifier = Modifier.testTag("save_student_eval_button")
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

