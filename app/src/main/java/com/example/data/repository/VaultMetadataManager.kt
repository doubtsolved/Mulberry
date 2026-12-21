package com.example.data.repository

import android.content.Context
import androidx.core.util.AtomicFile
import com.example.data.MulberryDatabase
import com.example.data.model.AgendaTaskEntity
import com.example.data.model.BookEntity
import com.example.data.model.BookStateItem
import com.example.data.model.LibraryStateConfig
import com.example.data.model.StudyTaskItem
import com.example.data.model.StudyTasksConfig
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import com.example.util.SafeFileWriter

object VaultMetadataManager {
    @Volatile
    var appContext: Context? = null

    private val gson: Gson by lazy {
        GsonBuilder().setPrettyPrinting().create()
    }

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun getMetadataDir(vaultRootPath: String): File {
        val dir = File(vaultRootPath, ".mulberry")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    private fun writeAtomic(targetFile: File, content: String) {
        SafeFileWriter.writeAtomically(targetFile, content)
    }

    private fun readAtomic(file: File): String? {
        return SafeFileWriter.readSafely(file)
    }

    suspend fun hydrateDatabaseFromMetadata(
        vaultRootPath: String,
        vaultId: String,
        context: Context? = null
    ) = withContext(Dispatchers.IO) {
        val ctx = context ?: appContext ?: return@withContext
        appContext = ctx.applicationContext
        val rootDir = File(vaultRootPath)
        if (!rootDir.exists() || !rootDir.isDirectory) return@withContext

        val db = MulberryDatabase.getInstance(ctx)
        val metadataDir = File(vaultRootPath, ".mulberry")
        if (!metadataDir.exists()) return@withContext

        // 1. Clean up legacy library_state.json and hydrate progress from /sdcard/Mulberry/reading_history.json
        val libraryFile = File(metadataDir, "library_state.json")
        if (libraryFile.exists()) {
            runCatching { libraryFile.delete() }
        }
        try {
            val readingHistory = com.example.util.MulberryStorageManager.loadReadingHistory(ctx)
            if (readingHistory.books.isNotEmpty()) {
                val dbBooks = db.bookDao().getAllBooksSync()
                val toUpdate = mutableListOf<BookEntity>()
                for (existing in dbBooks) {
                    val hydrated = com.example.util.MulberryStorageManager.applyReadingHistoryToBook(existing, readingHistory)
                    if (hydrated != existing) {
                        toUpdate.add(hydrated)
                    }
                }
                if (toUpdate.isNotEmpty()) {
                    db.bookDao().updateBooks(toUpdate)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // 2. Hydrate Study Tasks
        val tasksFile = File(metadataDir, "study_tasks.json")
        val tasksJson = readAtomic(tasksFile)
        if (!tasksJson.isNullOrBlank()) {
            try {
                val config = gson.fromJson(tasksJson, StudyTasksConfig::class.java)
                if (config?.tasks != null && config.tasks.isNotEmpty()) {
                    val existingTasks = db.agendaTaskDao().getAllTasksSync()
                    val existingTitles = existingTasks.map { it.title.trim().lowercase() }.toSet()
                    val allBooks = db.bookDao().getAllBooksSync()

                    for (taskItem in config.tasks) {
                        if (!existingTitles.contains(taskItem.title.trim().lowercase())) {
                            val linkedBook = if (taskItem.linkedBookRelativePath != null) {
                                val linkedAbs = try {
                                    File(vaultRootPath, taskItem.linkedBookRelativePath).canonicalPath
                                } catch (_: Exception) {
                                    File(vaultRootPath, taskItem.linkedBookRelativePath).absolutePath
                                }
                                allBooks.find { it.uriString == linkedAbs || it.fileName == File(taskItem.linkedBookRelativePath).name }
                            } else null

                            db.agendaTaskDao().insertTask(
                                AgendaTaskEntity(
                                    title = taskItem.title,
                                    isCompleted = taskItem.isCompleted,
                                    dateString = "Vault Sync",
                                    linkedBookId = linkedBook?.id,
                                    linkedBookTitle = linkedBook?.title,
                                    linkedChapterPage = taskItem.linkedPage
                                )
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    suspend fun persistVaultMetadata(
        vaultRootPath: String,
        vaultId: String,
        context: Context? = null
    ) = withContext(Dispatchers.IO) {
        val ctx = context ?: appContext ?: return@withContext
        appContext = ctx.applicationContext
        if (vaultRootPath.isBlank()) return@withContext

        val rootDir = File(vaultRootPath)
        if (!rootDir.exists() || !rootDir.isDirectory) return@withContext

        val db = MulberryDatabase.getInstance(ctx)
        val metadataDir = getMetadataDir(vaultRootPath)

        // Clean up legacy library_state.json since reading progress lives in /sdcard/Mulberry/reading_history.json
        val legacyLibState = File(metadataDir, "library_state.json")
        if (legacyLibState.exists()) {
            runCatching { legacyLibState.delete() }
        }

        val vaultIdInt = vaultId.toIntOrNull() ?: -1
        val dbBooks = if (vaultIdInt != -1) {
            db.bookDao().getBooksByVaultSync(vaultIdInt)
        } else {
            db.bookDao().getAllBooksSync().filter { it.uriString.startsWith(vaultRootPath) }
        }

        // Persist Tasks only
        val allTasks = db.agendaTaskDao().getAllTasksSync()
        val taskItems = allTasks.map { task ->
            val relPath = if (task.linkedBookId != null) {
                val book = dbBooks.find { it.id == task.linkedBookId }
                book?.let {
                    try {
                        File(it.uriString).toRelativeString(rootDir)
                    } catch (_: Exception) {
                        null
                    }
                }
            } else null

            StudyTaskItem(
                id = task.id.toString(),
                title = task.title,
                isCompleted = task.isCompleted,
                dueDate = null,
                linkedBookRelativePath = relPath,
                linkedPage = task.linkedChapterPage
            )
        }

        val tasksConfig = StudyTasksConfig(
            version = 1,
            lastUpdated = System.currentTimeMillis(),
            tasks = taskItems
        )
        val tasksJson = gson.toJson(tasksConfig)
        writeAtomic(File(metadataDir, "study_tasks.json"), tasksJson)
    }
}
