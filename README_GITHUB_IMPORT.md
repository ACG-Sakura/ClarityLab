# GitHub ZIP import — ClarityLab v0.1.10

1. Open the `ACG-Sakura/ClarityLab` repository.
2. Replace `.github/workflows/ClarityLab_Import_Bootstrap_Workflow.yml` with `ClarityLab_0.1.10_Import_Bootstrap_Workflow.yml` from the v0.1.10 BuildConfig package. Keep this fixed filename inside GitHub.
3. Commit the workflow replacement first so the next source upload uses the corrected model-bundle URL.
4. Upload `ClarityLab_0.1.10_GitHub_Import.zip` to the repository root and commit it.
5. GitHub Actions installs API 37, NDK/CMake, downloads and verifies the NCNN Vulkan package, downloads the full official Real-ESRGAN v0.2.5.0 Ubuntu bundle, verifies the expected Anime `.param` and `.bin` files, runs unit tests and builds the arm64 Debug APK.
6. Download the `ClarityLab-0.1.10-Debug-APK` artifact from that Actions run.

The source ZIP filename includes the version and must keep that name. The workflow file inside GitHub keeps its fixed filename. Do not upload the regular Source ZIP or BuildConfig ZIP as the source-import ZIP.

The workflow stages model weights only during the build; the large `.param` and `.bin` files are excluded from source control. The APK embeds them in its assets. Only the Debug variant is produced; a stable signed Release variant is deferred.
