# ClarityLab Android

**Version:** `0.2.21`  
**Application ID:** `com.claritylab.app`  
**Purpose:** Local Android image enhancement; first native model path is Real-ESRGAN x4plus-anime through NCNN.  
**Target test device:** OnePlus Ace 5 Pro / Android 16 / 16 GB RAM.

## What's new in 0.2.21

- Advanced Android `versionCode` to `19` and `versionName` to `0.2.21`.
- Fixed the unit-test compilation error in `TilePlannerTest`: `coreWidth` and `coreHeight` are `TileRegion` properties, not `AxisTile` properties.
- Kept the v0.2.2 adaptive tile planner, detailed inference diagnostics, opaque-tile fast path, model behavior and user-facing features unchanged.
- This patch addresses the exact Gradle failure reported by GitHub Actions; a successful CI build still needs to be confirmed by the next Actions run.

## What's new in 0.2.2

- Advanced Android `versionCode` to `18` and `versionName` to `0.2.2`.
- Re-samples thermal status and system/process memory headroom between horizontal tile bands, adapting the next band to 256 / 192 / 128 px cores while keeping processing serial and gap-free.
- Detects low Java-heap headroom in addition to Android system low-memory signals; it does not claim to measure native/Vulkan memory.
- Adds average tile preparation time, average tile output/write time, streaming PNG encoding time and the tile core sizes actually used to the result diagnostics.
- Skips creation of the 4× alpha bitmap and alpha plane for fully opaque tiles; transparent tiles keep the previous alpha-preservation path.
- Keeps the Real-ESRGAN Anime model, its native x4 inference and the 1×/2× filtered downscale behavior unchanged.

## What's new in 0.2.1

- Advanced Android `versionCode` to `17` and `versionName` to `0.2.1`.
- “取消剩余任务” now immediately marks queued images as cancelled and displays feedback; the current image continues to completion.
- Added “取消全部任务” with a confirmation step. It immediately cancels queued images and cooperatively stops the active image at the next safe tile boundary.
- The active task shows “正在取消” while an in-flight JNI/NCNN tile returns. Streaming PNG encoding also checks the cancellation request per scanline.
- Unfinished temporary output is removed on cancellation; already completed outputs remain available to save.
- Fixed cancellation propagation so a requested cancellation is not converted into a generic image-processing failure, and added a tile-gate cancellation test.

## What's new in 0.2.0

- Advanced Android `versionCode` to `16` and `versionName` to `0.2.0`.
- Moved stale temporary-session cleanup to one-per-process application startup so Activity recreation does not clear a live batch. A fresh process removes abandoned temporary PNG/RGBA data; model weights are excluded.
- Added a safe tile-boundary pause gate. The active native tile completes before pause takes effect; resume continues with the next tile.
- Clarified that “取消剩余任务” finishes the current image and cancels queued images. Cancelling while paused resumes the current image to its next safe completion boundary.
- Added pause-gate JVM tests and surfaced cleanup errors rather than silently proceeding.

## What's new in 0.1.14

- Advanced Android `versionCode` to `15` and `versionName` to `0.1.14`.
- Added 1× output and pixel-count caps: 4× ≤5 MP, 2× ≤12 MP, 1× ≤30 MP; larger images are skipped.
- Applied those limits per image, so one oversized image does not stop the rest of a batch.
- Kept the Real-ESRGAN Anime model's native 4× inference path; 1× and 2× outputs are filtered downscales, not separate native-scale models.
- Limited each image-picker selection/batch to 10 unique images.
- Replaced the full-output `ARGB_8888` Bitmap with a disk-backed RGBA canvas; the final PNG is encoded scanline-by-scanline in bounded IDAT chunks.
- Added a free-space check before Vulkan/CPU initialization, with a specific storage error instead of a misleading GPU-initializing state.
- Added streamed PNG encoder tests for dimensions, color channels, alpha and invalid raw-file lengths.

## Previous 0.1.12 update notes
- Returning from the batch result page to Home (result-page button or Android system Back) now clears the current input selection, thumbnails, current preview/viewer state, batch task queue, progress, diagnostics and unsaved temporary outputs.
- Temporary files under `cacheDir/claritylab-session` are deleted before Home is re-enabled, preventing cleanup from racing a newly started batch.
- Images already saved to `Pictures/ClarityLab` and persistent model weights under `filesDir/models` are not touched.
- The return action is blocked while a MediaStore save is in progress, avoiding a race with output copying.
- Image type, selected model, scale and denoise preferences are preserved for the next batch.
- Old preview and thumbnail bitmaps are released after the previous UI composition is gone.
- No inference algorithm, model weights, Vulkan path or diagnostic semantics were changed.

## What works in this milestone

- The home workbench, manual image type selection, multi-image Photo Picker (up to 10), thumbnails, full-screen zoom viewer and four denoise presets remain available.
- Real image inference is currently enabled only for **Anime** category + **Real-ESRGAN Anime** model. Other model cards remain visible as “开发中” and cannot be selected until their own adapters are integrated.
- One image is decoded and processed at a time. Tiles are sent serially, never concurrently. The tile core is re-selected between horizontal bands from Android thermal status and system/process memory headroom (normal 256 px, moderate thermal pressure 192 px, severe thermal/low memory 128 px; context overlap 16 px). The current band is never changed in-flight.
- The model is a fixed x4 model. The 4× option uses its native output; 2× and 1× downsize the x4 result after tile inference. Lower output scales reduce final storage requirements but do not proportionally lower inference compute.
- Output scale is checked against source pixel count (aspect ratio independent): 4× up to 5 MP, 2× up to 12 MP, 1× up to 30 MP. Above 30 MP is currently unsupported. A batch checks each image independently and skips only the image that exceeds its selected scale limit.
- The app has no `INTERNET` permission. Model weights are packaged into the APK by the GitHub build workflow; the installed app does not download models or upload user images.

## Important limits and behavior

## Inference diagnostics semantics

- The displayed Vulkan device name comes from NCNN's Vulkan physical-device information. NCNN device type 3 (CPU) is never treated as GPU acceleration; types 0–2 are the discrete/integrated/virtual GPU paths.
- The app reports Vulkan as the completed backend only if all tiles finish through the Vulkan-enabled NCNN path without triggering the handled CPU-retry path. This confirms the NCNN Vulkan path; NCNN can still place unsupported operators on CPU.
- If Vulkan initialization/device discovery is unavailable, the task runs directly on CPU and reports that reason. If a Vulkan session/tile fails with a handled native error, ClarityLab discards the partial output and restarts that image on CPU.
- Total elapsed time includes model preparation, decode, tile inference, output composition and PNG encoding. Average per-tile JNI timing measures the full JNI call and data transfer, not only GPU kernel time. Separate averages are also provided for decode/RGB-alpha preparation and tile output/downscale/raw-file writes, together with the whole-image PNG encoding time.

- Real image processing and 4× dimensions were confirmed on the target phone with v0.1.10 (996 × 1280 → 3984 × 5120). The v0.1.11 diagnostic screen was validated on the target phone to verify the reported backend and GPU name; an image result alone does not prove Vulkan was used.
- If Vulkan initialization or a native Vulkan tile fails with a handled backend error, the current image is restarted using NCNN CPU inference and the reason is included in the result diagnostics. A system kill, driver-level process crash or device reset cannot be guaranteed to recover automatically.
- Only `arm64-v8a` is packaged in this development build, matching the target phone. x86 emulator images are not supported by this APK.
- Pause is now honored at tile boundaries. A tile already executing in JNI/Vulkan is allowed to finish, including its non-overlapping output write, before the next tile is dispatched. “取消剩余任务” deliberately finishes the current image and then stops queued images. A process kill during a task cannot preserve the in-memory queue; a fresh process removes abandoned temporary-session files on startup.
- The current model does not expose a separate denoise-strength parameter. The four UI denoise presets are preserved for future model adapters; with Real-ESRGAN Anime the engine reports that the requested denoise preset is not independently applied.
- “取消剩余任务” immediately marks queued images cancelled while the active image finishes. “取消全部任务” immediately cancels queued images and stops the active image after the current uninterruptible JNI tile returns; incomplete temporary outputs are cleaned, while already completed results are preserved.
- Two-times output is a filtered resize of the model's x4 result, not a separately trained native x2 model.
- The final output is backed by a temporary raw RGBA file and encoded as PNG scanlines; no full-size output Bitmap is allocated. This reduces managed-heap pressure but requires temporary disk space. The preflight reserves about twice the raw RGBA size plus 64 MiB; very large images may still be rejected if storage is low.
- Tile size, one-in-flight scheduling and yielding reduce peak working-set and long uninterrupted submissions, but do not guarantee a perfectly stutter-free display. Real Adreno driver behavior still needs device acceptance testing.
- Other models (Real-CUGAN, Waifu2x, general Real-ESRGAN x4plus, GFPGAN and CodeFormer) are catalog entries only; they are not yet runnable.

## GitHub Actions build

The project contains one development workflow:

`.github/workflows/ClarityLab_Import_Bootstrap_Workflow.yml`

1. Replace the repository's fixed-name workflow with `ClarityLab_0.2.21_Import_Bootstrap_Workflow.yml` from the BuildConfig package. Keep the filename inside GitHub exactly `ClarityLab_Import_Bootstrap_Workflow.yml` and commit this change first.
2. Upload `ClarityLab_0.2.21_GitHub_Import.zip` to the root of `ACG-Sakura/ClarityLab` and commit it afterward.
3. The workflow validates the version, installs Android API 37.0, NDK `29.0.14206865` and CMake `3.31.6`.
4. It downloads the NCNN `20260526` Android Vulkan package and verifies its published SHA-256.
5. It downloads the full Ubuntu portable archive from the official Real-ESRGAN v0.2.5.0 release (not the small CLI-only archive), checks the archive size and ZIP integrity, then verifies the `realesrgan-x4plus-anime.param` and `.bin` files before staging them into APK assets.
6. It runs `:app:testDebugUnitTest` and `:app:assembleDebug`, then uploads one artifact: `ClarityLab-0.2.21-Debug-APK`. The APK inside is `ClarityLab_0.2.21_Debug.apk`.

For a manual run, open Actions → **Import versioned ClarityLab ZIP and build Debug APK** → Run workflow. It selects the highest versioned import ZIP in the repository. The uploaded versioned ZIP is retained after source import, so the bot's follow-up commit does not trigger a duplicate build.

Debug APKs use a runner-generated debug signing key. Keys are not guaranteed to match between separate GitHub runner sessions, so Android may require uninstalling an earlier Debug build before installing a new one. Do not treat this Debug APK as a signed release package.

## Batch and output-memory behavior

- The picker and active batch are limited to 10 distinct images. Images remain processed sequentially.
- Per tile, the model output core is written to a temporary random-access RGBA file. The final PNG is encoded one row at a time using bounded IDAT chunks. This removes the previous full-size output Bitmap allocation; temporary disk capacity is checked before any inference session is initialized.
- The preflight reserves approximately twice the raw RGBA canvas size plus 64 MiB to accommodate both the raw canvas and PNG output. If space is insufficient, the task fails with a storage-space explanation; choose a lower output scale or free device storage.
- The temporary raw canvas is deleted after successful encoding and also in failure/cancellation cleanup.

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
