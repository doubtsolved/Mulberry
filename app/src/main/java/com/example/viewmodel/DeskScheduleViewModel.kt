package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MulberryDatabase
import com.example.data.model.BookEntity
import com.example.data.schedule.ScheduleRepository
import com.example.data.schedule.model.ReadingSession
import com.example.data.schedule.model.ScheduleVaultFile
import com.mulberry.app.analytics.MulberryAnalytics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

class DeskScheduleViewModel(private val app: Application) : AndroidViewModel(app) {

    private val scheduleRepo = ScheduleRepository.getInstance(app)
    private val db = MulberryDatabase.getInstance(app)

    val scheduleState: StateFlow<ScheduleVaultFile> = scheduleRepo.scheduleState

    private val downloadManager = com.example.util.BookDownloadManager.getInstance(app, db.bookDao())

    val downloadedBooks: StateFlow<List<BookEntity>> = combine(
        db.bookDao().getDownloadedBooks(),
        com.example.util.MulberryStorageManager.readingHistoryFlow
    ) { books, history ->
        books.map { com.example.util.MulberryStorageManager.applyReadingHistoryToBook(it, history) }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allCatalogBooks: StateFlow<List<BookEntity>> = combine(
        db.bookDao().getAllBooks(),
        com.example.util.MulberryStorageManager.readingHistoryFlow
    ) { books, history ->
        books.map { com.example.util.MulberryStorageManager.applyReadingHistoryToBook(it, history) }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun deleteDownloadedBook(book: BookEntity) {
        viewModelScope.launch {
            downloadManager.deleteDownload(book)
        }
    }

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    init {
        // Synchronize physical /sdcard/Mulberry/ storage and reading_history.json with database immediately
        viewModelScope.launch(Dispatchers.IO) {
            com.example.util.MulberryStorageManager.loadReadingHistory(app)
            com.example.util.MulberryStorageManager.syncDiskWithDatabase(app, db.bookDao())
            scheduleRepo.loadSchedule()
        }
    }

    // Date Bounds Helpers
    private fun getTodayBounds(): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfToday = cal.timeInMillis

        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        val endOfToday = cal.timeInMillis

        return Pair(startOfToday, endOfToday)
    }

    private fun getTomorrowBounds(): Pair<Long, Long> {
        val (_, endOfToday) = getTodayBounds()
        val cal = Calendar.getInstance().apply {
            timeInMillis = endOfToday + 1L
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfTomorrow = cal.timeInMillis

        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        val endOfTomorrow = cal.timeInMillis

        return Pair(startOfTomorrow, endOfTomorrow)
    }

    // Active Today Sessions (Scheduled for today, or overdue from past, not completed)
    val activeTodaySessions: StateFlow<List<ReadingSession>> = scheduleState.map { file ->
        val (_, endOfToday) = getTodayBounds()
        file.sessions
            .filter { !it.isCompleted && it.scheduledEpochMillis <= endOfToday }
            .sortedBy { it.snoozedUntilEpochMillis ?: it.scheduledEpochMillis }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Completed Today Sessions
    val completedTodaySessions: StateFlow<List<ReadingSession>> = scheduleState.map { file ->
        val (startOfToday, endOfToday) = getTodayBounds()
        file.sessions
            .filter { it.isCompleted && (it.completedEpochMillis ?: it.scheduledEpochMillis) in startOfToday..endOfToday }
            .sortedByDescending { it.completedEpochMillis ?: it.scheduledEpochMillis }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Tomorrow Sessions (Not completed)
    val tomorrowSessions: StateFlow<List<ReadingSession>> = scheduleState.map { file ->
        val (startOfTomorrow, endOfTomorrow) = getTomorrowBounds()
        file.sessions
            .filter { !it.isCompleted && it.scheduledEpochMillis in startOfTomorrow..endOfTomorrow }
            .sortedBy { it.scheduledEpochMillis }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Upcoming Sessions (After tomorrow, not completed)
    val upcomingSessions: StateFlow<List<ReadingSession>> = scheduleState.map { file ->
        val (_, endOfTomorrow) = getTomorrowBounds()
        file.sessions
            .filter { !it.isCompleted && it.scheduledEpochMillis > endOfTomorrow }
            .sortedBy { it.scheduledEpochMillis }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Weekly Pacing Metrics
    val weeklyGoalPages: StateFlow<Int> = scheduleState.map { file ->
        file.weeklyGoalPages.coerceAtLeast(10)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 200)

    val weeklyGoalMinutes: StateFlow<Int> = scheduleState.map { file ->
        file.weeklyGoalMinutes.coerceAtLeast(30)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 420)

    private fun getCurrentWeekBounds(): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfWeek = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, 6)
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        val endOfWeek = cal.timeInMillis
        return Pair(startOfWeek, endOfWeek)
    }

    val weeklyCompletedPages: StateFlow<Int> = combine(
        scheduleState,
        com.example.util.MulberryStorageManager.readingHistoryFlow
    ) { file, history ->
        val (startOfWeek, endOfWeek) = getCurrentWeekBounds()
        val weekLogs = history.logs.filter { log ->
            val ts = if (log.endedAtEpochMillis > 0L) log.endedAtEpochMillis else log.startedAtEpochMillis
            ts in startOfWeek..endOfWeek
        }
        val loggedSessionIds = weekLogs.mapNotNull { it.sessionId }.toSet()
        val pagesFromHistory = weekLogs.sumOf { it.pagesVisitedCount.coerceAtLeast(0) }
        val unloggedSessionPages = file.sessions
            .filter {
                it.isCompleted &&
                    it.id !in loggedSessionIds &&
                    (it.completedEpochMillis ?: it.scheduledEpochMillis) in startOfWeek..endOfWeek
            }
            .sumOf { if (it.actualPagesRead > 0) it.actualPagesRead else it.totalPages }
        val weekKey = scheduleRepo.getCurrentWeekKey()
        val scheduleTotal = scheduleRepo.getWeeklyCompletedPages(file.sessions, file.extraWeeklyPages[weekKey] ?: 0)
        maxOf(pagesFromHistory + unloggedSessionPages, scheduleTotal)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val weeklyCompletedMinutes: StateFlow<Int> = combine(
        scheduleState,
        com.example.util.MulberryStorageManager.readingHistoryFlow
    ) { file, history ->
        val (startOfWeek, endOfWeek) = getCurrentWeekBounds()
        val weekLogs = history.logs.filter { log ->
            val ts = if (log.endedAtEpochMillis > 0L) log.endedAtEpochMillis else log.startedAtEpochMillis
            ts in startOfWeek..endOfWeek
        }
        val loggedSessionIds = weekLogs.mapNotNull { it.sessionId }.toSet()
        val secondsFromHistory = weekLogs.sumOf { it.durationSeconds.coerceAtLeast(0L) }
        val minutesFromHistory = if (secondsFromHistory > 0L) {
            (secondsFromHistory / 60L).toInt().coerceAtLeast(1)
        } else {
            0
        }
        val unloggedSessionMinutes = file.sessions
            .filter {
                it.isCompleted &&
                    it.id !in loggedSessionIds &&
                    (it.completedEpochMillis ?: it.scheduledEpochMillis) in startOfWeek..endOfWeek
            }
            .sumOf { if (it.actualDurationMinutes > 0) it.actualDurationMinutes else it.plannedDurationMinutes }
        val scheduleMinutes = scheduleRepo.getWeeklyCompletedMinutes(file.sessions)
        maxOf(minutesFromHistory + unloggedSessionMinutes, scheduleMinutes)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val weeklyPlannedPages: StateFlow<Int> = scheduleState.map { file ->
        scheduleRepo.getWeeklyPlannedPages(file.sessions)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val weeklyProgressPercent: StateFlow<Int> = combine(weeklyCompletedPages, weeklyGoalPages) { completed, goal ->
        if (goal <= 0) 0 else ((completed.toFloat() / goal.toFloat()) * 100f).toInt().coerceIn(0, 100)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val todayPagesCount: StateFlow<Int> = activeTodaySessions.map { sessions ->
        sessions.sumOf { it.totalPages }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    // Actions
    fun addSession(
        book: BookEntity,
        startPage: Int,
        endPage: Int,
        scheduledEpochMillis: Long,
        reminderMinutesBefore: Int,
        microNote: String
    ) {
        val totalPages = (endPage - startPage + 1).coerceAtLeast(1)
        val plannedMinutes = totalPages * 2
        val canonicalSlug = com.example.util.MulberryStorageManager.resolveCanonicalSlug(
            slug = book.slug,
            title = book.title,
            filePath = book.binFilePath.ifEmpty { book.uriString },
            bookId = book.id
        )
        val session = ReadingSession(
            bookSlug = canonicalSlug,
            bookTitle = book.title,
            subject = book.subject.ifEmpty { "General" },
            resourceType = book.type.ifEmpty { "BOOK" },
            startPage = startPage,
            endPage = endPage,
            plannedDurationMinutes = plannedMinutes,
            scheduledEpochMillis = scheduledEpochMillis,
            reminderMinutesBefore = reminderMinutesBefore,
            microNote = microNote.trim()
        )
        viewModelScope.launch {
            scheduleRepo.addSession(session)
            MulberryAnalytics.logStudyGoalCreated(
                subject = book.subject.ifEmpty { "General" },
                chapter = book.title,
                pageCount = totalPages
            )
        }
    }

    fun editSession(updatedSession: ReadingSession) {
        viewModelScope.launch(Dispatchers.IO) {
            scheduleRepo.updateSession(updatedSession)
        }
    }

    fun snoozeSession(sessionId: String, minutes: Int = 30) {
        viewModelScope.launch(Dispatchers.IO) {
            scheduleRepo.snoozeSession(sessionId, minutes)
            MulberryAnalytics.logStudySessionRescheduled(delayMinutes = minutes)
        }
    }

    fun markCompleted(sessionId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val session = scheduleRepo.scheduleState.value.sessions.find { it.id == sessionId }
            scheduleRepo.markCompleted(sessionId)
            if (session != null) {
                val book = db.bookDao().getBookBySlug(session.bookSlug)
                    ?: db.bookDao().getAllBooksSync().find { it.title.equals(session.bookTitle, ignoreCase = true) }
                val effectiveSubject = book?.subject?.ifEmpty { session.subject.ifEmpty { "General" } } ?: session.subject.ifEmpty { "General" }
                MulberryAnalytics.logStudyGoalCompleted(
                    subject = effectiveSubject,
                    chapter = session.bookTitle
                )
                val canonicalSlug = com.example.util.MulberryStorageManager.resolveCanonicalSlug(
                    slug = book?.slug?.ifEmpty { session.bookSlug } ?: session.bookSlug,
                    title = book?.title?.ifEmpty { session.bookTitle } ?: session.bookTitle,
                    filePath = book?.binFilePath?.ifEmpty { book.uriString } ?: "",
                    bookId = book?.id ?: -1
                )
                val totalPages = maxOf(book?.pageCount ?: 0, session.endPage, 1)
                val targetPage = session.endPage.coerceIn(1, totalPages)
                com.example.util.MulberryStorageManager.flushReadingProgressAsync(
                    context = app,
                    bookSlug = canonicalSlug,
                    bookTitle = book?.title?.ifEmpty { session.bookTitle } ?: session.bookTitle,
                    subject = effectiveSubject,
                    bookId = book?.id ?: -1,
                    bookPath = book?.binFilePath?.ifEmpty { book.uriString } ?: "",
                    lastReadPage = targetPage,
                    totalPages = totalPages,
                    deltaDurationSeconds = (session.plannedDurationMinutes * 60L),
                    startPage = session.startPage,
                    endPage = session.endPage,
                    pagesVisitedCount = session.totalPages,
                    sessionId = session.id,
                    sessionLogId = "session_${session.id}"
                )
            }
        }
    }

    fun toggleCompleted(sessionId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val session = scheduleRepo.scheduleState.value.sessions.find { it.id == sessionId } ?: return@launch
            val willBeCompleted = !session.isCompleted
            scheduleRepo.toggleCompleted(sessionId)

            val book = db.bookDao().getBookBySlug(session.bookSlug)
                ?: db.bookDao().getAllBooksSync().find { it.title.equals(session.bookTitle, ignoreCase = true) }
            val effectiveSubject = book?.subject?.ifEmpty { session.subject.ifEmpty { "General" } } ?: session.subject.ifEmpty { "General" }

            if (willBeCompleted) {
                MulberryAnalytics.logStudyGoalCompleted(
                    subject = effectiveSubject,
                    chapter = session.bookTitle
                )
                val canonicalSlug = com.example.util.MulberryStorageManager.resolveCanonicalSlug(
                    slug = book?.slug?.ifEmpty { session.bookSlug } ?: session.bookSlug,
                    title = book?.title?.ifEmpty { session.bookTitle } ?: session.bookTitle,
                    filePath = book?.binFilePath?.ifEmpty { book.uriString } ?: "",
                    bookId = book?.id ?: -1
                )
                val totalPages = maxOf(book?.pageCount ?: 0, session.endPage, 1)
                val targetPage = session.endPage.coerceIn(1, totalPages)
                com.example.util.MulberryStorageManager.flushReadingProgressAsync(
                    context = app,
                    bookSlug = canonicalSlug,
                    bookTitle = book?.title?.ifEmpty { session.bookTitle } ?: session.bookTitle,
                    subject = effectiveSubject,
                    bookId = book?.id ?: -1,
                    bookPath = book?.binFilePath?.ifEmpty { book.uriString } ?: "",
                    lastReadPage = targetPage,
                    totalPages = totalPages,
                    deltaDurationSeconds = (session.plannedDurationMinutes * 60L),
                    startPage = session.startPage,
                    endPage = session.endPage,
                    pagesVisitedCount = session.totalPages,
                    sessionId = session.id,
                    sessionLogId = "session_${session.id}"
                )
            }
        }
    }

    fun bumpSession(sessionId: String, daysToAdd: Int = 1) {
        viewModelScope.launch(Dispatchers.IO) {
            scheduleRepo.bumpSession(sessionId, daysToAdd)
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            scheduleRepo.deleteSession(sessionId)
        }
    }

    fun updateWeeklyGoal(newGoalPages: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            scheduleRepo.updateWeeklyGoal(newGoalPages)
            val targetHours = (newGoalPages / 30f)
            MulberryAnalytics.logWeeklyGoalUpdated(targetHours = targetHours)
        }
    }

    fun updateWeeklyGoalMinutes(newGoalMinutes: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            scheduleRepo.updateWeeklyGoalMinutes(newGoalMinutes)
            val targetHours = newGoalMinutes / 60f
            MulberryAnalytics.logWeeklyGoalUpdated(targetHours = targetHours)
        }
    }

    fun reload() {
        if (_isRefreshing.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isRefreshing.value = true
            try {
                com.example.util.MulberryStorageManager.loadReadingHistory(getApplication())
                com.example.util.MulberryStorageManager.syncDiskWithDatabase(getApplication(), db.bookDao())
                scheduleRepo.loadSchedule()
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                delay(300)
                _isRefreshing.value = false
            }
        }
    }
}
