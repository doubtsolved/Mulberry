package com.example.util

import android.content.Context
import android.os.Environment
import android.util.Log
import com.example.data.MulberryDatabase
import com.example.data.dao.BookDao
import com.example.data.model.BookEntity
import com.example.data.model.encodePreviewUrls
import com.example.data.model.previewUrls
import com.example.data.schedule.model.BookReadingState
import com.example.data.schedule.model.ReadingActivityLog
import com.example.data.schedule.model.ReadingHistoryIndex
import com.google.gson.GsonBuilder
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileReader
import java.io.FileWriter
import java.util.UUID

/**
 * Metadata record stored in /sdcard/Mulberry/downloaded_books.json
 * Contains complete catalog and file information to track offline textbooks.
 */
data class DownloadedBookMetadata(
    @SerializedName("id") val id: String,
    @SerializedName("title") val title: String,
    @SerializedName("author") val author: String = "",
    @SerializedName("edition") val edition: String = "",
    @SerializedName("prof") val prof: String = "",
    @SerializedName("year") val year: String = "",
    @SerializedName("subject") val subject: String = "",
    @SerializedName("type") val type: String = "",
    @SerializedName("tags") val tags: List<String> = emptyList(),
    @SerializedName("totalPages") val totalPages: Int = 0,
    @SerializedName("sizeMb") val sizeMb: Double = 0.0,
    @SerializedName("coverUrl") val coverUrl: String = "",
    @SerializedName("previewUrls") val previewUrls: List<String>? = null,
    @SerializedName("fileName") val fileName: String,
    @SerializedName("localPath") val localPath: String,
    @SerializedName("fileSizeBytes") val fileSizeBytes: Long = 0L,
    @SerializedName("downloadedAt") val downloadedAt: Long = System.currentTimeMillis(),
    @SerializedName("format") val format: String = "aes-256-gcm",
    @SerializedName("isEncrypted") val isEncrypted: Boolean = true,
    @SerializedName("uploader") val uploader: String = ""
)

/**
 * Root JSON structure for /sdcard/Mulberry/downloaded_books.json
 */
data class DownloadedBooksIndex(
    @SerializedName("version") val version: Int = 1,
    @SerializedName("updatedAt") val updatedAt: Long = System.currentTimeMillis(),
    @SerializedName("storageDirectory") val storageDirectory: String = "/sdcard/Mulberry",
    @SerializedName("totalBooks") val totalBooks: Int = 0,
    @SerializedName("books") val books: List<DownloadedBookMetadata> = emptyList()
)

/**
 * Metadata record stored in /sdcard/Mulberry/downloaded_external.json
 */
data class ExternalBookMetadata(
    @SerializedName("id") val id: String,
    @SerializedName("title") val title: String,
    @SerializedName("author") val author: String = "Local Import",
    @SerializedName("prof") val prof: String = "1st Prof",
    @SerializedName("subject") val subject: String = "Anatomy",
    @SerializedName("type") val type: String = "Standard Textbook",
    @SerializedName("totalPages") val totalPages: Int = 0,
    @SerializedName("sizeMb") val sizeMb: Double = 0.0,
    @SerializedName("localPath") val localPath: String,
    @SerializedName("coverUrl") val coverUrl: String,
    @SerializedName("isExternal") val isExternal: Boolean = true,
    @SerializedName("contributedStatus") val contributedStatus: String = "NONE"
)

/**
 * Root JSON structure for /sdcard/Mulberry/downloaded_external.json
 */
data class DownloadedExternalIndex(
    @SerializedName("version") val version: Int = 1,
    @SerializedName("updatedAt") val updatedAt: Long = System.currentTimeMillis(),
    @SerializedName("books") val books: List<ExternalBookMetadata> = emptyList()
)

/**
 * Individual reading session or milestone entry (retained for one-time migration only)
 */
data class ReadingSessionLog(
    @SerializedName("timestamp") val timestamp: Long = System.currentTimeMillis(),
    @SerializedName("startPage") val startPage: Int,
    @SerializedName("endPage") val endPage: Int,
    @SerializedName("pagesRead") val pagesRead: Int,
    @SerializedName("durationMinutes") val durationMinutes: Int = 0
)

/**
 * Legacy structured reading telemetry per book (retained for one-time migration only)
 */
data class BookReadingProgressRecord(
    @SerializedName("id") val id: String = "",
    @SerializedName("slug") val slug: String = "",
    @SerializedName("title") val title: String = "",
    @SerializedName("author") val author: String = "",
    @SerializedName("edition") val edition: String = "",
    @SerializedName("prof") val prof: String = "",
    @SerializedName("subject") val subject: String = "",
    @SerializedName("lastReadPage") val lastReadPage: Int = 0,
    @SerializedName("totalPages") val totalPages: Int = 0,
    @SerializedName("progressPercent") val progressPercent: Int = 0,
    @SerializedName("lastReadEpochMillis") val lastReadEpochMillis: Long = System.currentTimeMillis(),
    @SerializedName("cumulativePagesRead") val cumulativePagesRead: Int = 0,
    @SerializedName("isCompleted") val isCompleted: Boolean = false,
    @SerializedName("history") val history: List<ReadingSessionLog> = emptyList()
)

/**
 * Legacy root telemetry payload (retained for one-time migration only)
 */
data class ReadingProgressTelemetryIndex(
    @SerializedName("version") val version: Int = 1,
    @SerializedName("updatedAt") val updatedAt: Long = System.currentTimeMillis(),
    @SerializedName("storageDirectory") val storageDirectory: String = "/sdcard/Mulberry/.schedule",
    @SerializedName("totalBooksTracked") val totalBooksTracked: Int = 0,
    @SerializedName("totalPagesCompleted") val totalPagesCompleted: Int = 0,
    @SerializedName("books") val books: List<BookReadingProgressRecord> = emptyList()
)

/**
 * Manages physical offline storage and unified reading progress for Project Mulberry:
 * - Direct storage directory: /sdcard/Mulberry/
 * - Single source of truth for reading progress & history: /sdcard/Mulberry/reading_history.json
 * - Catalog-indexed tracking file: /sdcard/Mulberry/downloaded_books.json
 */
object MulberryStorageManager {
    private const val TAG = "MulberryStorageManager"
    const val TRACKING_FILE_NAME = "downloaded_books.json"
    const val STUDY_PLANNER_FILE_NAME = "study_planner.json"
    const val READING_HISTORY_FILE_NAME = "reading_history.json"
    const val EXTERNAL_TRACKING_FILE_NAME = "downloaded_external.json"

    private val gson by lazy {
        GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create()
    }

    private val historyMutex = Mutex()
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _readingHistoryFlow = MutableStateFlow(ReadingHistoryIndex())
    val readingHistoryFlow: StateFlow<ReadingHistoryIndex> = _readingHistoryFlow.asStateFlow()

    @Volatile
    private var isHistoryLoaded = false

    /**
     * Resolves a canonical, non-empty bookSlug from any available identifier so reading progress
     * is never dropped or mismatched across Desk, Library, and ReaderActivity.
     */
    fun resolveCanonicalSlug(
        slug: String = "",
        title: String = "",
        filePath: String = "",
        bookId: Int = -1
    ): String {
        val cleanSlug = slug.trim()
        if (cleanSlug.isNotBlank()) return cleanSlug

        if (filePath.isNotBlank() && !filePath.startsWith("content://")) {
            val fileNameNoExt = File(filePath).nameWithoutExtension.trim()
            if (fileNameNoExt.isNotBlank() && !fileNameNoExt.startsWith("ephemeral_")) {
                return fileNameNoExt.slugify().ifEmpty { fileNameNoExt }
            }
        }

        if (title.isNotBlank()) {
            val slugFromTitle = title.slugify()
            if (slugFromTitle.isNotBlank()) return slugFromTitle
        }

        return if (bookId != -1) "book_$bookId" else "unknown_book"
    }

    /**
     * Resolves the primary /sdcard/Mulberry directory, creating it if needed.
     */
    fun getMulberryDirectory(context: Context): File {
        // 1. Standard External Storage Directory (/sdcard/Mulberry or /storage/emulated/0/Mulberry)
        val extStorage = Environment.getExternalStorageDirectory()
        val standardDir = File(extStorage, "Mulberry")
        if (standardDir.exists() || standardDir.mkdirs()) {
            return standardDir
        }

        // 2. Direct absolute path fallback
        val directSdcard = File("/sdcard/Mulberry")
        if (directSdcard.exists() || directSdcard.mkdirs()) {
            return directSdcard
        }

        // 3. App-specific external files dir fallback (always guaranteed writable)
        val appExtDir = context.getExternalFilesDir(null)
        val appMulberry = File(appExtDir ?: context.filesDir, "Mulberry")
        if (!appMulberry.exists()) {
            appMulberry.mkdirs()
        }
        return appMulberry
    }

    /**
     * Returns the tracking JSON file located at /sdcard/Mulberry/downloaded_books.json
     */
    fun getTrackingJsonFile(context: Context): File {
        val dir = getMulberryDirectory(context)
        return File(dir, TRACKING_FILE_NAME)
    }

    /**
     * Returns the target .bin file path for a book inside /sdcard/Mulberry/
     */
    fun getBinFileForBook(context: Context, slug: String): File {
        val dir = getMulberryDirectory(context)
        return File(dir, "$slug.bin")
    }

    /**
     * Resolves the primary study planner file at /sdcard/Mulberry/study_planner.json
     */
    fun getStudyPlannerJsonFile(context: Context): File {
        val dir = getMulberryDirectory(context)
        return File(dir, STUDY_PLANNER_FILE_NAME)
    }

    /**
     * Resolves the primary reading history file at /sdcard/Mulberry/reading_history.json
     */
    fun getReadingHistoryJsonFile(context: Context): File {
        val dir = getMulberryDirectory(context)
        return File(dir, READING_HISTORY_FILE_NAME)
    }

    /**
     * Removes deprecated overlapping progress files so only /sdcard/Mulberry/reading_history.json
     * and /sdcard/Mulberry/.history/collection.json remain on disk.
     */
    private fun cleanupDeprecatedProgressFiles(context: Context) {
        runCatching {
            val legacyScheduleProgress = getReadingProgressJsonFile(context)
            if (legacyScheduleProgress.exists()) legacyScheduleProgress.delete()

            val legacyActivityEvents = File(File(getMulberryDirectory(context), ".history"), "activity_events.json")
            if (legacyActivityEvents.exists()) legacyActivityEvents.delete()

            val legacyInternalMetrics = File(context.filesDir, "study_analytics_metrics.json")
            if (legacyInternalMetrics.exists()) legacyInternalMetrics.delete()
        }
    }

    /**
     * Reads and parses /sdcard/Mulberry/reading_history.json with automatic one-time migration
     * from legacy files and updates readingHistoryFlow.
     */
    fun loadReadingHistory(context: Context): ReadingHistoryIndex {
        val file = getReadingHistoryJsonFile(context)
        if (file.exists() && file.length() > 0L) {
            val content = SafeFileWriter.readSafely(file)
            if (!content.isNullOrBlank()) {
                val parsed = runCatching {
                    gson.fromJson(content, ReadingHistoryIndex::class.java)
                }.getOrNull()
                if (parsed != null) {
                    val sanitized = parsed.copy(
                        books = parsed.books ?: emptyList(),
                        logs = parsed.logs ?: emptyList()
                    )
                    _readingHistoryFlow.value = sanitized
                    isHistoryLoaded = true
                    cleanupDeprecatedProgressFiles(context)
                    return sanitized
                }
            }
        }

        // Automatic one-time migration from /sdcard/Mulberry/.schedule/reading_progress.json if present
        val legacyFile = getReadingProgressJsonFile(context)
        if (legacyFile.exists() && legacyFile.length() > 0L) {
            try {
                val legacyContent = SafeFileWriter.readSafely(legacyFile)
                if (!legacyContent.isNullOrBlank()) {
                    val legacyIndex = gson.fromJson(legacyContent, ReadingProgressTelemetryIndex::class.java)
                    if (legacyIndex != null && legacyIndex.books.isNotEmpty()) {
                        val migratedBooks = legacyIndex.books.map { b ->
                            BookReadingState(
                                bookSlug = resolveCanonicalSlug(slug = b.slug, title = b.title),
                                bookTitle = b.title,
                                subject = b.subject,
                                lastReadPage = b.lastReadPage.coerceAtLeast(1),
                                totalPages = b.totalPages.coerceAtLeast(1),
                                progressPercent = b.progressPercent.coerceIn(0, 100),
                                lastReadEpochMillis = b.lastReadEpochMillis,
                                totalTimeSeconds = (b.cumulativePagesRead * 120L)
                            )
                        }
                        val migratedLogs = legacyIndex.books.flatMap { b ->
                            val resolvedSlug = resolveCanonicalSlug(slug = b.slug, title = b.title)
                            b.history.map { h ->
                                ReadingActivityLog(
                                    bookSlug = resolvedSlug,
                                    bookTitle = b.title,
                                    subject = b.subject,
                                    startedAtEpochMillis = h.timestamp - (h.durationMinutes * 60_000L),
                                    endedAtEpochMillis = h.timestamp,
                                    durationSeconds = (h.durationMinutes * 60L).coerceAtLeast(h.pagesRead * 120L),
                                    startPage = h.startPage.coerceAtLeast(1),
                                    endPage = h.endPage.coerceAtLeast(1),
                                    pagesVisitedCount = h.pagesRead.coerceAtLeast(1)
                                )
                            }
                        }
                        val migratedHistory = ReadingHistoryIndex(
                            version = 2,
                            updatedAt = System.currentTimeMillis(),
                            books = migratedBooks,
                            logs = migratedLogs
                        )
                        SafeFileWriter.writeAtomically(file, gson.toJson(migratedHistory))
                        cleanupDeprecatedProgressFiles(context)
                        _readingHistoryFlow.value = migratedHistory
                        isHistoryLoaded = true
                        Log.i(TAG, "Successfully migrated legacy reading_progress.json to reading_history.json")
                        return migratedHistory
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed migrating legacy reading_progress.json", e)
            }
        }

        cleanupDeprecatedProgressFiles(context)
        val empty = ReadingHistoryIndex()
        _readingHistoryFlow.value = empty
        isHistoryLoaded = true
        return empty
    }

    /**
     * Looks up a book's saved reading state from /sdcard/Mulberry/reading_history.json
     * by matching slug, slugified title, or title.
     */
    fun getBookReadingState(
        context: Context,
        bookSlug: String,
        bookTitle: String = ""
    ): BookReadingState? {
        val index = if (isHistoryLoaded) _readingHistoryFlow.value else loadReadingHistory(context)
        val slugTrimmed = bookSlug.trim()
        val titleTrimmed = bookTitle.trim()
        val titleSlug = if (titleTrimmed.isNotEmpty()) titleTrimmed.slugify() else ""

        return index.books.firstOrNull { state ->
            (slugTrimmed.isNotEmpty() && state.bookSlug.equals(slugTrimmed, ignoreCase = true)) ||
                (titleSlug.isNotEmpty() && state.bookSlug.equals(titleSlug, ignoreCase = true)) ||
                (titleTrimmed.isNotEmpty() && state.bookTitle.equals(titleTrimmed, ignoreCase = true))
        }
    }

    /**
     * Overlays the canonical reading progress from /sdcard/Mulberry/reading_history.json onto a BookEntity.
     */
    fun applyReadingHistoryToBook(
        book: BookEntity,
        history: ReadingHistoryIndex = _readingHistoryFlow.value
    ): BookEntity {
        val canonicalSlug = resolveCanonicalSlug(
            slug = book.slug,
            title = book.title,
            filePath = book.binFilePath.ifEmpty { book.uriString },
            bookId = book.id
        )
        val state = history.books.firstOrNull {
            (book.slug.isNotBlank() && it.bookSlug.equals(book.slug, ignoreCase = true)) ||
                it.bookSlug.equals(canonicalSlug, ignoreCase = true) ||
                (book.title.isNotBlank() && it.bookTitle.equals(book.title, ignoreCase = true))
        } ?: return book

        val resolvedTotalPages = if (state.totalPages > 1) state.totalPages else book.pageCount.coerceAtLeast(1)
        val clampedPage = state.lastReadPage.coerceIn(1, resolvedTotalPages)
        val computedPercent = ((clampedPage.toFloat() / resolvedTotalPages.toFloat()) * 100f)
            .toInt()
            .coerceIn(0, 100)
        val effectivePercent = if (state.lastReadEpochMillis > 0L && clampedPage > 1 && computedPercent == 0) {
            1
        } else {
            state.progressPercent.coerceAtLeast(computedPercent).coerceIn(0, 100)
        }

        return book.copy(
            slug = book.slug.ifEmpty { canonicalSlug },
            lastReadPage = clampedPage,
            pageCount = resolvedTotalPages,
            progressPercent = effectivePercent,
            lastReadTimestamp = maxOf(book.lastReadTimestamp, state.lastReadEpochMillis)
        )
    }

    /**
     * Non-cancellable, mutex-protected flush of reading progress and session activity to
     * /sdcard/Mulberry/reading_history.json AND Room database cache.
     * Safe to invoke from ReaderActivity.onPause(), back navigation, or debounced page turns.
     */
    fun flushReadingProgressAsync(
        context: Context,
        bookId: Int = -1,
        bookPath: String = "",
        bookSlug: String,
        bookTitle: String,
        subject: String,
        lastReadPage: Int,
        totalPages: Int,
        deltaDurationSeconds: Long,
        startPage: Int,
        endPage: Int,
        pagesVisitedCount: Int,
        sessionId: String? = null,
        sessionLogId: String? = null,
        sessionStartedAtMillis: Long = 0L,
        recordLogEntry: Boolean = true
    ) {
        val appContext = context.applicationContext
        appScope.launch {
            recordReadingActivity(
                context = appContext,
                bookId = bookId,
                bookPath = bookPath,
                bookSlug = bookSlug,
                bookTitle = bookTitle,
                subject = subject,
                lastReadPage = lastReadPage,
                totalPages = totalPages,
                durationSeconds = deltaDurationSeconds,
                startPage = startPage,
                endPage = endPage,
                pagesVisitedCount = pagesVisitedCount,
                sessionId = sessionId,
                sessionLogId = sessionLogId,
                sessionStartedAtMillis = sessionStartedAtMillis,
                recordLogEntry = recordLogEntry
            )
        }
    }

    /**
     * Persists truthful reading activity to /sdcard/Mulberry/reading_history.json
     * using SafeFileWriter.writeAtomically() under historyMutex and syncs Room BookDao.
     */
    suspend fun recordReadingActivity(
        context: Context,
        bookSlug: String,
        bookTitle: String,
        subject: String,
        lastReadPage: Int,
        totalPages: Int,
        durationSeconds: Long,
        startPage: Int,
        endPage: Int,
        pagesVisitedCount: Int,
        sessionId: String? = null,
        bookId: Int = -1,
        bookPath: String = "",
        sessionLogId: String? = null,
        sessionStartedAtMillis: Long = 0L,
        recordLogEntry: Boolean = true
    ) = withContext(Dispatchers.IO + NonCancellable) {
        val appContext = context.applicationContext
        val db = runCatching { MulberryDatabase.getInstance(appContext) }.getOrNull()
        val bookDao = db?.bookDao()

        val dbBook = runCatching {
            when {
                bookSlug.isNotBlank() -> bookDao?.getBookBySlug(bookSlug)
                bookId != -1 -> bookDao?.getBookById(bookId)
                else -> null
            } ?: bookDao?.getAllBooksSync()?.firstOrNull {
                (bookId != -1 && it.id == bookId) ||
                    (bookPath.isNotBlank() && (it.binFilePath == bookPath || it.uriString == bookPath)) ||
                    (bookTitle.isNotBlank() && it.title.equals(bookTitle, ignoreCase = true))
            }
        }.getOrNull()

        val canonicalSlug = resolveCanonicalSlug(
            slug = bookSlug.ifEmpty { dbBook?.slug ?: "" },
            title = bookTitle.ifEmpty { dbBook?.title ?: "" },
            filePath = bookPath.ifEmpty { dbBook?.binFilePath?.ifEmpty { dbBook.uriString } ?: "" },
            bookId = if (bookId != -1) bookId else (dbBook?.id ?: -1)
        )
        if (canonicalSlug.isBlank()) return@withContext

        val now = System.currentTimeMillis()
        val resolvedTitle = bookTitle.ifBlank { dbBook?.title ?: canonicalSlug }
        val resolvedSubject = subject.ifBlank { dbBook?.subject ?: "" }
        val totalSafePages = maxOf(totalPages, dbBook?.pageCount ?: 1, 1)
        val clampedPage = lastReadPage.coerceIn(1, totalSafePages)
        val rawPercent = ((clampedPage.toFloat() / totalSafePages.toFloat()) * 100f).toInt().coerceIn(0, 100)
        val effectivePercent = if (clampedPage > 1 && rawPercent == 0) 1 else rawPercent
        val safeDeltaSeconds = durationSeconds.coerceAtLeast(0L)

        historyMutex.withLock {
            try {
                val historyFile = getReadingHistoryJsonFile(appContext)
                val current = loadReadingHistory(appContext)

                val existingBookState = current.books.firstOrNull {
                    it.bookSlug.equals(canonicalSlug, ignoreCase = true) ||
                        (resolvedTitle.isNotBlank() && it.bookTitle.equals(resolvedTitle, ignoreCase = true))
                }

                val updatedBookState = BookReadingState(
                    bookSlug = canonicalSlug,
                    bookTitle = resolvedTitle.ifEmpty { existingBookState?.bookTitle ?: "" },
                    subject = resolvedSubject.ifEmpty { existingBookState?.subject ?: "" },
                    lastReadPage = clampedPage,
                    totalPages = totalSafePages,
                    progressPercent = effectivePercent,
                    lastReadEpochMillis = now,
                    totalTimeSeconds = (existingBookState?.totalTimeSeconds ?: 0L) + safeDeltaSeconds
                )

                val updatedBooks = current.books.filterNot {
                    it.bookSlug.equals(canonicalSlug, ignoreCase = true) ||
                        (resolvedTitle.isNotBlank() && it.bookTitle.equals(resolvedTitle, ignoreCase = true))
                } + updatedBookState

                val updatedLogs = if (recordLogEntry) {
                    val targetLogId = sessionLogId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
                    val existingLogIndex = current.logs.indexOfFirst { it.logId == targetLogId }

                    if (existingLogIndex >= 0) {
                        val existingLog = current.logs[existingLogIndex]
                        val mergedLog = existingLog.copy(
                            sessionId = sessionId ?: existingLog.sessionId,
                            bookSlug = canonicalSlug,
                            bookTitle = resolvedTitle.ifEmpty { existingLog.bookTitle },
                            subject = resolvedSubject.ifEmpty { existingLog.subject },
                            endedAtEpochMillis = now,
                            durationSeconds = existingLog.durationSeconds + safeDeltaSeconds,
                            endPage = endPage.coerceIn(1, totalSafePages),
                            pagesVisitedCount = maxOf(existingLog.pagesVisitedCount, pagesVisitedCount.coerceAtLeast(1))
                        )
                        current.logs.toMutableList().apply {
                            set(existingLogIndex, mergedLog)
                        }
                    } else {
                        val startedMillis = if (sessionStartedAtMillis > 0L) {
                            sessionStartedAtMillis
                        } else {
                            now - (safeDeltaSeconds * 1000L)
                        }
                        val newLog = ReadingActivityLog(
                            logId = targetLogId,
                            sessionId = sessionId,
                            bookSlug = canonicalSlug,
                            bookTitle = resolvedTitle,
                            subject = resolvedSubject,
                            startedAtEpochMillis = startedMillis,
                            endedAtEpochMillis = now,
                            durationSeconds = safeDeltaSeconds,
                            startPage = startPage.coerceIn(1, totalSafePages),
                            endPage = endPage.coerceIn(1, totalSafePages),
                            pagesVisitedCount = pagesVisitedCount.coerceAtLeast(1)
                        )
                        current.logs + newLog
                    }
                } else {
                    current.logs
                }

                val updatedIndex = current.copy(
                    version = 2,
                    updatedAt = now,
                    books = updatedBooks,
                    logs = updatedLogs
                )

                SafeFileWriter.writeAtomically(historyFile, gson.toJson(updatedIndex))
                _readingHistoryFlow.value = updatedIndex
                isHistoryLoaded = true
                Log.d(TAG, "Updated reading_history.json for $canonicalSlug: page $clampedPage/$totalSafePages ($effectivePercent%), +${safeDeltaSeconds}s")
            } catch (e: Exception) {
                Log.e(TAG, "Failed writing reading_history.json", e)
            }
        }

        // Synchronize Room BookDao immediately so all UI StateFlows reflect the updated progress
        if (bookDao != null) {
            runCatching {
                if (dbBook != null) {
                    bookDao.updateBook(
                        dbBook.copy(
                            slug = dbBook.slug.ifEmpty { canonicalSlug },
                            lastReadPage = clampedPage,
                            pageCount = totalSafePages,
                            progressPercent = effectivePercent,
                            lastReadTimestamp = now
                        )
                    )
                } else {
                    if (bookId != -1) {
                        bookDao.updateReadingProgress(bookId, clampedPage, effectivePercent, now)
                    }
                    bookDao.updateReadingProgressBySlug(canonicalSlug, clampedPage, effectivePercent, now)
                    if (bookPath.isNotBlank()) {
                        bookDao.updateProgress(bookPath, clampedPage, totalSafePages, effectivePercent.toFloat(), now)
                    }
                }
            }.onFailure { e ->
                Log.w(TAG, "Failed syncing Room BookDao after reading_history update", e)
            }
        }
    }

    /**
     * Resolves the structured schedule directory at /sdcard/Mulberry/.schedule/
     */
    fun getScheduleDirectory(context: Context): File {
        val baseDir = getMulberryDirectory(context)
        val scheduleDir = File(baseDir, ".schedule")
        if (!scheduleDir.exists()) {
            scheduleDir.mkdirs()
        }
        return scheduleDir
    }

    /**
     * Returns the legacy schedule configuration file at /sdcard/Mulberry/.schedule/schedule.json
     */
    fun getScheduleJsonFile(context: Context): File {
        val dir = getScheduleDirectory(context)
        return File(dir, "schedule.json")
    }

    /**
     * Returns the legacy reading progress tracking file at /sdcard/Mulberry/.schedule/reading_progress.json
     */
    fun getReadingProgressJsonFile(context: Context): File {
        val dir = getScheduleDirectory(context)
        return File(dir, "reading_progress.json")
    }

    /**
     * Reads reading progress from unified /sdcard/Mulberry/reading_history.json
     */
    fun loadReadingProgress(context: Context): ReadingProgressTelemetryIndex {
        val history = loadReadingHistory(context)
        val records = history.books.map { state ->
            val bookLogs = history.logs.filter { it.bookSlug.equals(state.bookSlug, ignoreCase = true) }
            BookReadingProgressRecord(
                id = state.bookSlug,
                slug = state.bookSlug,
                title = state.bookTitle,
                subject = state.subject,
                lastReadPage = state.lastReadPage,
                totalPages = state.totalPages,
                progressPercent = state.progressPercent,
                lastReadEpochMillis = state.lastReadEpochMillis,
                cumulativePagesRead = bookLogs.sumOf { it.pagesVisitedCount },
                isCompleted = state.progressPercent >= 100,
                history = bookLogs.map { log ->
                    ReadingSessionLog(
                        timestamp = log.endedAtEpochMillis,
                        startPage = log.startPage,
                        endPage = log.endPage,
                        pagesRead = log.pagesVisitedCount,
                        durationMinutes = (log.durationSeconds / 60L).toInt().coerceAtLeast(1)
                    )
                }
            )
        }
        return ReadingProgressTelemetryIndex(
            version = 2,
            updatedAt = history.updatedAt,
            storageDirectory = getMulberryDirectory(context).absolutePath,
            totalBooksTracked = records.size,
            totalPagesCompleted = records.sumOf { it.cumulativePagesRead },
            books = records
        )
    }

    /**
     * Records reading progress to unified /sdcard/Mulberry/reading_history.json.
     */
    suspend fun recordReadingProgress(
        context: Context,
        book: BookEntity,
        newLastReadPage: Int
    ) = withContext(Dispatchers.IO) {
        val slug = resolveCanonicalSlug(
            slug = book.slug,
            title = book.title,
            filePath = book.binFilePath.ifEmpty { book.uriString },
            bookId = book.id
        )
        recordReadingActivity(
            context = context,
            bookId = book.id,
            bookPath = book.binFilePath.ifEmpty { book.uriString },
            bookSlug = slug,
            bookTitle = book.title,
            subject = book.subject,
            lastReadPage = newLastReadPage,
            totalPages = book.pageCount,
            durationSeconds = 0L,
            startPage = newLastReadPage,
            endPage = newLastReadPage,
            pagesVisitedCount = 1,
            recordLogEntry = false
        )
    }

    /**
     * Reads and parses /sdcard/Mulberry/downloaded_books.json.
     */
    fun loadTrackingIndex(context: Context): DownloadedBooksIndex {
        val jsonFile = getTrackingJsonFile(context)
        if (!jsonFile.exists() || jsonFile.length() == 0L) {
            return DownloadedBooksIndex(
                storageDirectory = getMulberryDirectory(context).absolutePath,
                totalBooks = 0,
                books = emptyList()
            )
        }

        return try {
            FileReader(jsonFile).use { reader ->
                val index = gson.fromJson(reader, DownloadedBooksIndex::class.java)
                index ?: DownloadedBooksIndex(
                    storageDirectory = getMulberryDirectory(context).absolutePath,
                    totalBooks = 0,
                    books = emptyList()
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse $TRACKING_FILE_NAME: ${e.message}", e)
            DownloadedBooksIndex(
                storageDirectory = getMulberryDirectory(context).absolutePath,
                totalBooks = 0,
                books = emptyList()
            )
        }
    }

    /**
     * Resolves all downloaded books as BookEntity objects hydrated with /sdcard/Mulberry/reading_history.json.
     */
    fun loadDownloadedBooks(context: Context): List<BookEntity> {
        val index = loadTrackingIndex(context)
        val history = loadReadingHistory(context)
        return index.books.map { meta ->
            val rawBook = BookEntity(
                id = (meta.id.hashCode() and 0x7FFFFFFF),
                slug = meta.id,
                title = meta.title,
                author = meta.author,
                edition = meta.edition,
                prof = meta.prof,
                year = meta.year,
                subject = meta.subject,
                type = meta.type,
                pageCount = meta.totalPages.coerceAtLeast(1),
                sizeMb = meta.sizeMb,
                coverUrl = meta.coverUrl,
                previewUrlsCsv = encodePreviewUrls(meta.previewUrls),
                binFilePath = meta.localPath,
                isDownloaded = true
            )
            applyReadingHistoryToBook(rawBook, history)
        }
    }

    /**
     * Atomically writes updated index to /sdcard/Mulberry/downloaded_books.json.
     */
    fun saveTrackingIndex(context: Context, index: DownloadedBooksIndex) {
        val dir = getMulberryDirectory(context)
        if (!dir.exists()) dir.mkdirs()

        val jsonFile = File(dir, TRACKING_FILE_NAME)
        val tempFile = File(dir, "$TRACKING_FILE_NAME.tmp")

        try {
            FileWriter(tempFile).use { writer ->
                gson.toJson(index, writer)
                writer.flush()
            }
            if (jsonFile.exists()) jsonFile.delete()
            if (!tempFile.renameTo(jsonFile)) {
                tempFile.copyTo(jsonFile, overwrite = true)
                tempFile.delete()
            }
            Log.d(TAG, "Saved ${index.books.size} books to ${jsonFile.absolutePath}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write $TRACKING_FILE_NAME: ${e.message}", e)
            if (tempFile.exists()) tempFile.delete()
        }
    }

    /**
     * Records or updates a downloaded book in the local tracking JSON.
     */
    fun recordDownloadedBook(
        context: Context,
        book: BookEntity,
        binFile: File
    ) {
        val currentIndex = loadTrackingIndex(context)
        val currentBooks = currentIndex.books.filterNot { it.id == book.slug || it.id == "book_${book.id}" }.toMutableList()

        val tagsList = if (book.tagsCsv.isNotBlank()) {
            book.tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        } else emptyList()

        val record = DownloadedBookMetadata(
            id = book.slug.ifEmpty { "book_${book.id}" },
            title = book.title,
            author = book.author,
            edition = book.edition,
            prof = book.prof,
            year = book.year,
            subject = book.subject,
            type = book.type,
            tags = tagsList,
            totalPages = book.pageCount,
            sizeMb = if (book.sizeMb > 0.0) book.sizeMb else (binFile.length() / (1024.0 * 1024.0)),
            coverUrl = book.coverUrl,
            previewUrls = book.previewUrls,
            fileName = binFile.name,
            localPath = binFile.absolutePath,
            fileSizeBytes = binFile.length(),
            downloadedAt = System.currentTimeMillis(),
            format = "aes-256-gcm",
            isEncrypted = true,
            uploader = book.uploader
        )

        currentBooks.add(record)
        currentBooks.sortBy { it.title }

        val newIndex = currentIndex.copy(
            updatedAt = System.currentTimeMillis(),
            storageDirectory = getMulberryDirectory(context).absolutePath,
            totalBooks = currentBooks.size,
            books = currentBooks
        )
        saveTrackingIndex(context, newIndex)
    }

    /**
     * Removes a downloaded book from the local tracking JSON.
     */
    fun removeDownloadedBook(context: Context, slugOrId: String) {
        val currentIndex = loadTrackingIndex(context)
        val filtered = currentIndex.books.filterNot { it.id == slugOrId || it.fileName.contains(slugOrId) }

        val newIndex = currentIndex.copy(
            updatedAt = System.currentTimeMillis(),
            totalBooks = filtered.size,
            books = filtered
        )
        saveTrackingIndex(context, newIndex)
    }

    /**
     * Scans /sdcard/Mulberry/ and synchronizes database state with physical .bin files,
     * downloaded_books.json, AND /sdcard/Mulberry/reading_history.json (single source of truth).
     */
    suspend fun syncDiskWithDatabase(context: Context, bookDao: BookDao) = withContext(Dispatchers.IO) {
        try {
            val dir = getMulberryDirectory(context)
            val index = loadTrackingIndex(context)
            val history = loadReadingHistory(context)
            val allBooks = bookDao.getAllBooksSync()
            val bookMap = allBooks.associateBy { it.slug.ifEmpty { "book_${it.id}" } }

            val foundBinSlugs = mutableSetOf<String>()

            // 1. Check all index entries
            for (meta in index.books) {
                val binFile = File(meta.localPath)
                if (binFile.exists() && binFile.length() > 12) {
                    foundBinSlugs.add(meta.id)
                    val book = bookMap[meta.id]
                    if (book != null && (!book.isDownloaded || book.binFilePath != binFile.absolutePath)) {
                        bookDao.updateDownloadStateBySlug(
                            slug = meta.id,
                            isDownloaded = true,
                            binFilePath = binFile.absolutePath,
                            fileSizeBytes = binFile.length()
                        )
                    }
                }
            }

            // 2. Scan directory directly for any .bin files not yet in index
            val binFiles = dir.listFiles { f -> f.isFile && f.name.endsWith(".bin") } ?: emptyArray()
            for (bin in binFiles) {
                val slug = bin.nameWithoutExtension
                foundBinSlugs.add(slug)
                val book = bookMap[slug]
                if (book != null && (!book.isDownloaded || book.binFilePath != bin.absolutePath)) {
                    bookDao.updateDownloadStateBySlug(
                        slug = slug,
                        isDownloaded = true,
                        binFilePath = bin.absolutePath,
                        fileSizeBytes = bin.length()
                    )
                    recordDownloadedBook(context, book, bin)
                }
            }

            // 3. Mark removed downloads in DB if .bin file no longer exists
            for (book in allBooks) {
                val slug = book.slug.ifEmpty { "book_${book.id}" }
                if (book.isDownloaded && !foundBinSlugs.contains(slug)) {
                    val file = File(book.binFilePath)
                    if (!file.exists()) {
                        bookDao.updateDownloadStateBySlug(
                            slug = slug,
                            isDownloaded = false,
                            binFilePath = "",
                            fileSizeBytes = 0L
                        )
                    }
                }
            }

            // 4. Hydrate all books in Room DB from /sdcard/Mulberry/reading_history.json
            if (history.books.isNotEmpty()) {
                val refreshedBooks = bookDao.getAllBooksSync()
                val booksToUpdate = mutableListOf<BookEntity>()
                for (dbBook in refreshedBooks) {
                    val hydrated = applyReadingHistoryToBook(dbBook, history)
                    if (hydrated != dbBook) {
                        booksToUpdate.add(hydrated)
                    }
                }
                if (booksToUpdate.isNotEmpty()) {
                    bookDao.updateBooks(booksToUpdate)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error synchronizing disk with database: ${e.message}", e)
        }
    }

    fun getExternalTrackingJsonFile(context: Context): File {
        val dir = getMulberryDirectory(context)
        return File(dir, EXTERNAL_TRACKING_FILE_NAME)
    }

    fun loadDownloadedExternal(context: Context): DownloadedExternalIndex {
        val file = getExternalTrackingJsonFile(context)
        if (file.exists() && file.length() > 0L) {
            val content = SafeFileWriter.readSafely(file)
            if (!content.isNullOrBlank()) {
                val parsed = runCatching { gson.fromJson(content, DownloadedExternalIndex::class.java) }.getOrNull()
                if (parsed != null) return parsed
            }
        }
        return DownloadedExternalIndex()
    }

    suspend fun recordDownloadedExternal(context: Context, book: ExternalBookMetadata) = withContext(Dispatchers.IO) {
        val file = getExternalTrackingJsonFile(context)
        val current = loadDownloadedExternal(context)
        val updatedBooks = current.books.filter { it.id != book.id } + book
        val updated = current.copy(
            updatedAt = System.currentTimeMillis(),
            books = updatedBooks
        )
        SafeFileWriter.writeAtomically(file, gson.toJson(updated))
    }

    suspend fun updateExternalContributedStatus(context: Context, bookId: String, status: String) = withContext(Dispatchers.IO) {
        val file = getExternalTrackingJsonFile(context)
        val current = loadDownloadedExternal(context)
        val updatedBooks = current.books.map {
            if (it.id == bookId) it.copy(contributedStatus = status) else it
        }
        val updated = current.copy(
            updatedAt = System.currentTimeMillis(),
            books = updatedBooks
        )
        SafeFileWriter.writeAtomically(file, gson.toJson(updated))
    }

    fun isBookInMulberry(context: Context, fileName: String, fileSizeBytes: Long): Boolean {
        val downloaded = loadTrackingIndex(context)
        if (downloaded.books.any {
                it.fileName.equals(fileName, ignoreCase = true) ||
                    (fileSizeBytes > 0 && it.fileSizeBytes == fileSizeBytes)
            }) {
            return true
        }
        val external = loadDownloadedExternal(context)
        val cleanTitle = cleanBookTitle(fileName)
        return external.books.any {
            it.title.equals(cleanTitle, ignoreCase = true) ||
                it.title.equals(fileName, ignoreCase = true)
        }
    }
}
