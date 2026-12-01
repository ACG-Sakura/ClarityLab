# ClarityLab v0.1.6 build configuration

The fixed workflow path inside GitHub remains:

`.github/workflows/ClarityLab_Import_Bootstrap_Workflow.yml`

The downloadable standalone workflow is versioned as `ClarityLab_0.1.6_Import_Bootstrap_Workflow.yml`. Copy it into GitHub using the fixed repository filename shown above.

## What changed in v0.1.6

The previous run failed before Gradle because the workflow requested `platforms;android-37`. SDK Manager publishes API 37.0 under the package ID `platforms;android-37.0`. This workflow now installs that package and creates the `platforms/android-37` compatibility link expected by the project's `compileSdk = 37` lookup.

## What the workflow does

1. Triggers when a versioned `ClarityLab_<version>_GitHub_Import.zip` is committed at the repository root, or can be run manually from Actions.
2. Validates the archive and checks its filename version against `app/build.gradle.kts` `versionName`.
3. Extracts the Android project into the repository root while preserving the importer workflow and uploaded ZIP.
4. Installs the correct SDK platform package. For compileSdk 37, it installs `platforms;android-37.0` and provides the AGP-compatible `android-37` path.
5. Runs `:app:testDebugUnitTest` and `:app:assembleDebug`.
6. Uploads a single versioned Debug APK artifact. It does not build an unsigned Release APK in the development stage.

## Upload procedure

- Replace `.github/workflows/ClarityLab_Import_Bootstrap_Workflow.yml` with the same path from this package.
- Upload `ClarityLab_0.1.6_GitHub_Import.zip` to the repository root and commit it.
- Do not upload the BuildConfig ZIP itself as a source ZIP. Do not upload the regular Source ZIP to trigger the importer.

`android-ci.yml` and `release-build.yml` are intentionally not included. Development builds are handled by this single importer workflow; release signing will be added when the app is ready for release.

The project contains `gradle-wrapper.properties`, but not the generated Gradle Wrapper JAR. GitHub Actions installs Gradle 9.5.0 through `gradle/actions/setup-gradle@v4`. For local Wrapper use, install Gradle 9.5.0 and run `bootstrap-wrapper.sh` or `bootstrap-wrapper.bat`.
