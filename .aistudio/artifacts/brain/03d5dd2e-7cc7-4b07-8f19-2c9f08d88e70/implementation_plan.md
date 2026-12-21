# Unified Reading Progress & Telemetry via `reading_history.json`

This plan resolves all reading progress loss, race conditions, and state desynchronization bugs when opening a book, turning pages, closing the reader, and reopening the app later, while consolidating all overlapping progress stores exclusively into `/sdcard/Mulberry/reading_history.json`.

## User Review & Critical Decisions

> [!IMPORTANT]
> The following architectural decisions were confirmed with you and govern this implementation:

- **Confirmed Decision 1 (Single Source of Truth)**: Keep `/sdcard/Mulberry/.history/collection.json` strictly for user collections, deprecate all overlapping progress files (`reading_progress.json`, `activity_events.json`, `library_state.json`, and `study_analytics_metrics.json`), and unify all reading progress and session history exclusively in `/sdcard/Mulberry/reading_history.json`.
- **Confirmed Decision 2 (Unified Dashboard & Weekly Stats)**: Drive all book resume pages, progress percentages, Study Dashboard metrics (streak, total time, velocity, daily/subject breakdown, recent sessions), and Desk weekly reading stats directly from `/sdcard/Mulberry/reading_history.json`.
- **Confirmed Decision 3 (Debounced + Non-Cancellable Persistence)**: Auto-save current page progress (debounced on page changes) while reading and guarantee final state & session telemetry writes on reader pause/exit using an application-scoped non-cancellable coroutine with mutex synchronization.

---

## 1. Overview & Core Concept

- **What It Does**: Eliminates five root-cause bugs that caused reading progress to reset or fail to persist across reader closes and app restarts, and replaces four competing JSON/DB progress trackers with a single reactive, mutex-guarded engine backed by `/sdcard/Mulberry/reading_history.json`.
- **Target Audience / Persona**: Medical students using Mulberry to read textbooks and notes across multiple study sessions who expect their exact page position, progress bars, weekly goals, and study analytics to remain 100% accurate and synchronized everywhere in the app.
- **Key Value**:
  - **Zero Page Loss on Exit or App Restart**: Books always reopen at the exact page last read—even if the user swipes back quickly, backgrounds the app, or force-closes and reopens the app later.
  - **Cross-App Reactive Sync**: Updating progress in the PDF reader immediately updates the reactive `readingHistoryFlow` and syncs Room's `BookEntity` cache so Desk Shelf cards, Library cards, Continue Reading, Weekly Progress, and Study Hub Metrics reflect the change without delay or duplication.

---

## 2. Root-Cause Bugs Identified & Visual/UX Impact

### Root-Cause Bugs Found in Reading Progress Flow
1. **Cancelled Coroutine & Duplicate Race on Reader Close**:
   - Pressing Back or the TopBar Back button in `ReaderActivity` called `saveReadingProgress()` and immediately called `finish()`, which triggered `onPause()` -> `saveReadingProgress()` a second time, followed milliseconds later by `onDestroy()`.
   - Because `saveReadingProgress()` ran inside `lifecycleScope.launch(Dispatchers.IO)`, two uncoordinated coroutines raced to write `reading_history.json` while `onDestroy()` cancelled `lifecycleScope` mid-write.
   - Furthermore, when `saveReadingProgress()` ran inside `handleOnBackPressed()` before `onPause()`, `resumeTimestamp` had not yet been folded into `accumulatedActiveSeconds`, resulting in `0s` duration logs or double-counted deltas.
2. **Missing `bookSlug` When Opening Books from Desk or Library**:
   - `ReaderActivity.launch(...)` only passed `bookPath`, `bookTitle`, and `bookId`, omitting `EXTRA_BOOK_SLUG`.
   - When `ReaderActivity` opened a book (or saved progress), if `bookId` lookup failed or had a blank slug, `effectiveSlug` resolved to `""`, causing `recordReadingActivity()` to silently abort without writing to `/sdcard/Mulberry/reading_history.json`.
3. **Reader Restored Page from Stale DB Instead of `reading_history.json`**:
   - On book open, `startAsyncPreparation()` only queried Room `bookDao` instead of checking `/sdcard/Mulberry/reading_history.json` first.
   - On app reopen, `CatalogSyncEngine.reconcileCatalogWithDatabase()` and `MulberryStorageManager.syncDiskWithDatabase()` synced `.bin` files and catalog metadata without hydrating `lastReadPage`, `progressPercent`, or `lastReadTimestamp` from `/sdcard/Mulberry/reading_history.json`.
   - Even worse, `VaultMetadataManager.hydrateDatabaseFromMetadata()` overwrote book progress from legacy `.mulberry/library_state.json`, and `MulberryStorageManager.loadDownloadedBooks()` hardcoded `lastReadPage = 1, progressPercent = 0`.
4. **Initial Page Overwrite Race in `SinglePagePdfViewer`**:
   - `SinglePagePdfViewer` initialized `pagerState` using an unkeyed `remember { ... }` block before `pageCount` was finalized, and its `LaunchedEffect(currentSpread.leftPageIndex, currentSpread.rightPageIndex)` immediately emitted `onPageChanged(0)` before jumping to the restored page, resetting `currentSinglePage` back to page 1.
5. **Disconnected & Seeded Fake Metrics in `StudyMetricsManager`**:
   - `StudyMetricsManager` read from a separate internal `study_analytics_metrics.json` seeded with hardcoded fake demo data (e.g., 18h 40m, Robbins Pathology) and was never called by `ReaderActivity`.

### User Experience & Visual Design Continuity
- **Aesthetic & Iconography**: Preserves the existing Mulberry theme palettes (`OLDED`, `PAPER`, `MIDNIGHT`, `FOREST`, `ESPRESSO`, `DUSK`) and uses **Microsoft Fluent Icons** (`FluentIcons`) exclusively across all components (zero emojis).
- **Truthful Study Dashboard & Shelf Cards**:
  - Shelf and Library book cards display real-time `Page X of Y` and progress bars hydrated from `/sdcard/Mulberry/reading_history.json`.
  - Study Hub & Metrics (`StudyDashboardScreen`) displays truthful student metrics (total study time, active day streak, reading velocity, 7-day consistency matrix, subject breakdown, and recent study sessions) computed live from `/sdcard/Mulberry/reading_history.json`.

---

## 3. Key Product Decisions & Trade-Offs

- **Decision 1: Mutex-Protected Application Scope for `reading_history.json`**
  - *Chosen Approach*: Centralize all reads and writes to `/sdcard/Mulberry/reading_history.json` inside `MulberryStorageManager` using a process-wide `Mutex`, an application-scoped `CoroutineScope(SupervisorJob() + Dispatchers.IO)`, and a reactive `StateFlow<ReadingHistoryIndex>`.
  - *Why*: Guarantees that closing `ReaderActivity` never cancels an in-flight disk write and eliminates concurrent read-modify-write corruption.
  - *Alternatives Considered*: Keeping `lifecycleScope` in `ReaderActivity`—rejected because Activity destruction cancels pending IO coroutines.
- **Decision 2: Distinguish Checkpoint Page Updates vs. Session Activity Logs**
  - *Chosen Approach*:
    - While turning pages, a debounced (800ms) checkpoint updates the book's `BookReadingState` (`lastReadPage`, `totalPages`, `progressPercent`, `lastReadEpochMillis`) in `/sdcard/Mulberry/reading_history.json` and Room DB without spamming `logs`.
    - On `onPause()` / reader close, a single idempotent session flush folds the unrecorded active elapsed seconds and newly visited pages into `BookReadingState.totalTimeSeconds` and appends/updates the session's `ReadingActivityLog` entry in `/sdcard/Mulberry/reading_history.json`.
  - *Why*: Prevents duplicate log entries when pausing/resuming or pressing Back while ensuring the current page is always saved even if the process is killed mid-session.
- **Decision 3: Reactive Hydration Across Room DB, Desk, and Study Dashboard**
  - *Chosen Approach*: Whenever `syncDiskWithDatabase()`, `CatalogSyncEngine`, or `loadReadingHistory()` runs—and whenever `ReaderActivity` updates progress—`reading_history.json` hydrates Room's `books` table by slug/title so all existing `Flow<List<BookEntity>>` observers in `MulberryViewModel` and `DeskScheduleViewModel` stay 100% synchronized.

---

## 4. Technical Architecture & Data Strategy *(Technical Reference)*

### Architecture & Data Flow Diagram

```
┌────────────────────────────────────────────────────────────────────────────┐
│                   /sdcard/Mulberry/reading_history.json                    │
│  ┌──────────────────────────────────┐  ┌────────────────────────────────┐  │
│  │ books: List<BookReadingState>    │  │ logs: List<ReadingActivityLog> │  │
│  │ • bookSlug, bookTitle, subject   │  │ • logId, sessionId, bookSlug   │  │
│  │ • lastReadPage, totalPages       │  │ • startedAt, endedAt, duration │  │
│  │ • progressPercent, lastReadEpoch │  │ • startPage, endPage, visited  │  │
│  │ • totalTimeSeconds               │  └────────────────────────────────┘  │
│  └──────────────────────────────────┘                                      │
└───────────────────▲────────────────────────────────────┬───────────────────┘
                    │ Atomic Write (Mutex + AppScope)    │ Reactive StateFlow
                    │ & Canonical Read                   ▼
┌───────────────────┴────────────────────────────────────────────────────────┐
│              MulberryStorageManager (Unified History Engine)               │
│  • readingHistoryFlow: StateFlow<ReadingHistoryIndex>                      │
│  • updateBookPageProgress()  [Debounced 800ms on page turn + Room sync]    │
│  • flushReadingSession()     [Idempotent onPause/exit + Room & Plan sync]  │
│  • syncDiskWithDatabase()    [Hydrates Room BookEntity from history JSON]  │
└───────▲──────────────────────┬─────────────────────────┬───────────────────┘
        │                      │                         │
        │ Page Turn & Exit     │ Hydrated Book Flows     │ Derived Metrics
        ▼                      ▼                         ▼
┌───────────────────┐  ┌───────────────────────┐  ┌──────────────────────────┐
│  ReaderActivity   │  │ Desk & Library Views  │  │  StudyMetricsManager &   │
│  & PdfViewer      │  │ • DeskScheduleVM      │  │  ScheduleRepository      │
│ • Deterministic   │  │ • MulberryViewModel   │  │ • Streak, Velocity,      │
│   canonical slug  │  │ • Resume Page Badges  │  │   7-Day Matrix, Subjects │
│ • Restores page   │  │ • Continue Reading    │  │ • Weekly Completed Pages │
│   from JSON first │  │   & Shelf Progress    │  │   & Minutes from JSON    │
└───────────────────┘  └───────────────────────┘  └──────────────────────────┘
```

### Data Model & Canonical Key Strategy
- **Canonical `bookSlug` Resolution**:
  - Every book opened in `ReaderActivity` resolves a deterministic `bookSlug` in priority order:
    1. Explicit `EXTRA_BOOK_SLUG` passed from `DeskRootScreen`, `LibraryScreen`, or `MainActivity`.
    2. Room `BookEntity.slug` matched by `bookId`, `binFilePath`, `uriString`, or `title`.
    3. File name without extension (for `/sdcard/Mulberry/<slug>.bin` or external PDFs) slugified consistently.
- **`ReadingHistoryIndex` (`/sdcard/Mulberry/reading_history.json`)**:
  - `books`: Holds the latest `BookReadingState` per `bookSlug` (`lastReadPage`, `totalPages`, `progressPercent`, `lastReadEpochMillis`, `totalTimeSeconds`, `bookTitle`, `subject`).
  - `logs`: Holds chronological `ReadingActivityLog` entries (`logId`, `sessionId`, `bookSlug`, `bookTitle`, `subject`, `startedAtEpochMillis`, `endedAtEpochMillis`, `durationSeconds`, `startPage`, `endPage`, `pagesVisitedCount`).

### Interactive Component & State Mapping
1. **Opening a Book (`DeskRootScreen`, `LibraryScreen`, `MainActivity` -> `ReaderActivity` -> `SinglePagePdfViewer`)**:
   - All `ReaderActivity.launch()` call sites pass `bookSlug = book.slug`.
   - `ReaderActivity.startAsyncPreparation()` loads the book's state from `MulberryStorageManager.getBookReadingState(context, effectiveSlug, bookTitle)` (falling back to Room DB only if not yet in `reading_history.json`).
   - If not launching a scheduled session with an explicit `sessionStartPage`, `ReaderActivity` sets `currentSinglePage` and `singlePageTargetJump` to `(savedPage - 1).coerceIn(0, detectedPageCount - 1)` before transitioning `readerLoadState` to `Ready`.
   - `SinglePagePdfViewer` keys `initialSpreadIndex` and `activeAnchorPageIndex` properly on `initialPage` and `pageCount`, and suppresses premature page-0 emissions while syncing to `initialPage`.
2. **Turning Pages (`SinglePagePdfViewer` -> `ReaderActivity`)**:
   - When the user navigates to a new page/spread, `ReaderActivity` updates `currentSinglePage`, records visited page numbers in `visitedPages`, and triggers a debounced (800ms) call to `MulberryStorageManager.updateBookPageProgress(...)`.
   - In dual-page spread mode, if the restored `initialPage` is the right-hand page of a spread, `currentSinglePage` preserves that exact page unless the user turns to a different spread.
3. **Pausing / Closing the Reader (`ReaderActivity.onPause` & Back Navigation)**:
   - Back navigation (`handleOnBackPressed` and TopBar back button) simply calls `flushAndFinish()`, which flushes progress once and calls `finish()`.
   - `onPause()` folds elapsed time since `resumeTimestamp` into `unflushedActiveSeconds` and invokes `flushReadingProgressAsync()` using `MulberryStorageManager`'s application-scoped coroutine (never cancelled by `onDestroy()`).
   - Delta tracking (`unflushedActiveSeconds`, `unflushedVisitedPages`, `currentSessionLogId`) ensures that even if `onPause()` is called multiple times during a reading session, time and visited pages are never double-counted or lost.
4. **Reopening the App & Navigating Across Tabs (`MulberryStorageManager`, `CatalogSyncEngine`, `StudyMetricsManager`, `DeskScheduleViewModel`)**:
   - `MulberryStorageManager.syncDiskWithDatabase()` and `CatalogSyncEngine.reconcileCatalogWithDatabase()` overlay `lastReadPage`, `progressPercent`, `pageCount`, and `lastReadTimestamp` from `/sdcard/Mulberry/reading_history.json` onto Room `BookEntity` rows so `reading_history.json` always wins.
   - `VaultMetadataManager` stops overwriting book reading progress from `.mulberry/library_state.json`.
   - `MulberryHistoryManager` retains only `collection.json` management and delegates any history lookups to `MulberryStorageManager.loadReadingHistory()`.
   - `StudyMetricsManager` computes `StudyMetricsData` reactively from `MulberryStorageManager.readingHistoryFlow` (`/sdcard/Mulberry/reading_history.json`), removing `study_analytics_metrics.json` and all fake demo sessions.
   - `DeskScheduleViewModel` derives weekly completed pages and minutes by combining `/sdcard/Mulberry/reading_history.json` logs from the current week with scheduled session status, and reloads `reading_history.json` on resume/refresh.
