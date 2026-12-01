# ClarityLab v0.1.7 build configuration

The fixed workflow path inside GitHub remains:

`.github/workflows/ClarityLab_Import_Bootstrap_Workflow.yml`

The downloadable standalone workflow is versioned as `ClarityLab_0.1.7_Import_Bootstrap_Workflow.yml`. Copy it into GitHub using the fixed repository filename shown above.

## What the workflow does

1. Triggers when a versioned `ClarityLab_<version>_GitHub_Import.zip` is committed at the repository root, or can be run manually from Actions.
2. Validates the archive and checks its filename version against `app/build.gradle.kts` `versionName`.
3. Extracts the Android project into the repository root while preserving the importer workflow and uploaded ZIP.
4. Installs the Android SDK platform. For `compileSdk = 37`, it installs `platforms;android-37.0` and creates the `android-37` compatibility path required by the existing AGP lookup.
5. Runs `:app:testDebugUnitTest` and `:app:assembleDebug`.
6. Uploads a single versioned Debug APK artifact. It does not build an unsigned Release APK in the development stage.

## Upload procedure

- Replace `.github/workflows/ClarityLab_Import_Bootstrap_Workflow.yml` with the versioned workflow file from this package, keeping the fixed path/name inside GitHub.
- Upload `ClarityLab_0.1.7_GitHub_Import.zip` to the repository root and commit it.
- Do not upload the BuildConfig ZIP itself as a source ZIP. Do not upload the regular Source ZIP to trigger the importer.

`android-ci.yml` and `release-build.yml` are intentionally not included. Development builds are handled by this single importer workflow; release signing will be added when the app is ready for release.

The project contains `gradle-wrapper.properties`, but not the generated Gradle Wrapper JAR. GitHub Actions installs Gradle 9.5.0 through `gradle/actions/setup-gradle@v4`. For local Wrapper use, install Gradle 9.5.0 and run `bootstrap-wrapper.sh` or `bootstrap-wrapper.bat`.
