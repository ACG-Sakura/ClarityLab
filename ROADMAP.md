# Development roadmap

## 0.1.9 — Fix official Anime model asset source

- [x] Replace the CLI-only v0.2.0 archive URL with the full official Real-ESRGAN v0.2.5.0 Ubuntu portable bundle.
- [x] Add early archive-size, ZIP-integrity and model-file presence checks.
- [ ] Verify the corrected native Debug APK build in GitHub Actions.
- [ ] Test actual Vulkan inference on the OnePlus Ace 5 Pro / Adreno GPU.

## 0.1.8 — First native Real-ESRGAN Anime integration

- [x] Add NCNN Android Vulkan prebuilt integration for `arm64-v8a`.
- [x] Add JNI session lifecycle, model loading and tile inference entry points.
- [x] Wire the Real-ESRGAN x4plus-anime model adapter with explicit `data` / `output` blob names.
- [x] Try Vulkan first and retry the image on CPU after handled native backend errors.
- [x] Connect overlapped tile planning to region decode, inference, core crop and output assembly.
- [x] Add per-tile progress callbacks and serial tile scheduling with a yield between tiles.
- [x] Add output-memory checks, native resource cleanup and MediaStore save.
- [ ] Verify the new native Debug APK builds in GitHub Actions.
- [ ] Test actual Vulkan inference on the OnePlus Ace 5 Pro / Adreno GPU.
- [ ] Compare CPU and Vulkan output, speed, memory, temperature and UI responsiveness.
- [ ] Test large images, transparency, EXIF orientation, failed save and app termination.

## 0.2.0 — Stabilize the first real model

- Improve streaming output assembly to reduce final-bitmap memory pressure.
- Add more precise native error codes and a visible CPU/Vulkan mode indicator.
- Improve cancellation at safe tile boundaries and ensure pause/cancel UI text matches behavior.
- Calibrate default tile size on the Ace 5 Pro; thermal/memory policy is currently sampled per image.
- Verify color handling, EXIF orientation, alpha and edge seams across representative images.

## 0.3.0 — Add another image category/model

- Evaluate Real-CUGAN or Waifu2x for anime image noise-removal controls.
- Only enable a model after its input/output normalization, tensor names, scales, denoise mapping, memory needs and license are verified.
- Add per-model capability metadata so unsupported controls are disabled or explained.

## 0.4.0 — General photos and portraits

- Add a general photo model, then evaluate portrait restoration separately.
- Compare model results sequentially and add before/after zoom comparison.
- Avoid loading multiple models at once.

## 0.5.0 — Production-quality local workflow

- Add streaming/chunked output encoding and more robust recovery from process death.
- Improve pause/resume for long images without interrupting an active native tile.
- Add model package management with checksums and license notices.
- Configure a stable private signing key and signed release build only when ready for distribution.
