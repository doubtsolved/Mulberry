package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "vaults")
data class VaultEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val uriString: String,
    val pathDisplay: String,
    val bookCount: Int = 0,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val vaultId: Int = 1,
    val title: String,
    val author: String = "",
    val fileName: String = "",
    val uriString: String = "",
    val pageCount: Int = 1,
    val fileSizeBytes: Long = 0L,
    val isFavorite: Boolean = false,
    val lastReadPage: Int = 1,
    val progressPercent: Int = 0,
    val lastReadTimestamp: Long = 0L,
    val parentFolder: String = "Vault",
    // Catalog fields
    val slug: String = "",
    val edition: String = "",
    val prof: String = "",
    val year: String = "",
    val subject: String = "",
    val type: String = "",
    val tagsCsv: String = "",
    val sizeMb: Double = 0.0,
    val coverUrl: String = "",
    val downloadUrl: String = "",
    val driveFallbackUrl: String = "",
    val telegramDeepLink: String = "",
    val uploader: String = "",
    val previewUrlsCsv: String = "",
    val isDownloaded: Boolean = false,
    val binFilePath: String = ""
)

val BookEntity.path: String get() = if (binFilePath.isNotBlank()) binFilePath else uriString
val BookEntity.fileSize: Long get() = if (fileSizeBytes > 0) fileSizeBytes else (sizeMb * 1024 * 1024).toLong()
val BookEntity.rawFileName: String get() = fileName.ifEmpty { "$slug.bin" }
val BookEntity.lastPage: Int get() = lastReadPage
val BookEntity.totalPages: Int get() = pageCount
val BookEntity.previewUrls: List<String>
    get() = decodePreviewUrls(previewUrlsCsv)

fun encodePreviewUrls(urls: List<String>?): String =
    urls.orEmpty()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .joinToString("\n")

fun decodePreviewUrls(encoded: String?): List<String> =
    encoded.orEmpty()
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .toList()

@Entity(tableName = "snips")
data class SnipEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val bookId: Int = 0,
    val bookSlug: String = "",
    val bookTitle: String = "",
    val subject: String = "",
    val pageNumber: Int = 1,
    val title: String = "",
    val tags: String = "",
    val imagePath: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Deprecated("Legacy agenda task entity. Replaced by ScheduleRepository and /sdcard/Mulberry/study_planner.json")
@Entity(tableName = "agenda_tasks")
data class AgendaTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val isCompleted: Boolean = false,
    val dateString: String,
    val linkedBookId: Int? = null,
    val linkedBookTitle: String? = null,
    val linkedChapterPage: Int? = null,
    val linkedLectureUrl: String? = null,
    val linkedLectureTitle: String? = null,
    val orderIndex: Int = 0
)

@Entity(tableName = "exams")
data class ExamEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val examDateMillis: Long,
    val totalChaptersCount: Int = 10,
    val remainingChaptersCount: Int = 8,
    val syllabusJson: String = "[]" // JSON array of items: [{"title":"Ch. 1 Cell Physiology", "completed": true}, ...]
)

@Entity(tableName = "annotations")
data class AnnotationEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val bookId: Int,
    val pageIndex: Int,
    val strokePointsJson: String, // JSON array of x,y coordinates
    val colorHex: String,
    val strokeWidth: Float,
    val type: String, // PEN, HIGHLIGHTER, NOTE
    val timestamp: Long = System.currentTimeMillis()
)
