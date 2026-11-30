# 更新日志

## 0.1.1 — 2026-11-30

- 新增 GitHub Actions Debug APK 自动构建与单元测试工作流。
- 新增手动/标签触发的 Release 变体构建工作流（当前产物未签名）。
- 修正并锁定 Android Gradle Plugin、Gradle、Kotlin、JDK 的兼容版本组合。
- 新增 TilePlanner：将图片划分为不重叠的核心输出区，并为模型输入预留重叠上下文。
- 新增分块规划和模型推荐排序测试。
- 新增上游项目研究与第三方许可证记录。
- 明确说明：NCNN JNI 推理、真实模型权重、分块图像读写与 MediaStore 保存尚未完成。


## 0.1.2 - 2026-11-30
- Bumped application versionCode to 3 and versionName to 0.1.2.
- Updated Android GitHub Actions workflows to use the current Android SDK setup action and install only required SDK packages.
- Kept the existing application feature scope; this is a build/configuration maintenance release.


## 0.1.3 - 2026-11-30
- Bumped Android versionCode to 4 and versionName to 0.1.3.
- Fixed GitHub Actions SDK setup: removed the redundant `yes | sdkmanager --licenses` pipeline that failed with `Broken pipe` under `pipefail`.
- Kept the development feature scope unchanged; this is a build-pipeline maintenance release.


## 0.1.4 - 2026-11-30
- Bumped Android versionCode to 5 and versionName to 0.1.4.
- Updated compileSdk from API 36 to API 37 to satisfy the Compose 1.12.1 AAR metadata requirement.
- Kept targetSdk at API 36; compileSdk and targetSdk are intentionally independent.
- Updated the GitHub importer workflow to read compileSdk from app/build.gradle.kts and install the matching Android SDK platform automatically.
