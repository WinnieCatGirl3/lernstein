package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BrickStatus
import com.example.data.BrickType
import com.example.data.DeckWithBricks
import com.example.data.LearningBrickEntity
import com.example.ui.BrickFilterState
import com.example.ui.SubjectSummary

private data class BrickSearchResult(
    val deckWithBricks: DeckWithBricks,
    val brick: LearningBrickEntity
)

@Composable
fun BrickSearchLauncherBar(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)),
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("search_launcher_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stringResource(R.string.search_bar_placeholder),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Rounded.FilterList,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun SearchAndFilterView(
    allDecks: List<DeckWithBricks>,
    subjects: List<SubjectSummary>,
    filter: BrickFilterState,
    selectedBrickId: Long?,
    onQueryChange: (String) -> Unit,
    onSubjectFilterSelect: (String?) -> Unit,
    onDeckFilterSelect: (Long?) -> Unit,
    onStatusFilterSelect: (BrickStatus?) -> Unit,
    onTypeFilterSelect: (BrickType?) -> Unit,
    onResetFilters: () -> Unit,
    onOpenDeck: (DeckWithBricks) -> Unit,
    onBrickClick: (LearningBrickEntity) -> Unit,
    onStatusCycle: (LearningBrickEntity) -> Unit,
    onHelpClick: (LearningBrickEntity) -> Unit,
    onSpeakClick: ((LearningBrickEntity) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val normalizedQuery = filter.query.trim().lowercase()

    val availableTopics = remember(allDecks, filter.subject) {
        if (filter.subject == null) {
            allDecks
        } else {
            allDecks.filter { it.deck.subject.equals(filter.subject, ignoreCase = true) }
        }
    }

    val matchingTopics = remember(availableTopics, normalizedQuery, filter.deckId) {
        availableTopics.filter { deckItem ->
            val matchesDeckFilter = filter.deckId == null || deckItem.deck.id == filter.deckId
            val matchesText = normalizedQuery.isEmpty() ||
                deckItem.deck.title.lowercase().contains(normalizedQuery) ||
                deckItem.deck.subject.lowercase().contains(normalizedQuery)
            matchesDeckFilter && matchesText
        }
    }

    val matchingBricks = remember(availableTopics, filter, normalizedQuery) {
        availableTopics
            .asSequence()
            .filter { filter.deckId == null || it.deck.id == filter.deckId }
            .flatMap { deckItem ->
                deckItem.bricks.asSequence().map { brick ->
                    BrickSearchResult(deckWithBricks = deckItem, brick = brick)
                }
            }
            .filter { (deckItem, brick) ->
                val matchesStatus = filter.status == null || brick.status == filter.status
                val matchesType = filter.brickType == null || brick.brickType == filter.brickType
                val matchesText = normalizedQuery.isEmpty() ||
                    brick.title.lowercase().contains(normalizedQuery) ||
                    brick.learningGoal.lowercase().contains(normalizedQuery) ||
                    (brick.taskContext?.lowercase()?.contains(normalizedQuery) == true) ||
                    (brick.targetPhrase?.lowercase()?.contains(normalizedQuery) == true) ||
                    (brick.nativeTranslation?.lowercase()?.contains(normalizedQuery) == true) ||
                    (brick.exampleSentence?.lowercase()?.contains(normalizedQuery) == true) ||
                    (brick.exampleTranslation?.lowercase()?.contains(normalizedQuery) == true) ||
                    deckItem.deck.title.lowercase().contains(normalizedQuery) ||
                    deckItem.deck.subject.lowercase().contains(normalizedQuery)
                matchesStatus && matchesType && matchesText
            }
            .toList()
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = filter.query,
            onValueChange = onQueryChange,
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            label = { Text(stringResource(R.string.search_input_label)) },
            placeholder = { Text(stringResource(R.string.search_bar_placeholder)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null
                )
            },
            trailingIcon = {
                if (filter.query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.testTag("clear_search_query_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.search_clear_query)
                        )
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("brick_search_input")
        )

        // Filter 1: Subject (Fach)
        if (subjects.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 1.dp),
                modifier = Modifier.testTag("search_subject_filter_row")
            ) {
                item {
                    FilterChip(
                        selected = filter.subject == null,
                        onClick = { onSubjectFilterSelect(null) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Folder,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.search_filter_subject_all)) },
                        modifier = Modifier.testTag("search_filter_subject_all")
                    )
                }
                items(subjects, key = { it.name }) { subject ->
                    FilterChip(
                        selected = filter.subject.equals(subject.name, ignoreCase = true),
                        onClick = {
                            val next = if (filter.subject.equals(subject.name, ignoreCase = true)) {
                                null
                            } else {
                                subject.name
                            }
                            onSubjectFilterSelect(next)
                        },
                        label = { Text(subject.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("search_filter_subject_${subject.name}")
                    )
                }
            }
        }

        // Filter 2: Topic (Thema)
        if (availableTopics.size > 1) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 1.dp),
                modifier = Modifier.testTag("search_topic_filter_row")
            ) {
                item {
                    FilterChip(
                        selected = filter.deckId == null,
                        onClick = { onDeckFilterSelect(null) },
                        label = { Text(stringResource(R.string.search_filter_topic_all)) },
                        modifier = Modifier.testTag("search_filter_topic_all")
                    )
                }
                items(availableTopics, key = { it.deck.id }) { deckItem ->
                    FilterChip(
                        selected = filter.deckId == deckItem.deck.id,
                        onClick = {
                            val next = if (filter.deckId == deckItem.deck.id) null else deckItem.deck.id
                            onDeckFilterSelect(next)
                        },
                        label = {
                            Text(
                                text = deckItem.deck.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("search_filter_topic_${deckItem.deck.id}")
                    )
                }
            }
        }

        // Filter 3: Status & Brick Type
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 1.dp),
            modifier = Modifier.testTag("search_status_type_filter_row")
        ) {
            item {
                FilterChip(
                    selected = filter.status == BrickStatus.NOT_LEARNED,
                    onClick = {
                        onStatusFilterSelect(
                            if (filter.status == BrickStatus.NOT_LEARNED) null else BrickStatus.NOT_LEARNED
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    label = { Text(stringResource(R.string.stats_not_learned_label)) },
                    modifier = Modifier.testTag("search_filter_status_not_learned")
                )
            }
            item {
                FilterChip(
                    selected = filter.status == BrickStatus.IN_PROGRESS,
                    onClick = {
                        onStatusFilterSelect(
                            if (filter.status == BrickStatus.IN_PROGRESS) null else BrickStatus.IN_PROGRESS
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Construction,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    label = { Text(stringResource(R.string.status_in_progress)) },
                    modifier = Modifier.testTag("search_filter_status_in_progress")
                )
            }
            item {
                FilterChip(
                    selected = filter.status == BrickStatus.MASTERED,
                    onClick = {
                        onStatusFilterSelect(
                            if (filter.status == BrickStatus.MASTERED) null else BrickStatus.MASTERED
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    label = { Text(stringResource(R.string.stats_mastered_label)) },
                    modifier = Modifier.testTag("search_filter_status_mastered")
                )
            }
            item {
                FilterChip(
                    selected = filter.brickType == BrickType.THEORY,
                    onClick = {
                        onTypeFilterSelect(
                            if (filter.brickType == BrickType.THEORY) null else BrickType.THEORY
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    label = { Text(stringResource(R.string.material_type_theory)) },
                    modifier = Modifier.testTag("search_filter_type_theory")
                )
            }
            item {
                FilterChip(
                    selected = filter.brickType == BrickType.WORKSHEET,
                    onClick = {
                        onTypeFilterSelect(
                            if (filter.brickType == BrickType.WORKSHEET) null else BrickType.WORKSHEET
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Assignment,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    label = { Text(stringResource(R.string.brick_badge_worksheet)) },
                    modifier = Modifier.testTag("search_filter_type_worksheet")
                )
            }
        }

        // Results Summary Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (matchingBricks.size == 1) {
                    stringResource(R.string.search_results_count_one)
                } else {
                    stringResource(R.string.search_results_count_many, matchingBricks.size)
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (filter.hasActiveFilters) {
                TextButton(
                    onClick = onResetFilters,
                    modifier = Modifier.testTag("search_reset_filters_button")
                ) {
                    Text(stringResource(R.string.search_filter_reset))
                }
            }
        }

        // Results List
        if (matchingBricks.isEmpty() && matchingTopics.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = 84.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)),
                    modifier = Modifier.testTag("search_empty_card")
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SearchOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = stringResource(R.string.search_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.search_empty_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (filter.hasActiveFilters) {
                            OutlinedButton(onClick = onResetFilters) {
                                Text(stringResource(R.string.search_filter_reset))
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("search_results_list"),
                contentPadding = PaddingValues(bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (matchingTopics.isNotEmpty() && (normalizedQuery.isNotEmpty() || filter.subject != null)) {
                    item(key = "matching_topics_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.search_matching_topics),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(matchingTopics, key = { it.deck.id }) { deckItem ->
                                    val doneCount = deckItem.bricks.count { it.status == BrickStatus.MASTERED }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                                        ),
                                        onClick = { onOpenDeck(deckItem) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("search_topic_jump_${deckItem.deck.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Column {
                                                Text(
                                                    text = deckItem.deck.subject.uppercase(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = "${deckItem.deck.title} ($doneCount/${deckItem.bricks.size})",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                contentDescription = stringResource(R.string.search_open_topic),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                items(
                    items = matchingBricks,
                    key = { it.brick.id }
                ) { result ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            onClick = { onOpenDeck(result.deckWithBricks) },
                            modifier = Modifier.testTag("search_brick_context_${result.brick.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${result.deckWithBricks.deck.subject} · ${result.deckWithBricks.deck.title} #${result.brick.orderIndex}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.search_open_topic),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        LearningBrickCard(
                            brick = result.brick,
                            isSelected = result.brick.id == selectedBrickId,
                            compact = false,
                            onClick = { onBrickClick(result.brick) },
                            onStatusCycle = { onStatusCycle(result.brick) },
                            onHelpClick = { onHelpClick(result.brick) },
                            onSpeakClick = onSpeakClick?.let { cb -> { cb(result.brick) } }
                        )
                    }
                }
            }
        }
    }
}
