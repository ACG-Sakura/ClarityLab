## 0.2.21 — 2026-12-09

- Bumped Android `versionCode` from 18 to 19 and `versionName` from 0.2.2 to 0.2.21.
- Fixed the v0.2.2 unit-test compilation failure in `TilePlannerTest`: `coreWidth` and `coreHeight` belong to `TileRegion`, not its `AxisTile` members (`x` / `y`). The assertions now read the dimensions from each `TileRegion`.
- No production inference, adaptive tile scheduling, image output or UI behavior was changed in this build-fix patch.
- GitHub Actions must confirm the complete unit-test suite and arm64 Debug APK build; no APK build is claimed by this source package.

## 0.2.2 — 2026-12-09

- Advanced Android `versionCode` from 17 to 18 and `versionName` from 0.2.1 to 0.2.2.
- Replaced the fixed per-image tile list with lazy, adaptive horizontal-band planning. Android thermal status and memory headroom are sampled again between bands, and the next band's core tiles can move between 256, 192 and 128 px without gaps or overlaps.
- Extended low-memory detection to include this process's remaining Java heap headroom as well as Android's system low-memory flag, available system memory and system threshold. This is a conservative scheduling signal; it does not measure native or Vulkan allocations.
- Added detailed per-image timings for region decode/RGB-alpha preparation, native JNI tile calls, tile output conversion/downscale/raw-file writes and streaming PNG encoding.
- Added a result-page summary of the core tile sizes used and the new timing breakdown, making performance tests easier to compare.
- Added an opaque-tile fast path: if the decoded tile contains no non-opaque pixels, the engine no longer creates a 4× alpha Bitmap or alpha pixel plane; transparent tiles retain the prior 4× alpha-resampling path.
- Added unit tests for adaptive tile-plan coverage when tile sizes change between bands and for process-heap/system-memory pressure selection.
- No model weights, NCNN native code, output scale limits, or inference model were changed. Adaptive sizing is sampled between horizontal bands, not during an in-flight tile.
- GitHub Actions and target-phone validation are still required; no APK build or device performance improvement is claimed in this source package.

## 0.2.1 — 2026-12-08

- Bumped Android `versionCode` from 16 to 17 and `versionName` from 0.2.0 to 0.2.1.
- Changed “取消剩余任务” to immediately mark all queued images as cancelled and show an inline confirmation notice; the currently processing image is allowed to finish as before.
- Added “取消全部任务” with a confirmation dialog. Queued images are marked cancelled immediately, while the active image receives a cooperative cancel request and stops at the next safe tile boundary after any in-flight JNI/NCNN call returns.
- Added a distinct “正在取消” active-task status. After the active image stops, unfinished raw/PNG temporary output is removed; already completed image results remain available to save.
- Extended cancellation checks to the end of native tile inference and throughout streaming PNG scanline encoding, and fixed engine cancellation propagation so user-requested cancellation is not misreported as a processing failure.
- Added a unit test that verifies cancellation unblocks a paused tile gate and is observed at the next safe boundary.

## 0.2.0 — 2026-12-08

- Bumped Android `versionCode` from 15 to 16 and `versionName` from 0.1.14 to 0.2.0.
- Moved stale processing-cache cleanup to the application process startup hook. An Activity recreation no longer independently clears the active session directory; a fresh app process removes orphaned PNG/RGBA intermediates left by a prior process exit. Persistent model files remain untouched.
- Hardened temporary-session creation and deletion so failed cleanup is surfaced instead of silently reusing a partially deleted directory. Home navigation now remains in place and shows an error when cleanup fails.
- Added a thread-safe tile-boundary pause gate. A pause request waits for the current NCNN/JNI tile and its output write to finish, then prevents the next tile from starting until resumed. It does not attempt to interrupt an in-flight Vulkan operation.
- Kept “取消剩余任务” semantics explicit: the current image finishes, then queued images are marked cancelled. Cancelling while paused releases the pause gate so the current image can finish safely.
- Added JVM tests for pause/resume gate blocking, idempotent controls and safe release.
- Target-device thermal calibration, EXIF orientation verification and CPU/Vulkan visual/performance comparisons remain pending real-device testing; no device-specific performance numbers are claimed in this release.

## 0.1.14 — 2026-12-01

- Bumped Android `versionCode` from 14 to 15 and `versionName` from 0.1.13 to 0.1.14.
- Added source-pixel-count output limits: 4× up to 5 million pixels, 2× up to 12 million pixels, 1× up to 30 million pixels; images above 30 million pixels are not processed.
- Added 1× output by filtered downscaling of the Real-ESRGAN Anime model's native 4× tile result. The 1×/2× settings reduce final dimensions and temporary storage, but do not proportionally reduce model inference compute.
- Made available output chips respond to the currently previewed image and automatically lower a now-ineligible selection when switching to a larger image.
- Added per-image output-limit validation before Vulkan/CPU initialization. An over-limit image is marked as skipped while the remaining eligible images in the batch continue.
- Added unit tests for the 5 MP / 12 MP / 30 MP boundaries and common 16:9, 1:1, 4:3 and portrait dimensions.

## 0.1.13 — 2026-12-01

- Bumped Android `versionCode` from 13 to 14 and `versionName` from 0.1.12 to 0.1.13.
- Reduced the maximum number of images in one selection/batch from 20 to 10. The Android Photo Picker limit, remaining-capacity calculation and UI counters all use the same limit.
- Replaced the full-size output `ARGB_8888` Bitmap with a disk-backed RGBA canvas. Each completed tile writes only its non-overlapping core rows to a temporary `.rgba` file.
- Added a streaming PNG encoder that reads the backing file one scanline at a time and emits bounded 64 KiB IDAT chunks. A full-resolution output Bitmap is no longer allocated during final assembly/encoding.
- Added a free-space preflight that reserves space for the raw RGBA canvas, encoded PNG and a filesystem margin. Insufficient disk space is reported before Vulkan initialization, avoiding the misleading “正在初始化 Vulkan GPU” state for a storage rejection.
- Kept tile inference serial, model weights, NCNN/Vulkan backend selection, alpha preservation and the x4 model / filtered x2 output behavior unchanged.
- Added JVM tests for streamed PNG validity, pixel channels and alpha preservation, and invalid raw-canvas length rejection.

## 0.1.12 — 2026-12-01

- Bumped Android `versionCode` from 12 to 13 and `versionName` from 0.1.11 to 0.1.12.
- Added a single result-to-home reset path used by both the result-page button and Android system Back.
- Returning home now clears the selected input image list, current selection, preview/viewer bitmaps, batch task queue, diagnostics, progress/pause state, and unsaved temporary output files.
- Added a guard that prevents leaving the result page while MediaStore saving is in progress, avoiding a race with output copying.
- Saved gallery images and persistent model files are not deleted. Image category, selected model, scale and denoise preferences are preserved.
- Preview thumbnails and viewer bitmaps are released after the UI frame has switched away from the previous page.

## 0.1.11 — 2026-12-01

- Bumped Android `versionCode` from 11 to 12 and `versionName` from 0.1.10 to 0.1.11.
- Added JNI queries for the Vulkan physical-device name and physical-device type using NCNN `get_gpu_info()`. Software Vulkan CPU devices are not reported as GPU acceleration.
- Added live inference status reporting: the processing page distinguishes Vulkan initialization, confirmed first-tile Vulkan execution, direct CPU execution and CPU retry after a Vulkan error.
- Added per-image final diagnostics: actual selected backend path, GPU device name when Vulkan completes, CPU reason when applicable, end-to-end processing time, tile count and average JNI tile-call duration.
- A Vulkan route is only marked active after the first native tile call returns successfully. If a handled Vulkan tile/session error occurs, the output is discarded and the image is restarted from the beginning on CPU.
- Clarified in UI/documentation that the average tile time measures the full JNI tile call (including input/output transfer and conversion), not an isolated Vulkan kernel benchmark.
- Added unit tests for Vulkan, CPU-fallback and CPU-only diagnostic/status mapping.
- No model weights, UI layout or image-processing algorithm were changed.

# Changelog

## 0.1.10 — 2026-12-01

- Fixed the native Android build failure caused by the NCNN Android package compiling consumers with `-fno-exceptions` while the JNI bridge used `try`/`catch`.
- Reworked JNI model loading and tile processing to use NCNN status codes, JNI exception checks, checked `malloc` allocations and explicit cleanup; removed C++ exception handlers and exception-dependent temporary vectors/strings.
- Made `-fno-exceptions` and `-fno-rtti` explicit for the JNI bridge target so future native builds use the intended NCNN-compatible compiler mode.
- Advanced Android `versionCode` from 10 to 11 and `versionName` from 0.1.9 to 0.1.10.
- No UI, model download source, inference graph, or model weights were changed.

## 0.1.9 — 2026-12-01

- Bumped Android `versionCode` from 9 to 10 and `versionName` from 0.1.8 to 0.1.9.
- Fixed the GitHub Actions model source: the former `xinntao/Real-ESRGAN-ncnn-vulkan` v0.2.0 Ubuntu asset was only a small CLI executable archive, not the model-weight archive required by the app.
- Switched model extraction to the full portable Ubuntu archive from the official `xinntao/Real-ESRGAN` v0.2.5.0 release.
- Added archive-size and ZIP-integrity guards, explicit checks for both Anime `.param` and `.bin` assets, archive-content diagnostics, and SHA-256 logging.
- No UI or inference algorithm changes in this patch; the build now has a correct upstream model-asset source, pending GitHub Runner confirmation.

## 0.1.8 — 2026-12-01

- Bumped Android `versionCode` from 8 to 9 and `versionName` from 0.1.7 to 0.1.8.
- Added a native JNI bridge to NCNN and a CMake shared library for `arm64-v8a`.
- Added the first real model adapter: Real-ESRGAN x4plus-anime, loaded from packaged `.param` and `.bin` assets.
- Added Vulkan-first execution with a handled-error CPU retry path.
- Connected the overlap-aware tile planner to actual image-region decode, model inference, core cropping and output bitmap assembly.
- Added per-tile progress callbacks, one tile in flight and a coroutine yield between completed tiles.
- Added an output-memory guard, native session cleanup and clearer errors for missing model assets.
- Added 2× output as a filtered resize of the model's native x4 result; 4× uses the model output directly.
- Added MediaStore save to `Pictures/ClarityLab`; cached output is deleted only after a successful save.
- Updated GitHub Actions to install the pinned NDK/CMake versions, download NCNN with SHA-256 verification, obtain the upstream model bundle and build a Debug-only APK.
- Other catalog models remain marked as in development. RealESRGAN Anime does not accept a separate denoise preset.
- This integration is not yet validated on the target phone; GitHub build success and on-device Vulkan inference are separate acceptance steps.

## 0.1.7 — 2026-12-01

- Bumped Android `versionCode` from 7 to 8 and `versionName` from 0.1.6 to 0.1.7.
- Added Photo Picker multi-selection for up to 20 images, with per-image thumbnails, selection switching, individual removal, add-more and clear-all.
- Added sequential batch-task UI with per-image status, aggregate progress, pause/resume between images and cancel-remaining behavior.
- Added a blurred, crop-to-fill preview backdrop while preserving the original image fully fitted in the foreground.
- Added a dedicated full-screen preview with pinch zoom, pan and double-tap zoom/reset.
- Replaced the percentage denoise slider with four named presets: Off, Light, Standard and Strong.
- Removed the Advanced Settings sheet and redundant confirmation buttons. Category changes apply immediately; model and output selections update immediately.
- Replaced the max-three-model toast with disabled unchecked model cards and a live selected-count label.
- Added a thermal/memory-aware tile policy with 256/192/128 px core tile sizes, one concurrent tile and a yield-between-tiles contract.
- Kept the app fully local, the launcher label `ClarityLab`, and `applicationId` unchanged.

## 0.1.6 — 2026-12-01

- Bumped Android `versionCode` from 6 to 7 and `versionName` from 0.1.5 to 0.1.6.
- Fixed GitHub Actions SDK setup for API 37: SDK Manager publishes the platform package as `platforms;android-37.0`, not `platforms;android-37`.
- Added a CI compatibility link from `platforms/android-37` to the installed `android-37.0` directory so AGP's `compileSdk = 37` lookup can resolve the platform.
- Added explicit checks that the API 37 platform is installed and the AGP lookup path exists before Gradle starts.

## 0.1.5 — 2026-12-01

- Bumped Android `versionCode` from 5 to 6 and `versionName` from 0.1.4 to 0.1.5.
- Changed the visible application name and launcher label to `ClarityLab`; removed the home-screen subtitle.
- Replaced the long vertically stacked settings form with a compact home workspace.
- Moved manual image type selection, multi-model selection and output settings into Material 3 modal bottom sheets.
- Limited model selection to three and changed the initial state to one recommended model.
- Added source image resolution, MIME type and estimated output resolution to the image preview area.
- Added dedicated processing and result page scaffolding.
- Kept `applicationId` unchanged to preserve app identity across upgrades.

## 0.1.4 — 2026-11-30

- Bumped Android `versionCode` to 5 and `versionName` to 0.1.4.
- Updated `compileSdk` to API 37 to satisfy Compose 1.12.1 AAR metadata requirements.
- Kept `targetSdk` at API 36.

## 0.1.3 — 2026-11-30

- Bumped Android `versionCode` to 4 and `versionName` to 0.1.3.
- Fixed GitHub Actions SDK setup by removing the redundant `yes | sdkmanager --licenses` pipeline.

## 0.1.2 — 2026-11-30

- Bumped application `versionCode` to 3 and `versionName` to 0.1.2.
- Updated Android GitHub Actions SDK setup.

## 0.1.1 — 2026-11-30

- Added the initial Android application shell, model catalog and tile-planning foundation.
- Added GitHub Actions build workflow and upstream/third-party notices.

