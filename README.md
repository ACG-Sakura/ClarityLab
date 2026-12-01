# ClarityLab Android

**Version:** `0.1.12`  
**Application ID:** `com.claritylab.app`  
**Purpose:** Local Android image enhancement; first native model path is Real-ESRGAN x4plus-anime through NCNN.  
**Target test device:** OnePlus Ace 5 Pro / Android 16 / 16 GB RAM.

## What's new in 0.1.12

- Advanced Android `versionCode` to `13` and `versionName` to `0.1.12`.
- Returning from the batch result page to Home (result-page button or Android system Back) now clears the current input selection, thumbnails, current preview/viewer state, batch task queue, progress, diagnostics and unsaved temporary outputs.
- Temporary files under `cacheDir/claritylab-session` are deleted before Home is re-enabled, preventing cleanup from racing a newly started batch.
- Images already saved to `Pictures/ClarityLab` and persistent model weights under `filesDir/models` are not touched.
- The return action is blocked while a MediaStore save is in progress, avoiding a race with output copying.
- Image type, selected model, scale and denoise preferences are preserved for the next batch.
- Old preview and thumbnail bitmaps are released after the previous UI composition is gone.
- No inference algorithm, model weights, Vulkan path or diagnostic semantics were changed.

## What works in this milestone

- The home workbench, manual image type selection, multi-image Photo Picker (up to 20), thumbnails, full-screen zoom viewer and four denoise presets remain available.
- Real image inference is currently enabled only for **Anime** category + **Real-ESRGAN Anime** model. Other model cards remain visible as “开发中” and cannot be selected until their own adapters are integrated.
- One image is decoded and processed at a time. Tiles are sent serially, never concurrently. The tile core is selected before each image from Android thermal/memory signals (normal 256 px, moderate thermal pressure 192 px, severe thermal/low memory 128 px; context overlap 16 px).
- The model is a fixed x4 model. The 4× option uses its native output; the 2× option downsizes the x4 result after tile inference.
- The app has no `INTERNET` permission. Model weights are packaged into the APK by the GitHub build workflow; the installed app does not download models or upload user images.

## Important limits and behavior

## Inference diagnostics semantics

- The displayed Vulkan device name comes from NCNN's Vulkan physical-device information. NCNN device type 3 (CPU) is never treated as GPU acceleration; types 0–2 are the discrete/integrated/virtual GPU paths.
- The app reports Vulkan as the completed backend only if all tiles finish through the Vulkan-enabled NCNN path without triggering the handled CPU-retry path. This confirms the NCNN Vulkan path; NCNN can still place unsupported operators on CPU.
- If Vulkan initialization/device discovery is unavailable, the task runs directly on CPU and reports that reason. If a Vulkan session/tile fails with a handled native error, ClarityLab discards the partial output and restarts that image on CPU.
- Total elapsed time includes model preparation, decode, tile inference, output composition and PNG encoding. Average per-tile timing measures the full JNI call and data transfer, not only GPU kernel time.

- Real image processing and 4× dimensions were confirmed on the target phone with v0.1.10 (996 × 1280 → 3984 × 5120). The v0.1.12 diagnostic screen still needs a fresh install/build to verify the reported backend and GPU name; an image result alone does not prove Vulkan was used.
- If Vulkan initialization or a native Vulkan tile fails with a handled backend error, the current image is restarted using NCNN CPU inference and the reason is included in the result diagnostics. A system kill, driver-level process crash or device reset cannot be guaranteed to recover automatically.
- Only `arm64-v8a` is packaged in this development build, matching the target phone. x86 emulator images are not supported by this APK.
- Pause/cancel is safe at image boundaries. A tile already executing in JNI/Vulkan is allowed to finish before the next safe cancellation check.
- The current model does not expose a separate denoise-strength parameter. The four UI denoise presets are preserved for future model adapters; with Real-ESRGAN Anime the engine reports that the requested denoise preset is not independently applied.
- Two-times output is a filtered resize of the model's x4 result, not a separately trained native x2 model.
- The whole final output bitmap is currently held in memory after a guarded estimate. Very large source images may be rejected before inference.
- Tile size, one-in-flight scheduling and yielding reduce peak working-set and long uninterrupted submissions, but do not guarantee a perfectly stutter-free display. Real Adreno driver behavior still needs device acceptance testing.
- Other models (Real-CUGAN, Waifu2x, general Real-ESRGAN x4plus, GFPGAN and CodeFormer) are catalog entries only; they are not yet runnable.

## GitHub Actions build

The project contains one development workflow:

`.github/workflows/ClarityLab_Import_Bootstrap_Workflow.yml`

1. Replace the repository's fixed-name workflow with `ClarityLab_0.1.12_Import_Bootstrap_Workflow.yml` from the BuildConfig package. Keep the filename inside GitHub exactly `ClarityLab_Import_Bootstrap_Workflow.yml` and commit this change first.
2. Upload `ClarityLab_0.1.12_GitHub_Import.zip` to the root of `ACG-Sakura/ClarityLab` and commit it afterward.
3. The workflow validates the version, installs Android API 37.0, NDK `29.0.14206865` and CMake `3.31.6`.
4. It downloads the NCNN `20260526` Android Vulkan package and verifies its published SHA-256.
5. It downloads the full Ubuntu portable archive from the official Real-ESRGAN v0.2.5.0 release (not the small CLI-only archive), checks the archive size and ZIP integrity, then verifies the `realesrgan-x4plus-anime.param` and `.bin` files before staging them into APK assets.
6. It runs `:app:testDebugUnitTest` and `:app:assembleDebug`, then uploads one artifact: `ClarityLab-0.1.12-Debug-APK`. The APK inside is `ClarityLab_0.1.12_Debug.apk`.

For a manual run, open Actions → **Import versioned ClarityLab ZIP and build Debug APK** → Run workflow. It selects the highest versioned import ZIP in the repository. The uploaded versioned ZIP is retained after source import, so the bot's follow-up commit does not trigger a duplicate build.

Debug APKs use a runner-generated debug signing key. Keys are not guaranteed to match between separate GitHub runner sessions, so Android may require uninstalling an earlier Debug build before installing a new one. Do not treat this Debug APK as a signed release package.

## Toolchain

- Android Gradle Plugin: 9.3.1
- Gradle: 9.5.0
- JDK: 17
- Kotlin / Compose Compiler Plugin: 2.4.21
- Compose BOM: 2026.09.00
- `compileSdk`: 37 (SDK package `platforms;android-37.0`)
- `targetSdk`: 36
- `minSdk`: 26
- Android NDK: `29.0.14206865`
- CMake: `3.31.6`
- NCNN: `20260526` Android Vulkan prebuilt package; arm64-v8a is linked into this app.

The repository contains `gradle-wrapper.properties` but not the generated Wrapper JAR. GitHub Actions installs Gradle 9.5.0 through `gradle/actions/setup-gradle@v4`. For a local native build, install JDK 17, Android SDK, NDK, CMake and the NCNN Android Vulkan package, then pass `-PncnnInstallRoot=<extracted-ncnn-package-root>` to Gradle. Also stage the two Anime model files as `app/src/main/assets/models/realesrgan_anime/model.param` and `model.bin`.

## Privacy and temporary files

- No `INTERNET` permission is declared.
- Android Photo Picker is used; broad photo-library access is not requested.
- No image-processing history database is used. The current batch queue exists only in memory for the active session.
- Temporary work files are stored under `cacheDir/claritylab-session` and cleared at startup and best-effort on normal activity destruction. Android may terminate a process without running an exit callback, so next-launch cleanup remains necessary.
- Model files are copied to `filesDir/models/realesrgan_anime` and are deliberately separate from temporary result/cache cleanup.
- A successful MediaStore save creates a user-owned image in `Pictures/ClarityLab`; the temporary copy is then deleted.

## Upstream and licensing notes

See [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) and [`docs/UPSTREAM_RESEARCH.md`](docs/UPSTREAM_RESEARCH.md). NCNN and Real-ESRGAN components are used as upstream dependencies; only the required model `.param`/`.bin` files are extracted from the official full portable bundle. Keep the notices bundled with the project and re-check model-weight redistribution terms before any public release.
