# Seiri Gallery

Android gallery for photos and videos already stored on the device. Albums, the photo grid, and the viewer read MediaStore directly, so they open before tagging finishes. A background Room index parses unified `<stem>.seiri.json` sidecar files (`photo.jpg` next to `photo.seiri.json`) into ratings, artists, franchises, characters, meta, and general tags, then fills in badges without blocking scrolling. Images pinch-zoom. Videos open in an external player.

The app needs Android 15 (API 35) or newer. All files access and media management are both required.

Modules:

- `:core:model` and `:core:tags` are plain Kotlin (folder rules and the sidecar parser).
- `:core:data` is Room, MediaStore, and the indexer.
- `:core:ui` is the theme and shared composables.
- `:feature:albums`, `:feature:album`, `:feature:viewer`, `:feature:onboarding`, `:feature:settings`, and `:feature:search` are the screens.

## Build

```
source ~/.android-env
./gradlew assembleRelease assembleDebug testDebugUnitTest lint
```

Screenshot goldens are recorded with `./gradlew recordRoborazziDebug`.

## Credit

The MediaStore query, including trashed items, and the dynamic Material You theme are adapted from [Coon Gallery](https://github.com/BOTPanzer/Coon-Gallery) by Alejandro Paniagua Moreno (@BOTPanzer).

## License

GNU General Public License v3.0. See `LICENSE`.
