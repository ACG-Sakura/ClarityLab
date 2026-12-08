# GitHub ZIP import — ClarityLab v0.2.1

1. Open the `ACG-Sakura/ClarityLab` repository.
2. Replace `.github/workflows/ClarityLab_Import_Bootstrap_Workflow.yml` with `ClarityLab_0.2.1_Import_Bootstrap_Workflow.yml` from the v0.2.1 BuildConfig package. Keep this fixed filename inside GitHub.
3. Commit the workflow replacement first so the next source upload uses the v0.2.1 workflow.
4. Upload `ClarityLab_0.2.1_GitHub_Import.zip` to the repository root and commit it.
5. GitHub Actions installs API 37, NDK/CMake, downloads and verifies the NCNN Vulkan package, downloads the full official Real-ESRGAN v0.2.5.0 Ubuntu bundle, verifies the expected Anime `.param` and `.bin` files, runs unit tests (including streamed PNG encoder and tile-pause-gate tests) and builds the arm64 Debug APK.
6. Download the `ClarityLab-0.2.1-Debug-APK` artifact from that Actions run.

The source ZIP filename includes the version and must keep that name. The workflow file inside GitHub keeps its fixed filename. Do not upload the regular Source ZIP or BuildConfig ZIP as the source-import ZIP.

The workflow stages model weights only during the build; the large `.param` and `.bin` files are excluded from source control. The APK embeds them in its assets. Only the Debug variant is produced; a stable signed Release variant is deferred.

The v0.2.1 app limits each batch to 10 images and uses a disk-backed RGBA canvas plus streaming PNG encoding for large output images. Ensure the device has sufficient free storage for the temporary raw canvas and final PNG.
