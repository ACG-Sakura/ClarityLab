# ClarityLab development roadmap

## v0.1.14 — pixel-aware output sizing

- [x] Add 1× final output using filtered downscaling from the native 4× result.
- [x] Apply source-pixel limits independent of aspect ratio: 4× ≤5 MP, 2× ≤12 MP, 1× ≤30 MP.
- [x] Reject images above 30 MP before starting inference.
- [x] Skip only policy-blocked images while continuing the rest of a batch.
- [x] Add boundary and aspect-ratio policy tests.
- [ ] Verify the GitHub Actions unit-test and Debug APK build.
- [ ] Test 1× / 2× / 4× output sizes and mixed-resolution batches on the OnePlus Ace 5 Pro.

## v0.1.14 — batch cap and disk-backed output

- [x] Limit one Photo Picker selection and batch to 10 unique images.
- [x] Keep batch execution sequential and tile inference single-flight.
- [x] Replace the full-resolution output Bitmap with a disk-backed RGBA canvas.
- [x] Encode the final PNG scanline-by-scanline with bounded IDAT chunks.
- [x] Check available cache-volume space before NCNN Vulkan enumeration/session initialization.
- [x] Add unit tests for PNG dimensions, pixel channel order, alpha preservation and invalid backing-file length.
- [ ] Verify Android Gradle + NDK Debug APK build in GitHub Actions.
- [ ] Test 10-image batches and large-source images on the OnePlus Ace 5 Pro.
- [ ] Record app peak memory, temporary storage use, output-encode time and thermal behavior.

## v0.2.0 — stabilize the first real model

- Improve recovery from process death and stale raw-output cleanup.
- Improve cancellation at safe tile boundaries and keep pause/cancel state accurate.
- Calibrate default tile size on the Ace 5 Pro; thermal/memory policy is currently sampled per image.
- Verify color handling, EXIF orientation, alpha and edge seams across representative images.
- Compare CPU and Vulkan output, speed, memory, temperature and UI responsiveness.

## v0.3.0 — add another anime model

- Evaluate Real-CUGAN or Waifu2x for anime image noise-removal controls.
- Only enable a model after its input/output normalization, tensor names, scales, denoise mapping, memory needs and license are verified.
- Add per-model capability metadata so unsupported controls are disabled or explained.

## v0.4.0 — general photos and portraits

- Add a general photo model, then evaluate portrait restoration separately.
- Compare model results sequentially and add before/after zoom comparison.
- Avoid loading multiple models at once.

## v0.5.0 — production-quality local workflow

- Add model package management with checksums and license notices.
- Improve pause/resume for long images without interrupting an active native tile.
- Configure a stable private signing key and signed release build only when ready for distribution.
