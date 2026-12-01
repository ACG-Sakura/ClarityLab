# GitHub ZIP import — ClarityLab v0.1.6

1. Open the `ACG-Sakura/ClarityLab` repository.
2. Replace `.github/workflows/ClarityLab_Import_Bootstrap_Workflow.yml` with the versioned workflow file from the v0.1.6 BuildConfig package, keeping this fixed path/name inside GitHub.
3. Upload `ClarityLab_0.1.6_GitHub_Import.zip` to the repository root and commit it.
4. GitHub Actions validates and expands the project, installs Android API 37.0 using the package ID that SDK Manager publishes, runs unit tests and builds a Debug APK.
5. Download the `ClarityLab-0.1.6-Debug-APK` artifact from that Actions run.

The source ZIP filename includes the version number and must keep that name. The workflow file inside GitHub keeps its fixed filename. The separate BuildConfig ZIP is a backup/configuration package; do not upload it as the source-import ZIP.
