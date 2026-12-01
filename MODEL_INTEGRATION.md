# Model integration notes — ClarityLab 0.1.12

## Model currently wired into the app

- UI model ID: `realesrgan_anime`
- Upstream model family: Real-ESRGAN x4plus-anime (`realesrgan-x4plus-anime` in the upstream NCNN bundle)
- Model files are copied by the build workflow into APK assets at `models/realesrgan_anime/model.param` and `model.bin`.
- The Android app copies those assets into private `filesDir/models/realesrgan_anime` on first use. These persistent model files are not part of temporary cache cleanup.
- This model produces x4 output. The app uses that output for 4×; 2× is produced by filtered downsampling of the x4 tile output.
- The model has no independent user-facing denoise strength parameter. Off/Light/Standard/Strong remain UI-level preferences for future models; the current adapter reports that they are not independently applied.

## Native execution path

1. `NcnnImageProcessingEngine` verifies category, selected model and output parameters.
2. It ensures the packaged `.param` and `.bin` assets exist in app-private storage.
3. JNI initializes NCNN and checks Vulkan device availability. When available, ClarityLab reads the Vulkan physical-device name from NCNN `get_gpu_info()` and creates a Vulkan-enabled session. A handled Vulkan session/tile error discards the partial output and restarts the whole image in CPU mode.
4. The source is opened using `BitmapRegionDecoder`. The app calculates an output-size memory estimate before allocating the final bitmap.
5. `TilePlanner` creates cores up to the selected tile size and adds a 16 px input context overlap. A tile is decoded, converted to RGB bytes and submitted to native NCNN.
6. Native code expects input blob `data`, output blob `output`, and exactly 4× output dimensions. An unexpected tensor shape is rejected.
7. The Kotlin adapter crops scaled overlap from the model output and writes only the core region into the destination. It processes one tile at a time and yields after each tile.
8. The image is encoded as a temporary PNG. Native session, decoder and bitmap resources are released in `finally` blocks.
9. The batch manager proceeds to the next image only after the current image has completed. Pause/cancel takes effect at image boundaries.
10. A successful save copies the temporary PNG into Android MediaStore under `Pictures/ClarityLab`; only then is the temporary file deleted.

## Backend diagnostics in 0.1.12

- NCNN device types 0 (discrete), 1 (integrated) and 2 (virtual) may use the Vulkan path; type 3 (CPU) is treated as CPU-only and is never labelled GPU acceleration.
- The processing page reports the selected backend attempt. It changes to “Vulkan GPU 正在推理” only after the first JNI tile call returns a valid non-null result; a Vulkan error changes the status to CPU with its reason.
- The result page records the backend path that completed the whole image, the Vulkan device name when the Vulkan path completed, any CPU fallback/direct-CPU reason, total end-to-end image processing time, successful tile count and average JNI tile-call time.
- Average tile time wraps the complete `nativeProcessTile()` JNI call, including Java/Kotlin-to-native byte transfer, NCNN input setup, model execution, output packing and return transfer. It is not a GPU-kernel-only benchmark.
- “Vulkan GPU” means the NCNN Vulkan compute path completed the image without a handled error and without CPU retry. NCNN may still run operators on CPU when an operator has no Vulkan implementation; this status does not claim that every operator ran on GPU.
- A successful Vulkan run is a backend-path confirmation, not a long-duration thermal/stability certification. Real-device stress testing is still required.

## Current limitations

- Only the anime category and this one model are enabled. Real-CUGAN, Waifu2x, general Real-ESRGAN, GFPGAN and CodeFormer remain disabled until their adapters and model files are integrated.
- Only `arm64-v8a` is packaged in this development build. NCNN Vulkan physical-device type 0 (discrete), 1 (integrated) and 2 (virtual) are shown as Vulkan GPU paths; type 3 (CPU/software Vulkan device) is deliberately treated as CPU so the UI does not claim GPU acceleration.
- Tile size is selected once before each image from Android thermal/memory signals. The native operation is serial; live per-tile thermal re-planning is not yet implemented.
- A native inference call cannot be interrupted safely mid-tile. Cancellation and pause are handled at completed tile/image boundaries as appropriate.
- Vulkan CPU fallback handles ordinary native initialization/inference errors but cannot guarantee recovery from process death or a driver/system reset.
- The whole final output bitmap is currently held in memory. An estimated heap-budget guard rejects oversized outputs; streaming output assembly is a future improvement.
- Per-tile timing measures the complete JNI call from Kotlin (pixel transfer, native model execution, output packing and JNI return), not isolated GPU shader/kernel time. Total per-image elapsed time includes model preparation, image decoding, tile processing, output assembly and PNG encoding.
- EXIF orientation behavior and wide-gamut color handling still require device tests.

## Integration references

- NCNN Android Vulkan release `20260526` (arm64-v8a prebuilt package).
- Real-ESRGAN release `v0.2.5.0`, full Ubuntu portable archive (contains the upstream ncnn anime model files).
- Official NCNN model blob names are `data` and `output` in the selected Real-ESRGAN adapter; keep these names and the 4× model shape pinned together.

Before enabling another model, record its exact release/tag, model architecture, blob names, input/output normalization, scaling, denoise support, asset hashes and license terms. Do not reuse the anime model's preprocessing assumptions without verifying the model.
