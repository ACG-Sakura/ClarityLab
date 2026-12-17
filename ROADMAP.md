# ClarityLab development roadmap

## v0.2.21 — CI test compilation fix

- [x] Correct `TilePlannerTest` to read `coreWidth` / `coreHeight` from `TileRegion`, not `AxisTile`.
- [x] Keep production inference and adaptive tile scheduler unchanged.
- [ ] Verify `:app:testDebugUnitTest` and arm64 Debug APK through GitHub Actions.


## v0.2.2 — adaptive performance and resource diagnostics

- [x] Re-sample Android thermal status and process/system memory headroom between horizontal tile bands during long images.
- [x] Adapt the next band's tile core size among 256 / 192 / 128 px while preserving gap-free output coverage and serial inference.
- [x] Track per-image tile-size history and split decode/preparation, JNI inference, tile-output and PNG-encoding timings.
- [x] Avoid allocating a 4× alpha bitmap/plane for tiles whose decoded pixels are fully opaque.
- [x] Add unit coverage for adaptive tile coverage, changing band sizes and process-heap memory pressure.
- [ ] Verify GitHub Actions unit tests and arm64 Debug APK build for v0.2.2.
- [ ] On the OnePlus Ace 5 Pro, record repeated 2854 × 4096 runs: average JNI time, preparation/output time, PNG encode time, selected tile sizes, temperature and memory behavior.
- [ ] Compare opaque JPEG and alpha PNG processing to ensure the alpha fast path preserves transparent-image output correctly.

## v0.2.1 — responsive batch cancellation

- [x] Immediately show queued-task cancellation when “取消剩余任务” is tapped.
- [x] Add “取消全部任务” and request confirmation before stopping the active image.
- [x] Cooperatively stop the active image at a safe tile boundary; never interrupt a native JNI/NCNN tile in flight.
- [x] Check cancellation during streamed PNG encoding and remove incomplete output.
- [x] Preserve already completed image outputs.
- [ ] Verify GitHub Actions unit tests and Debug APK build for v0.2.1.
- [x] Verify both cancellation actions on the OnePlus Ace 5 Pro; user reports the controls work as expected.

## v0.2.0 — stability and safe processing controls

- [x] Move orphaned processing-cache cleanup to one-per-process Application startup, avoiding Activity recreation cleanup races.
- [x] Make cleanup failure observable and prevent Home navigation from silently continuing with an uncleared session.
- [x] Add pause/resume at safe tile boundaries; never interrupt an active NCNN/JNI tile.
- [x] Keep “cancel remaining” semantics deterministic: finish the active image and mark pending images cancelled.
- [x] Add JVM coverage for pause-gate blocking and idempotent resume behavior.
- [ ] Calibrate tile sizes and thermal behavior on the OnePlus Ace 5 Pro under sustained workloads.
- [ ] Verify EXIF orientation, color handling, alpha preservation and tile-edge seams with a representative device image set.
- [ ] Compare CPU and Vulkan output, speed, memory, temperature and UI responsiveness on-device.
- [ ] Verify GitHub Actions unit tests and Debug APK build for v0.2.0.

## v0.1.14 — pixel-aware output sizing

- [x] Add 1× final output using filtered downscaling from the native 4× result.
- [x] Apply source-pixel limits independent of aspect ratio: 4× ≤5 MP, 2× ≤12 MP, 1× ≤30 MP.
- [x] Reject images above 30 MP before starting inference.
- [x] Skip only policy-blocked images while continuing the rest of a batch.
- [x] Add boundary and aspect-ratio policy tests.
- [ ] Verify the GitHub Actions unit-test and Debug APK build.
- [ ] Test 1× / 2× / 4× output sizes and mixed-resolution batches on the OnePlus Ace 5 Pro.

## v0.1.13 — batch cap and disk-backed output

- [x] Limit one Photo Picker selection and batch to 10 unique images.
- [x] Keep batch execution sequential and tile inference single-flight.
- [x] Replace the full-resolution output Bitmap with a disk-backed RGBA canvas.
- [x] Encode the final PNG scanline-by-scanline with bounded IDAT chunks.
- [x] Check available cache-volume space before NCNN Vulkan enumeration/session initialization.
- [x] Add unit tests for PNG dimensions, pixel channel order, alpha preservation and invalid backing-file length.
- [ ] Verify Android Gradle + NDK Debug APK build in GitHub Actions.
- [ ] Test 10-image batches and large-source images on the OnePlus Ace 5 Pro.
- [ ] Record app peak memory, temporary storage use, output-encode time and thermal behavior.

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
