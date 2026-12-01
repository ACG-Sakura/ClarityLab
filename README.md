# ClarityLab Android

**Version:** `0.1.6`  
**Application ID:** `com.claritylab.app`  
**Purpose:** Fully local Android image enhancement app (AI inference is still under development).  
**Target test device:** OnePlus Ace 5 Pro / Android 16 / 16 GB RAM.

## What's new in 0.1.6

- Fixed the GitHub Actions API 37 SDK package selection. SDK Manager publishes Android API 37.0 as `platforms;android-37.0`, not `platforms;android-37`.
- Added a CI-only `platforms/android-37` compatibility link for the Android Gradle Plugin's integer `compileSdk = 37` path lookup.
- Added explicit checks for SDK installation and the compatibility path before Gradle starts.
- Kept the v0.1.5 compact home workspace and Material 3 bottom-sheet settings unchanged.
- Kept Debug-only development APK builds; no unsigned Release APK is generated.

## Current application features

- Visible app and launcher name: **ClarityLab**. No subtitle is displayed.
- Compact home workspace with image preview and summary cards; the full settings list is not placed on the home page.
- Manual image-category selection in a Material 3 modal bottom sheet: anime, portrait, landscape/building and general.
- AI model selection in a modal bottom sheet. Model names show suitability tags and category recommendations. Up to three may be selected and are intended to run sequentially.
- Output scale and denoise preference are configured together in a bottom sheet.
- Advanced information appears in a separate bottom sheet.
- The image preview shows source resolution, MIME type, file size and estimated output dimensions.
- Processing and result pages are scaffolds for future engine output.
- `applicationId` remains `com.claritylab.app` to preserve app identity across upgrades.

## Current limitations (important)

The app currently provides the redesigned UI and local image-selection/preview flow, but **does not yet perform real AI image enhancement**. The NCNN/Vulkan JNI runtime, model assets, model-specific inference adapters, tile inference/stitching, cancellation, and MediaStore saving are not yet integrated. Pressing the processing button will explicitly report that the model/runtime is unavailable rather than pretend that an image was enhanced.

The advanced-settings sheet describes the planned resource and tile strategy. The existing `TilePlanner` only calculates tile geometry; it does not yet execute model inference or dynamically calibrate tile sizes on the phone.

## Build with GitHub Actions

The project includes only one development workflow:

`.github/workflows/ClarityLab_Import_Bootstrap_Workflow.yml`

1. Replace the repository's fixed-name workflow with `ClarityLab_0.1.6_Import_Bootstrap_Workflow.yml` from the BuildConfig package.
2. Upload `ClarityLab_0.1.6_GitHub_Import.zip` to the root of the `ACG-Sakura/ClarityLab` repository and commit it.
3. The workflow validates the ZIP filename against `versionName`, extracts the source, installs the Android SDK platform, runs unit tests and builds a Debug APK.
4. For API 37, the workflow installs `platforms;android-37.0`. It then creates the `platforms/android-37` compatibility link required for AGP's `compileSdk = 37` lookup.
5. Open the Actions run and download `ClarityLab-0.1.6-Debug-APK`. The artifact contains `ClarityLab_0.1.6_Debug.apk`.

For a manual run, open Actions → **Import versioned ClarityLab ZIP and build Debug APK** → Run workflow. It selects the highest versioned import ZIP in the repository.

The workflow keeps the uploaded versioned ZIP in the repository after import. This prevents the bot's source-import commit from triggering a second build by deleting the ZIP. Old import ZIPs can be removed manually when convenient.

Debug APKs use the runner-generated debug signing key. Keys are not guaranteed to match between separate GitHub runner sessions, so Android may require uninstalling an earlier debug build before installing a later one. Do not treat the Debug APK as a signed release package.

## Toolchain

- Android Gradle Plugin: 9.3.1
- Gradle: 9.5.0
- JDK: 17
- Kotlin / Compose Compiler Plugin: 2.4.21
- Compose BOM: 2026.09.00
- `compileSdk`: 37 (API package 37.0)
- `targetSdk`: 36
- `minSdk`: 26

The repository contains `gradle-wrapper.properties` but not the generated wrapper JAR. GitHub Actions installs Gradle 9.5.0 via `gradle/actions/setup-gradle@v4`. To generate a local wrapper, install Gradle 9.5.0 first and run `./bootstrap-wrapper.sh` (Windows: `bootstrap-wrapper.bat`).

## Privacy and temporary files

- No `INTERNET` permission is declared.
- The app uses Android Photo Picker and does not request broad photo-library access.
- No image-processing history database is used.
- Temporary session files are cleared at app startup and best-effort on normal activity destruction. Android may terminate a process without running an exit callback, so previous-session cleanup is also performed on next launch.
- Model files are stored separately from temporary session data and must not be deleted by cache cleanup.
