# Upstream research notes

The following projects are architecture and implementation references; no upstream implementation is copied wholesale into this release.

- **RealCUGAN Android SDK** — https://github.com/aoihoshizaki/realcugan-android-sdk. Relevant for Kotlin-friendly NCNN/Vulkan access, cancellation, disposal, memory preflight, tile sizing and Adreno-specific safety. Pin and inspect a commit before adapting code.
- **MatUnCNN** — https://github.com/Celesth/MatUnCNN. Useful reference for Kotlin + C++ + Jetpack Compose + Material 3 structure. Its reported Adreno/Vulkan stability notes mean the implementation must be tested on our target device.
- **RealSR-NCNN-Android** — https://github.com/ra1nyxin/RealSR-NCNN-Android. Useful for understanding packaging multiple NCNN model families in Android apps.
- **Tencent ncnn** — https://github.com/Tencent/ncnn. Planned mobile inference runtime; exact build and enabled third-party components must be pinned and documented.

## ClarityLab decisions

- Image type remains manual. The app does not infer a user's private image category.
- Images remain local; the manifest does not declare `INTERNET`.
- Multiple selected models are intended to run sequentially, not concurrently.
- Tile input includes neighboring context, but only the non-overlapping core belongs in final output.
- Current tile dimensions are planning defaults, not phone-specific performance guarantees.
- Vulkan support detection does not prove a specific model will execute correctly on a particular Adreno driver; GPU and CPU paths both require real-device tests.
- Code licenses and pretrained model-weight licenses are assessed separately.
