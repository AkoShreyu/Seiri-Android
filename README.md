# Seiri Gallery

Android gallery for photos and videos already stored on the device. This phase lists albums, opens a folder (plus All, Favorites, and Trash), and shows a viewer. Images pinch-zoom. Videos open in an external player.

The app needs Android 15 (API 35) or newer. All files access is required. Media management is recommended so system favorite and trash flags stay visible.

## Build

```
./gradlew assembleDebug testDebugUnitTest lint
```

Screenshot goldens are recorded with `./gradlew recordRoborazziDebug`.

## Credit

The MediaStore query, including trashed items, and the dynamic Material You theme are adapted from [Coon Gallery](https://github.com/BOTPanzer/Coon-Gallery) by Alejandro Paniagua Moreno (@BOTPanzer).

## License

GNU General Public License v3.0. See `LICENSE`.
