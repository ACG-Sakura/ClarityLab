# Development roadmap

## 0.1.7 — Batch workflow, preview polish and resource-policy foundation

- [x] Multi-select up to 20 images with thumbnails, add-more, per-image remove and clear-all.
- [x] Sequential batch task list with per-image states and aggregate progress.
- [x] Pause/resume at image boundaries and stop remaining tasks.
- [x] Blurred preview fill behind the uncropped foreground image.
- [x] Full-screen preview with pinch zoom, pan and double-tap zoom/reset.
- [x] Denoise presets (Off / Light / Standard / Strong).
- [x] Remove Advanced Settings UI, confirmation buttons and max-model toast.
- [x] Add Android thermal/memory-informed tile-size policy and serial tile scheduling contract.
- [ ] Verify on the OnePlus Ace 5 Pro: multi-select, large thumbnail batch, blur smoothness, zoom gestures and orientation changes.
- [ ] Verify GitHub Actions tests and Debug APK build for v0.1.7.

## 0.2.0 — NCNN inference foundation

- Integrate a pinned NCNN Android arm64 runtime and JNI model-loading API.
- Add Vulkan capability checks and CPU fallback; verify real inference rather than relying only on device capability flags.
- Implement cancellable/progress-aware inference, deterministic native-resource disposal and one-tile-at-a-time dispatch.
- Recheck thermal/memory pressure between tiles; reduce tile size or insert longer yields under pressure.
- Audit model file, source code and native dependency licenses independently.

## 0.3.0 — First real AI processing pipeline

- Integrate one real model and its permitted model assets.
- Decode large source images in regions rather than retaining the full source and output in memory.
- Feed overlapped tile inputs to the model, crop each model output to the tile's non-overlapping core, and write output incrementally.
- Add OOM protection, cancellation and cleanup on failure.
- Add real per-image and per-tile progress to the batch queue.

## 0.4.0 — Model variety and result comparison

- Add an anime model, a general photo model and portrait restoration only after device testing.
- Run selected models sequentially and present switchable comparison results.
- Add a zoomable original/result comparison surface.

## 0.5.0 — Complete local workflow

- Save final results to Android MediaStore.
- Clean temporary output only after successful save or explicit discard.
- Add robust background-work lifecycle handling and true pause/cancel integration.
- Prepare a stable signed release build and GitHub Releases workflow.
