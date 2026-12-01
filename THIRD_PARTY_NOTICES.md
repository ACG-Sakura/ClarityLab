# Third-party project and license notes

This document records upstream projects evaluated as implementation references. Referencing a project does not mean its code or model weights are included in ClarityLab.

| Project | Relevance | Repository license reviewed | Current use |
|---|---|---|---|
| Tencent ncnn — https://github.com/Tencent/ncnn | Mobile inference runtime, ARM CPU and Vulkan | BSD 3-Clause for ncnn, with separate notices for third-party components | Planned; not vendored |
| RealCUGAN Android SDK — https://github.com/aoihoshizaki/realcugan-android-sdk | Android NCNN/Vulkan lifecycle, cancellation, memory checks, tile sizing and Adreno safeguards | MIT | Design reference only |
| MatUnCNN — https://github.com/Celesth/MatUnCNN | Kotlin, Compose, Material 3 and local upscaling app architecture | MIT | Design reference only |
| RealSR-NCNN-Android — https://github.com/ra1nyxin/RealSR-NCNN-Android | Android packaging for several NCNN model families | MIT; separate upstream notices also apply | Architecture reference only |
| Real-ESRGAN — https://github.com/xinntao/Real-ESRGAN | General image restoration model family | BSD 3-Clause code license | Model candidate; no weights included |
| Real-CUGAN — https://github.com/bilibili/ailab/tree/main/Real-CUGAN | Anime-oriented restoration model family | MIT license in its project directory | Model candidate; no weights included |

## Model-weight caveat

Code licenses and model-weight licenses are not interchangeable. Before distributing `.param`, `.bin`, `.onnx`, `.pth` or other model assets, ClarityLab must record the exact asset source, author, license, attribution requirements, redistribution conditions and checksum. No third-party model weights are included in this project package.
