# Changelog

All notable changes to Seiri Android will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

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
