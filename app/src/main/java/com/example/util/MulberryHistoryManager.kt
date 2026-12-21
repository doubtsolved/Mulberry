package com.example.util

import android.content.Context
import android.util.Log
import com.example.data.model.BookEntity
import com.google.gson.GsonBuilder
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileReader
import java.io.FileWriter
import java.util.Calendar
import java.util.UUID

/**
 * Immutable activity / movement event recorded in /sdcard/Mulberry/.history/activity_events.json
 */
data class UserMovementEvent(
    @SerializedName("id") val id: String = UUID.randomUUID().toString(),
    @SerializedName("eventType") val eventType: String, // OPEN_BOOK, READING_PROGRESS, START_SESSION, COMPLETE_SESSION, ADD_FILE, CREATE_COLLECTION
    @SerializedName("timestamp") val timestamp: Long = System.currentTimeMillis(),
    @SerializedName("bookSlug") val bookSlug: String = "",
    @SerializedName("bookTitle") val bookTitle: String = "",
    @SerializedName("bookAuthor") val bookAuthor: String = "",
    @SerializedName("bookSubject") val bookSubject: String = "",
    @SerializedName("page") val page: Int = 0,
    @SerializedName("totalPages") val totalPages: Int = 0,
    @SerializedName("progressPercent") val progressPercent: Int = 0,
    @SerializedName("durationMinutes") val durationMinutes: Int = 0,
    @SerializedName("durationSeconds") val durationSeconds: Long = 0L,
    @SerializedName("collectionName") val collectionName: String = "",
    @SerializedName("metadata") val metadata: Map<String, String> = emptyMap()
)

/**
 * Root history ledger stored at /sdcard/Mulberry/.history/activity_events.json
 */
data class ActivityEventsIndex(
    @SerializedName("version") val version: Int = 1,
    @SerializedName("storageDirectory") val storageDirectory: String = "/sdcard/Mulberry/.history",
    @SerializedName("updatedAt") val updatedAt: Long = System.currentTimeMillis(),
    @SerializedName("totalEvents") val totalEvents: Int = 0,
    @SerializedName("weeklyGoalMinutes") val weeklyGoalMinutes: Int = 420, // default 7 hours (420 mins)
    @SerializedName("events") val events: List<UserMovementEvent> = emptyList()
)

/**
 * Custom collections created by user, stored in /sdcard/Mulberry/.history/collection.json
 * Contains collection based folders and books in it details along with their complete metadata.
 */
data class CustomCollectionItem(
    @SerializedName("id") val id: String = UUID.randomUUID().toString(),
    @SerializedName("name") val name: String,
    @SerializedName("description") val description: String = "",
    @SerializedName("resourceCount") val resourceCount: Int = 0,
    @SerializedName("bookSlugs") val bookSlugs: List<String> = emptyList(),
    @SerializedName("books") val books: List<BookEntity> = emptyList(),
    @SerializedName("createdAt") val createdAt: Long = System.currentTimeMillis()
)

data class CollectionsIndex(
    @SerializedName("version") val version: Int = 1,
    @SerializedName("updatedAt") val updatedAt: Long = System.currentTimeMillis(),
    @SerializedName("collections") val collections: List<CustomCollectionItem> = emptyList()
)

/**
 * Manages user telemetry, activity ledger, and custom collections in /sdcard/Mulberry/.history/
 */
object MulberryHistoryManager {
    private const val TAG = "MulberryHistoryManager"
    private const val HISTORY_FILE_NAME = "activity_events.json"
    private const val COLLECTIONS_FILE_NAME = "collection.json"
    private const val LEGACY_COLLECTIONS_FILE_NAME = "collections.json"

    private val gson by lazy {
        GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create()
    }

    private val _historyFlow = MutableStateFlow<ActivityEventsIndex?>(null)
    val historyFlow: StateFlow<ActivityEventsIndex?> = _historyFlow.asStateFlow()

    private val _collectionsFlow = MutableStateFlow<List<CustomCollectionItem>>(emptyList())
    val collectionsFlow: StateFlow<List<CustomCollectionItem>> = _collectionsFlow.asStateFlow()

    fun getHistoryDirectory(context: Context): File {
        val baseDir = MulberryStorageManager.getMulberryDirectory(context)
        val historyDir = File(baseDir, ".history")
        if (!historyDir.exists()) {
            historyDir.mkdirs()
        }
        return historyDir
    }

    fun getHistoryJsonFile(context: Context): File {
        return File(getHistoryDirectory(context), HISTORY_FILE_NAME)
    }

    fun getCollectionsJsonFile(context: Context): File {
        val dir = getHistoryDirectory(context)
        val target = File(dir, COLLECTIONS_FILE_NAME)
        if (!target.exists()) {
            val legacy = File(dir, LEGACY_COLLECTIONS_FILE_NAME)
            if (legacy.exists()) {
                runCatching { legacy.copyTo(target, overwrite = true) }
            }
        }
        return target
    }

    /**
     * Maps /sdcard/Mulberry/reading_history.json into ActivityEventsIndex for backwards compatibility.
     */
    fun loadHistoryIndex(context: Context): ActivityEventsIndex {
        // Clean up legacy activity_events.json if it still exists
        runCatching {
            val legacyFile = getHistoryJsonFile(context)
            if (legacyFile.exists()) legacyFile.delete()
        }
        val readingHistory = MulberryStorageManager.loadReadingHistory(context)
        val booksBySlug = readingHistory.books.associateBy { it.bookSlug }
        val mappedEvents = readingHistory.logs.map { log ->
            val bookState = booksBySlug[log.bookSlug]
            val totalPages = (bookState?.totalPages ?: 1).coerceAtLeast(1)
            val endPage = log.endPage.coerceAtLeast(1)
            val percent = ((endPage.toFloat() / totalPages.toFloat()) * 100f).toInt().coerceIn(0, 100)
            val ts = if (log.endedAtEpochMillis > 0L) log.endedAtEpochMillis else log.startedAtEpochMillis
            UserMovementEvent(
                id = log.logId,
                eventType = "READING_PROGRESS",
                timestamp = ts,
                bookSlug = log.bookSlug,
                bookTitle = log.bookTitle,
                bookSubject = log.subject.ifEmpty { bookState?.subject ?: "Medical" },
                page = endPage,
                totalPages = totalPages,
                progressPercent = percent,
                durationMinutes = (log.durationSeconds / 60L).toInt().coerceAtLeast(if (log.durationSeconds > 0L) 1 else 0),
                durationSeconds = log.durationSeconds
            )
        }
        val mappedIndex = ActivityEventsIndex(
            storageDirectory = MulberryStorageManager.getMulberryDirectory(context).absolutePath,
            updatedAt = readingHistory.updatedAt,
            totalEvents = mappedEvents.size,
            events = mappedEvents
        )
        _historyFlow.value = mappedIndex
        return mappedIndex
    }

    /**
     * Records reading progress/activity directly to /sdcard/Mulberry/reading_history.json.
     */
    suspend fun recordMovement(
        context: Context,
        eventType: String,
        book: BookEntity? = null,
        page: Int = 0,
        durationMinutes: Int = 0,
        durationSeconds: Long = 0L,
        collectionName: String = "",
        extraMetadata: Map<String, String> = emptyMap()
    ) = withContext(Dispatchers.IO) {
        try {
            if (book != null) {
                val effectiveSlug = MulberryStorageManager.resolveCanonicalSlug(
                    slug = book.slug,
                    title = book.title,
                    filePath = book.binFilePath.ifEmpty { book.uriString },
                    bookId = book.id
                )
                val targetPage = when {
                    page > 0 -> page
                    book.lastReadPage > 0 -> book.lastReadPage
                    else -> 1
                }
                val totalPages = book.pageCount.coerceAtLeast(targetPage).coerceAtLeast(1)
                val effSeconds = if (durationSeconds > 0L) durationSeconds else (durationMinutes * 60L)
                if (eventType == "READING_PROGRESS" || eventType == "COMPLETE_SESSION" || effSeconds > 0L || page > 0) {
                    MulberryStorageManager.recordReadingActivity(
                        context = context,
                        bookSlug = effectiveSlug,
                        bookTitle = book.title,
                        subject = book.subject,
                        lastReadPage = targetPage,
                        totalPages = totalPages,
                        durationSeconds = effSeconds,
                        startPage = book.lastReadPage.coerceAtLeast(1),
                        endPage = targetPage,
                        pagesVisitedCount = kotlin.math.abs(targetPage - book.lastReadPage.coerceAtLeast(1)) + 1,
                        sessionId = extraMetadata["sessionId"]
                    )
                }
            }
            loadHistoryIndex(context)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to record movement to reading_history.json: ${e.message}", e)
        }
    }

    /**
     * Discovers recently opened books directly from /sdcard/Mulberry/reading_history.json
     */
    fun getRecentlyOpenedBooks(context: Context, allBooks: List<BookEntity>): List<BookEntity> {
        val history = MulberryStorageManager.loadReadingHistory(context)
        val sortedStates = history.books
            .filter { it.lastReadEpochMillis > 0L || it.lastReadPage > 0 }
            .sortedByDescending { it.lastReadEpochMillis }

        val seenKeys = mutableSetOf<String>()
        val result = mutableListOf<BookEntity>()

        for (state in sortedStates) {
            val key = state.bookSlug.ifEmpty { state.bookTitle.lowercase().trim() }
            if (seenKeys.add(key)) {
                val matched = allBooks.find {
                    (it.slug.isNotBlank() && it.slug.equals(state.bookSlug, ignoreCase = true)) ||
                        it.title.equals(state.bookTitle, ignoreCase = true)
                }
                if (matched != null) {
                    result.add(MulberryStorageManager.applyReadingHistoryToBook(matched, history))
                } else if (state.bookTitle.isNotBlank()) {
                    val total = state.totalPages.coerceAtLeast(1)
                    val lastPg = state.lastReadPage.coerceIn(1, total)
                    val pct = ((lastPg.toFloat() / total.toFloat()) * 100f).toInt().coerceIn(0, 100)
                    result.add(
                        BookEntity(
                            id = (state.bookSlug.hashCode() and 0x7FFFFFFF),
                            slug = state.bookSlug,
                            title = state.bookTitle,
                            author = "",
                            subject = state.subject.ifEmpty { "Medical" },
                            lastReadPage = lastPg,
                            pageCount = total,
                            progressPercent = pct,
                            lastReadTimestamp = state.lastReadEpochMillis,
                            isDownloaded = true
                        )
                    )
                }
            }
        }
        return result
    }

    /**
     * Calculates weekly completed reading minutes directly from /sdcard/Mulberry/reading_history.json.
     */
    fun calculateWeeklyReadingMinutes(context: Context): Int {
        val history = MulberryStorageManager.loadReadingHistory(context)
        val cal = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfWeek = cal.timeInMillis

        val totalSeconds = history.logs
            .filter { (if (it.endedAtEpochMillis > 0L) it.endedAtEpochMillis else it.startedAtEpochMillis) >= startOfWeek }
            .sumOf { it.durationSeconds }
        return (totalSeconds / 60L).toInt()
    }

    /**
     * Returns a 7-element boolean list for Mon-Sun representing whether reading occurred on each day of current week,
     * derived from /sdcard/Mulberry/reading_history.json.
     */
    fun getWeeklyDayActivity(context: Context): List<Boolean> {
        val history = MulberryStorageManager.loadReadingHistory(context)
        val cal = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
        }
        val currentWeek = cal.get(Calendar.WEEK_OF_YEAR)
        val currentYear = cal.get(Calendar.YEAR)

        val daysWithActivity = BooleanArray(7) { false }

        for (log in history.logs) {
            cal.timeInMillis = if (log.endedAtEpochMillis > 0L) log.endedAtEpochMillis else log.startedAtEpochMillis
            if (cal.get(Calendar.WEEK_OF_YEAR) == currentWeek && cal.get(Calendar.YEAR) == currentYear) {
                val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
                val mappedIndex = when (dayOfWeek) {
                    Calendar.MONDAY -> 0
                    Calendar.TUESDAY -> 1
                    Calendar.WEDNESDAY -> 2
                    Calendar.THURSDAY -> 3
                    Calendar.FRIDAY -> 4
                    Calendar.SATURDAY -> 5
                    Calendar.SUNDAY -> 6
                    else -> 0
                }
                daysWithActivity[mappedIndex] = true
            }
        }
        return daysWithActivity.toList()
    }

    /**
     * Loads custom collections from /sdcard/Mulberry/.history/collection.json
     * Strictly NO preloaded collections!
     */
    fun loadCollections(context: Context): List<CustomCollectionItem> {
        val file = getCollectionsJsonFile(context)
        if (!file.exists() || file.length() == 0L) {
            val emptyList = emptyList<CustomCollectionItem>()
            saveCollections(context, emptyList)
            _collectionsFlow.value = emptyList
            return emptyList
        }
        return try {
            FileReader(file).use { reader ->
                val index = gson.fromJson(reader, CollectionsIndex::class.java)
                val rawList = index?.collections ?: emptyList()
                val cleanedList = rawList.filterNot { col ->
                    col.name.equals("Must Read", ignoreCase = true) ||
                    col.name.equals("Exam Prep", ignoreCase = true) ||
                    col.id == "ee42f806-e7e5-400e-a87d-6962b83915d0" ||
                    col.id == "d758cefb-81c0-4a8a-a508-708a53942595"
                }

                val downloadedBooks: List<BookEntity> = MulberryStorageManager.loadDownloadedBooks(context)
                val history = MulberryStorageManager.loadReadingHistory(context)
                val enrichedList = cleanedList.map { col ->
                    if (col.books.isEmpty() && col.bookSlugs.isNotEmpty()) {
                        val resolvedBooks = downloadedBooks.filter { b: BookEntity ->
                            val slug = b.slug.ifEmpty { "book_${b.id}" }
                            col.bookSlugs.contains(slug) || col.bookSlugs.contains(b.title)
                        }.map { MulberryStorageManager.applyReadingHistoryToBook(it, history) }
                        col.copy(
                            books = resolvedBooks,
                            resourceCount = resolvedBooks.size
                        )
                    } else {
                        val hydratedBooks = col.books.map { MulberryStorageManager.applyReadingHistoryToBook(it, history) }
                        col.copy(
                            books = hydratedBooks,
                            resourceCount = if (hydratedBooks.isNotEmpty()) hydratedBooks.size else col.bookSlugs.size
                        )
                    }
                }

                if (enrichedList != rawList) {
                    saveCollections(context, enrichedList)
                }
                _collectionsFlow.value = enrichedList
                enrichedList
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed reading collections: ${e.message}", e)
            emptyList()
        }
    }

    /**
     * Saves updated custom collections to disk.
     */
    fun saveCollections(context: Context, collections: List<CustomCollectionItem>) {
        try {
            val file = getCollectionsJsonFile(context)
            val index = CollectionsIndex(collections = collections)
            FileWriter(file).use { writer ->
                gson.toJson(index, writer)
                writer.flush()
            }
            _collectionsFlow.value = collections
        } catch (e: Exception) {
            Log.e(TAG, "Failed saving collections: ${e.message}", e)
        }
    }

    /**
     * Adds a new collection.
     */
    fun addCollection(context: Context, name: String, description: String = "") {
        val current = loadCollections(context).toMutableList()
        val newCol = CustomCollectionItem(
            name = name.trim(),
            description = description.trim(),
            resourceCount = 0,
            bookSlugs = emptyList(),
            books = emptyList()
        )
        current.add(newCol)
        saveCollections(context, current)
    }

    /**
     * Adds a complete book metadata object to a specific collection.
     */
    fun addBookToCollection(context: Context, collectionId: String, book: BookEntity) {
        val current = loadCollections(context).toMutableList()
        val index = current.indexOfFirst { it.id == collectionId }
        if (index != -1) {
            val col = current[index]
            val slug = book.slug.ifEmpty { "book_${book.id}" }
            val alreadyPresent = col.books.any { (it.slug.isNotBlank() && it.slug == slug) || it.id == book.id }
            if (!alreadyPresent) {
                val updatedBooks = col.books + book
                val updatedSlugs = if (col.bookSlugs.contains(slug)) col.bookSlugs else (col.bookSlugs + slug)
                current[index] = col.copy(
                    books = updatedBooks,
                    bookSlugs = updatedSlugs,
                    resourceCount = updatedBooks.size
                )
                saveCollections(context, current)
            }
        }
    }

    /**
     * Overload to add by bookSlug (resolves book metadata from downloaded books).
     */
    fun addBookToCollection(context: Context, collectionId: String, bookSlug: String) {
        val downloaded: List<BookEntity> = MulberryStorageManager.loadDownloadedBooks(context)
        val matched = downloaded.find { it.slug == bookSlug || it.id.toString() == bookSlug || it.title.equals(bookSlug, ignoreCase = true) }
            ?: BookEntity(
                id = (bookSlug.hashCode() and 0x7FFFFFFF),
                title = bookSlug,
                author = "",
                subject = "Medical",
                isDownloaded = true
            )
        addBookToCollection(context, collectionId, matched)
    }

    /**
     * Removes a book from a specific collection by slug or ID.
     */
    fun removeBookFromCollection(context: Context, collectionId: String, bookSlugOrId: String) {
        val current = loadCollections(context).toMutableList()
        val index = current.indexOfFirst { it.id == collectionId }
        if (index != -1) {
            val col = current[index]
            val updatedBooks = col.books.filterNot {
                it.slug == bookSlugOrId || it.id.toString() == bookSlugOrId || it.title.equals(bookSlugOrId, ignoreCase = true)
            }
            val updatedSlugs = col.bookSlugs.filterNot { it == bookSlugOrId }
            current[index] = col.copy(
                books = updatedBooks,
                bookSlugs = updatedSlugs,
                resourceCount = updatedBooks.size
            )
            saveCollections(context, current)
        }
    }

    /**
     * Deletes a collection completely.
     */
    fun deleteCollection(context: Context, collectionId: String) {
        val current = loadCollections(context).filterNot { it.id == collectionId }
        saveCollections(context, current)
    }
}
