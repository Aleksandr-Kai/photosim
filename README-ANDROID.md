# PhotoSim for Android

The Android app is a native Kotlin Activity that shows the web calculator in a WebView. The bundled HTML, CSS, JavaScript, fonts and images live in `app/src/main/assets`, so the app works fully offline and **declares no permissions** (not even internet).

- Package: `io.github.aleksandrkai.photosim` (Kotlin namespace stays `com.focuscalc.dof`)
- `minSdk 23`, `targetSdk 36`
- Locked to landscape, fullscreen (system bars hidden, content kept out from under display cutouts)
- UI language follows the device (English / Russian)
- External links (the author's Telegram) open in the browser; the WebView itself only ever shows the bundled assets, so the page's `window.AndroidApp` bridge is never exposed to other sites

## Updating the web code inside the app

`index.html`, `styles.css` and `script.js` in the repository root are the source of truth.

```
python3 tools/sync-android-assets.py
```

copies them into `app/src/main/assets` (swapping the Google Fonts links for the bundled IBM Plex fonts and enabling the fullscreen HUD by orientation alone) and refreshes the GitHub Pages copies in `docs/`.

## Build

Needs the Android SDK (platform 36) and Gradle 8.13. Create `local.properties` with `sdk.dir=...` if your SDK is not found automatically.

```
gradle assembleDebug     # installable debug build (package ...photosim.debug)
gradle bundleRelease     # app/build/outputs/bundle/release/app-release.aab for Google Play
gradle assembleRelease   # signed APK for direct installs
```

Release builds are signed with the upload key described in `keystore.properties` (not in git; see `store/PLAY_CONSOLE_CHECKLIST.md`). Without that file the release build is produced unsigned.

## Publishing

Everything for the Google Play listing (texts, graphics, screenshots, console checklist) is in [`store/`](store/).
