# Upstream research notes — 2026-11-30

## Selected references

### 1. RealCUGAN Android SDK
https://github.com/aoihoshizaki/realcugan-android-sdk

Most relevant for the first native engine integration because its README describes a Kotlin-friendly NCNN/Vulkan API, cancellation, explicit disposal, memory preflight, adaptive tile sizing, a serial task model, and Adreno-specific safety handling. Its repository is marked MIT. ClarityLab will first verify API and source compatibility against a pinned commit before copying or adapting code.

### 2. MatUnCNN
https://github.com/Celesth/MatUnCNN

Useful for a Kotlin + C++ + Jetpack Compose + Material 3 application shell and a user-facing local upscaling workflow. Its README currently notes an Adreno/Vulkan device-loss issue, which is especially relevant to the Qualcomm target phone. The rendered README also contains visible merge-conflict markers in part of its feature list, so it is a useful design reference but should not be copied wholesale. It is marked MIT. We will not assume its current code is production-stable without building and testing it ourselves.

### 3. RealSR-NCNN-Android
https://github.com/ra1nyxin/RealSR-NCNN-Android

Useful for understanding how an Android GUI wraps multiple native CLI tools and exposes model families such as Real-CUGAN, Real-ESRGAN, Waifu2x and SRMD. Its repository license is MIT; it includes a separate notice for realsr-ncnn-vulkan. ClarityLab will borrow architectural ideas, not blindly embed its whole toolchain.

### 4. Tencent ncnn
https://github.com/Tencent/ncnn

The planned inference runtime. Its source/binary license is BSD 3-Clause, with additional third-party component notices described in its license file. The exact Android build configuration and enabled components must be pinned for the app.

## Engineering decisions

- Keep image selection manual; never auto-classify a private photo.
- Keep all inference local and do not request the Android INTERNET permission.
- Load one model at a time; compare selected models sequentially to limit RAM and thermal pressure.
- Use overlapped input tiles with a non-overlapping core output region. Crop the model output to each tile's core before writing to the destination image. This is a safe starting design; feather blending can be evaluated after visual tests.
- Do not claim adaptive tile sizing until it is calibrated with the exact model and tested on the OnePlus Ace 5 Pro.
- Test Vulkan and CPU independently. A Vulkan availability check alone is not proof that a model will run correctly on a particular Adreno driver.

## Build toolchain decision

AGP 9.3.1 + Gradle 9.5.0 + JDK 17 + Kotlin/Compose compiler plugin 2.4.21. This keeps Kotlin 2.4.21 within its documented full-support AGP range and avoids combining KGP 2.4.21 with AGP 9.5, which is outside the Kotlin compatibility table reviewed on 2026-11-30.
