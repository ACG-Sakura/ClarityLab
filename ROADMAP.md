# Development roadmap

## 0.1.6 — API 37 GitHub Actions SDK package fix

- [x] Correct package ID from `platforms;android-37` to `platforms;android-37.0`.
- [x] Add an AGP-compatible `platforms/android-37` path link after installing API 37.0.
- [x] Keep the v0.1.5 compact UI and bottom-sheet behavior unchanged.
- [ ] Verify GitHub Actions SDK installation and Gradle build for v0.1.6.
- [ ] Install and test the v0.1.6 Debug APK on the OnePlus Ace 5 Pro.

## 0.1.5 — Home and settings UI redesign

- [x] Rename visible app and launcher label to ClarityLab; remove subtitle.
- [x] Compact home screen without a long list of settings cards.
- [x] Bottom sheets for manual image category, AI model selection, output scale/denoise and advanced information.
- [x] Model tags and category recommendations; maximum three models; one selected by default.
- [x] Show image dimensions and estimated output dimensions.
- [x] Add processing/result page scaffolding and remove stale version text.
- [x] Keep `applicationId` unchanged.
- [ ] Verify on the OnePlus Ace 5 Pro that the home layout fits without scrolling at system font scaling and display-size defaults.
- [ ] Verify bottom-sheet behavior, photo picker, preview and state retention on rotation/process recreation.
- [ ] Verify GitHub Actions tests and Debug APK build for v0.1.5.

## 0.2.0 — NCNN inference foundation

- Integrate a pinned NCNN Android arm64 runtime.
- Add JNI model loading, one-tile inference, cancellation, and deterministic native-resource disposal.
- Add Vulkan capability checks and CPU fallback; verify real inference rather than relying only on device capability flags.
- Audit model file, source code and native dependency licenses independently.

## 0.3.0 — First real AI processing pipeline

- Integrate one real model and its permitted model assets.
- Decode large source images in regions rather than retaining the full source and output in memory.
- Feed overlapped tile inputs to the model, crop each model output to the tile's non-overlapping core, and write output incrementally.
- Add OOM protection, cancellation and cleanup on failure.

## 0.4.0 — Model variety and result comparison

- Add an anime model, a general photo model and portrait restoration only after device testing.
- Run selected models sequentially and present switchable comparison results.
- Add a zoomable original/result comparison surface.

## 0.5.0 — Complete local workflow

- Save final results to Android MediaStore.
- Clean temporary output only after successful save or explicit discard.
- Add real task progress, model status, resource monitoring and device-temperature safeguards.
- Prepare a stable signed release build and GitHub Releases workflow.
