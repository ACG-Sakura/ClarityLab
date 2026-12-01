## 0.1.12 — inference backend visibility

- [x] Query the Vulkan device name from NCNN via JNI.
- [x] Report Vulkan initialization and confirmed first-tile execution in the processing UI.
- [x] Distinguish direct CPU execution from CPU retry after a handled Vulkan failure.
- [x] Record per-image end-to-end duration, tile count and average JNI tile-call duration.
- [x] Add unit tests for diagnostic/status mapping.
- [ ] Verify Android Gradle + NDK Debug APK build in GitHub Actions.
- [ ] Confirm the displayed backend and device name on the OnePlus Ace 5 Pro.
- [ ] Stress-test repeated/batch inference, thermal behavior and Vulkan fallback.

# Development roadmap

## 0.1.10 — JNI no-exceptions build compatibility

- [x] Remove `try`/`catch` from the JNI bridge to match the NCNN Android package's `-fno-exceptions` compiler mode.
- [x] Replace bridge-owned temporary `std::vector` / `std::string` allocations with checked JNI string access and checked `malloc` allocations.
- [x] Use NCNN status codes and explicit cleanup paths for native model loading and tile processing.
- [x] Make `-fno-exceptions` and `-fno-rtti` explicit on the JNI target.
- [x] Verify the corrected Android native Debug APK build in GitHub Actions.
- [x] Complete one real image inference and confirm expected 4× dimensions on the target phone.
- [ ] Verify whether the successful run used Vulkan GPU or CPU fallback.
- [ ] Stress-test repeated/batch inference, thermal behavior and Vulkan fallback.

## 0.1.8 — First native Real-ESRGAN Anime integration

- [x] Add NCNN Android Vulkan prebuilt integration for `arm64-v8a`.
- [x] Add JNI session lifecycle, model loading and tile inference entry points.
- [x] Wire the Real-ESRGAN x4plus-anime model adapter with explicit `data` / `output` blob names.
- [x] Try Vulkan first and retry the image on CPU after handled native backend errors.
- [x] Connect overlapped tile planning to region decode, inference, core crop and output assembly.
- [x] Add per-tile progress callbacks and serial tile scheduling with a yield between tiles.
- [x] Add output-memory checks, native resource cleanup and MediaStore save.
- [x] Verify the new native Debug APK builds in GitHub Actions.
- [x] Complete a real Anime image enhancement on the OnePlus Ace 5 Pro and confirm 4× dimensions (996 × 1280 → 3984 × 5120).
- [ ] Verify whether the successful image used Vulkan GPU or CPU fallback.
- [ ] Stress-test repeated/batch inference, thermal behavior and Vulkan fallback.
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
