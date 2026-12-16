package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BrickStatus
import com.example.data.BrickType
import com.example.data.DailyStudyStatEntity
import com.example.data.DeckWithBricks
import com.example.data.NotificationSettingsConfig
import com.example.ui.StudyTimerUiState
import com.example.ui.theme.LocalBrickColors
import kotlin.math.max
import kotlin.math.roundToInt

private data class SubjectChartEntry(
    val subject: String,
    val topicCount: Int,
    val mastered: Int,
    val inProgress: Int,
    val notLearned: Int,
    val total: Int
)

private data class DifficultyChartEntry(
    val level: Int,
    val label: String,
    val mastered: Int,
    val inProgress: Int,
    val notLearned: Int
) {
    val total: Int get() = mastered + inProgress + notLearned
}

@Composable
fun StatisticsDashboard(
    allDecks: List<DeckWithBricks>,
    onSelectSubject: (String) -> Unit,
    onSelectDeck: (DeckWithBricks) -> Unit,
    dailyStudyStats: List<DailyStudyStatEntity> = emptyList(),
    studyTimer: StudyTimerUiState = StudyTimerUiState(),
    dailyGoalSeconds: Long = NotificationSettingsConfig.DEFAULT_DAILY_GOAL_MINUTES * 60L,
    onToggleStudyTimer: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val allBricks = remember(allDecks) { allDecks.flatMap { it.bricks } }

    var animateChart by remember { mutableStateOf(false) }
    LaunchedEffect(allBricks.size) {
        animateChart = true
    }
    val animationProgress by animateFloatAsState(
        targetValue = if (animateChart) 1f else 0f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "statsChartReveal"
    )

    if (allDecks.isEmpty() || allBricks.isEmpty()) {
        Column(modifier = modifier.fillMaxSize()) {
            DailyStudyStatsCard(
                todaySeconds = studyTimer.todaySeconds,
                goalSeconds = dailyGoalSeconds,
                recentStats = dailyStudyStats,
                timer = studyTimer,
                onToggleTimer = onToggleStudyTimer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
            )
            StatisticsEmptyState(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        }
        return
    }

    val masteredTotal = allBricks.count { it.status == BrickStatus.MASTERED }
    val inProgressTotal = allBricks.count { it.status == BrickStatus.IN_PROGRESS }
    val notLearnedTotal = allBricks.count { it.status == BrickStatus.NOT_LEARNED }

    val theoryBricks = allBricks.filter { it.brickType == BrickType.THEORY }
    val worksheetBricks = allBricks.filter { it.brickType == BrickType.WORKSHEET }

    val defaultGeneralSubject = stringResource(R.string.default_subject_general)
    val subjectEntries = remember(allDecks, defaultGeneralSubject) {
        allDecks
            .groupBy { it.deck.subject.trim().ifBlank { defaultGeneralSubject } }
            .entries
            .map { (subject, decks) ->
                val bricks = decks.flatMap { it.bricks }
                SubjectChartEntry(
                    subject = subject,
                    topicCount = decks.size,
                    mastered = bricks.count { it.status == BrickStatus.MASTERED },
                    inProgress = bricks.count { it.status == BrickStatus.IN_PROGRESS },
                    notLearned = bricks.count { it.status == BrickStatus.NOT_LEARNED },
                    total = bricks.size
                )
            }
            .sortedByDescending { entry ->
                if (entry.total > 0) entry.mastered.toFloat() / entry.total.toFloat() else 0f
            }
    }

    val difficultyLabels = listOf(
        1 to stringResource(R.string.difficulty_foundation),
        2 to stringResource(R.string.difficulty_intermediate),
        3 to stringResource(R.string.difficulty_advanced)
    )
    val difficultyEntries = remember(allBricks, difficultyLabels) {
        difficultyLabels.map { (level, label) ->
            val tierBricks = allBricks.filter { it.difficulty.coerceIn(1, 3) == level }
            DifficultyChartEntry(
                level = level,
                label = label,
                mastered = tierBricks.count { it.status == BrickStatus.MASTERED },
                inProgress = tierBricks.count { it.status == BrickStatus.IN_PROGRESS },
                notLearned = tierBricks.count { it.status == BrickStatus.NOT_LEARNED }
            )
        }
    }

    val sortedTopics = remember(allDecks) {
        allDecks.sortedByDescending { deck ->
            val total = deck.bricks.size.coerceAtLeast(1)
            deck.bricks.count { it.status == BrickStatus.MASTERED }.toFloat() / total.toFloat()
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("stats_dashboard"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 92.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.stats_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.stats_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            DailyStudyStatsCard(
                todaySeconds = studyTimer.todaySeconds,
                goalSeconds = dailyGoalSeconds,
                recentStats = dailyStudyStats,
                timer = studyTimer,
                onToggleTimer = onToggleStudyTimer,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            OverallDonutStatsCard(
                mastered = masteredTotal,
                inProgress = inProgressTotal,
                notLearned = notLearnedTotal,
                totalTopics = allDecks.size,
                theoryMastered = theoryBricks.count { it.status == BrickStatus.MASTERED },
                theoryTotal = theoryBricks.size,
                worksheetMastered = worksheetBricks.count { it.status == BrickStatus.MASTERED },
                worksheetTotal = worksheetBricks.size,
                animationProgress = animationProgress
            )
        }

        item {
            SubjectStackedBarChartCard(
                entries = subjectEntries,
                animationProgress = animationProgress,
                onSelectSubject = onSelectSubject
            )
        }

        item {
            DifficultyColumnChartCard(
                entries = difficultyEntries,
                animationProgress = animationProgress
            )
        }

        item {
            Text(
                text = stringResource(R.string.stats_topics_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(sortedTopics, key = { it.deck.id }) { deckItem ->
            TopicStatRow(
                deckWithBricks = deckItem,
                animationProgress = animationProgress,
                onClick = { onSelectDeck(deckItem) }
            )
        }
    }
}

@Composable
private fun OverallDonutStatsCard(
    mastered: Int,
    inProgress: Int,
    notLearned: Int,
    totalTopics: Int,
    theoryMastered: Int,
    theoryTotal: Int,
    worksheetMastered: Int,
    worksheetTotal: Int,
    animationProgress: Float
) {
    val brickColors = LocalBrickColors.current
    val total = (mastered + inProgress + notLearned).coerceAtLeast(1)
    val masteredPercent = ((mastered.toFloat() / total.toFloat()) * 100f).roundToInt()
    val donutDesc = stringResource(R.string.stats_donut_desc, masteredPercent)

    val masteredColor = brickColors.masteredAccent
    val inProgressColor = brickColors.inProgressAccent
    val notLearnedColor = brickColors.notLearnedAccent
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_donut_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.stats_overall_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.stats_overall_summary, mastered, total, totalTopics),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(136.dp)
                        .semantics { contentDescription = donutDesc }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeWidth = 18.dp.toPx()
                        val diameter = size.minDimension - strokeWidth
                        val topLeft = Offset(
                            x = (size.width - diameter) / 2f,
                            y = (size.height - diameter) / 2f
                        )
                        val arcSize = Size(diameter, diameter)

                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth)
                        )

                        val segments = listOf(
                            mastered to masteredColor,
                            inProgress to inProgressColor,
                            notLearned to notLearnedColor
                        ).filter { it.first > 0 }

                        val gapDegrees = if (segments.size > 1) 5f else 0f
                        val totalGap = gapDegrees * segments.size
                        val usableDegrees = (360f - totalGap) * animationProgress

                        var currentStart = -90f
                        segments.forEach { (count, color) ->
                            val sweep = usableDegrees * (count.toFloat() / total.toFloat())
                            if (sweep > 0.5f) {
                                drawArc(
                                    color = color,
                                    startAngle = currentStart,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                )
                            }
                            currentStart += sweep + gapDegrees
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${(masteredPercent * animationProgress).roundToInt()}%",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.stats_mastered_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatLegendRow(
                        color = masteredColor,
                        label = stringResource(R.string.stats_mastered_label),
                        count = mastered,
                        total = total
                    )
                    StatLegendRow(
                        color = inProgressColor,
                        label = stringResource(R.string.stats_in_progress_label),
                        count = inProgress,
                        total = total
                    )
                    StatLegendRow(
                        color = notLearnedColor,
                        label = stringResource(R.string.stats_not_learned_label),
                        count = notLearned,
                        total = total
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (theoryTotal > 0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(
                                    R.string.stats_type_theory_count,
                                    theoryMastered,
                                    theoryTotal
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (worksheetTotal > 0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Assignment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(
                                    R.string.stats_type_worksheet_count,
                                    worksheetMastered,
                                    worksheetTotal
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatLegendRow(
    color: Color,
    label: String,
    count: Int,
    total: Int
) {
    val pct = ((count.toFloat() / total.coerceAtLeast(1).toFloat()) * 100f).roundToInt()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = "$count ($pct%)",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SubjectStackedBarChartCard(
    entries: List<SubjectChartEntry>,
    animationProgress: Float,
    onSelectSubject: (String) -> Unit
) {
    val brickColors = LocalBrickColors.current

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_subject_chart_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.stats_subjects_chart_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.stats_subjects_chart_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            entries.forEach { entry ->
                val pct = if (entry.total > 0) {
                    ((entry.mastered.toFloat() / entry.total.toFloat()) * 100f).roundToInt()
                } else {
                    0
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    onClick = { onSelectSubject(entry.subject) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("stats_subject_row_${entry.subject}")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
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
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = entry.subject,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${entry.mastered}/${entry.total} ($pct%)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = brickColors.masteredAccent
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        StackedHorizontalProgressCanvas(
                            mastered = entry.mastered,
                            inProgress = entry.inProgress,
                            notLearned = entry.notLearned,
                            animationProgress = animationProgress,
                            heightDp = 12f
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StackedHorizontalProgressCanvas(
    mastered: Int,
    inProgress: Int,
    notLearned: Int,
    animationProgress: Float,
    heightDp: Float
) {
    val brickColors = LocalBrickColors.current
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val tickColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val masteredColor = brickColors.masteredAccent
    val inProgressColor = brickColors.inProgressAccent

    val total = (mastered + inProgress + notLearned).coerceAtLeast(1).toFloat()

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
    ) {
        val radius = size.height / 2f
        val corner = CornerRadius(radius, radius)

        // Draw track for full width (represents remaining/unlearned space)
        drawRoundRect(
            color = trackColor,
            size = size,
            cornerRadius = corner
        )

        val masteredW = size.width * (mastered / total) * animationProgress
        val inProgressW = size.width * (inProgress / total) * animationProgress

        // Active progress (in-progress + mastered)
        val combinedActive = (masteredW + inProgressW).coerceAtMost(size.width)
        if (combinedActive > 0f) {
            drawRoundRect(
                color = inProgressColor,
                size = Size(combinedActive, size.height),
                cornerRadius = corner
            )
        }
        if (masteredW > 0f) {
            drawRoundRect(
                color = masteredColor,
                size = Size(masteredW.coerceAtMost(size.width), size.height),
                cornerRadius = corner
            )
        }

        // Subtle quartile markers at 25%, 50%, 75%
        listOf(0.25f, 0.5f, 0.75f).forEach { fraction ->
            val x = size.width * fraction
            drawLine(
                color = tickColor,
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = 1.dp.toPx()
            )
        }
    }
}

private data class DifficultyBarStat(
    val entry: DifficultyChartEntry,
    val shareFraction: Float,
    val sharePercent: Int
)

private fun computeDifficultyBarStats(entries: List<DifficultyChartEntry>): List<DifficultyBarStat> {
    val totalAll = entries.sumOf { it.total }
    if (totalAll <= 0) {
        return entries.map { DifficultyBarStat(entry = it, shareFraction = 0f, sharePercent = 0) }
    }
    val rawPcts = entries.map { (it.total.toDouble() / totalAll.toDouble()) * 100.0 }
    val floored = rawPcts.map { kotlin.math.floor(it).toInt() }.toMutableList()
    var remainderPoints = 100 - floored.sum()
    val indicesByRemainder = rawPcts.indices.sortedByDescending { rawPcts[it] - floored[it] }
    var cursor = 0
    while (remainderPoints > 0 && indicesByRemainder.isNotEmpty()) {
        val targetIdx = indicesByRemainder[cursor % indicesByRemainder.size]
        floored[targetIdx] += 1
        remainderPoints -= 1
        cursor += 1
    }
    return entries.mapIndexed { idx, entry ->
        DifficultyBarStat(
            entry = entry,
            shareFraction = (entry.total.toFloat() / totalAll.toFloat()).coerceIn(0f, 1f),
            sharePercent = floored[idx]
        )
    }
}

@Composable
private fun DifficultyColumnChartCard(
    entries: List<DifficultyChartEntry>,
    animationProgress: Float
) {
    val brickColors = LocalBrickColors.current
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
    val unlearnedBarFill = brickColors.notLearnedAccent.copy(alpha = 0.22f)
    val unlearnedBarBorder = brickColors.notLearnedAccent.copy(alpha = 0.55f)
    val masteredColor = brickColors.masteredAccent
    val inProgressColor = brickColors.inProgressAccent
    val stats = remember(entries) { computeDifficultyBarStats(entries) }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_difficulty_chart_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.stats_difficulty_chart_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.stats_difficulty_chart_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Point count & exact percentage share above each column
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 38.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                stats.forEach { stat ->
                    Text(
                        text = "${stat.entry.total} · ${stat.sharePercent}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Y-axis percentage labels + vertical bar chart
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .width(38.dp)
                        .height(148.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "100%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "50%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "0%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(148.dp)
                ) {
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    listOf(0f, 0.5f, 1f).forEach { ratio ->
                        val y = size.height * (1f - ratio)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = if (ratio > 0f) dashEffect else null
                        )
                    }

                    val slotWidth = size.width / stats.size.coerceAtLeast(1)
                    val barWidth = (slotWidth * 0.44f).coerceAtMost(56.dp.toPx())
                    val corner = CornerRadius(10.dp.toPx(), 10.dp.toPx())

                    stats.forEachIndexed { index, stat ->
                        val entry = stat.entry
                        val centerX = slotWidth * index + slotWidth / 2f
                        val left = centerX - barWidth / 2f

                        // Subtle full-height column backdrop
                        drawRoundRect(
                            color = trackColor,
                            topLeft = Offset(left, 0f),
                            size = Size(barWidth, size.height),
                            cornerRadius = corner
                        )

                        if (entry.total > 0 && stat.shareFraction > 0f) {
                            val totalHeight = (size.height * stat.shareFraction * animationProgress)
                                .coerceAtLeast(4.dp.toPx())
                            val masteredHeight = totalHeight * (entry.mastered.toFloat() / entry.total.toFloat())
                            val inProgressHeight = totalHeight * (entry.inProgress.toFloat() / entry.total.toFloat())

                            // Proportional bar for this difficulty tier's share of all bricks
                            drawRoundRect(
                                color = unlearnedBarFill,
                                topLeft = Offset(left, size.height - totalHeight),
                                size = Size(barWidth, totalHeight),
                                cornerRadius = corner
                            )
                            drawRoundRect(
                                color = unlearnedBarBorder,
                                topLeft = Offset(left, size.height - totalHeight),
                                size = Size(barWidth, totalHeight),
                                cornerRadius = corner,
                                style = Stroke(width = 1.25.dp.toPx())
                            )

                            // Active progress (in-progress + mastered) filling up from the bottom
                            val activeCombinedHeight = masteredHeight + inProgressHeight
                            if (activeCombinedHeight > 0f) {
                                drawRoundRect(
                                    color = inProgressColor,
                                    topLeft = Offset(left, size.height - activeCombinedHeight),
                                    size = Size(barWidth, activeCombinedHeight),
                                    cornerRadius = corner
                                )
                            }

                            // Mastered progress filling up from the bottom
                            if (masteredHeight > 0f) {
                                drawRoundRect(
                                    color = masteredColor,
                                    topLeft = Offset(left, size.height - masteredHeight),
                                    size = Size(barWidth, masteredHeight),
                                    cornerRadius = corner
                                )
                            }
                        }
                    }
                }
            }

            // Tier labels + mastery count below each column
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 38.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                stats.forEach { stat ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stat.entry.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "${stat.entry.mastered}/${stat.entry.total}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopicStatRow(
    deckWithBricks: DeckWithBricks,
    animationProgress: Float,
    onClick: () -> Unit
) {
    val brickColors = LocalBrickColors.current
    val bricks = deckWithBricks.bricks
    val mastered = bricks.count { it.status == BrickStatus.MASTERED }
    val inProgress = bricks.count { it.status == BrickStatus.IN_PROGRESS }
    val notLearned = bricks.count { it.status == BrickStatus.NOT_LEARNED }
    val total = bricks.size.coerceAtLeast(1)
    val pct = ((mastered.toFloat() / total.toFloat()) * 100f).roundToInt()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("stats_topic_row_${deckWithBricks.deck.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = deckWithBricks.deck.subject.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = deckWithBricks.deck.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "$mastered/${bricks.size} · $pct%",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (mastered == bricks.size && bricks.isNotEmpty()) {
                        brickColors.masteredAccent
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            StackedHorizontalProgressCanvas(
                mastered = mastered,
                inProgress = inProgress,
                notLearned = notLearned,
                animationProgress = animationProgress,
                heightDp = 8f
            )
        }
    }
}

@Composable
private fun StatisticsEmptyState(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = 84.dp)
            .testTag("stats_empty_state"),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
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
                        imageVector = Icons.Rounded.BarChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(14.dp)
                            .size(32.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.stats_empty_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.stats_empty_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
