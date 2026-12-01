# GitHub ZIP import — ClarityLab v0.1.7

1. Open the `ACG-Sakura/ClarityLab` repository.
2. Replace `.github/workflows/ClarityLab_Import_Bootstrap_Workflow.yml` with `ClarityLab_0.1.7_Import_Bootstrap_Workflow.yml` from the v0.1.7 BuildConfig package, keeping this fixed path/name inside GitHub.
3. Upload `ClarityLab_0.1.7_GitHub_Import.zip` to the repository root and commit it.
4. GitHub Actions validates the ZIP version, extracts the source, installs Android API 37.0, runs unit tests and builds a Debug APK.
5. Download the `ClarityLab-0.1.7-Debug-APK` artifact from that Actions run.

The source ZIP filename includes the version number and must keep that name. The workflow file inside GitHub keeps its fixed filename. The separate BuildConfig ZIP is a backup/configuration package; do not upload it as the source-import ZIP.
