# ClarityLab v0.2.21 build configuration

The fixed workflow path inside GitHub remains:

`.github/workflows/ClarityLab_Import_Bootstrap_Workflow.yml`

The downloadable standalone workflow is versioned as `ClarityLab_0.2.21_Import_Bootstrap_Workflow.yml`. Copy it into GitHub using the fixed repository filename shown above.

## What this workflow does

1. Detects `ClarityLab_<version>_GitHub_Import.zip` in the repository root and validates that its version matches `app/build.gradle.kts`.
2. Extracts source to the repository root, preserving the importer workflow and the uploaded ZIP.
3. Installs Android API 37.0, NDK `29.0.14206865` and CMake `3.31.6`.
4. Downloads NCNN release `20260526` Android Vulkan package and verifies its pinned SHA-256.
5. Finds the arm64-v8a NCNN CMake package directory dynamically.
6. Downloads the full portable Ubuntu bundle from the official `xinntao/Real-ESRGAN` release `v0.2.5.0`, verifies ZIP integrity and checks both Anime model files before staging them into app assets.
7. Runs `:app:testDebugUnitTest` and builds one `arm64-v8a` Debug APK.
8. Uploads `ClarityLab_0.2.21_Debug.apk` as artifact `ClarityLab-0.2.21-Debug-APK`.

## v0.2.21 build fix

The v0.2.2 Actions failure was a Kotlin test-source compile error, not an Android SDK, NDK, CMake, NCNN or model-download failure. `TilePlannerTest.kt` referenced `tile.x.coreWidth` and `tile.y.coreHeight`, but those computed properties belong to `TileRegion`. The two assertions now use `tile.coreWidth` and `tile.coreHeight`. No production code was changed by this patch.

## Upload procedure

- Replace `.github/workflows/ClarityLab_Import_Bootstrap_Workflow.yml` with the versioned standalone workflow file; do not change the filename inside GitHub.
- Commit that workflow update first.
- Upload `ClarityLab_0.2.21_GitHub_Import.zip` to the repository root and commit it afterward.
- Do not upload BuildConfig ZIP or the regular Source ZIP as the source-import ZIP.

## Toolchain

- Android Gradle Plugin: 9.3.1
- Gradle: 9.5.0
- JDK: 17
- Kotlin / Compose Compiler Plugin: 2.4.21
- Compose BOM: 2026.09.00
- `compileSdk`: 37 (SDK package `platforms;android-37.0`)
- `targetSdk`: 36
- NDK: `29.0.14206865`
- CMake: `3.31.6`
