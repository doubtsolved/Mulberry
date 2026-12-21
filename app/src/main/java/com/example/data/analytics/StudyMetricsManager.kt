package com.example.data.analytics

import android.content.Context
import android.util.Log
import com.example.data.analytics.model.StudyMetricsData
import com.example.data.analytics.model.StudySessionRecord
import com.example.data.schedule.model.ReadingHistoryIndex
import com.example.util.MulberryStorageManager
import com.example.util.slugify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Derives all Study Dashboard analytics directly from /sdcard/Mulberry/reading_history.json.
 * Legacy study_analytics_metrics.json and hardcoded demo seeds have been removed.
 */
class StudyMetricsManager private constructor(private val appContext: Context) {

    companion object {
        private const val TAG = "StudyMetricsManager"
        private const val LEGACY_METRICS_FILE_NAME = "study_analytics_metrics.json"

        @Volatile
        private var instance: StudyMetricsManager? = null

        fun getInstance(context: Context): StudyMetricsManager {
            return instance ?: synchronized(this) {
                instance ?: StudyMetricsManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _metrics = MutableStateFlow(StudyMetricsData())
    val metrics: StateFlow<StudyMetricsData> = _metrics.asStateFlow()

    init {
        scope.launch {
            runCatching {
                val legacyFile = File(appContext.filesDir, LEGACY_METRICS_FILE_NAME)
                if (legacyFile.exists()) legacyFile.delete()
            }
            val initialHistory = MulberryStorageManager.loadReadingHistory(appContext)
            _metrics.value = computeMetricsFromReadingHistory(initialHistory)

            MulberryStorageManager.readingHistoryFlow.collectLatest { history ->
                _metrics.value = computeMetricsFromReadingHistory(history)
            }
        }
    }

    fun refresh() {
        scope.launch {
            val history = MulberryStorageManager.loadReadingHistory(appContext)
            _metrics.value = computeMetricsFromReadingHistory(history)
        }
    }

    private fun computeMetricsFromReadingHistory(history: ReadingHistoryIndex): StudyMetricsData {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val booksBySlug = history.books.associateBy { it.bookSlug }

        // Pre-populate current week's Mon-Sun dates with 0 minutes
        val dailyMinutesMap = mutableMapOf<String, Int>()
        for (i in 0 until 7) {
            val c = Calendar.getInstance().apply {
                firstDayOfWeek = Calendar.MONDAY
                set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_YEAR, i)
            }
            dailyMinutesMap[dateFormat.format(c.time)] = 0
        }

        val dailySecondsByDate = mutableMapOf<String, Long>()
        val subjectSecondsMap = mutableMapOf<String, Long>()
        var totalSecondsFromLogs = 0L
        var totalPagesFromLogs = 0

        for (log in history.logs) {
            val timestamp = if (log.endedAtEpochMillis > 0L) log.endedAtEpochMillis else log.startedAtEpochMillis
            if (timestamp <= 0L) continue
            val dateStr = dateFormat.format(Date(timestamp))
            val seconds = log.durationSeconds.coerceAtLeast(0L)
            totalSecondsFromLogs += seconds
            totalPagesFromLogs += log.pagesVisitedCount.coerceAtLeast(0)

            dailySecondsByDate[dateStr] = (dailySecondsByDate[dateStr] ?: 0L) + seconds

            val rawSubject = log.subject.ifBlank {
                booksBySlug[log.bookSlug]?.subject ?: "Medical Core"
            }
            val effectiveSubject = if (rawSubject.isBlank() || rawSubject.equals("General", ignoreCase = true)) {
                "Medical Core"
            } else {
                rawSubject
            }
            subjectSecondsMap[effectiveSubject] = (subjectSecondsMap[effectiveSubject] ?: 0L) + seconds
        }

        val totalSecondsFromBooks = history.books.sumOf { it.totalTimeSeconds.coerceAtLeast(0L) }
        val effectiveTotalSeconds = maxOf(totalSecondsFromLogs, totalSecondsFromBooks)
        val totalStudyMinutes = if (effectiveTotalSeconds > 0L) {
            (effectiveTotalSeconds / 60L).coerceAtLeast(1L)
        } else {
            0L
        }

        for ((dateStr, secs) in dailySecondsByDate) {
            val mins = if (secs > 0L) (secs / 60L).toInt().coerceAtLeast(1) else 0
            dailyMinutesMap[dateStr] = mins
        }

        val subjectMinutesMap = mutableMapOf<String, Int>()
        for ((subj, secs) in subjectSecondsMap) {
            val mins = if (secs > 0L) (secs / 60L).toInt().coerceAtLeast(1) else 0
            if (mins > 0) {
                subjectMinutesMap[subj] = mins
            }
        }
        if (subjectMinutesMap.isEmpty() && history.books.isNotEmpty()) {
            for (bookState in history.books) {
                if (bookState.totalTimeSeconds > 0L || bookState.lastReadPage > 1) {
                    val subj = if (bookState.subject.isNotBlank() && !bookState.subject.equals("General", ignoreCase = true)) {
                        bookState.subject
                    } else {
                        "Medical Core"
                    }
                    val mins = (bookState.totalTimeSeconds / 60L).toInt().coerceAtLeast(1)
                    subjectMinutesMap[subj] = (subjectMinutesMap[subj] ?: 0) + mins
                }
            }
        }

        val totalPagesFromBooks = history.books
            .filter { it.lastReadEpochMillis > 0L }
            .sumOf { it.lastReadPage.coerceAtLeast(0) }
        val effectiveTotalPages = maxOf(totalPagesFromLogs, totalPagesFromBooks)

        val readingVelocity = if (effectiveTotalPages > 0 && totalStudyMinutes > 0L) {
            (totalStudyMinutes.toFloat() / effectiveTotalPages.toFloat()).coerceIn(0.2f, 30.0f)
        } else {
            0f
        }

        val activeDateStrings = mutableSetOf<String>()
        activeDateStrings.addAll(dailySecondsByDate.keys)
        for (bookState in history.books) {
            if (bookState.lastReadEpochMillis > 0L) {
                activeDateStrings.add(dateFormat.format(Date(bookState.lastReadEpochMillis)))
            }
        }

        val (currentStreak, bestStreak, lastStudyDate) = calculateStreaks(activeDateStrings, dateFormat)

        val recentSessions = history.logs
            .sortedByDescending { if (it.endedAtEpochMillis > 0L) it.endedAtEpochMillis else it.startedAtEpochMillis }
            .take(20)
            .map { log ->
                val rawSubj = log.subject.ifBlank {
                    booksBySlug[log.bookSlug]?.subject ?: "Medical Core"
                }
                val subj = if (rawSubj.isBlank() || rawSubj.equals("General", ignoreCase = true)) "Medical Core" else rawSubj
                val mins = if (log.durationSeconds > 0L) (log.durationSeconds / 60L).toInt().coerceAtLeast(1) else 1
                val ts = if (log.endedAtEpochMillis > 0L) log.endedAtEpochMillis else log.startedAtEpochMillis
                StudySessionRecord(
                    id = log.logId,
                    bookTitle = log.bookTitle.ifBlank { booksBySlug[log.bookSlug]?.bookTitle ?: "Medical Textbook" },
                    subject = subj,
                    durationMinutes = mins,
                    pagesRead = log.pagesVisitedCount.coerceAtLeast(1),
                    timestampEpochMillis = ts
                )
            }

        return StudyMetricsData(
            version = 1,
            totalStudyMinutes = totalStudyMinutes,
            currentStreakDays = currentStreak,
            bestStreakDays = bestStreak,
            lastStudyDate = lastStudyDate,
            totalPagesRead = effectiveTotalPages,
            readingVelocityMinPerPage = readingVelocity,
            dailyMinutes = dailyMinutesMap,
            subjectMinutes = subjectMinutesMap,
            recentSessions = recentSessions
        )
    }

    private fun calculateStreaks(
        activeDates: Set<String>,
        dateFormat: SimpleDateFormat
    ): Triple<Int, Int, String> {
        if (activeDates.isEmpty()) return Triple(0, 0, "")
        val sortedDates = activeDates.sorted()
        val lastStudyDate = sortedDates.last()

        val parsedEpochDays = sortedDates.mapNotNull { str ->
            runCatching {
                val d = dateFormat.parse(str) ?: return@mapNotNull null
                val cal = Calendar.getInstance().apply {
                    time = d
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                (cal.timeInMillis / 86_400_000L).toInt()
            }.getOrNull()
        }.distinct().sorted()

        if (parsedEpochDays.isEmpty()) return Triple(0, 0, lastStudyDate)

        var bestStreak = 1
        var runningStreak = 1
        for (i in 1 until parsedEpochDays.size) {
            if (parsedEpochDays[i] == parsedEpochDays[i - 1] + 1) {
                runningStreak++
                if (runningStreak > bestStreak) bestStreak = runningStreak
            } else {
                runningStreak = 1
            }
        }

        val todayStr = dateFormat.format(Date())
        val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val yesterdayStr = dateFormat.format(yesterdayCal.time)

        var currentStreak = 0
        if (activeDates.contains(todayStr) || activeDates.contains(yesterdayStr)) {
            val checkCal = Calendar.getInstance()
            if (!activeDates.contains(todayStr)) {
                checkCal.add(Calendar.DAY_OF_YEAR, -1)
            }
            while (activeDates.contains(dateFormat.format(checkCal.time))) {
                currentStreak++
                checkCal.add(Calendar.DAY_OF_YEAR, -1)
            }
        }
        bestStreak = maxOf(bestStreak, currentStreak)
        return Triple(currentStreak, bestStreak, lastStudyDate)
    }

    suspend fun recordStudySession(
        bookTitle: String,
        subject: String,
        durationMinutes: Int,
        pagesRead: Int
    ): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                val slug = bookTitle.slugify().ifEmpty { "study_session" }
                val existingState = MulberryStorageManager.getBookReadingState(appContext, slug, bookTitle)
                val startPage = existingState?.lastReadPage?.coerceAtLeast(1) ?: 1
                val endPage = startPage + pagesRead.coerceAtLeast(1) - 1
                val totalPages = maxOf(existingState?.totalPages ?: 100, endPage)

                MulberryStorageManager.recordReadingActivity(
                    context = appContext,
                    bookSlug = existingState?.bookSlug ?: slug,
                    bookTitle = bookTitle,
                    subject = subject,
                    lastReadPage = endPage,
                    totalPages = totalPages,
                    durationSeconds = (durationMinutes.coerceAtLeast(1) * 60L),
                    startPage = startPage,
                    endPage = endPage,
                    pagesVisitedCount = pagesRead.coerceAtLeast(1)
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed logging study session to reading_history.json", e)
            }
        }
    }
}
