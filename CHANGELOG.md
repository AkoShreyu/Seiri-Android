# Changelog

All notable changes to Seiri Android will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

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
