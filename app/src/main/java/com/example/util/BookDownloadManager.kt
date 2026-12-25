package com.example.util

import android.content.Context
import android.util.Log
import com.example.data.dao.BookDao
import com.example.data.model.BookEntity
import com.mulberry.app.analytics.MulberryAnalytics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext

sealed class DownloadProgressState {
    object Idle : DownloadProgressState()
    data class Downloading(
        val bookSlug: String,
        val progressPercent: Int,
        val bytesRead: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long = 0L,
        val etaSeconds: Int = -1
    ) : DownloadProgressState()
    data class Completed(val bookSlug: String, val filePath: String) : DownloadProgressState()
    data class Error(val bookSlug: String, val message: String) : DownloadProgressState()
}

class BookDownloadManager private constructor(
    private val context: Context,
    private val bookDao: BookDao
) {
    companion object {
        private const val TAG = "BookDownloadManager"

        @Volatile
        private var INSTANCE: BookDownloadManager? = null

        fun getInstance(context: Context, bookDao: BookDao): BookDownloadManager {
            return INSTANCE ?: synchronized(this) {
                val instance = BookDownloadManager(context.applicationContext, bookDao)
                INSTANCE = instance
                instance
            }
        }
    }

    // App-level dedicated scope so downloads survive screen navigation and ViewModel clearances
    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateLock = Any()
    private val tokenGenerator = AtomicLong(0L)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val activeCalls = ConcurrentHashMap<String, Call>()
    private val activeTokens = ConcurrentHashMap<String, Long>()

    private val httpClient = OkHttpClient.Builder()
        .dns(BookContributionManager.appDns)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val _downloadState = MutableStateFlow<DownloadProgressState>(DownloadProgressState.Idle)
    val downloadState: StateFlow<DownloadProgressState> = _downloadState.asStateFlow()

    /**
     * Launch book download on the persistent application-scoped downloadScope.
     * Survives Activity recreation and ViewModel disposal.
     */
    fun downloadBook(book: BookEntity): Job {
        val targetSlug = book.slug.ifEmpty { "book_${book.id}" }
        synchronized(stateLock) {
            val existing = activeJobs[targetSlug]
            if (existing != null && existing.isActive && activeTokens.containsKey(targetSlug)) {
                return existing
            }

            val token = tokenGenerator.incrementAndGet()
            activeTokens[targetSlug] = token
            _downloadState.value = DownloadProgressState.Downloading(targetSlug, 0, 0, 0)

            val job = downloadScope.launch {
                executeDownload(book, targetSlug, token)
            }
            activeJobs[targetSlug] = job
            job.invokeOnCompletion {
                synchronized(stateLock) {
                    activeJobs.remove(targetSlug, job)
                    activeTokens.remove(targetSlug, token)
                }
            }
            return job
        }
    }

    suspend fun downloadBookSuspend(book: BookEntity): Boolean {
        val job = downloadBook(book)
        job.join()
        return _downloadState.value is DownloadProgressState.Completed
    }

    fun cancelDownload(bookSlug: String) {
        val callToCancel: Call?
        val jobToCancel: Job?
        val cancelledToken: Long?
        synchronized(stateLock) {
            cancelledToken = activeTokens.remove(bookSlug)
            callToCancel = activeCalls.remove(bookSlug)
            jobToCancel = activeJobs.remove(bookSlug)

            val current = _downloadState.value
            val matchesBook = (current is DownloadProgressState.Downloading && current.bookSlug == bookSlug) ||
                (current is DownloadProgressState.Error && current.bookSlug == bookSlug)
            if (matchesBook) {
                _downloadState.value = DownloadProgressState.Idle
            }
        }

        // Abort OkHttp call immediately outside the lock so blocking socket reads unblock right away
        try {
            callToCancel?.cancel()
        } catch (_: Exception) {}
        try {
            jobToCancel?.cancel()
        } catch (_: Exception) {}

        val mulberryDir = MulberryStorageManager.getMulberryDirectory(context)
        if (cancelledToken != null) {
            val tokenTempFile = File(mulberryDir, "$bookSlug.$cancelledToken.tmp")
            if (tokenTempFile.exists()) {
                try { tokenTempFile.delete() } catch (_: Exception) {}
            }
        }
        val legacyTempFile = File(mulberryDir, "$bookSlug.tmp")
        if (legacyTempFile.exists()) {
            try { legacyTempFile.delete() } catch (_: Exception) {}
        }
    }

    private fun isTokenActive(slug: String, token: Long): Boolean {
        return activeTokens[slug] == token
    }

    private suspend fun executeDownload(book: BookEntity, targetSlug: String, token: Long): Boolean = withContext(Dispatchers.IO) {
        val targetUrl = book.downloadUrl.ifEmpty { book.driveFallbackUrl }

        if (targetUrl.isBlank()) {
            synchronized(stateLock) {
                if (isTokenActive(targetSlug, token)) {
                    _downloadState.value = DownloadProgressState.Error(targetSlug, "No download mirror available")
                }
            }
            return@withContext false
        }

        val mulberryDir = MulberryStorageManager.getMulberryDirectory(context)
        if (!mulberryDir.exists()) mulberryDir.mkdirs()

        val targetBinFile = MulberryStorageManager.getBinFileForBook(context, targetSlug)
        val tempBinFile = File(mulberryDir, "$targetSlug.$token.tmp")
        var activeCall: Call? = null
        var lastReportedProgress = 0

        try {
            val request = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", "Mulberry-Android-Applet")
                .build()

            val call = httpClient.newCall(request)
            synchronized(stateLock) {
                if (!isTokenActive(targetSlug, token) || !coroutineContext.isActive) {
                    return@withContext false
                }
                activeCall = call
                activeCalls[targetSlug] = call
            }

            call.execute().use { response ->
                if (!isTokenActive(targetSlug, token) || !coroutineContext.isActive || call.isCanceled()) {
                    throw CancellationException("Download cancelled")
                }

                if (!response.isSuccessful) {
                    val errorCode = response.code
                    val errorType = if (errorCode in 400..599) "server" else "network"
                    MulberryAnalytics.logBookDownloadFailed(
                        bookId = targetSlug,
                        errorCode = errorCode,
                        errorType = errorType
                    )
                    synchronized(stateLock) {
                        if (isTokenActive(targetSlug, token)) {
                            _downloadState.value = DownloadProgressState.Error(
                                targetSlug,
                                "Server returned HTTP ${response.code}"
                            )
                        }
                    }
                    return@withContext false
                }

                val body = response.body ?: throw IOException("Empty response body")
                val contentLength = body.contentLength()
                val sizeMb = if (contentLength > 0) (contentLength / (1024.0 * 1024.0)) else 0.0
                MulberryAnalytics.logBookDownloadStarted(
                    bookId = targetSlug,
                    bookTitle = book.title,
                    subject = book.subject,
                    sizeMb = sizeMb
                )

                body.byteStream().use { input ->
                    FileOutputStream(tempBinFile).use { output ->
                        val buffer = ByteArray(32768)
                        var bytesReadTotal = 0L
                        var read: Int
                        var lastReportTime = 0L
                        val downloadStartTime = System.currentTimeMillis()

                        while (input.read(buffer).also { read = it } != -1) {
                            coroutineContext.ensureActive()
                            if (!isTokenActive(targetSlug, token) || call.isCanceled()) {
                                throw CancellationException("Download cancelled")
                            }

                            output.write(buffer, 0, read)
                            bytesReadTotal += read

                            val now = System.currentTimeMillis()
                            if (now - lastReportTime > 200 || (contentLength > 0 && bytesReadTotal == contentLength)) {
                                lastReportTime = now
                                val progress = if (contentLength > 0) {
                                    ((bytesReadTotal * 100) / contentLength).toInt().coerceIn(0, 100)
                                } else {
                                    50
                                }
                                val elapsedMs = (now - downloadStartTime).coerceAtLeast(1L)
                                val speedBps = if (elapsedMs >= 450L && bytesReadTotal > 0L) {
                                    ((bytesReadTotal * 1000.0) / elapsedMs).toLong()
                                } else {
                                    0L
                                }
                                val etaSec = if (speedBps > 0L && contentLength > bytesReadTotal) {
                                    ((contentLength - bytesReadTotal).toDouble() / speedBps).toInt().coerceAtLeast(1)
                                } else {
                                    -1
                                }
                                lastReportedProgress = progress
                                synchronized(stateLock) {
                                    if (isTokenActive(targetSlug, token)) {
                                        _downloadState.value = DownloadProgressState.Downloading(
                                            bookSlug = targetSlug,
                                            progressPercent = progress,
                                            bytesRead = bytesReadTotal,
                                            totalBytes = contentLength,
                                            speedBytesPerSec = speedBps,
                                            etaSeconds = etaSec
                                        )
                                    } else {
                                        throw CancellationException("Download cancelled")
                                    }
                                }
                            }
                        }
                        output.flush()
                    }
                }
            }

            // Final check before committing temp file to disk & database
            coroutineContext.ensureActive()
            if (!isTokenActive(targetSlug, token) || activeCall?.isCanceled() == true) {
                throw CancellationException("Download cancelled")
            }

            // Successfully downloaded, atomically rename with fallback
            if (targetBinFile.exists()) targetBinFile.delete()
            if (!tempBinFile.renameTo(targetBinFile)) {
                tempBinFile.copyTo(targetBinFile, overwrite = true)
                tempBinFile.delete()
            }

            // Record into /sdcard/Mulberry/downloaded_books.json tracking index
            MulberryStorageManager.recordDownloadedBook(
                context = context,
                book = book,
                binFile = targetBinFile
            )

            // Update local Room database
            bookDao.updateDownloadStateBySlug(
                slug = targetSlug,
                isDownloaded = true,
                binFilePath = targetBinFile.absolutePath,
                fileSizeBytes = targetBinFile.length()
            )

            synchronized(stateLock) {
                if (isTokenActive(targetSlug, token)) {
                    _downloadState.value = DownloadProgressState.Completed(targetSlug, targetBinFile.absolutePath)
                }
            }
            MulberryAnalytics.logBookDownloadCompleted(
                bookId = targetSlug,
                bookTitle = book.title,
                subject = book.subject
            )
            true
        } catch (e: CancellationException) {
            MulberryAnalytics.logBookDownloadCancelled(
                bookId = targetSlug,
                progressPercent = lastReportedProgress
            )
            Log.d(TAG, "Download gracefully cancelled for $targetSlug")
            if (tempBinFile.exists()) {
                try { tempBinFile.delete() } catch (_: Exception) {}
            }
            synchronized(stateLock) {
                val current = _downloadState.value
                if (!activeTokens.containsKey(targetSlug) &&
                    current is DownloadProgressState.Downloading &&
                    current.bookSlug == targetSlug
                ) {
                    _downloadState.value = DownloadProgressState.Idle
                }
            }
            false
        } catch (e: Exception) {
            // OkHttp throws IOException("Canceled") when call.cancel() interrupts execute()/read()
            if (!isTokenActive(targetSlug, token) || !coroutineContext.isActive || activeCall?.isCanceled() == true) {
                MulberryAnalytics.logBookDownloadCancelled(
                    bookId = targetSlug,
                    progressPercent = lastReportedProgress
                )
                Log.d(TAG, "Download HTTP call aborted for $targetSlug")
                if (tempBinFile.exists()) {
                    try { tempBinFile.delete() } catch (_: Exception) {}
                }
                synchronized(stateLock) {
                    val current = _downloadState.value
                    if (!activeTokens.containsKey(targetSlug) &&
                        current is DownloadProgressState.Downloading &&
                        current.bookSlug == targetSlug
                    ) {
                        _downloadState.value = DownloadProgressState.Idle
                    }
                }
                return@withContext false
            }

            Log.e(TAG, "Download failed for $targetSlug: ${e.message}", e)
            val errorType = when (e) {
                is java.net.SocketTimeoutException,
                is java.net.UnknownHostException,
                is java.net.ConnectException -> "network"
                is java.io.FileNotFoundException,
                is java.io.SyncFailedException -> "storage"
                else -> {
                    val msg = e.message?.lowercase() ?: ""
                    if (msg.contains("enospc") || msg.contains("space") || msg.contains("disk") || msg.contains("storage")) {
                        "storage"
                    } else {
                        "network"
                    }
                }
            }
            MulberryAnalytics.logBookDownloadFailed(
                bookId = targetSlug,
                errorCode = -1,
                errorType = errorType
            )
            if (tempBinFile.exists()) {
                try { tempBinFile.delete() } catch (_: Exception) {}
            }
            synchronized(stateLock) {
                if (isTokenActive(targetSlug, token)) {
                    _downloadState.value = DownloadProgressState.Error(targetSlug, e.message ?: "Network error")
                }
            }
            false
        } finally {
            activeCall?.let { call ->
                activeCalls.remove(targetSlug, call)
            }
        }
    }

    suspend fun deleteDownload(book: BookEntity): Boolean = withContext(Dispatchers.IO) {
        val targetSlug = book.slug.ifEmpty { "book_${book.id}" }
        val targetBinFile = if (book.binFilePath.isNotBlank()) {
            File(book.binFilePath)
        } else {
            MulberryStorageManager.getBinFileForBook(context, targetSlug)
        }

        if (targetBinFile.exists()) {
            targetBinFile.delete()
        }

        // Also remove legacy vault copy if exists
        val legacyVaultFile = File(File(context.filesDir, "vault"), "$targetSlug.bin")
        if (legacyVaultFile.exists()) {
            try { legacyVaultFile.delete() } catch (_: Exception) {}
        }

        // Update tracking index
        MulberryStorageManager.removeDownloadedBook(context, targetSlug)

        bookDao.updateDownloadStateBySlug(
            slug = targetSlug,
            isDownloaded = false,
            binFilePath = "",
            fileSizeBytes = 0L
        )
        synchronized(stateLock) {
            val current = _downloadState.value
            if (current is DownloadProgressState.Completed && current.bookSlug == targetSlug) {
                _downloadState.value = DownloadProgressState.Idle
            }
        }
        true
    }

    fun getTotalVaultStorageBytes(): Long {
        val mulberryDir = MulberryStorageManager.getMulberryDirectory(context)
        if (!mulberryDir.exists() || !mulberryDir.isDirectory) return 0L
        return mulberryDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}
