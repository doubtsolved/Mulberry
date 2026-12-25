# Fix Book Preview Images Sync & Sheet Visibility

Resolve why the horizontal book preview strip does not appear in the modal sheet by fixing catalog cache staleness, hardening local database migration and reconciliation, triggering an automatic refresh when a book has no stored previews yet, and tightening the preview strip layout and scroll handling so multiple thumbnails are immediately visible below the tags.

## User Review & Critical Decisions

> [!IMPORTANT]
> Your previous design choices remain unchanged (horizontal strip below tags, full-screen pinch-to-zoom gallery, and `http://doubtsolved.eu.org/book/?id=` share link). Live verification confirmed all 120 catalog books already contain 4–5 valid HTTPS preview `.webp` URLs, so the fix targets the app's sync, migration, and strip layout pipeline directly.

- **Confirmed Root Causes Found**:
  - **Stale Edge Cache & Overwrite Risk**: The primary CDN serves `catalog.json` with a 12-hour edge cache and 7-day client cache; if a stale edge response arrives without `previewUrls`, the sync engine neither checks the GitHub origin fallback nor protects existing stored preview URLs from being overwritten with empty text.
  - **Schema Default Alignment**: Existing upgraded databases default `previewUrlsCsv` to empty text, while the entity definition omitted the matching default annotation—and offline seed data contained no preview URLs.
  - **No On-Open Retry or Loading State**: Opening a book before a fresh sync finishes silently hides the strip instead of triggering a quick catalog refresh or displaying a subtle loading row.
  - **Scroll & Above-the-Fold Tightness**: The strip's press wrapper inside the horizontal list can interfere with smooth scrolling, and taller thumbnails (`98 × 132 dp`) push the strip closer to the bottom edge on compact phones.

## 1. Overview & Core Concept

- **What It Fixes**: Guarantees that opening any catalog book's modal sheet reliably fetches, stores, and displays its `previewUrls` thumbnails right below the tag row—even immediately after an app update or when a CDN edge node lags behind GitHub.
- **Target Audience / Persona**: Students browsing Mulberry Shelf on phones or tablets who want immediate visual previews before downloading.
- **Key Value**: Eliminates silent empty states and ensures the preview strip looks crisp, stays smoothly scrollable, and always opens the full-screen pinch-to-zoom viewer.

## 2. User Experience & Visual Design

- **Key User Flows**:
  - **Fresh Sync or App Upgrade**: App opens a book modal sheet → if `previewUrls` are already stored, the `"Preview Pages"` strip renders immediately below tags showing 3+ compact portrait thumbnails with a peek of the next page.
  - **Migrated / Stale Book Opened**: If a book temporarily has no stored preview URLs while a sync runs (or when an automatic retry kicks off on sheet open), a sleek tonal skeleton row briefly appears below tags and crossfades straight into the real thumbnails as soon as catalog data arrives.
  - **Offline / No Previews Available**: If sync finishes and a book genuinely has no preview URLs, the section collapses cleanly with zero blank gap.
  - **Horizontal Swipe & Full-Screen Zoom**: Swiping left/right across the strip scrolls smoothly without gesture conflict; tapping any thumbnail opens the full-screen swipeable pinch-to-zoom gallery on that exact page.
- **Visual Identity & Theme**:
  - Preserves Mulberry's Liquid Glass aesthetic, semantic theme colors, bundled Poppins/Inter typography, and **Microsoft Fluent icons exclusively** (zero emojis).
  - Compact `3:4` portrait thumbnails: `88 × 118 dp` on phones (fitting cleanly above the bottom action bar with a clear horizontal scroll peek) and `104 × 138 dp` on wide tablets/landscape.
  - Subtle specular rim, frosted page-number pill, tonal loading placeholder, and clean error fallback tile remain intact.
- **Interactive Feedback & Motion**:
  - Uses standard ripple + clean clickable handling inside the horizontal `LazyRow` so touch scrolling and tapping never fight each other.
  - Smooth animated fade/collapse transition between loading skeleton, populated thumbnails, and empty state.

## 3. Key Product Decisions & Trade-Offs

- **Origin-Aware Fallback & Non-Destructive Merge**:
  - *Chosen Approach*: When syncing `catalog.json`, if the CDN payload has zero books containing `previewUrls` (or fails), immediately fetch the raw GitHub origin (5-minute cache). During reconciliation, preserve any existing non-empty `previewUrlsCsv` when an incoming record has empty preview data, and also match catalog items accurately by slug or title.
  - *Why*: Eliminates stale regional CDN edge nodes wiping out or hiding preview images while keeping jsDelivr fast whenever it is fresh.
- **Strict Room Schema Default Match**:
  - *Chosen Approach*: Annotate `previewUrlsCsv` with the exact empty-string default matching `MIGRATION_2_3` so Room validation passes identically on both fresh installs and upgraded devices.
  - *Why*: Guarantees zero destructive resets and protects users' downloaded books and reading progress.
- **Automatic On-Open Sync + Subtle Loading Strip**:
  - *Chosen Approach*: When the modal sheet opens for a book whose `previewUrls` are empty and no sync is active, trigger a background refresh once and display a compact loading placeholder row only while syncing.
  - *Why*: Upgraded users immediately see previews populate without needing to close the sheet or manually pull to refresh.
- **Reliable Horizontal Strip Layout & Gesture Handling**:
  - *Chosen Approach*: Switch the thumbnail strip to a standard left-aligned scrollable layout with crisp edge padding (cleanly centered only when there are 1–2 items on wide/compact layouts that fit without overflow) and replace custom press interception inside the `LazyRow` with standard clickable touch feedback.
  - *Why*: Guarantees thumbnails are never clipped, scrolling is silky-smooth, and more pages fit visibly above the fold on standard phone screens.

## 4. Technical Architecture & Data Strategy *(Technical Reference)*

### Architecture & Component Diagram

```text
┌────────────────────────────────────────────────────────────────────┐
│                    Catalog Sync (Freshness-Guarded)                │
│  1. Fetch jsDelivr CDN catalog.json                                │
│  2. If missing OR zero books have previewUrls ──► Fetch raw GitHub │
│  3. Choose newer / preview-populated catalog payload               │
│  4. Log sync summary (source, total books, books with previews)    │
└────────────────────────────────┬───────────────────────────────────┘
                                 │
                                 ▼
┌────────────────────────────────────────────────────────────────────┐
│               Database Reconciliation & Schema Safety              │
│  • Non-destructive Room upgrade with matching default annotations  │
│  • Preserve existing non-empty previewUrlsCsv if incoming is blank │
│  • Keep offline downloaded-book metadata JSON in sync              │
└────────────────────────────────┬───────────────────────────────────┘
                                 │ reactive BookEntity flow
                                 ▼
┌────────────────────────────────────────────────────────────────────┐
│                 Active Book Modal Sheet (Responsive)               │
│  • On open: if previewUrls empty & not syncing, trigger refresh    │
│  • While syncing & empty ──► subtle shimmer placeholder strip      │
│  • When populated ──► BookPreviewStrip below tags                  │
│      • Compact 3:4 cards (88×118 dp phone / 104×138 dp wide)       │
│      • Clean clickable + ripple inside horizontal LazyRow          │
│      • Tap card ──► Full-screen pinch-to-zoom gallery              │
│  • Share button continues using http://doubtsolved.eu.org/book/?id=│
└────────────────────────────────────────────────────────────────────┘
```

### Data Model & State
- **Database Entity**: Adds matching default-value metadata on `previewUrlsCsv` across both entity definitions so schema validation matches `MIGRATION_2_3` verbatim.
- **Sync Diagnostics**: Adds concise `Log.d` / `Log.w` logging inside the catalog sync engine showing which endpoint responded, total books parsed, and how many carried valid `previewUrls`.
- **Modal Sheet State**: Tracks whether an automatic on-open refresh has already been attempted for the currently opened book ID so it never loops repeatedly on genuinely offline or preview-free books.

### Interactive Component & State Mapping
- **Catalog Sync**: Guards against stale CDN payloads lacking `previewUrls` by falling back to raw GitHub origin, and never overwrites non-empty local `previewUrlsCsv` with blanks.
- **Sheet Open Effect**: Runs once per opened book ID; if `previewUrls.isEmpty()` and `!isSyncing`, calls `refreshLibrary()`.
- **Preview Strip**: Renders loading skeleton tiles while `isSyncing && previewUrls.isEmpty()`, renders the scrollable `LazyRow` of `PreviewPageThumbnail` cards as soon as `previewUrls.isNotEmpty()`, and collapses cleanly when neither applies.
- **Full-Screen Gallery**: Unchanged gesture-safe pinch-to-zoom pager starting at the tapped card index.

### Verification Plan
- Run a clean build check to confirm Room schema/KSP generation and Compose compilation succeed with zero errors.
- Confirm the live catalog parser check matches all 120 books (4–5 HTTPS `.webp` URLs each), verify R8 keeps all `previewUrls` fields, and verify the sheet layout fits the hero cover, metadata, tags, preview strip, and download bar harmoniously across phone and wide screens.
