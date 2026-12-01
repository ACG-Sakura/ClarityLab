# Changelog

## 0.1.6 — 2026-12-01

- Bumped Android `versionCode` from 6 to 7 and `versionName` from 0.1.5 to 0.1.6.
- Fixed GitHub Actions SDK setup for API 37: SDK Manager publishes the platform package as `platforms;android-37.0`, not `platforms;android-37`.
- Added a CI compatibility link from `platforms/android-37` to the installed `android-37.0` directory so AGP's `compileSdk = 37` lookup can resolve the platform.
- Added explicit checks that the API 37 platform is installed and the AGP lookup path exists before Gradle starts.
- Removed a duplicate `TextButton` import from the main activity source.
- Kept the v0.1.5 compact home screen, bottom-sheet settings, app label and Debug-only development build behavior unchanged.

## 0.1.5 — 2026-12-01

- Bumped Android `versionCode` from 5 to 6 and `versionName` from 0.1.4 to 0.1.5.
- Changed the visible application name and launcher label to `ClarityLab`; removed the home-screen subtitle.
- Replaced the long vertically stacked settings form with a compact home workspace.
- Moved manual image type selection, multi-model selection, output scale/denoise settings and advanced information into Material 3 modal bottom sheets.
- Limited model selection to three and changed the initial state to one recommended model.
- Added source image resolution, MIME type and estimated output resolution to the image preview area.
- Added dedicated processing and result page scaffolding while preserving explicit messaging that inference and save-to-gallery are not yet integrated.
- Removed the obsolete 0.1.1 status text and manual cache-clear control from the main screen.
- Kept `applicationId` unchanged to preserve app identity across upgrades.
- Simplified GitHub Actions to build unit tests and a Debug APK only; Release APK generation is deferred until release preparation.

## 0.1.4 — 2026-11-30
- Bumped Android versionCode to 5 and versionName to 0.1.4.
- Updated compileSdk to API 37 to satisfy Compose 1.12.1 AAR metadata requirements.
- Kept targetSdk at API 36.

## 0.1.3 — 2026-11-30
- Bumped Android versionCode to 4 and versionName to 0.1.3.
- Fixed GitHub Actions SDK setup by removing the redundant `yes | sdkmanager --licenses` pipeline.

## 0.1.2 — 2026-11-30
- Bumped application versionCode to 3 and versionName to 0.1.2.
- Updated Android GitHub Actions SDK setup.

## 0.1.1 — 2026-11-30
- Added the initial Android application shell, model catalog and tile-planning foundation.
- Added GitHub Actions build workflow and upstream/third-party notices.
