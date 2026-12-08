# Upstream research and pinned implementation inputs — 2026-12-01

## NCNN Android runtime

- Project: https://github.com/Tencent/ncnn
- Pinned release: `20260526`
- Selected asset: `ncnn-20260526-android-vulkan.zip`
- Selected ABI in this app: `arm64-v8a`
- Published asset SHA-256: `26909c92eed35afed4a966b5e9e503fcb0a529691ea3f910ec2c94a4fff52804`
- Package CMake config is documented under `${ANDROID_ABI}/lib/cmake/ncnn/ncnnConfig.cmake` for Android prebuilt releases.
- License: BSD 3-Clause for NCNN, plus individual third-party component notices from the exact distribution.

The release package build is associated with Android NDK r29. ClarityLab pins NDK `29.0.14206865` and downloads the matching NCNN package through GitHub Actions. CMake resolves the imported NCNN target and its Vulkan dependencies through `find_package(ncnn CONFIG REQUIRED)`.

## Real-ESRGAN Anime model

- Model project: https://github.com/xinntao/Real-ESRGAN
- Selected upstream bundle: `Real-ESRGAN` release `v0.2.5.0`, full Ubuntu portable archive `realesrgan-ncnn-vulkan-20220424-ubuntu.zip` (published asset size 46,931,474 bytes).
- Selected model: `realesrgan-x4plus-anime` (x4 model optimized for anime images).
- Important correction: the similarly named `Real-ESRGAN-ncnn-vulkan` repository v0.2.0 Ubuntu asset is a small CLI-only archive and does not contain the `.param`/`.bin` pair. That was the cause of the v0.1.8 workflow failure.
- The v0.2.5.0 portable archive is documented by the official Real-ESRGAN README as the portable executable bundle that includes the binaries and models. The workflow extracts only the exact `.param`/`.bin` model pair and does not copy the host Linux executable into the Android APK.
- The JNI adapter uses NCNN input blob `data` and output blob `output`; it rejects output shapes that are not exactly 4× input dimensions.
- Real-ESRGAN's model project code carries a BSD 3-Clause license. The NCNN/Vulkan wrapper project carries an MIT license. Keep both notices and the NCNN component notices with the build.
- The Real-ESRGAN model project is BSD 3-Clause. The full model/project notice and the NCNN component terms are bundled in the APK under `assets/licenses/`. The v0.2.5.0 archive metadata does not expose a published SHA-256 in GitHub's release API; the workflow verifies ZIP integrity, enforces a minimum size to distinguish it from the CLI-only package, verifies both expected model filenames, and logs SHA-256 values for traceability. Re-check upstream asset terms before public production distribution.

## Implementation references

- RealCUGAN Android SDK: https://github.com/aoihoshizaki/realcugan-android-sdk — reviewed for lifecycle, memory preflight, cancellation and Adreno safeguards; not copied into this adapter.
- MatUnCNN: https://github.com/Celesth/MatUnCNN — reviewed for Android/Compose architecture; not copied wholesale.
- RealSR-NCNN-Android: https://github.com/ra1nyxin/RealSR-NCNN-Android — reviewed for Android model packaging patterns; not copied wholesale.

## ClarityLab execution decisions

- Keep image category manual; do not infer a user's private image category.
- Keep images local; the manifest does not declare `INTERNET`.
- Process one image at a time and one tile at a time. Never load several model instances concurrently.
- Tile input includes 16 px neighboring context; only the non-overlapping core output is written to the disk-backed RGBA canvas and later streamed into PNG.
- Tile core defaults are chosen per image from Android thermal and memory signals (256/192/128 px). This is a conservative policy, not a GPU utilization meter or a guarantee of stutter-free UI.
- Try Vulkan first when NCNN reports a compatible device; retry the image on CPU after a handled native Vulkan error. Real Adreno driver behavior still requires device acceptance testing.
- Code licenses, pretrained model licenses and model-weight redistribution terms are separate checks.
