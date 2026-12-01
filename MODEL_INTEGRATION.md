# Model integration notes

The model catalog currently contains metadata only. Model weights and the NCNN runtime are not bundled, and the processing engine explicitly returns an unavailable result until native inference is integrated.

| Model ID | Display name | Intended use | Integration status |
|---|---|---|---|
| `realesrgan_anime` | Real-ESRGAN Anime | Anime and illustration upscaling | Planned |
| `realcugan` | Real-CUGAN | Anime denoise and upscaling | Planned |
| `waifu2x` | Waifu2x | Anime illustration denoise/upscale | Planned |
| `realesrgan_x4plus` | Real-ESRGAN x4plus | General photos, people and landscapes | Planned |
| `gfpgan` | GFPGAN | Face restoration | Planned |
| `codeformer` | CodeFormer | Face detail reconstruction | Planned |

Before bundling any model, pin the exact upstream revision and record the asset URL, checksum, license, attribution, redistribution terms and any restrictions. Source-code licensing must not be assumed to cover pretrained weights.

The intended first implementation uses NCNN on `arm64-v8a`, with Vulkan when a model/device combination is confirmed stable and CPU fallback when Vulkan initialization or inference fails. Only one model should be resident at a time. Multi-model comparison is sequential, not concurrent.

The current tile-planning parameters are a 256 px core region with 16 px contextual overlap. This is a geometry default only, not a measured safe tile size. It must be calibrated for the selected model and the OnePlus Ace 5 Pro's available memory and Adreno driver before large-image processing is enabled.
