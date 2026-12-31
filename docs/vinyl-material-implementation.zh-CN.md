# Vinyl Material（黑胶材质渲染器）实现总结

本文档总结 **Vinyl Material** 在倒数日预览卡面中的架构设计、核心算法与跨端实现细节。当前已完成 **HTML/Web 端**、**Android（Jetpack Compose）端** 与 **iOS（SwiftUI / `Glasmio/ios`）端** 的封装与集成（注：iOS 端本次仅写入源码，未执行远程打包）。

---

## 一、设计目标与文件清单

系统仅需输入**一个基础色号（`baseColor`）**与**一张可选用户图片**，即可通过解耦的八层物理渲染自动生成背景光照、纸张材质、唱片主体与沟槽、角度反光、双层阴影和自适应文字。改变主题色只影响配色派生结果，不改变纸张纹理结构与黑胶物理属性。

| 平台 | 文件路径 | 核心职责 |
| :--- | :--- | :--- |
| **Web / HTML** | `html/vinyl-material.js` | 独立导出 `window.VinylMaterial`，实现 OKLCH 配色、对比度计算、512px 纸纹/824px 盘面/512px 反光纹理生成与缓存、`renderCardHTML` 及 `syncRadius` |
| **Web / HTML** | `html/countdown-faces.js` | 在 `palette(base)` 保留 `base`，将 `FACES.vinyl` 委托给 `VinylMaterial.renderCardHTML`，挂载与 `resize` 时调用 `VinylMaterial.syncRadius(card)` |
| **Web / HTML** | `html/countdown.css` | 为 `.cdf-vinyl` 提供 `isolation: isolate` 叠层隔离、固定 `512px` 纸纹平铺与 `soft-light` 混合、旋转盘面与静止高光/阴影层级 |
| **Web / HTML** | `html/bootstrap.js`, `html/sw.js` | 将 `vinyl-material.js` 加入按序加载列表与 Service Worker 离线缓存列表 |
| **Android** | `Glasmio/todo/src/main/java/com/todo/app/VinylMaterial.kt` | 独立实现 `VinylMaterialConfig`、`VinylMaterialEngine`、`VinylTextureCache` 与 `VinylMaterialCard` |
| **Android** | `Glasmio/todo/src/main/java/com/todo/app/CountdownPreviewStyles.kt` | `CountdownStylePalette` 保留 `baseColor`；`NumberWithUnit` 支持可选 `Shadow`；`VinylFace` 切换为调用 `VinylMaterialCard` |
| **iOS** | `Glasmio/ios/TodoReminders/Features/Countdown/VinylMaterial.swift` | 独立实现 `VinylMaterialConfig`、`VinylMaterialEngine`、`VinylTextureCache`、`MaterialSurfaceBackdrop` 与 `VinylMaterialCard` |
| **iOS** | `Glasmio/ios/TodoReminders/Features/Countdown/CountdownPreviewFaces.swift` | `CountdownStylePalette` 保留原始 ARGB 值；`Face` 切换为 `MaterialSurfaceBackdrop`；`VinylFace` 及其余 11 个纯色/纸张卡面全部接入统一材质与对比度逻辑 |

---

## 二、统一配置接口与八层渲染架构

### 1. 配置结构

Web 端（`VinylMaterial.defaultConfig`）与 Android 端（`VinylMaterialConfig`）采用一致的默认配置：

```text
baseColor          = #353A24   // 唯一基础输入色（HEX / Compose Color）
lightAngle         = 225       // 主光源角度（向右 0° 顺时针递增，225° 为左上方）
textureStrength    = 0.15      // 纸张纹理 Soft Light 不透明度
reflectionStrength = 1.0       // 黑胶扇形反光与边缘高光强度倍率
shadowStrength     = 1.0       // 接触阴影与环境阴影强度倍率
```

### 2. 由下至上的八层渲染结构

```mermaid
flowchart TB
    Input["输入: baseColor + 可选用户图片"] --> OKLCH["OKLCH 色彩引擎<br/>派生 lit / mid / base / shadow / highlight / contactShadow"]
    OKLCH --> L1["第 1 层: 面积光源径向渐变 + 6% 边缘暗角"]
    L1 --> L2["第 2 层: 512x512 无缝灰度纸张纹理 (Soft Light)"]
    L2 --> L3["第 3 层: 卡片边缘微弱高光与底边压暗"]
    L3 --> L4["第 4 层: 静止双层唱片阴影 (接触阴影 + 环境阴影)"]
    L4 --> L5["第 5 层: 旋转黑胶主体 + 4% 环境反射 + 1.5pt 程序化沟槽 + 中心圆标/唱孔"]
    L5 --> L6["第 6 层: 静止双扇形角度反光 (225° 主光斑 + 45° 对侧光斑)"]
    L6 --> L7["第 7 层: 静止边缘厚度 (D × 0.004) 与受光侧极细边缘高光"]
    L7 --> L8["第 8 层: 纹理层之上的文字层 (WCAG 4.5:1 自动对比度 + 局部防撞渐变)"]
```

---

## 三、关键模块实现细节

### 1. OKLCH 自动配色与 sRGB 色域映射

- **线性空间与 OKLab 转换**：先将 sRGB 经 gamma 解码为线性 RGB，再转入 LMS 立方根空间求得 OKLCH 的 `(L, C, H)`；对近无彩色（`C < 1e-5`）将 `C` 与 `H` 归零，避免纯黑、纯白或中性灰出现浮点色相偏移。
- **动态亮度限制**：`baseL = clamp(L, 0.16, 0.86)`。当输入纯黑（`#000000`）或纯白（`#FFFFFF`）时允许渲染基准亮度微调，保留顶部受光面与底部背光面的明暗梯度。
- **步进与色域收敛**：`deltaL >= 0` 时限制不超过 `(0.98 - baseL) * 0.75`，`deltaL < 0` 时限制不低于 `-(baseL - 0.05) * 0.65`；对超出 sRGB 的颜色在 `[0, C]` 区间做 24 次二分查找缩小 `C`，而非直接裁剪 RGB 分量。

以 `#353A24` 为例，双端实测派生色板完全一致：

| 用途 | `deltaL` | `chromaScale` | 派生结果 |
| :--- | :--- | :--- | :--- |
| `base`（基础色） | `0` | `1.00` | `#353A24` |
| `lit`（受光区域） | `+0.12` | `1.05` | `#555B42` |
| `mid`（中间区域） | `+0.04` | `1.00` | `#3F452E` |
| `shadow`（背光区域） | `-0.055` | `0.90` | `#282C19` |
| `highlight`（边缘高光） | `+0.20` | `0.65` | `#6C7061` |
| `contactShadow`（接触阴影） | `-0.13` | `0.75` | `#16190B` |

### 2. 卡片面积光源与尺寸自适应

- **光源中心**：`lightAngle = 225°` 时固定为相对坐标 `(0.12, 0.10)`；若传入其他角度，则围绕 `(0.5, 0.5)` 平滑旋转并限制在 `[0.04, 0.96]`。
- **光照半径**：严格等于**卡片对角线 × 0.85**（`hypot(W, H) * 0.85`），渐变色标为 `0% lit -> 40% mid -> 72% base -> 100% shadow`，并叠加一层中心 `62%` 起向外渐变至 `6%` 不透明度的边缘暗角。
- **自适应方式**：
  - Web 端默认以 `270×470` 设计单位给出回退变量 `--vm-rad: calc(var(--u) * 460.73)`，在挂载、切页及 `resize` 时通过 `syncRadius` 写入实时像素半径 `--vm-rad`。
  - Android 端在 `BoxWithConstraints` 的 `Canvas` 内直接读取实测画布宽高 `hypot(w, h) * 0.85f`。

### 3. 无缝灰度纸张纹理与图层隔离

- **纹理合成**：使用固定种子（`0x56494E59`）的确定性伪随机生成器，一次性绘制 `512×512` 灰度图并全局缓存：
  - **微观颗粒（`0.5–1pt`）**：以 `128` 为中性基准的三重平均微噪，在 `0.15` 不透明度下提供细密纸面肌理；
  - **低频纤维（`2–5pt`）**：周期为 `4px` 与 `8px` 的双线性插值网格噪声，叠加以 `[-512, 0, +512]` 九宫格环形包裹绘制的 420 条微弱纤维丝，确保四边无缝平铺且不随卡片旋转或重新随机。
- **固定物理尺度（不随卡片等比例放大）**：
  - Web 端使用 `background-size: 512px 512px; background-repeat: repeat; mix-blend-mode: soft-light;`；外层 `.cdf-vinyl` 设置 `isolation: isolate`，保证 `soft-light` 仅混合卡片背景，不穿透外层也不影响 `z-index: 2` 的文字层。
  - Android 端通过 `BitmapShader(..., TileMode.REPEAT, TileMode.REPEAT)` 配合 `setLocalMatrix` 缩放 `max(1f, density.density * 0.65f)`，确保在高分屏上单个纹理颗粒始终保持在 `~0.65dp`（`0.5–1pt`）的固定物理大小；并将第 1–3 层放进独立的 `CompositingStrategy.Offscreen` 图层中执行 `BlendMode.Softlight`，使上方唱片与文字层保持锐利清晰。

### 4. 黑胶唱片盘面、沟槽与反光解耦

- **盘面与沟槽（旋转层）**：
  - 按直径 `206 × 4 = 824px` 超采样绘制并按 `palette.lit` 缓存：外缘过渡到 `#080808`，盘面在 `#141414` 与 `#242424` 间径向过渡，同时以线性空间混入 `4%` 的 `palette.lit` 模拟环境光漫反射。
  - 沟槽从中心标贴外缘 `0.38R + 1.5pt` 绘制到 `0.97R`，按 `1.5pt` 间距由两条紧贴同心圆构成凹陷感：暗线 `#0C0C0C`（线宽 `0.5pt`，不透明度 `0.50`）与紧邻亮线 `#333333`（线宽 `0.3pt`，不透明度 `0.15`），并在中心标贴外缘补一道压痕暗环。
  - **中心标贴**：有用户图片时裁切显示在 `38%` 直径圆标内；无图片时显示干净的派生色圆标与中心唱孔（`7.5u`），**不显示标题文字**，避免旋转时阅读困难。
- **角度反光与边缘高光（静止层）**：
  - 以 `mixLinearRGB("#FFF8E9", palette.highlight, 0.15)` 生成贴近主题冷暖倾向的淡反光色，预计算 3600 项（`0.1°` 精度）查找表计算：
    $$I(\theta) = \text{strength} \cdot \left(0.20\,G(\theta, 225^\circ, 22^\circ) + 0.13\,G(\theta, 45^\circ, 28^\circ)\right)$$
  - 在 `[0.38R, 0.982R]` 沟槽环带做平滑边界收口与轻微径向增益，再在最外侧沿 `lightAngle - 55°` 至 `lightAngle + 65°` 绘制 `D × 0.004` 宽度的极细边缘高光。
  - 缓存键为 `reflectionColor | lightAngle | reflectionStrength`，唱片旋转动画仅作用于盘面与中心圆标，反光与阴影完全静止。

### 5. 双层阴影与文字对比度保底

- **双层阴影**：在唱片直径 `D`（`206u`）下绘制两层静止圆影：
  - **接触阴影**：偏移 `(D × 0.003, D × 0.005)`、模糊 `D × 0.006`、不透明度 `45%`（由 `#080808` 与派生 `contactShadow` 按 `0.55` 线性混合）；
  - **环境阴影**：偏移 `(D × 0.012, D × 0.025)`、模糊 `D × 0.04`、不透明度 `30%`。
  - Android 端直接在 `Canvas` 的 `nativeCanvas` 上使用 `BlurMaskFilter` 绘制，避免被 `206u` 容器边界裁切模糊半径。
- **文字颜色自动计算**：
  - 按实际面积光与暗角公式采样底部文字区 `3×3` 网格共 9 个背景色点，分别计算暖白 `#F3F0E4` 与暖黑 `#24241F` 的最小对比度，择优作为主文字色 `primaryText`。
  - 若主文字在局部区域仍未达到 `4.5:1`（例如 `#007AFF` 或中性灰 `#808080`），自动解算最小局部渐变底衬 `scrimAlpha` 以保证普通文字对比度 `>= 4.5:1`。
  - 次要文字（日期）从 `mixLinearRGB(primaryText, localBackground, 0.25)` 起步，若对比度低于 `4.5:1` 则按 `0.025` 步长递减混合比例直至达标；同时去掉了原有的 `opacity: 0.55` 叠加，避免二次降对比度。
  - 文字仅附加 `0.5–1pt` 微弱投影（不透明度 `0.16`），不使用厚重浮雕效果。

---

## 四、验证记录

1. **Web / HTML 端**：
   - 使用 `node --check` 校验 `html/vinyl-material.js`、`html/countdown-faces.js`、`html/bootstrap.js`、`html/sw.js` 语法通过。
   - 使用无头 Chrome 实际加载本地服务并测试 `#353A24`、`#007AFF`、`#FF7EB6`、`#F5EFE6`、`#000000`、`#FFFFFF`、`#808080`、`#D4A373`、`#2B2D42`、`#98C1D9` 共 10 种颜色及有图/无图状态，JS 异常数为 `0`，无图中心标贴已确认无标题且排版无遮挡。
2. **Android 端**：
   - 执行 `.\gradlew.bat :todo:assembleRelease`（含 Kotlin 编译、`lintVitalRelease` 与 R8 混淆打包）构建通过，生成 `Glasmio/todo/build/outputs/apk/release/todo-release.apk`。
   - 已通过 `adb install -r` 安装至测试机（`24129PN74C`，`com.chronotask.app`）并成功拉起运行。
