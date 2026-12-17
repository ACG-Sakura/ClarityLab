# Model integration notes — ClarityLab 0.2.21

## Model currently wired into the app

- UI model ID: `realesrgan_anime`
- Upstream model family: Real-ESRGAN x4plus-anime (`realesrgan-x4plus-anime` in the upstream NCNN bundle)
- Model files are copied by the build workflow into APK assets at `models/realesrgan_anime/model.param` and `model.bin`.
- The Android app copies those assets into private `filesDir/models/realesrgan_anime` on first use. These persistent model files are not part of temporary cache cleanup.
- This model produces x4 output. The app uses that output for 4×; 2× and 1× are produced by filtered downsampling of the x4 tile output.
- The model has no independent user-facing denoise strength parameter. Off/Light/Standard/Strong remain UI-level preferences for future models; the current adapter reports that they are not independently applied.

## Native execution path

1. `NcnnImageProcessingEngine` verifies category, selected model and output parameters.
2. It ensures the packaged `.param` and `.bin` assets exist in app-private storage.
3. JNI initializes NCNN and checks Vulkan device availability. When available, ClarityLab reads the Vulkan physical-device name from NCNN `get_gpu_info()` and creates a Vulkan-enabled session. A handled Vulkan session/tile error discards the partial output and restarts the whole image in CPU mode.
4. The source is opened using `BitmapRegionDecoder`. The app calculates output dimensions and checks free cache-volume space before initializing Vulkan/CPU. It reserves room for a raw RGBA backing file, the encoded PNG and a 64 MiB margin.
5. `TilePlanner` creates cores up to the selected tile size and adds a 16 px input context overlap. A tile is decoded, converted to RGB bytes and submitted to native NCNN.
6. Native code expects input blob `data`, output blob `output`, and exactly 4× output dimensions. An unexpected tensor shape is rejected.
7. The Kotlin adapter crops scaled overlap from the model output and writes only the core region into a random-access, disk-backed RGBA canvas. It processes one tile at a time and yields after each tile.
8. `StreamingPngEncoder` reads the RGBA canvas one scanline at a time and writes bounded PNG IDAT chunks. No full-resolution output Bitmap is created. The raw canvas is deleted after PNG encoding, and native session/decoder/tile Bitmap resources are released in `finally` blocks.
9. The batch manager proceeds to the next image only after the current image has completed. Pause/cancel takes effect at image boundaries.
10. A successful save copies the temporary PNG into Android MediaStore under `Pictures/ClarityLab`; only then is the temporary file deleted.

## Backend diagnostics in 0.2.2

- NCNN device types 0 (discrete), 1 (integrated) and 2 (virtual) may use the Vulkan path; type 3 (CPU) is treated as CPU-only and is never labelled GPU acceleration.
- The processing page reports the selected backend attempt. It changes to “Vulkan GPU 正在推理” only after the first JNI tile call returns a valid non-null result; a Vulkan error changes the status to CPU with its reason.
- The result page records the backend path that completed the whole image, the Vulkan device name when the Vulkan path completed, any CPU fallback/direct-CPU reason, total end-to-end image processing time, successful tile count and average JNI tile-call time.
- It also records average time for region decode/RGB-alpha preparation, tile output conversion/downscale/raw-file writes, PNG encoding, and the core tile sizes actually selected for the image. These timings separate the main managed stages from the full JNI call (including JNI data transfer and model execution).
- Average tile time wraps the complete `nativeProcessTile()` JNI call, including Java/Kotlin-to-native byte transfer, NCNN input setup, model execution, output packing and return transfer. It is not a GPU-kernel-only benchmark.
- “Vulkan GPU” means the NCNN Vulkan compute path completed the image without a handled error and without CPU retry. NCNN may still run operators on CPU when an operator has no Vulkan implementation; this status does not claim that every operator ran on GPU.
- A successful Vulkan run is a backend-path confirmation, not a long-duration thermal/stability certification. Real-device stress testing is still required.

## Current limitations

- Only the anime category and this one model are enabled. Real-CUGAN, Waifu2x, general Real-ESRGAN, GFPGAN and CodeFormer remain disabled until their adapters and model files are integrated.
- Only `arm64-v8a` is packaged in this development build. NCNN Vulkan physical-device type 0 (discrete), 1 (integrated) and 2 (virtual) are shown as Vulkan GPU paths; type 3 (CPU/software Vulkan device) is deliberately treated as CPU so the UI does not claim GPU acceleration.
- In 0.2.2, tile size is sampled once per horizontal band from Android thermal status plus system and process-heap memory headroom. The band size is fixed before that band starts, so an in-flight tile is never resized or interrupted. The next band can use 256, 192 or 128 px cores; overlap remains 16 px and native inference remains serial. This is a load-control heuristic, not a GPU utilization meter or a promise of shorter total processing time.
- A native inference call cannot be interrupted safely mid-tile. Cancellation and pause are handled at completed tile/image boundaries as appropriate.
- Vulkan CPU fallback handles ordinary native initialization/inference errors but cannot guarantee recovery from process death or a driver/system reset.
- The final output is assembled through a temporary raw RGBA file and streamed PNG encoding rather than a full output Bitmap. This trades high peak managed-heap usage for temporary storage usage. The preflight requires free space of approximately twice the raw RGBA canvas size plus 64 MiB; very large images can still be rejected when device storage is low. PNG encoding also adds disk I/O and may take additional time.
- Per-tile timing measures the complete JNI call from Kotlin (pixel transfer, native model execution, output packing and JNI return), not isolated GPU shader/kernel time. Total per-image elapsed time includes model preparation, image decoding, tile processing, output assembly and PNG encoding.
- EXIF orientation behavior and wide-gamut color handling still require device tests.

## Integration references

- NCNN Android Vulkan release `20260526` (arm64-v8a prebuilt package).
- Real-ESRGAN release `v0.2.5.0`, full Ubuntu portable archive (contains the upstream ncnn anime model files).
- Official NCNN model blob names are `data` and `output` in the selected Real-ESRGAN adapter; keep these names and the 4× model shape pinned together.

Before enabling another model, record its exact release/tag, model architecture, blob names, input/output normalization, scaling, denoise support, asset hashes and license terms. Do not reuse the anime model's preprocessing assumptions without verifying the model.

## Batch limit and streaming output in 0.2.0

- The Photo Picker, UI counter and accepted URI list all cap one batch at 10 unique images. The batch manager remains sequential.
- Each model tile writes only its non-overlapping output core to a random-access RGBA canvas on disk. A streaming PNG writer reads one row at a time and emits 64 KiB IDAT chunks.
- Before NCNN session creation, ClarityLab checks cache-volume free space for the raw canvas, a conservative encoded-output allowance and a 64 MiB reserve. A storage rejection occurs before the UI reports Vulkan initialization.
- The final full-size output Bitmap allocation and its heap-budget rejection have been removed. Tile working buffers remain bounded by the selected tile dimensions.


## Output scale policy in 0.2.0

The current native model remains a fixed 4× Real-ESRGAN Anime model. The app allows final output at 4×, 2× or 1×, where 2× and 1× are filtered downscales of the native 4× result. This does not reduce the NCNN model's underlying inference computation; it reduces output dimensions and disk-backed RGBA/PNG storage.

Source-image pixel limits are independent of aspect ratio: 4× for up to 5,000,000 pixels, 2× for up to 12,000,000 pixels, 1× for up to 30,000,000 pixels, and no processing above 30,000,000 pixels. Each image in a batch is checked independently before GPU/CPU initialization; policy-blocked images are skipped while eligible images continue.


## Batch cancellation behavior in 0.2.1

- “取消剩余任务” immediately marks queued images as cancelled; the active image continues to completion.
- “取消全部任务” immediately marks queued images as cancelled and requests cooperative cancellation of the active image.
- A JNI/NCNN inference tile is not interruptible. The active image stops after the in-flight tile returns, at the next safe tile boundary. PNG encoding also checks cancellation per scanline.
- The in-flight image is shown as “正在取消” until cleanup finishes. Its incomplete temporary output is removed; outputs from images already completed are retained.
