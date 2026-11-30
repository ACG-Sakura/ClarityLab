# Third-party project and license notes

This file records projects evaluated as implementation references. Referencing a project does not mean its source code or model weights have been copied into ClarityLab.

| Project | How it informs ClarityLab | Repository license seen during review | Current use |
|---|---|---|---|
| [Tencent ncnn](https://github.com/Tencent/ncnn) | Mobile inference runtime, ARM CPU and Vulkan backend | BSD 3-Clause for ncnn, with separate terms for listed third-party components | Planned runtime; not yet vendored |
| [RealCUGAN Android SDK](https://github.com/aoihoshizaki/realcugan-android-sdk) | Android lifecycle, cancellation, memory preflight, tile sizing and Adreno safeguards | MIT | Design reference only |
| [MatUnCNN](https://github.com/Celesth/MatUnCNN) | Kotlin/Compose application structure and NCNN integration patterns | MIT | Design reference only |
| [RealSR-NCNN-Android](https://github.com/ra1nyxin/RealSR-NCNN-Android) | Existing Android CLI/GUI packaging and supported NCNN model families | MIT; its notice also identifies the MIT license for the referenced realsr-ncnn-vulkan component | Architecture reference only |
| [Real-ESRGAN](https://github.com/xinntao/Real-ESRGAN) | General image restoration model family and model documentation | BSD 3-Clause code license | Model candidate; model files not bundled |
| [Real-CUGAN](https://github.com/bilibili/ailab/tree/main/Real-CUGAN) | Anime-oriented restoration model family | MIT license in the Real-CUGAN directory | Model candidate; model files not bundled |

## Important model-weight caveat

Code licenses and model-weight licenses are not interchangeable. Before bundling or distributing any `.param`, `.bin`, `.onnx`, `.pth` or other model asset, ClarityLab must record the exact asset source, author, license, attribution requirements, redistribution conditions and checksum. No third-party model weights are included in this project package yet.

The ncnn project also lists third-party components with their own license terms. A production package must include the applicable notices for the exact ncnn build and enabled components.
