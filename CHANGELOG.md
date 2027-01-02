# Changelog

All notable changes to Seiri Android will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

## [0.6.6] - 2027-01-02
### Changes
- **Top-bar album header:** Moved the album name and size/item count summary directly onto the top bar beside the back button, using `enterAlways` scrolling so it collapses completely when scrolling down and reappears immediately when scrolling up slightly.
- **Grid corner rounding:** Masonry and River layouts (plus drag previews and zoom morph transitions) now use sharp `0dp` corners when **Grid spacing** is below the `3dp` default, and rounded `12dp` corners at `3dp` and above.
- **Zoom level setting:** Added a persistent **Zoom level** selector (`Compact (5 col)`, `Normal (3 col)`, `Zoomed in`) in **Settings > Photos Tab** for changing grid zoom without pinch gestures.
- **Tag on PC job thumbnails:** Recent jobs in **Tag on PC** now show a thumbnail collage (up to 4 items) per job, plus thumbnails beside expanded failed/skipped items.
- **Updater auto-relaunch & Markdown notes:** After an in-app update completes, Seiri now attempts to relaunch automatically on `MY_PACKAGE_REPLACED` (with a high-priority notification fallback for Android 15+ background launch restrictions). Release notes now render in Markdown with a **Show more** / **Show less** toggle.
- **Hidden album shortcuts:** Hidden albums now stay visible in Collections shortcuts and can be opened directly from a shortcut (while still staying excluded from **All** and **Favorites**). The hidden (`VisibilityOff`) icon is shown only inside **Edit shortcuts**.
- **UI revamps:** Revamped **Edit shortcuts** (card-grouped sections, drag-and-drop reordering, tag search), **Album order** (top dropdown selector instead of chips + drag-and-drop reordering with album cover thumbnails), and **Hidden folders** (card-grouped layout, tap to open folder, trailing tonal **Unhide** button, single Add FAB, relative paths, and refreshed empty state).

### Fixes
- **QR scanner on Play Services devices:** Added missing ML Kit `barcode_ui` manifest metadata and ProGuard keep rules, unwrapped the hosting `Activity` reliably, kept consistent scanner options, surfaced actual Google Play Services / `ApiException` status codes in errors and logs, auto-launched scanning after on-demand module install, fell back to direct `startScan()` when availability probing fails, and stopped latching `Unavailable` across taps.
- **Zoom sync across tabs:** Fixed `rememberGridZoomLevel` so changing the zoom level in Settings immediately updates the Photos tab when returning to it.
- **Unindexed hidden folder loading:** Opening a hidden folder directly via shortcut falls back cleanly to MediaStore sort when not present in the Room index.
- Updated `UserPreferencesTest.homePinsRoundTripAndFollowAFolderRename` to match the new behavior keeping hidden folders in `HOME_PINS` (fixes `0.6.5` CI failure).

## [0.6.5] - 2027-01-02
### Changes
- **Top-bar album header:** Moved the album name and size/item count summary directly onto the top bar beside the back button, using `enterAlways` scrolling so it collapses completely when scrolling down and reappears immediately when scrolling up slightly.
- **Grid corner rounding:** Masonry and River layouts (plus drag previews and zoom morph transitions) now use sharp `0dp` corners when **Grid spacing** is below the `3dp` default, and rounded `12dp` corners at `3dp` and above.
- **Zoom level setting:** Added a persistent **Zoom level** selector (`Compact (5 col)`, `Normal (3 col)`, `Zoomed in`) in **Settings > Photos Tab** for changing grid zoom without pinch gestures.
- **Tag on PC job thumbnails:** Recent jobs in **Tag on PC** now show a thumbnail collage (up to 4 items) per job, plus thumbnails beside expanded failed/skipped items.
- **Updater auto-relaunch & Markdown notes:** After an in-app update completes, Seiri now attempts to relaunch automatically on `MY_PACKAGE_REPLACED` (with a high-priority notification fallback for Android 15+ background launch restrictions). Release notes now render in Markdown with a **Show more** / **Show less** toggle.
- **Hidden album shortcuts:** Hidden albums now stay visible in Collections shortcuts and can be opened directly from a shortcut (while still staying excluded from **All** and **Favorites**). The hidden (`VisibilityOff`) icon is shown only inside **Edit shortcuts**.
- **UI revamps:** Revamped **Edit shortcuts** (card-grouped sections, drag-and-drop reordering, tag search), **Album order** (top dropdown selector instead of chips + drag-and-drop reordering with album cover thumbnails), and **Hidden folders** (card-grouped layout, tap to open folder, trailing tonal **Unhide** button, single Add FAB, relative paths, and refreshed empty state).

### Fixes
- **QR scanner on Play Services devices:** Added missing ML Kit `barcode_ui` manifest metadata and ProGuard keep rules, unwrapped the hosting `Activity` reliably, kept consistent scanner options, surfaced actual Google Play Services / `ApiException` status codes in errors and logs, auto-launched scanning after on-demand module install, fell back to direct `startScan()` when availability probing fails, and stopped latching `Unavailable` across taps.
- **Zoom sync across tabs:** Fixed `rememberGridZoomLevel` so changing the zoom level in Settings immediately updates the Photos tab when returning to it.
- **Unindexed hidden folder loading:** Opening a hidden folder directly via shortcut falls back cleanly to MediaStore sort when not present in the Room index.

## [0.6.4] - 2027-01-02
- Fixed `AboutVersionAndIconTest` to verify against the live package version/code dynamically instead of hardcoded `0.6.2`.
- Updated `GalleryScreenshotTest` baselines for the compact 2-line album header and Collections `"Order"` header (without `"Pinned"` / `"Edit"`).
- Includes all changes from **0.6.3**: Hold to select toggle & overflow Select, Random/Resolution/Tag count/Rating sort, compact collapsible album header, Collections album ordering & redesigned Settings > Collections, Trash foreign-media & `.trashed-<ts>-<stem>.seiri.json` sidecar lifecycle, Search `tag_count:x+` / `50+` / `100+` / Favorites filter, Grid spacing fix, Default startup tab fix, and Play Services QR module install.

## [0.6.3] - 2027-01-02
- Added **Hold to select** toggle in **Settings > Appearance & Theme** (scoped to inside albums, Photos tab, and Search results; Collections album long-press stays enabled). When off, **Select** appears in the overflow menu.
- Added **Random** sort (deterministic per-session `splitMix64` seed shared with the Viewer, plus **Reshuffle**) alongside **Resolution**, **Tag count** (Most/Fewest), and **Rating** (Explicit/General first) in the Sort menu, with Room-backed album sorting for tag count and rating.
- Shrunk the album header to a compact 2-line layout (single-line ellipsized name + size & item count) that collapses completely when scrolling down.
- Added **Album order** for Collections (**On this device**): last edited, oldest, name (A–Z / Z–A), size, item count, and manual ordering, with a dedicated `Album order` editor.
- Removed the `"Pinned"` header, `"Edit"` button on Collections, and the `Shortcuts` switches (`hiddenShortcuts`) from **Settings > Collections**; added **Shortcuts editing** and **Album order** entries that open their editors directly.
- Fixed Trash restore and permanent delete for media trashed by another app (MediaStore snapshot fallback with `MIME_TYPE`, `.trashed-<ts>-<stem>.seiri.json` sidecar pairing on trash, explicit sidecar-deletion warning, reload/reconcile on restore only, and `finishDelete()` verification).
- Added Search `tag_count:x+` (`>= x` semantics), `tagcount:` alias, `50+` and `100+` chips, and a **Favorites** filter (`is:fav` / `-is:fav`) in the Search Builder filters; removed unused `SearchFilterSheet.kt`.
- Fixed **Grid spacing** in **Settings > Appearance & Theme** by wiring `gridSpacingDp` into all four media grid layouts (Compact, Comfortable, Masonry, River) and the album preview grid.
- Fixed **Default startup tab** so switching it in Settings no longer immediately navigates away from Settings.
- Updated **Tag on PC** QR scanning to download the Play Services barcode module on demand via `ModuleInstall` and keep the button visible with an explanatory message only when tapped on devices without Play Services.

## [0.6.2] — 2027-01-01
- Added **Tag with PC** (`tag_on_pc`) to the viewer overflow / customizable quick actions menu (auto-appended once for existing installs), shown only when a connected paired PC is online and the item is an untrashed image.
- Redesigned the viewer bottom drawer: `Tags (N)` header with persisted **Sort** (A–Z / Confidence) and **Confidence %** (show/hide) toggles plus **Edit** mode (staged draft with `+` on every category, Rating edit, Captions `+`, and **Reset** / **Save** bar with discard confirmation).
- Styled viewer tags as pill-shaped category-tinted chips with adaptive multi-section row packing, ellipsized long tag text with full unwrapped name in the chip menu, and empty sections hidden outside Edit mode.
- Added collapsible **File Details** card (starts collapsed, default **Bottom** with a **Settings > Viewer Screen** `Bottom` / `Top` placement option), with Captions & Transcripts displayed right above it.
- Made all 6 category sections in the **Tags** tab (`RATING`, `ARTISTS`, `FRANCHISE`, `CHARACTERS`, `META`, `TAGS`) collapsible with state persisted in DataStore; removed `tagAutoCollapseCharacters`.

## [0.6.1] — 2027-01-01
- Unified `<stem>.seiri.json` sidecar support and `franchise` category rename (ADR-014), with `series:` search alias and DB migration clearing stale `.txt` index stamps.
- Viewer info sheet: restored Material 3 rounded outlined tag chips across all confidence display modes (`percent`, `decimal`, `bar`, `hidden`).
- Moved `Copy JSON` and `Clear tags` actions to the viewer overflow menu / customizable toolbar quick actions (auto-appended once for existing installs).
- Added caption creation (`+`) and editing directly in the info sheet; new and edited captions save under `manual` while preserving original model captions, and deleting a caption only removes the `.seiri.json` file when empty.

## [0.6.0] — TBD
- Adaptive launcher icon: two-heart mark (red front, teal back) on pink, plus a themed monochrome layer and notification small icon.
- App version set to 0.6.0 (versionCode 600). About reads the live package version.
- Material 3 Expressive motion scheme, wavy progress and loading indicators, animated progress counts, and a one-per-launch home header animation honoring reduced motion.

## Releases
- Release tags use `vX.Y.Z` (for example `v0.6.0`) on the commit that ships that version, or `vX.Y.Z-beta.N` for pre-releases.
- Android and desktop are versioned independently; tags in this repository describe this app only.
