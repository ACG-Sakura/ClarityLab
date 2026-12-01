# Model integration notes

## Current UI and workflow contract (v0.1.7)

- Users may select up to 20 source images in one batch.
- The app processes one image at a time; it does not decode all full-size source images into memory at once.
- Up to three model choices are carried into each image request and will run sequentially after a real engine exists.
- Denoise intent is represented by four app-level presets: Off (0.0), Light (0.25), Standard (0.5) and Strong (1.0). A model adapter must map these preferences to that model's actual accepted values. Models without an independent denoise control must clearly report that the preference is unsupported.
- Tile policy currently selects a 256 px core under normal conditions, 192 px under moderate thermal pressure, and 128 px under severe thermal pressure or low memory. Context overlap remains 16 px.
- Only one tile may be in flight, with a yield requested between tiles. This is a contract for the future native inference loop; it is not proof that a GPU scheduler is already running.
- Pause is currently defined at image boundaries. True pause/cancel inside one image requires a cancellable native engine and progress callbacks.

## Required native execution design

1. Pin the exact NCNN commit and build only the required Android arm64 components.
2. Load one selected model at a time and release it before switching models.
3. Decode source regions in bounded memory; do not decode a high-resolution source bitmap and all model outputs simultaneously.
4. Use `TilePlanner` core regions with context overlap. Crop model output by the scaled overlap and write only the non-overlapping core into the destination.
5. Dispatch one tile at a time on a background dispatcher. Never run JNI/Vulkan inference on the Android main thread.
6. Recheck Android thermal status and memory pressure between tiles. Reduce tile size or add a longer yield under pressure.
7. Release Vulkan/NCNN objects deterministically on success, error or cancellation.
8. Record per-tile/per-image progress and make cancellation safe at tile boundaries.
9. Save results through MediaStore only after successful output generation; do not retain task history.

## Important caveat

Reducing tile size can reduce peak working memory and the duration of individual submissions, but it does not guarantee a stutter-free display. Vulkan driver behavior, model graph, image resolution, device thermal state and Android scheduling all affect responsiveness. This must be measured on the OnePlus Ace 5 Pro after the actual model is integrated.
