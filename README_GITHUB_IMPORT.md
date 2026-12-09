# GitHub ZIP import — ClarityLab v0.2.2

1. Open the `ACG-Sakura/ClarityLab` repository.
2. Replace `.github/workflows/ClarityLab_Import_Bootstrap_Workflow.yml` with `ClarityLab_0.2.2_Import_Bootstrap_Workflow.yml` from the v0.2.2 BuildConfig package. Keep the workflow path and filename inside GitHub fixed.
3. Commit the workflow replacement first so the next source upload uses the v0.2.2 importer.
4. Upload `ClarityLab_0.2.2_GitHub_Import.zip` to the repository root and commit it.
5. GitHub Actions installs the pinned Android API/NDK/CMake toolchain, downloads and verifies the NCNN Vulkan package, obtains the official Real-ESRGAN Anime model files, runs `:app:testDebugUnitTest`, and builds the arm64 Debug APK.
6. Download the `ClarityLab-0.2.2-Debug-APK` artifact from that Actions run. The APK filename is `ClarityLab_0.2.2_Debug.apk`.

The workflow path inside GitHub remains `.github/workflows/ClarityLab_Import_Bootstrap_Workflow.yml`. Do not upload the regular Source ZIP or BuildConfig ZIP as the import ZIP. The versioned import ZIP remains in the repository after source import; the workflow excludes it from the importer's own follow-up commit to avoid a duplicate push-triggered build.

The workflow stages model weights only during the build. They are not committed into the project source. The app has no Internet permission and processes images locally. Only the arm64 Debug APK is produced; a stable signed Release build is deferred.

## v0.2.2 changes included in this import

- Adaptive tile core size is sampled between horizontal bands from thermal state and system/process memory headroom. In-flight native tiles are not interrupted, tiles remain serial, and output coverage stays gap-free.
- Result diagnostics include average preparation time, average JNI tile-call time, average tile-output/write time, PNG encoding time and the selected tile core sizes.
- Fully opaque tiles skip the 4x alpha Bitmap/plane allocation; transparent tiles retain alpha resampling.

## Build requirements

The workflow currently uses JDK 17, Gradle 9.5.0, Android API 37, NDK `29.0.14206865`, CMake 3.31.6 and the pinned arm64 NCNN Android Vulkan package. The app source includes Gradle wrapper properties but not the generated wrapper JAR; the GitHub workflow installs Gradle directly.
