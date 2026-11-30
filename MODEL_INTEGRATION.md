# AI 模型接入说明

## 当前决策

优先评估 RealCUGAN Android SDK 作为第一条端侧 JNI/NCNN 接入路径，因为它的 Android 实现文档明确提到取消、资源释放、内存预检、分块尺寸调整和部分 Adreno GPU 安全处理。正式采用前固定上游 commit，并检查其所有依赖和原生组件的许可证。

## 模型目录和适用范围

| 模型 | 首选图片类型 | 备注 |
|---|---|---|
| Real-ESRGAN x4plus | 真人、风景、通用 | 通用真实图像超分方向；需测试移动端模型转换与内存占用 |
| Real-ESRGAN Anime | 二次元、动漫 | 动漫风格模型，不与通用照片模型混为一类 |
| Real-CUGAN | 二次元、动漫 | 需要按具体模型变体、降噪档位和放大倍率分别适配 |
| Waifu2x | 二次元、插画 | 模型变体和推理实现存在差异，需统一适配接口 |
| GFPGAN | 真人、人像 | 人脸专用流程，通常作为人像增强链路的一部分 |
| CodeFormer | 真人、人像 | 人脸恢复方向；需明确保真度/重建强度参数映射 |

## 模型适配器需要实现的能力

1. 模型元信息：名称、用途、许可、输入尺寸/倍数、所需文件。
2. 预处理：像素格式、色彩通道、归一化、边界填充。
3. 推理：CPU/Vulkan 设备选择、单块推理、进度、取消和错误码。
4. 后处理：裁去 overlap 对应的输出区域、色彩/位深处理。
5. 资源释放：任务结束后释放模型实例和临时张量。

## 分块约定

`TilePlanner` 的 tileSize 表示最终输出核心区域的最大边长，overlap 表示读取图像时向外扩展的上下文像素数。对每块输入执行模型后，输出裁去 `overlap × scale` 像素的上下文区域，再写入该块独占的 core 坐标。这样最终输出区域不重复写入，也不会在 core 网格上留空洞。

初期先用固定 tile 做设备实测，再根据 `ActivityManager.MemoryInfo`、模型的峰值内存表现和输入尺寸动态调整。动态策略不得在缺少目标设备实测时写死为“自动优化”。

多模型比较采用顺序执行，不建议在用户手机上同时并行驻留多份模型。

## 许可证与来源

- NCNN: https://github.com/Tencent/ncnn
- Real-ESRGAN: https://github.com/xinntao/Real-ESRGAN
- Real-CUGAN: https://github.com/bilibili/ailab/tree/main/Real-CUGAN
- RealCUGAN Android SDK: https://github.com/aoihoshizaki/realcugan-android-sdk
- MatUnCNN: https://github.com/Celesth/MatUnCNN
- RealSR-NCNN-Android: https://github.com/ra1nyxin/RealSR-NCNN-Android

模型权重可能有单独的许可证、署名、再分发和用途限制。正式打包前必须逐项检查所选代码和权重的许可证；当前工程没有捆绑任何模型权重。详细记录见 `THIRD_PARTY_NOTICES.md`。
