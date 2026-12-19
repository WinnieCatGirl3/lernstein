package com.example.data

import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "StudyTimer"
private const val FLUSH_EVERY_SECONDS = 30L

/**
 * Automatic tracking pauses after this long without any user interaction while
 * the app stays in the foreground (leaving the app pauses immediately).
 */
private const val AUTO_IDLE_TIMEOUT_MS = 5 * 60_000L

/**
 * Tracks active study time and persists it into [daily_study_stats].
 *
 * Tracking is fully automatic: time counts while the app is in the foreground
 * and the user interacted within the last [AUTO_IDLE_TIMEOUT_MS] (any touch
 * resets the idle window via [noteInteraction]). Leaving the app or going idle
 * pauses tracking and flushes immediately - no manual start/stop needed.
 *
 * Accumulated seconds are flushed into Room every [FLUSH_EVERY_SECONDS] seconds
 * (and on pause) so the daily quota, statistics and history chart stay fresh
 * without hammering the database.
 *
 * The timer also detects local midnight rollover and [onDailyGoalReached] fires
 * exactly once per day when the configured quota is first crossed.
 */
class StudyTimer(
    private val dao: StudyDao,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _sessionSeconds = MutableStateFlow(0L)
    val sessionSeconds: StateFlow<Long> = _sessionSeconds.asStateFlow()

    private val _todaySeconds = MutableStateFlow(0L)
    val todaySeconds: StateFlow<Long> = _todaySeconds.asStateFlow()

    /** Daily quota in seconds; kept in sync with [NotificationSettingsConfig.dailyGoalSeconds]. */
    @Volatile
    var dailyGoalSeconds: Long =
        NotificationSettingsConfig.DEFAULT_DAILY_GOAL_MINUTES * 60L

    /** Invoked at most once per local day when the quota is crossed while running. */
    @Volatile
    var onDailyGoalReached: ((day: String, totalSeconds: Long) -> Unit)? = null

    private var tickerJob: Job? = null
    private var pendingSeconds = 0L
    private var currentDay: String = dayKey()
    private var goalReachedDay: String? = null

    /** Serializes [flush] so concurrent callers cannot count the same seconds twice. */
    private val flushMutex = Mutex()

    @Volatile
    private var appForeground = false

    @Volatile
    private var lastInteractionAt = 0L

    init {
        refreshToday()
    }

    /** Reloads today's persisted total (e.g. after start or a midnight rollover). */
    fun refreshToday() {
        scope.launch {
            runCatching {
                val day = dayKey()
                val stored = dao.getDailyStat(day)?.totalSeconds ?: 0L
                currentDay = day
                _todaySeconds.value = stored
                // Never re-fire the celebration for a goal that was already reached today.
                if (dailyGoalSeconds > 0 && stored >= dailyGoalSeconds) {
                    goalReachedDay = day
                }
            }.onFailure { Log.w(TAG, "Failed to load today's study time: ${it.message}") }
        }
    }

    fun start() {
        if (_isRunning.value) return
        lastInteractionAt = SystemClock.elapsedRealtime()
        _isRunning.value = true
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive && _isRunning.value) {
                delay(1000L)
                tick()
            }
        }
    }

    fun stop() {
        if (!_isRunning.value && pendingSeconds == 0L) return
        _isRunning.value = false
        tickerJob?.cancel()
        tickerJob = null
        scope.launch { flush() }
    }

    fun toggle() {
        if (_isRunning.value) stop() else start()
    }

    /** The app came to the foreground: resume automatic tracking. */
    fun onAppForeground() {
        appForeground = true
        noteInteraction()
    }

    /** The app left the foreground: pause and persist immediately. */
    fun onAppBackground() {
        appForeground = false
        stop()
    }

    /** Any user interaction keeps the automatic tracker alive (resets the idle window). */
    fun noteInteraction() {
        lastInteractionAt = SystemClock.elapsedRealtime()
        if (appForeground) start()
    }

    /**
     * Stops the timer, flushes pending seconds and releases the coroutine
     * scope. Call when the owner is destroyed so no ticker or flush job can
     * outlive it.
     */
    fun shutdown() {
        stop()
        // stop() flushes asynchronously; cancel only after that flush had its
        // chance so the last seconds are not lost.
        scope.launch {
            flush()
            scope.cancel()
        }
    }

    private suspend fun tick() {
        val today = dayKey()
        if (today != currentDay) {
            // Attribute everything tracked so far to the day it belongs to, then roll over.
            flush()
            currentDay = today
            _sessionSeconds.value = 0L
            runCatching { dao.getDailyStat(today)?.totalSeconds ?: 0L }
                .onSuccess { _todaySeconds.value = it }
                .onFailure { _todaySeconds.value = 0L }
            return
        }
        pendingSeconds += 1L
        _sessionSeconds.value += 1L
        if (pendingSeconds >= FLUSH_EVERY_SECONDS) {
            flush()
        }
        // Automatic mode: pause once the user stops interacting with the app.
        if (SystemClock.elapsedRealtime() - lastInteractionAt > AUTO_IDLE_TIMEOUT_MS) {
            stop()
        }
    }

    private suspend fun flush(): Unit = withContext(NonCancellable) {
        flushMutex.withLock {
            val seconds = pendingSeconds
            if (seconds <= 0L) return@withContext
            pendingSeconds = 0L
            val day = currentDay
            runCatching {
                val total = dao.addStudySeconds(day, seconds)
                _todaySeconds.value = total
                val goal = dailyGoalSeconds
                if (goal > 0 && total >= goal && goalReachedDay != day) {
                    goalReachedDay = day
                    onDailyGoalReached?.invoke(day, total)
                }
            }.onFailure { Log.w(TAG, "Failed to persist study time: ${it.message}") }
        }
    }

    companion object {
        /** Local day key (`yyyy-MM-dd`) used as primary key of `daily_study_stats`. */
        fun dayKey(date: Date = Date()): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)
    }
}
