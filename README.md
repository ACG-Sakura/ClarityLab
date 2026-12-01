# ClarityLab Android

**Version:** `0.1.7`  
**Application ID:** `com.claritylab.app`  
**Purpose:** Fully local Android image enhancement app (AI inference is still under development).  
**Target test device:** OnePlus Ace 5 Pro / Android 16 / 16 GB RAM.

## What's new in 0.1.7

- Added multi-image selection from Android Photo Picker, with a 20-image session cap, thumbnail strip, per-image removal and clear-all.
- Added a sequential batch-task screen with per-image states, aggregate progress, pause/resume between images and cancel-remaining behavior.
- Added blurred image-fill preview background while keeping the foreground image at its original aspect ratio and uncropped.
- Added a full-screen viewer with pinch zoom, pan and double-tap zoom/reset.
- Replaced the denoise slider with four discrete presets: Off, Light, Standard and Strong.
- Removed the Advanced Settings entry and confirmation buttons from settings sheets; selections apply immediately.
- Removed the model-limit toast. When three models are selected, remaining unchecked models are disabled; the `selected / 3` count remains visible.
- Added an internal thermal/memory-aware tile-size policy (256 / 192 / 128 px), one in-flight tile at a time and a yield-between-tiles policy for the future native inference loop.
- Kept the app label `ClarityLab`, no subtitle, and the same application ID.

## Current application features

- Visible app and launcher name: **ClarityLab**. No subtitle is displayed.
- Compact home workspace with image preview, blurred fill background and image information.
- Choose up to 20 images in one Photo Picker session; add more later, select a current image, remove individual images or clear the selection.
- Manual image-category selection in a Material 3 modal bottom sheet: anime, portrait, landscape/building and general. Selection takes effect immediately.
- AI model selection in a modal bottom sheet. Model names show suitability tags and category recommendations. Up to three may be selected; unchecked models become disabled at the limit. Selections take effect immediately.
- Output scale and denoise preset are configured together in a bottom sheet. Denoise presets are Off / Light / Standard / Strong.
- Full-screen image preview supports pinch zoom, pan and double-tap zoom/reset.
- Batch task UI processes items serially by design and reports each task state. Pause takes effect between images; cancel stops remaining items after the current item.
- Internal resource policy reads Android thermal status and memory pressure between images, selecting a conservative tile core size. It specifies one concurrent tile and yielding between tiles for the native inference implementation.
- `applicationId` remains `com.claritylab.app` to preserve app identity across upgrades.

## Current limitations (important)

The app currently provides the redesigned UI, multi-image selection, image preview and batch-task scaffolding, but **does not yet perform real AI image enhancement**. The NCNN/Vulkan JNI runtime, model assets, model-specific inference adapters, tile inference/stitching, true in-image progress reporting, interruptible native inference, MediaStore saving and completed-result export are not yet integrated. Pressing the processing button will explicitly report that the model/runtime is unavailable rather than pretend that an image was enhanced. Consequently, the current build can verify the selection and task UI, but cannot complete a real image-enhancement batch.

The resource policy is a scheduling foundation, not a live GPU utilization meter. It reads OS thermal/memory signals between image tasks. Once NCNN is integrated, the native inference loop must recheck pressure between tiles, dispatch only one tile at a time, yield between tiles, and support cancellation at safe boundaries. Reducing tile size alone cannot guarantee perfectly smooth UI or prevent thermal throttling; Vulkan driver behavior and model complexity must be tested on the target device.

The existing `TilePlanner` only calculates tile geometry; it does not yet execute model inference or stitch output. The current pause control takes effect between images; pausing in the middle of a native inference call will require a cancellable/progress-aware engine API.

## Build with GitHub Actions

The project includes only one development workflow:

`.github/workflows/ClarityLab_Import_Bootstrap_Workflow.yml`

1. Replace the repository's fixed-name workflow with `ClarityLab_0.1.7_Import_Bootstrap_Workflow.yml` from the BuildConfig package, keeping the fixed filename inside GitHub.
2. Upload `ClarityLab_0.1.7_GitHub_Import.zip` to the root of the `ACG-Sakura/ClarityLab` repository and commit it.
3. The workflow validates the ZIP filename against `versionName`, extracts the source, installs the Android SDK platform, runs unit tests and builds a Debug APK.
4. For API 37, the workflow installs `platforms;android-37.0`. It then creates the `platforms/android-37` compatibility link required for AGP's `compileSdk = 37` lookup.
5. Open the Actions run and download `ClarityLab-0.1.7-Debug-APK`. The artifact contains `ClarityLab_0.1.7_Debug.apk`.

For a manual run, open Actions → **Import versioned ClarityLab ZIP and build Debug APK** → Run workflow. It selects the highest versioned import ZIP in the repository.

The workflow keeps the uploaded versioned ZIP in the repository after import. Old import ZIPs can be removed manually when convenient.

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
- Selected image URIs and thumbnail bitmaps are held in the current app session only. The batch queue is not persisted as history.
- Temporary session files are cleared at app startup and best-effort on normal activity destruction. Android may terminate a process without running an exit callback, so previous-session cleanup is also performed on next launch.
- Model files are stored separately from temporary session data and must not be deleted by cache cleanup.
