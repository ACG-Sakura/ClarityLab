# ClarityLab v0.2.2 build configuration

The fixed workflow path inside GitHub remains:

`.github/workflows/ClarityLab_Import_Bootstrap_Workflow.yml`

The downloadable standalone workflow is versioned as `ClarityLab_0.2.2_Import_Bootstrap_Workflow.yml`. Copy it into GitHub using the fixed repository filename shown above.

## What this workflow does

The app source in this release compiles the JNI bridge with C++ exceptions and RTTI disabled, matching the supplied NCNN Android Vulkan package. The bridge does not use C++ `try`/`catch`; it checks JNI errors, NCNN return codes and allocation results.


1. Detects `ClarityLab_<version>_GitHub_Import.zip` in the repository root and validates that its version matches `app/build.gradle.kts`.
2. Extracts source to the repository root, preserving the importer workflow and the uploaded ZIP.
3. Installs Android API 37.0, NDK `29.0.14206865` and CMake `3.31.6`.
4. Downloads NCNN release `20260526` Android Vulkan package and verifies its published SHA-256.
5. Finds the arm64-v8a NCNN CMake package directory dynamically.
6. Downloads the full portable Ubuntu bundle from the official `xinntao/Real-ESRGAN` release `v0.2.5.0`. This is intentionally different from the small CLI-only archive in `xinntao/Real-ESRGAN-ncnn-vulkan` release `v0.2.0` that caused the previous failure.
7. Checks ZIP integrity and a minimum archive-size guard, then verifies that both `realesrgan-x4plus-anime.param` and `realesrgan-x4plus-anime.bin` exist and are non-empty before staging them into app assets. If they are missing, the log prints the `.param`/`.bin` entries found instead of failing later with an empty `cp` path.
8. Runs unit tests and builds one `arm64-v8a` Debug APK. It does not generate an unsigned Release APK.
9. Uploads `ClarityLab_0.2.2_Debug.apk` as artifact `ClarityLab-0.2.2-Debug-APK`.

## Upload procedure

- Replace `.github/workflows/ClarityLab_Import_Bootstrap_Workflow.yml` with the versioned standalone workflow file; do not change the filename inside GitHub.
- Commit that workflow update first.
- Upload `ClarityLab_0.2.2_GitHub_Import.zip` to the repository root and commit it afterward.
- Do not upload BuildConfig ZIP or the regular Source ZIP as the source-import ZIP.

`android-ci.yml` and `release-build.yml` are intentionally not included. Development builds are handled by this single importer workflow; release signing will be added when the app is ready for release.

## Local build

Install JDK 17, Android SDK API 37, NDK `29.0.14206865`, CMake `3.31.6`, Gradle 9.5.0 and extract the NCNN `20260526` Android Vulkan package. Obtain the Anime `.param` and `.bin` pair from the official Real-ESRGAN `v0.2.5.0` full Ubuntu portable bundle and stage it under `app/src/main/assets/models/realesrgan_anime/` as `model.param` and `model.bin`. Then build with:

`gradle -PncnnInstallRoot=<ncnn-package-root> :app:testDebugUnitTest :app:assembleDebug`

The generated Gradle Wrapper JAR is not included; use installed Gradle 9.5.0 or generate the wrapper with the supplied bootstrap script.

## Diagnostics carried forward

The application reports the NCNN Vulkan physical-device name and type, live backend state, direct CPU selection or CPU fallback reason, total per-image processing time, tile count and average full JNI tile-call duration. v0.2.2 adds average region decode/RGB-alpha preparation time, average tile output/downscale/raw-file write time, PNG encoding duration and the core tile sizes used. NCNN CPU device type 3 is not labelled as GPU acceleration. The UI only calls Vulkan active after the first native tile call succeeds. The native GPU name query uses `ncnn::get_gpu_info(gpuId).device_name()`.

## Included application behavior

The application limits each batch to 10 images. It writes the output tile cores into a random-access RGBA backing file and encodes PNG scanlines in bounded chunks, avoiding a full-size output Bitmap. Before starting a Vulkan or CPU session, it verifies that the cache volume has room for the raw canvas, encoded PNG and a 64 MiB reserve.

The app exposes 1×, 2× and 4× final output with source-pixel limits that do not depend on aspect ratio: 4× up to 5 MP, 2× up to 12 MP, and 1× up to 30 MP. Images above 30 MP are skipped. The current model still performs native 4× inference; 1×/2× are filtered output downscales and primarily reduce final dimensions and temporary storage, not model compute. A policy-blocked image does not stop later eligible images in the batch.


## Batch cancellation in v0.2.1

- “取消剩余任务” immediately marks queued images cancelled while the active image continues.
- “取消全部任务” asks for confirmation, marks queued images cancelled immediately and requests safe-boundary cancellation of the active image.
- NCNN/JNI inference already in flight is allowed to return; cancellation is then checked before another native tile starts and during streamed PNG encoding.
- Incomplete temporary PNG/RGBA output is removed. Results from already completed images remain saveable.


## Adaptive resource scheduling in v0.2.2

- Memory pressure includes Android's low-memory flag, available system memory versus the system threshold (with a 512 MiB conservative floor), and remaining Java heap headroom. It does not expose or estimate NCNN/Vulkan native allocation totals.
- Tile size is sampled at the beginning of each horizontal band. The band is tiled using one consistent core size; the following band can use a smaller or larger permitted size if thermal or memory conditions have changed. The 16 px input overlap and one-tile-at-a-time execution remain unchanged.
- The benchmark timings should be compared only for equivalent source dimensions, output scale, model, backend and phone thermal state. JNI timing includes data transfer and native model work, not only GPU kernels.
- The opaque-tile fast path skips the x4 alpha plane only after checking every decoded pixel alpha. If any pixel is not fully opaque, the previous resampled-alpha preservation path is used.
