package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DailyStudyStatEntity
import com.example.ui.StudyTimerUiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max

private data class StudyDayEntry(
    val day: String,
    val label: String,
    val seconds: Long,
    val isToday: Boolean
)

/**
 * Daily study quota progress, live session timer and a 7 day history bar chart.
 * Purely driven by [DailyStudyStatEntity] rows plus the running [StudyTimerUiState].
 */
@Composable
fun DailyStudyStatsCard(
    todaySeconds: Long,
    goalSeconds: Long,
    recentStats: List<DailyStudyStatEntity>,
    timer: StudyTimerUiState,
    onToggleTimer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val goal = goalSeconds.coerceAtLeast(60L)
    val todayMinutes = todaySeconds / 60L
    val goalMinutes = goal / 60L
    val fraction = (todaySeconds.toFloat() / goal.toFloat()).coerceIn(0f, 1f)
    val goalReached = todaySeconds >= goal

    var animateChart by remember { mutableStateOf(false) }
    LaunchedEffect(recentStats.size, todaySeconds > 0) {
        animateChart = true
    }
    val animationProgress by animateFloatAsState(
        targetValue = if (animateChart) 1f else 0f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "studyTimeChartReveal"
    )

    val locale = LocalConfiguration.current.locales[0]
    val history = remember(recentStats, todaySeconds, locale) {
        buildHistory(recentStats = recentStats, todaySeconds = todaySeconds, locale = locale)
    }
    val weekSeconds = remember(history) { history.sumOf { it.seconds } }

    val title = stringResource(R.string.stats_study_time_title)
    val todayLine = if (goalReached) {
        stringResource(R.string.stats_study_time_goal_reached, todayMinutes)
    } else {
        stringResource(R.string.stats_study_time_goal_progress, todayMinutes, goalMinutes)
    }
    val chartDesc = stringResource(R.string.stats_study_time_chart_desc, weekSeconds / 60L)

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("stats_study_time_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = onToggleTimer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("study_timer_toggle_button")
                ) {
                    Icon(
                        imageVector = if (timer.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (timer.isRunning) R.string.stats_study_time_pause
                            else R.string.stats_study_time_start
                        ),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = minutesText(todayMinutes),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (goalReached) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    Text(
                        text = todayLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                }

                QuotaProgressBar(
                    fraction = fraction,
                    goalReached = goalReached,
                    animationProgress = animationProgress
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (timer.isRunning) {
                        stringResource(R.string.stats_study_time_session, formatClock(timer.sessionSeconds))
                    } else {
                        stringResource(R.string.stats_study_time_week_total, weekSeconds / 60L)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.stats_study_time_goal_minutes, goalMinutes),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            HistoryBarChart(
                entries = history,
                goalSeconds = goal,
                animationProgress = animationProgress,
                contentDescription = chartDesc
            )
        }
    }
}

@Composable
private fun QuotaProgressBar(
    fraction: Float,
    goalReached: Boolean,
    animationProgress: Float
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val fillColor = if (goalReached) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.tertiary
    }
    val tickColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(14.dp)
    ) {
        val radius = size.height / 2f
        val corner = CornerRadius(radius, radius)
        drawRoundRect(color = trackColor, size = size, cornerRadius = corner)
        val fillWidth = size.width * fraction * animationProgress
        if (fillWidth > 0f) {
            drawRoundRect(
                color = fillColor,
                size = Size(fillWidth.coerceAtMost(size.width), size.height),
                cornerRadius = corner
            )
        }
        // Goal marker at 100% of the track
        drawLine(
            color = tickColor,
            start = Offset(size.width - 1.dp.toPx(), 0f),
            end = Offset(size.width - 1.dp.toPx(), size.height),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun HistoryBarChart(
    entries: List<StudyDayEntry>,
    goalSeconds: Long,
    animationProgress: Float,
    contentDescription: String
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    val barColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
    val todayBarColor = MaterialTheme.colorScheme.primary
    val goalLineColor = MaterialTheme.colorScheme.tertiary

    val maxSeconds = remember(entries, goalSeconds) {
        max(goalSeconds, entries.maxOfOrNull { it.seconds } ?: 0L).coerceAtLeast(60L)
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .semantics { this.contentDescription = contentDescription }
        ) {
            val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            val slotWidth = size.width / entries.size.coerceAtLeast(1)
            val barWidth = (slotWidth * 0.5f).coerceAtMost(40.dp.toPx())

            entries.forEachIndexed { index, entry ->
                val centerX = slotWidth * index + slotWidth / 2f
                val left = centerX - barWidth / 2f
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(left, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = corner
                )
                if (entry.seconds > 0L) {
                    val barHeight = (size.height * (entry.seconds.toFloat() / maxSeconds.toFloat()) *
                        animationProgress).coerceAtLeast(4.dp.toPx())
                    drawRoundRect(
                        color = if (entry.isToday) todayBarColor else barColor,
                        topLeft = Offset(left, size.height - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = corner
                    )
                }
            }

            // Daily quota reference line
            val goalY = size.height * (1f - goalSeconds.toFloat() / maxSeconds.toFloat())
            if (goalY >= 0f && goalY <= size.height) {
                drawLine(
                    color = goalLineColor,
                    start = Offset(0f, goalY),
                    end = Offset(size.width, goalY),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            entries.forEach { entry ->
                Text(
                    text = entry.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (entry.isToday) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private fun buildHistory(
    recentStats: List<DailyStudyStatEntity>,
    todaySeconds: Long,
    locale: Locale
): List<StudyDayEntry> {
    val storedByDay = recentStats.associate { it.day to it.totalSeconds }
    val keyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val labelFormat = SimpleDateFormat("EEE", locale)
    val today = Calendar.getInstance()
    return (6 downTo 0).map { offset ->
        val day = today.clone() as Calendar
        day.add(Calendar.DAY_OF_YEAR, -offset)
        val key = keyFormat.format(day.time)
        val seconds = if (offset == 0) {
            max(todaySeconds, storedByDay[key] ?: 0L)
        } else {
            storedByDay[key] ?: 0L
        }
        StudyDayEntry(
            day = key,
            label = labelFormat.format(day.time),
            seconds = seconds,
            isToday = offset == 0
        )
    }
}

/** Formats a session duration as `mm:ss` (or `h:mm:ss` beyond one hour). */
private fun formatClock(totalSeconds: Long): String {
    val seconds = totalSeconds.coerceAtLeast(0L)
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val secs = seconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, secs)
    }
}

@Composable
private fun minutesText(minutes: Long): String = when {
    minutes >= 60L -> stringResource(
        R.string.stats_study_time_hours,
        minutes / 60L,
        minutes % 60L
    )
    else -> stringResource(R.string.stats_study_time_minutes, ceil(minutes.toDouble()).toLong())
}
