package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CefrLevels
import com.example.ui.courseLevelLabel
import com.example.util.LocaleHelper

/** Step codes offered for manual creation - the first ten course steps. */
private val courseSteps = CefrLevels.manualChoices()

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanguageCourseSheetContent(
    onGenerateCourse: (targetLanguageCode: String, level: String, topicFocus: String) -> Unit,
    onClose: () -> Unit,
    initialTargetLanguage: String? = null,
    modifier: Modifier = Modifier
) {
    val defaultLang = remember(initialTargetLanguage) {
        val norm = initialTargetLanguage?.trim()?.lowercase().orEmpty()
        if (norm in LocaleHelper.supportedTargetLanguages) norm else "en"
    }
    var selectedLang by rememberSaveable(defaultLang) { mutableStateOf(defaultLang) }
    var selectedLevel by rememberSaveable { mutableStateOf("A0") }
    var topicText by rememberSaveable { mutableStateOf("") }

    val focusPresets = listOf(
        stringResource(R.string.language_focus_zero_start),
        stringResource(R.string.language_focus_daily),
        stringResource(R.string.language_focus_vocab),
        stringResource(R.string.language_focus_grammar),
        stringResource(R.string.language_focus_dialogues)
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.language_course_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.language_course_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("close_language_course_sheet")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_close)
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.language_target_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.testTag("language_target_row")
            ) {
                items(LocaleHelper.supportedTargetLanguages) { code ->
                    FilterChip(
                        selected = selectedLang == code,
                        onClick = { selectedLang = code },
                        label = { Text(targetLanguageLabel(code)) },
                        modifier = Modifier.testTag("lang_course_lang_$code")
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.language_level_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(courseSteps) { level ->
                    FilterChip(
                        selected = selectedLevel == level,
                        onClick = { selectedLevel = level },
                        label = {
                            Text(courseLevelLabel(level))
                        },
                        modifier = Modifier.testTag("lang_course_level_$level")
                    )
                }
            }
            if (selectedLevel == "A0") {
                Text(
                    text = stringResource(R.string.language_level_a0_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("lang_course_a0_hint")
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.language_focus_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                focusPresets.forEach { preset ->
                    FilterChip(
                        selected = topicText.equals(preset, ignoreCase = true),
                        onClick = {
                            topicText = if (topicText.equals(preset, ignoreCase = true)) "" else preset
                        },
                        label = { Text(preset) }
                    )
                }
            }
        }

        OutlinedTextField(
            value = topicText,
            onValueChange = { topicText = it },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            label = { Text(stringResource(R.string.language_topic_label)) },
            placeholder = { Text(stringResource(R.string.language_topic_hint)) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("lang_course_topic_input")
        )

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.language_course_info_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp)
            )
        }

        Button(
            onClick = { onGenerateCourse(selectedLang, selectedLevel, topicText.trim()) },
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("generate_language_course_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.language_course_generate_button))
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
fun targetLanguageLabel(code: String): String {
    return when (code.lowercase()) {
        "en" -> stringResource(R.string.target_lang_en)
        "es" -> stringResource(R.string.target_lang_es)
        "fr" -> stringResource(R.string.target_lang_fr)
        "it" -> stringResource(R.string.target_lang_it)
        "pt" -> stringResource(R.string.target_lang_pt)
        "de" -> stringResource(R.string.target_lang_de)
        "ja" -> stringResource(R.string.target_lang_ja)
        else -> code.uppercase()
    }
}
