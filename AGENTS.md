# Seiri Gallery — standing rules

Local Danbooru-style gallery built on unified `<stem>.seiri.json` sidecars (ADR-014). Package `com.akoshreyu.seiri`, Jetpack Compose + Material You, minSdk 35.
Modules: `app`, `core:{model,tags,data,bridge,ui}` (data, tags/search, bridge), `feature:{albums,album,viewer,onboarding,settings,search}` (screens), `baselineprofile`.

## Scope
- Features first; UI/UX polish comes after the app is feature complete.
- Only fix real, confirmed problems. No speculative optimisations or "while I'm here" rewrites.
- No dead code, no half-connected features: anything added is wired end to end, anything replaced is removed.

## Behaviour that must not regress
- Lag-free UI. Indexing runs in the background and never blocks the UI.
- Sidecars use `<stem>.seiri.json` (no `.txt` fallback, no `version` field, omit empty sections, delete file when empty).
- Canonical categories: `general`, `artist`, `franchise`, `character`, `meta`, `rating` (`franchise:` / `series:` in search; no `copyright` fallback). `tag_count` skips `rating`.
- Sidecar writes are atomic, preserve `manual_tags` (including `manual_tags.rating`), `captions`, and `transcripts` across AI retagging, and detect outside changes (refuse + reload rather than overwrite).
- Animations stay consistent: one shared exit animation (shrink back into thumbnail/cover) for viewer and albums, used by both back button and back gesture; shared fade elsewhere.

## Build and verify
- Run `source ~/.android-env` before any gradle command (on Windows, ensure `JAVA_HOME`/`ANDROID_HOME` are set and run `.\gradlew.bat`).
- Verify with `./gradlew assembleRelease assembleDebug testDebugUnitTest lint` before committing.
- Commit to `master` with clear messages and push.

## Report
- End with what changed (files, commit), how it was verified, and any doubts or unconfirmed assumptions.
