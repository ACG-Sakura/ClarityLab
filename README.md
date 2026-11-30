# 清晰工坊（ClarityLab）Android 项目

当前版本：`0.1.3`（构建流水线与分块规划基础）  
应用方向：完全本地运行的 Android AI 图片增强工具  
目标测试设备：OnePlus Ace 5 Pro / Android 16 / 16 GB RAM

## 本次更新

- 为 GitHub Actions 增加 Android Debug APK 自动构建工作流。
- 增加手动触发的 Release 变体构建工作流（当前产物为未签名 APK，不用于正式分发）。
- 修正构建工具版本组合：AGP 9.3.1、Gradle 9.5.0、JDK 17、Kotlin/Compose Compiler Plugin 2.4.21。
- 接入纯 Kotlin 的分块规划器：每块分为带上下文的读取区域和不重叠的核心输出区域。
- 增加分块规划与模型推荐顺序的单元测试。
- 更新第三方项目研究及许可证检查记录。

## 当前已经具备

- Material Design 3 蓝白界面。
- Android Photo Picker 导入单张图片，不申请读取整个相册的权限。
- 手动选择图片类型：二次元 / 真人 / 风景建筑 / 通用。
- 模型卡片展示名称、适用类型标签和用途说明。
- 可勾选多个模型，设计为顺序执行并比较结果，不同时常驻多个模型。
- 2× / 4× 放大倍率和降噪偏好控件。
- TilePlanner 可生成带上下文重叠区、核心输出区不重叠的分块网格。
- 临时会话目录和清理入口；应用启动时清理上次遗留临时文件，正常结束时尽力清理。
- Manifest 不声明 `INTERNET` 权限，不配置服务器或云端接口。
- 不建立图片历史数据库。模型文件与临时结果分开存放，缓存清理不会删除模型。

## 尚未完成（重要）

当前版本仍然**不能真正进行 AI 图片修复或超分辨率处理**。NCNN/Vulkan JNI 推理层、真实模型适配器、模型权重导入、图片分块读取/推理/合成、保存到相册和结果对比视图尚未完成。

点击“检查模型并开始处理”会明确提示推理层或模型文件未就绪，不会用普通锐化假装 AI 修复。

`TilePlanner` 当前只负责生成分块坐标与裁切上下文，不会自行处理图片，也不会自动判断设备可承受的 tile 尺寸。动态 tile 尺寸必须在实际模型和目标设备上测得峰值内存后再实现。

## GitHub Actions 构建 APK

项目已包含：`.github/workflows/android-ci.yml`。

1. 在 GitHub 新建一个空仓库。
2. 解压源码包，把 `ClarityLab_Android` 文件夹中的全部内容（包括 `.github` 目录）上传到仓库根目录。
3. 推送到 `main` 或 `master` 分支，或者在 GitHub 仓库的 **Actions** 页面手动运行 **Android CI**。
4. 工作流成功后，打开该次运行记录，在 **Artifacts** 下载 `ClarityLab-debug-<commit>`。
5. 解压后得到 `app-debug.apk`，传到手机安装测试。

Debug APK 使用 Android Gradle Plugin 自动生成的 debug 签名。它适合开发测试；GitHub 执行器每次都是干净环境时，debug 密钥不保证跨运行一致，因此新版本覆盖安装可能提示签名不一致。此时先卸载旧测试版再安装新 APK。正式长期升级需要配置固定的私有签名密钥。

`.github/workflows/release-build.yml` 目前只构建 **unsigned Release APK**，用于验证 release 变体，不可直接当作正式安装包分发。后续会在配置固定 keystore 与 GitHub Secrets 后加入签名发布。

### 本地构建

需要 JDK 17、Android SDK Platform 36、Build Tools 36.0.0 和 Gradle 9.5.0。当前交付包的 GitHub Actions 使用预装 Gradle 发行版执行构建，不依赖仓库内的 Wrapper JAR。若要在本机使用 Wrapper，先安装 Gradle 9.5.0，再运行 `./bootstrap-wrapper.sh`（Windows 运行 `bootstrap-wrapper.bat`）生成 `gradlew`、`gradlew.bat` 和 Wrapper JAR，然后执行 `./gradlew :app:testDebugUnitTest :app:assembleDebug`。

> 当前容器未安装 Android SDK/Gradle，也不能访问 GitHub 拉取依赖，因此此处没有声称已完成本地 Gradle 编译。以 GitHub Actions 的真实构建结果作为首个构建验收。

## 工具链

- Android Gradle Plugin：9.3.1
- Gradle：9.5.0
- JDK：17
- Kotlin / Compose Compiler Plugin：2.4.21
- Compose BOM：2026.09.00
- compileSdk / targetSdk：36
- minSdk：26（Android 8.0）

## 上游项目参考

详见 [`docs/UPSTREAM_RESEARCH.md`](docs/UPSTREAM_RESEARCH.md) 和 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)。当前参考实现尚未直接复制到工程中，模型权重也未捆绑。接入时逐项核对代码与权重许可证。

主要参考：
- [Tencent ncnn](https://github.com/Tencent/ncnn)
- [RealCUGAN Android SDK](https://github.com/aoihoshizaki/realcugan-android-sdk)
- [MatUnCNN](https://github.com/Celesth/MatUnCNN)
- [RealSR-NCNN-Android](https://github.com/ra1nyxin/RealSR-NCNN-Android)
- [Real-ESRGAN](https://github.com/xinntao/Real-ESRGAN)

## 下一阶段

1. 将 RealCUGAN Android SDK 的 JNI/NCNN 后端作为第一条接入候选，固定上游 commit 并检查全部第三方依赖。
2. 完成 `arm64-v8a` JNI 构建、Vulkan 能力检测和 CPU fallback。
3. 在 OnePlus Ace 5 Pro 实机上先跑小图，记录 GPU/CPU 稳定性、耗时、内存和温度。
4. 实现分块图片读取、单块推理、输出裁边与合成，再进行大图压力测试。
5. 加入真实模型和模型许可证清单，优先打通一个动漫模型及一个通用照片模型。
6. 完成多模型顺序比较、MediaStore 保存和自动清理。

## 隐私与缓存

所有图片处理目标均为本地执行。当前版本不包含网络权限，不实现上传、账号或统计。正常结束时尽力清理临时缓存；如果进程被系统直接终止，下一次启动时会清理遗留会话目录。模型文件应存放在 `filesDir/models/`，不能放入会话缓存目录。保存到系统相册的最终作品属于用户文件，不会被缓存清理删除。
