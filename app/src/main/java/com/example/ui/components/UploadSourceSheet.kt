package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DeckWithBricks
import com.example.data.StagedUploadItem
import com.example.data.CefrLevels
import com.example.data.UploadMaterialKind
import com.example.ui.courseLevelLabel
import com.example.util.LocaleHelper

@Composable
fun UploadSourceSheetContent(
    stagedItems: List<StagedUploadItem>,
    existingSubjects: List<String>,
    selectedSubjectOverride: String?,
    onSelectSubjectOverride: (String?) -> Unit,
    selectedMaterialKind: UploadMaterialKind,
    onSelectMaterialKind: (UploadMaterialKind) -> Unit,
    existingDecks: List<DeckWithBricks>,
    selectedTargetDeckId: Long?,
    onSelectTargetDeckId: (Long?) -> Unit,
    targetClassRoomName: String? = null,
    onClearTargetClassRoom: (() -> Unit)? = null,
    selectedTargetLanguage: String? = null,
    onSelectTargetLanguage: ((String?) -> Unit)? = null,
    selectedTargetLevel: String? = null,
    onSelectTargetLevel: ((String?) -> Unit)? = null,
    onOpenLanguageCourse: (() -> Unit)? = null,
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onPdfClick: () -> Unit,
    onRemoveItem: (Uri) -> Unit,
    onClearAll: () -> Unit,
    onAnalyzeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCustomSubjectField by remember(selectedSubjectOverride, existingSubjects) {
        mutableStateOf(
            selectedSubjectOverride != null &&
                existingSubjects.none { it.equals(selectedSubjectOverride, ignoreCase = true) }
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.upload_sheet_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.upload_sheet_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (selectedTargetDeckId == null && onOpenLanguageCourse != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                onClick = onOpenLanguageCourse,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("upload_open_language_course_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.upload_language_course_shortcut),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (!targetClassRoomName.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("upload_target_classroom_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.upload_target_classroom_badge, targetClassRoomName),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    if (onClearTargetClassRoom != null) {
                        IconButton(onClick = onClearTargetClassRoom) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.action_close),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Staged pages queue
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.upload_staged_header, stagedItems.size),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (stagedItems.isNotEmpty()) {
                        TextButton(
                            onClick = onClearAll,
                            modifier = Modifier.testTag("clear_staged_uploads_button")
                        ) {
                            Text(stringResource(R.string.upload_clear_all))
                        }
                    }
                }

                if (stagedItems.isEmpty()) {
                    Text(
                        text = stringResource(R.string.upload_staged_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                        modifier = Modifier.testTag("staged_pages_row")
                    ) {
                        itemsIndexed(stagedItems, key = { _, item -> item.uri.toString() }) { idx, item ->
                            StagedPageChip(
                                index = idx + 1,
                                item = item,
                                onRemove = { onRemoveItem(item.uri) }
                            )
                        }
                    }
                }
            }
        }

        // Add page buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompactUploadButton(
                icon = Icons.Rounded.PhotoCamera,
                label = stringResource(R.string.action_camera),
                onClick = onCameraClick,
                modifier = Modifier
                    .weight(1f)
                    .testTag("upload_option_camera")
            )
            CompactUploadButton(
                icon = Icons.Rounded.PhotoLibrary,
                label = stringResource(R.string.action_gallery),
                onClick = onGalleryClick,
                modifier = Modifier
                    .weight(1f)
                    .testTag("upload_option_gallery")
            )
            CompactUploadButton(
                icon = Icons.Rounded.PictureAsPdf,
                label = stringResource(R.string.action_pdf),
                onClick = onPdfClick,
                modifier = Modifier
                    .weight(1f)
                    .testTag("upload_option_pdf")
            )
        }

        // Material type selector (Lernzettel / Arbeitsblatt / Beides)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.upload_material_type_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.testTag("material_kind_selector_row")
            ) {
                item {
                    FilterChip(
                        selected = selectedMaterialKind == UploadMaterialKind.THEORY_SHEET,
                        onClick = { onSelectMaterialKind(UploadMaterialKind.THEORY_SHEET) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Description,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.material_type_theory)) },
                        modifier = Modifier.testTag("material_type_theory")
                    )
                }
                item {
                    FilterChip(
                        selected = selectedMaterialKind == UploadMaterialKind.WORKSHEET,
                        onClick = { onSelectMaterialKind(UploadMaterialKind.WORKSHEET) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Assignment,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.material_type_worksheet)) },
                        modifier = Modifier.testTag("material_type_worksheet")
                    )
                }
                item {
                    FilterChip(
                        selected = selectedMaterialKind == UploadMaterialKind.MIXED,
                        onClick = { onSelectMaterialKind(UploadMaterialKind.MIXED) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.LibraryBooks,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.material_type_mixed)) },
                        modifier = Modifier.testTag("material_type_mixed")
                    )
                }
            }
        }

        // Target topic selector: create new topic vs append to an existing topic
        if (existingDecks.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.upload_target_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("target_topic_selector_row")
                ) {
                    item {
                        FilterChip(
                            selected = selectedTargetDeckId == null,
                            onClick = { onSelectTargetDeckId(null) },
                            label = { Text(stringResource(R.string.upload_target_new_topic)) },
                            modifier = Modifier.testTag("target_topic_new")
                        )
                    }
                    items(existingDecks, key = { it.deck.id }) { deckItem ->
                        FilterChip(
                            selected = selectedTargetDeckId == deckItem.deck.id,
                            onClick = { onSelectTargetDeckId(deckItem.deck.id) },
                            label = {
                                Text(
                                    text = "${deckItem.deck.title} (${deckItem.deck.subject})",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag("target_topic_${deckItem.deck.id}")
                        )
                    }
                }
            }
        }

        // Optional subject assignment when creating a new topic
        if (selectedTargetDeckId == null) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.upload_subject_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = selectedSubjectOverride == null && !showCustomSubjectField,
                            onClick = {
                                showCustomSubjectField = false
                                onSelectSubjectOverride(null)
                            },
                            label = { Text(stringResource(R.string.upload_subject_auto)) }
                        )
                    }
                    items(existingSubjects) { subject ->
                        FilterChip(
                            selected = !showCustomSubjectField &&
                                selectedSubjectOverride.equals(subject, ignoreCase = true),
                            onClick = {
                                showCustomSubjectField = false
                                onSelectSubjectOverride(subject)
                            },
                            label = { Text(subject) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = showCustomSubjectField,
                            onClick = { showCustomSubjectField = true },
                            label = { Text(stringResource(R.string.upload_subject_custom)) }
                        )
                    }
                }

                if (showCustomSubjectField) {
                    OutlinedTextField(
                        value = selectedSubjectOverride.orEmpty(),
                        onValueChange = { onSelectSubjectOverride(it) },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.upload_subject_input_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_subject_input")
                    )
                }
            }

            if (onSelectTargetLanguage != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.upload_target_language_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("upload_target_language_row")
                    ) {
                        item {
                            FilterChip(
                                selected = selectedTargetLanguage.isNullOrBlank(),
                                onClick = { onSelectTargetLanguage(null) },
                                label = { Text(stringResource(R.string.upload_target_language_none)) },
                                modifier = Modifier.testTag("upload_target_lang_none")
                            )
                        }
                        items(LocaleHelper.supportedTargetLanguages) { code ->
                            FilterChip(
                                selected = selectedTargetLanguage.equals(code, ignoreCase = true),
                                onClick = {
                                    val next = if (selectedTargetLanguage.equals(code, ignoreCase = true)) null else code
                                    onSelectTargetLanguage(next)
                                },
                                label = { Text(targetLanguageLabel(code)) },
                                modifier = Modifier.testTag("upload_target_lang_$code")
                            )
                        }
                    }

                    // Course step for the language deck. Without a level the
                    // deck would be skipped by the CEFR step UI and could never
                    // trigger an automatic level-up (see CefrLevels).
                    val levelSelector = onSelectTargetLevel
                    if (!selectedTargetLanguage.isNullOrBlank() && levelSelector != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.language_level_label),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(CefrLevels.manualChoices()) { level ->
                                    FilterChip(
                                        selected = selectedTargetLevel == level,
                                        onClick = { levelSelector(level) },
                                        label = { Text(courseLevelLabel(level)) },
                                        modifier = Modifier.testTag("upload_level_$level")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = onAnalyzeClick,
            enabled = stagedItems.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("analyze_staged_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (stagedItems.size == 1) {
                    stringResource(R.string.upload_analyze_single_button)
                } else {
                    stringResource(R.string.upload_analyze_button, stagedItems.size)
                }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun StagedPageChip(
    index: Int,
    item: StagedUploadItem,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (item.isPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.Image,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Column {
                Text(
                    text = stringResource(R.string.upload_page_label, index),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(104.dp)
                )
            }
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.upload_remove_page),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun CompactUploadButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
