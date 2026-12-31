# 安卓像素风 UI 逻辑与 iOS 接入指南

更新日期：2026-12-05。

本文面向后续负责实现的开发者或 AI，说明安卓现有像素风如何组织、菜单与控件如何交互、动画如何工作，以及如何接入当前 SwiftUI 工程。

目标是保留同一套交互含义和像素风语言。iOS 可以采用适合自身的尺寸、排版、触摸范围和动画参数，不要求两端截图重合、每帧相同，或照搬 Compose 的实现细节。

**公共菜单、菜单内选择器、表单行与开关已接入代码，实际落地情况见第 15 节。** 第 2–6 节保留接入前的源码基线，第 7–13 节是设计与验收参考；标注为“建议”“拟新增”的接口不代表全部采用了相同命名。当前本机没有 Swift/Xcode，尚未完成 iOS 编译或设备运行验证。

## 1. 接入目标与验收尺度

应保留的内容：

- 所有菜单使用同一份业务动作，包括显示条件、禁用条件、选中状态、破坏性操作和子菜单关系。
- 像素风以实色面板、缺角轮廓、明暗边、硬阴影、强调色块表达层级与按压。
- 菜单展开有短促的分段感，选中块沿网格移动；按钮、开关和菜单行能明确区分按住、选中、禁用与关闭。
- 页面、弹层和二级页面能取得相同的皮肤、配色和控件规则。
- 换皮肤只改变呈现与交互反馈，不改变提醒事项、日历、倒数日、计时器等业务命令。

允许按 iOS 调整的内容：

- 菜单宽度、行高、外边距、按钮尺寸、字体大小、触摸范围。
- 动画时长、分段数量、轻微回弹幅度；先保留动效含义，再在设备上调手感。
- iPhone 的子菜单采用面板内前进/返回，iPad 根据空间采用覆盖式或并排式布局。
- 中文与长文本的换行方式、动态字体布局，以及系统键盘和日期选择器等平台交互。

验收应回答：“入口能否找到，反馈是否明确，动作是否正确，层级是否清楚，能否可靠关闭”，而不是比较相差几个像素。

## 2. 代码位置与现有基础

### 2.1 安卓参考入口

下表路径相对于 `Glasmio/`。

| 文件 | 负责内容 |
| --- | --- |
| [AppSkin.kt](../todo/src/main/java/com/todo/app/AppSkin.kt) | 皮肤持久化、像素表盘与全局皮肤联动 |
| [MainActivity.kt](../todo/src/main/java/com/todo/app/MainActivity.kt) | 根节点注入菜单、控件、玻璃替换和页面配色 |
| [TimerPixelChrome.kt](../todo/src/main/java/com/todo/app/TimerPixelChrome.kt) | 颜色、网格、位图文字、图标、计时器按钮与模式切换 |
| [PixelMenu.kt](../glasmio-ui/src/main/java/io/github/neoruaa/glasmio/ui/PixelMenu.kt) | 像素菜单主题、展开帧、面板、光标、箭头、点状分隔线 |
| [IosMenus.kt](../glasmio-ui/src/main/java/io/github/neoruaa/glasmio/ui/IosMenus.kt) | 菜单定位、显示与关闭、菜单行、像素与玻璃分支 |
| [IosCascadingMenu.kt](../glasmio-ui/src/main/java/io/github/neoruaa/glasmio/ui/IosCascadingMenu.kt) | 子菜单、父子层级、子菜单动画、关闭后执行动作 |
| [PixelControls.kt](../glasmio-ui/src/main/java/io/github/neoruaa/glasmio/ui/PixelControls.kt) | 公共按钮、开关、分段控件、列表绘制辅助 |
| [IosLists.kt](../glasmio-ui/src/main/java/io/github/neoruaa/glasmio/ui/IosLists.kt) | 分组面板、行高亮、分隔线、详情箭头 |
| [GlassPixelSkin.kt](../glasmio-glass/src/main/java/io/github/neoruaa/glasmio/glass/GlassPixelSkin.kt) | GlassSurface 切换为像素按钮面 |
| [IosSheets.kt](../glasmio-ui/src/main/java/io/github/neoruaa/glasmio/ui/IosSheets.kt) | Sheet 内容、顶部区域的主题传递和容器形状 |
| [IosAlerts.kt](../glasmio-ui/src/main/java/io/github/neoruaa/glasmio/ui/IosAlerts.kt)、[IosAlertMotion.kt](../glasmio-ui/src/main/java/io/github/neoruaa/glasmio/ui/IosAlertMotion.kt) | 像素弹窗表面、按钮，以及共用的弹窗进出场动画 |
| [GlasmioNavigationScaffold.kt](../glasmio-scaffold/src/main/java/io/github/neoruaa/glasmio/scaffold/GlasmioNavigationScaffold.kt) | 顶部工具栏分组、按压、像素与特定玻璃表面的选择 |
| [PixelNav.kt](../todo/src/main/java/com/todo/app/PixelNav.kt)、[SecondaryPagePixel.kt](../todo/src/main/java/com/todo/app/SecondaryPagePixel.kt) | 导航、视图切换、二级页面标题与预览控件 |

注意：文件名含 `Ios` 的安卓文件属于 Compose 组件库，不是 Swift 文件。

### 2.2 iOS 可以直接复用的部分

主要位于 [Features/Pixel](../ios/TodoReminders/Features/Pixel)。

| 现有能力 | 可复用内容 | 接入时的工作 |
| --- | --- | --- |
| `AppSkin.swift` | `AppSkinController`、`isPixel`、`pixelSkinRoot`、表盘联动 | 保持唯一皮肤来源，不再创建第二套设置 |
| `PixelColors.swift` | `PixelColors`、`PixelTheme`、`PixelCell`、配色派生 | 所有新菜单和控件从这里取颜色 |
| `PixelShapes.swift` | 面板、缺角形状、硬阴影、点状线、Canvas 绘制函数 | 新菜单表面复用绘制能力 |
| `PixelText.swift` | `PixelChromeText`、位图文字、图标、数字 | 按文字用途选用，正文无需统一替换 |
| `PixelControls.swift` | `PixelButtonStyle`、`PixelToggleStyle`、分段控件、复选框 | 增补公共交互样式和状态支持 |
| `PixelNav.swift` | 底部导航、选中块、更多入口 | 保留现有 iOS 导航组织，核对动效风格 |
| `MenusPixel.swift` | `menusPixelPage`、`MenusSegmentedPicker` | 保留页面适配，新增独立菜单与分组行能力 |

[AppContextMenu.swift](../ios/TodoReminders/App/AppContextMenu.swift) 当前包装系统 `contextMenu`，没有像素菜单渲染分支。[MenusPixel.swift](../ios/TodoReminders/Features/Pixel/MenusPixel.swift) 主要处理背景、标题、字体、开关和 Sheet 外观，尚未统一接管弹出菜单与 Form 的分组面板。

`menusPixelPage` 已接入某个页面，不代表该页面里的 `Menu`、`Picker`、`alert` 已经完成像素化。

### 2.3 两份 iOS 目录的处理

当前工作区同时存在：

```text
Todo/Glasmio/ios/TodoReminders/   开发源目录
Todo/ITD/TodoReminders/           独立的 iOS 构建工程源码
```

[ios/README.md](../ios/README.md) 约定以前者为开发源、后者用于构建；实际检查发现，两份目录的菜单页面适配、导航、工具代码和卡片触摸代码已有差异，ITD 也存在其他功能的本地修改。

实施时先比较本次涉及的文件，再按文件合并。记录改动在哪个工程完成、已同步哪些文件、实际编译的是哪个工程。本文不授权提交、推送、发布或整目录同步。

接入前开发源目录还保留 `Support/PixelSkin.swift`，其中有与 `Features/Pixel` 重名的旧定义。本次检查其他代码不再引用旧专有类型后，已移除此遗留文件，统一使用 `Features/Pixel`；旧文件副本保存在本地研究目录中。仍需在实际 Xcode 工程中完成编译确认。

## 3. 安卓的总体接入逻辑

安卓的核心做法是：皮肤只在根节点决定，公共组件根据环境中的主题选择绘制分支。

```text
AppSkinController.current
          |
          +-- 当前不是 Pixel --> 原有玻璃/系统风格组件
          |
          +-- 当前是 Pixel
                    |
                    +-- TimerPixelColors：当前计时器配色 + 明暗模式
                    +-- LocalGlasmioPixelMenu：弹出菜单与子菜单
                    +-- LocalGlasmioPixelControls：按钮、开关、列表等
                    +-- LocalGlassPixelSkin：把公共玻璃表面换成像素面板
                    +-- LocalCalendarPixel：页面标题、卡片、日历等应用层绘制
```

`MainActivity.kt` 在同一处注入这些环境，同时把普通内容色、次级文字色、分组背景和抬升面板色映射到像素配色。页面大多继续调用公共组件；组件内部判断是否存在像素主题。

因此，接入 iOS 的重点有三个：

1. 继续复用现有根环境，确保菜单和 Sheet 也能获得主题。
2. 建立可被原生渲染器与像素渲染器共同使用的菜单动作描述。
3. 让菜单、按钮、分组列表和弹层使用公共实现，减少每个业务页面重复判断皮肤。

不要根据“当前是否在计时器页面”决定菜单风格。安卓的像素皮肤作用于整个应用，计时器配色只是主题颜色来源。

## 4. 风格规则：应该迁移哪些视觉含义

### 4.1 面板与颜色

安卓常用一个约 `2dp` 的逻辑格作为描边和位移单位，并取整到设备像素。iOS 已有 `PixelCell` 与 `PixelMetrics.cell`，可继续使用约 `2pt` 的逻辑格；无需把 Android 的物理像素数量换算到 iPhone。

| 语义 | 表现 | iOS 对应 |
| --- | --- | --- |
| 页面底色 | 比面板更沉的底板色 | `px.track` |
| 凸起表面 | 实色填充，左上亮、右下暗 | `px.panel/panelHi/panelShade` |
| 凹槽 | 反转明暗关系 | `.sunken` 面板 |
| 主操作与选中块 | 强调色凸起块 | `px.accent/accentHi/accentShade` |
| 外轮廓 | 清晰描边、四角缺一格 | `px.outline` 与缺角路径 |
| 浮起层级 | 向右下偏移的硬阴影 | `px.shadow`；不必引入模糊阴影 |
| 次级信息 | 较弱但可读的文字 | `px.inkDim` |

安卓颜色派生会根据亮暗模式调整面板与文字；浅色强调色还会选择更可读的前景色。iOS 的 `PixelColors` 已有对应逻辑，新组件应读取它，避免每页另写一套颜色。

“像素风”也不意味着所有东西都使用同一种背景。主按钮、普通面板、凹槽、危险操作与选中项仍需保持明确区别。

### 4.2 文字与图标

安卓存在多种文字策略：

- `PixelText` 等负责位图文字，数字有单独的点阵字形。
- `PixelChromeText` 在中文语言环境下保留平滑文字，英文可使用位图文字。
- 公共菜单行在 `IosMenus.kt` 中使用普通正文文字；像素皮肤下调整字重与颜色。
- 二级页面大标题与分区标题另外走像素标题辅助组件。

iOS 建议大标题、装饰性数字和适合的按钮标签复用像素文字；菜单正文、用户输入、长说明和中文优先保证阅读。现有全页 `.fontDesign(.monospaced)` 不能替代这些用途区分，可在改造页面时收窄到确实需要的区域。

图标可以复用 `PixelIcon`、`PixelSymbol` 或现有 SF Symbols。先确保识别和语义统一，再决定哪些图标需要栅格化；无需为了迁移重新画完所有图标。

## 5. 安卓菜单与子菜单的实际行为

### 5.1 根菜单打开与关闭

普通像素菜单在 `PixelMenu.kt` 中配置线性进度：

| 项目 | 安卓参考值 | iOS 应保留的含义 |
| --- | --- | --- |
| 根菜单打开 | 210ms | 短促分段展开 |
| 根菜单关闭 | 150ms | 比打开更利落地收回 |
| 展开方式 | 六个离散面板状态 | 面板边界分段变化，内容从裁切区域露出 |
| 锚点 | 结合触发控件位置与上/下展开方向 | 菜单与触发入口有清楚关联 |
| 面板透明度 | 根菜单像素分支不做普通连续交叉淡化 | 保持实色表面的清晰感 |

六个参考状态如下。比例用于理解节奏，不是 iOS 验收尺寸。

| 状态 | 高度比例 | 宽度比例 | 额外位移 |
| --- | --- | --- | --- |
| 1 | 0.12 | 0.55 | 无 |
| 2 | 0.30 | 0.70 | 无 |
| 3 | 0.52 | 0.85 | 无 |
| 4 | 0.78 | 1.00 | 无 |
| 5 | 1.00 | 1.00 | 一个逻辑格的轻微下沉 |
| 6 | 1.00 | 1.00 | 回到最终位置 |

安卓按当前状态重新画面板，裁切内部内容，而不是把包含文字的完整菜单连续缩放。菜单从下方锚点向上打开时，展开方向也会反过来。

需要注意适用范围：`compact` 或由子菜单 reveal 管理的表面采用固定面板路径，不是每次都重新跑上述六帧。普通像素菜单也关闭了玻璃锚点 morph 路径。iOS 可以用更简单的自定义展开动画表达关系，无需移植玻璃变形算法。

### 5.2 菜单选项行

安卓公共菜单行的基础高度为 `44dp`；副标题和显式第二行另加空间。像素风改变的是表面反馈，不会取消动作的 enabled、destructive、subtitle 等语义。

按住可交互行时：

1. 背后出现强调色立体块。
2. 左侧出现三角光标。
3. 内容向右移动一个逻辑格。
4. 普通文字与图标切换到强调色上的前景色；危险操作仍保留危险语义。
5. 松开或取消后反馈复原，确认操作时执行对应动作。

禁用行降低不透明度，并停止点击和拖选响应。菜单分组之间使用点状线。

iOS 可以保留色块、轻微位移和禁用反馈；三角光标属于可选装饰。必须区分“手指正按住某行”与“这个选项已经被选中”，例如排序方式的勾选不能依赖按压状态表示。

### 5.3 子菜单不是单纯的横向滑出

`IosCascadingMenu.kt` 的现有实现让子菜单从选中的父行区域扩展成新面板。它会根据安全视口限制尺寸和位置，内容过长时允许滚动。

像素分支的关键行为：

- 打开参考时长 `180ms`，关闭 `140ms`。
- 几何变化分五档，外观变化分三档。
- 父菜单内容逐步变暗，最终约为原透明度的一半。
- 父菜单不随子菜单打开而缩小，避免缩放像素格。
- 详情箭头在展开跨过阈值后切换方向。
- 返回时保留父菜单；父行滚出有效区域等情况会撤销相应子菜单。

iOS 首选保留“父项 → 子项 → 返回父层”的关系。iPhone 可以在同一面板内显示返回标题和子项列表，iPad 有空间时可显示关联面板。子菜单的打开不执行父项业务动作，点按叶子项才执行动作。

### 5.4 关闭与业务动作的先后关系

安卓级联菜单使用 `pendingAction` 暂存动作，收起菜单后再执行，并通知外层菜单已经关闭。应用层对于菜单触发的跨 Tab 跳转，还存在等待菜单关闭的处理。

这项逻辑比时长是否一致更值得迁移：点击“编辑”“关联计时器”“设置”后，先完成菜单退场，再打开下一层页面或弹层，可避免残留面板、遮挡和手势重叠。

iOS 要建立统一的关闭完成出口。普通叶子操作默认关闭菜单后执行；需要连续勾选的菜单可明确配置保持打开。不要让每个调用点自己写不同的固定延迟。

## 6. 安卓控件与弹层的行为

### 6.1 按钮需要区分两类实现

安卓至少有两类像素按钮，不能把它们概括成唯一一种行为：

| 类别 | 位置 | 按压反馈 |
| --- | --- | --- |
| 公共按钮与公共玻璃表面替换 | `PixelControls.kt`、`GlassPixelSkin.kt` | 下沉一格、硬阴影消失，明暗边翻转 |
| 计时器专用 `PixelButton` | `TimerPixelChrome.kt` | 下沉、阴影变化、内容位移，保留其自身明暗边配方 |

iOS 现有 `PixelButtonStyle` 已有下沉和阴影反馈，较接近计时器专用实现。若接入公共工具栏和表单操作，可以扩展一个按压表面配方，让公共按钮采用明暗翻转；无需据此把所有现有按钮判定为错误。

两端应共同保留：禁用按钮不触发动作，按住与点击完成分开，取消触摸会恢复，按压不改变布局占位。建议用 `ButtonStyle.Configuration.isPressed` 驱动画面，避免在按钮上另写会抢夺滚动的点击手势。

### 6.2 开关

安卓公共像素开关使用凹槽轨道和凸起滑块。参考实现尺寸为 `63 × 28dp`，动画为 `120ms` 线性进度，再量化为三步。轨道在进度跨过中点后切换开关配色；滑块移动保持在网格上。

iOS 当前 `PixelSwitch` 约为 `16 × 9` 格，使用 `220ms` 的 snappy 动画；它已能表达像素开关，但与公共安卓开关的手感和比例不同。

iOS 接入建议：

- 延续原有 `Toggle` 的 Binding、禁用状态和可访问性语义，只替换控件外观。
- 使用约 `0.12–0.18s` 的短动画与少量离散位置，作为调试起点。
- 业务布尔值在操作确认时更新一次；动画进度只用于显示，不反向驱动业务值。
- 绘制尺寸可保留适合 iOS 的比例，触摸区域独立扩大；小滑块不应成为唯一命中区域。
- 从备份恢复、外部设置或业务限制回写状态时，开关正确反映实际值。

### 6.3 分段控件与底部导航

安卓让强调色块在凹槽或面板上移动，位置由弹簧驱动，再把边界取整到逻辑格。参考弹簧参数为 damping ratio `0.9`、stiffness `520`。

iOS 的 `PixelSelectionBackdrop`、`PixelSegmentedControl`、`PixelNavBar` 已采用相近思路：连续选择位置用于动画，绘制边界落到格点。可以保留现有 SwiftUI 弹簧，通过设备手感调节，无需把 Compose stiffness 直接当成 SwiftUI response。

选中状态必须来自业务 selection；手指按住、拖入与最终选中分别处理。空选项、失效 selection、快速跨多个选项和禁用状态都要有定义。iOS 的“更多”导航是已有平台组织方式，可以保留。

### 6.4 分组列表与设置行

安卓公共分组列表使用凸起面板；组内点状线由行与分组边界共同决定，避免首行多出分隔线。设置行带可选图标、标题、副标题、详情和像素箭头。

行按压高亮通过阈值切换强调色覆盖，视觉上有离散感。它与弹出菜单中“整行强调块 + 光标”的反馈属于不同层级，iOS 不必让所有设置行都出现三角光标。

iOS 可以先保留 `List` 的滚动、复用、选择、拖动和辅助功能，逐步替换行背景与分隔线。对希望绘制成一个整体面板的短设置分组，可使用自定义分组容器。只有明确需要自定义布局的区域才改成 `ScrollView + LazyVStack`；不要因皮肤改造一次性重写长任务列表。

现有 `MenusPixel.swift` 中关于 Form/List 难以逐格绘制的注释，应理解为当前适配方式的局限，不能据此认定 iOS 无法做自定义分组与行背景。

### 6.5 Sheet 与确认弹窗

安卓 Sheet 会把像素主题传入内容和顶部区域，必要时使用矩形外轮廓。Sheet 的拖动、展开收起和键盘避让仍由通用 Sheet 基础处理。

确认弹窗的像素分支改用像素面板与像素按钮，但外层依然调用共用 `IosAlertMotion`。当前共用实现的进入参考值为从 `1.2` 缩放到 `1`、约 `404ms` 的衰减过渡，并改变透明度；退出主要淡出。

因此不能把“菜单分段展开”应用到所有弹窗和 Sheet。iOS 建议继续使用系统 Sheet 承载编辑表单，在内部接入像素内容。应用自有的短确认弹窗如需像素面板，可单独实现 `PixelAlert`；系统权限、照片选择等界面继续采用系统实现。

### 6.6 工具栏、输入与其他控件

安卓顶部公共工具栏存在像素分支，按表面分组或分离绘制按钮；出现过程可采用分档透明度。源码还明确保留了一项例外：带固定 surface color 的确认动作可以继续使用玻璃表面。

iOS 可以沿用现有工具栏语义和 `pixelHidesGlass()` 等适配。在较新系统上检查系统玻璃底板与自绘面板是否重叠，并按工程已有可用性判断处理。

输入框、日期、颜色、步进器和滑块应逐个检查其安卓调用链。已核对的公共 `GlassControls.kt` 明确对开关与分段控件分流，不能由此推断每一种输入控件都有独立的像素动画。

iOS 可优先统一这些控件所在的行、边框、标题和强调色，保留系统文本编辑、输入法、选取、日期与颜色选择能力。没有源码依据时，不新增所谓“安卓原版”的像素键盘、像素输入光标或复杂滚轮动画。

## 7. iOS 建议架构

### 7.1 使用现有主题，增加菜单描述、呈现状态和渲染器

建议按职责组织，以下类型和文件名均为拟新增，不是已经存在的 API：

```text
现有 AppSkinController / PixelColors
                     |
业务页面 -- 构造同一份 AppMenuEntry 菜单树
                     |
                     +-- 非像素：NativeAppMenuRenderer
                     |              系统 Menu / contextMenu
                     |
                     +-- 像素：AppMenuPresenter
                                    |
                                    +-- 当前呈现范围的 PixelMenuHost
                                    +-- PixelMenuPanel / PixelMenuRow
                                    +-- PixelMenuMotion / PixelMenuLayout

原有 Store 与业务方法 <--- 菜单动作确认后调用
```

菜单描述负责“有哪些动作”；presenter 负责“哪个菜单正在显示、何时关闭”；渲染器负责“怎样画和交互”。这些职责分开后，同一项删除、排序或移动操作不会因为皮肤不同而形成两套业务代码。

### 7.2 为什么仅改 `appContextMenu` 不够

当前包装的输入是任意 `@ViewBuilder` 内容：里面可能是 `Button`、`Menu`、`Picker`、动态条件或其他 View。现有包装没有结构化的菜单项数据，不能把任意 SwiftUI View 当作可可靠提取标题、动作和子项的菜单模型。

建议增加接收菜单描述的新入口，逐步迁移调用点。旧入口为尚未迁移的页面保留。对于已有独立业务菜单构造函数的页面，先提取动作描述，再分别生成系统与像素界面。

`MenuStyle` 可以定制菜单相关的标准交互与外观，但本文需要明确控制弹出面板、子菜单、内容裁切和退场动作，所以选择应用自己的像素渲染器。不要把给菜单触发按钮加 `.pixelPanel()` 等同于弹出菜单已经完成接入。参见 [Apple MenuStyle 文档](https://developer.apple.com/documentation/swiftui/menustyle)。

### 7.3 菜单描述需要包含的字段

建议的最小描述：

| 字段 | 用途 |
| --- | --- |
| 稳定 `id` | 保留选中项、子菜单路径与 UI 身份；不要用标题做唯一身份 |
| `title` / `subtitle` | 已本地化的显示信息，允许副标题 |
| `systemImage` 或图标描述 | 同一语义分别采用系统或像素图标 |
| `role` | 普通、危险操作等语义 |
| `isEnabled` | 显示禁用态，并阻止实际执行 |
| `selectionState` | 未选、已选或混合态；与 pressed 分开 |
| `children` | 子菜单内容，或在展开时重新读取的子项提供器 |
| `dismissPolicy` | 默认关闭后执行，或显式保持菜单打开 |
| 业务动作 | 调用现有 Store/路由；在主线程执行 UI 相关变化 |
| 分组/分隔描述 | 避免只用空标题猜测分组 |

以下仅示意结构，不是可以直接编译使用的完整菜单套件：

```swift
enum AppMenuDismissPolicy {
    case afterClosing
    case keepOpen
}

struct AppMenuAction: Identifiable {
    let id: String
    let title: String
    let systemImage: String?
    let role: ButtonRole?
    let isEnabled: Bool
    let isSelected: Bool
    let dismissPolicy: AppMenuDismissPolicy
    let perform: @MainActor () -> Void
}

indirect enum AppMenuEntry {
    case action(AppMenuAction)
    case submenu(id: String, title: String, children: [AppMenuEntry])
    case separator(id: String)
}
```

菜单构造时读取当前数据；执行时再按稳定业务 ID 查找目标，必要时重新校验权限、只读状态和对象是否仍存在。避免长按前缓存完整 Reminder 后，在菜单关闭时把旧对象写回，覆盖用户刚完成的编辑。

### 7.4 菜单承载层级

建议为每个可独立呈现的范围提供 host，而不是让每一行自己创建弹窗。

```text
当前 Scene
  └─ 根导航容器
       ├─ 页面、工具栏、底部导航
       └─ PixelMenuHost（覆盖当前导航范围）

某个系统 Sheet / fullScreenCover
  └─ 该弹层内容容器
       ├─ 编辑器或设置页面
       └─ 独立的 PixelMenuHost（覆盖该弹层内部）
```

根视图的 overlay 不能据此假设能覆盖后来由系统呈现的 Sheet。Sheet 中的菜单必须使用该呈现范围的 host，或使用绑定到当前呈现控制器的专用适配器。

每个 host 接收所在范围的 `isPixel`、`pixelPalette`、颜色模式、语言和必要业务依赖。保持每个范围最多一个活动菜单；更上层弹层出现时收起下层菜单。多窗口状态隔离，不用全局单例寻找任意 key window。

纯 SwiftUI overlay 是第一实现选择。若真实验证发现当前工具栏布局无法提供足够稳定的锚点，再加入小范围 `UIViewRepresentable`/`UIHostingController` 适配。UIKit 层只负责坐标、承载和手势交接，不重新实现菜单业务。

### 7.5 锚点与布局

建议用 `anchorPreference` 或命名坐标空间把触发区域上报到所属 host，再在同一坐标空间计算位置。SwiftUI 提供偏好值与 overlay 组合能力，见 [Preferences](https://developer.apple.com/documentation/swiftui/preferences) 和 [overlayPreferenceValue](https://developer.apple.com/documentation/swiftui/view/overlaypreferencevalue(_:alignment:_:))。

布局过程：

1. 获得触发区域、host 可见范围、安全区域与菜单所需内容尺寸。
2. 优先选择空间足够的上下方向，横向限制在可见范围内。
3. 超出可用高度时限制菜单高度，内部滚动；不要把文字整体缩小到不可读。
4. 绘制时保留硬阴影余量，内容裁切与外部阴影裁切分开。
5. 打开期间固定已选择的展开方向；旋转或尺寸变化后重新布局，空间变化过大时关闭重开。
6. 来源离屏、目标对象消失或页面退出时撤销菜单。不要保留失效锚点继续响应动作。

工具栏按钮可能需要专用锚点适配，不能假设普通页面的偏好值一定穿过所有原生导航承载层。iPad 分屏也应基于当前 host 的尺寸，不能用整块 `UIScreen` 的宽高决定位置。

## 8. iOS 动画与状态如何实现

### 8.1 保留状态关系，使用 iOS 动画驱动

建议的根菜单状态：

```mermaid
stateDiagram-v2
    [*] --> hidden
    hidden --> opening: 请求打开并取得有效锚点
    opening --> open: 展开结束
    opening --> closing: 取消或来源失效
    open --> closing: 外部点击或确认叶子动作
    closing --> hidden: 退场结束并清理
```

子菜单路径、当前按住项和待执行动作是另外的状态，不要把它们都压进一个 `Bool`。

建议至少记录：

```text
activeMenuID / sourceID   当前菜单及来源
phase                    hidden / opening / open / closing
progress                 仅用于面板动画
submenuPath              当前展开的子菜单路径
pressedItemID            当前按住项
pendingAction            关闭后要执行的动作
presentationGeneration   区分这次展示与已被取消的旧展示
```

关闭动作统一经过 presenter：停止接受新动作、开始退场、完成清理，再至多执行一次待执行命令。若退场完成前又打开另一个菜单，旧完成回调必须先核对展示身份，不能关闭新菜单或执行旧动作。

### 8.2 分段动效的实现选择

推荐让 SwiftUI 动画一个连续的 `progress`，在绘制时转换为有限状态。示意：

```swift
// 仅是量化规则示例；调用方保证 steps > 0。
func stepped(_ progress: Double, steps: Int) -> Double {
    let p = min(max(progress, 0), 1)
    return p >= 0.999 ? 1 : floor(p * Double(steps)) / Double(steps)
}
```

菜单面板可使用 `Animatable` View 或 Shape 接收 progress，计算当前展开矩形，并以此绘制表面、裁切内容。开关只量化滑块位置，分段选择只把选中块边界落到格点。

这样业务状态仍只变化一次，动画中间帧由渲染层处理；无需每隔几十毫秒直接修改页面布局或业务 selection。若使用逐帧 Task，也必须集中在公共动画驱动中，支持取消，禁止每个菜单行各自启动定时器。

建议起步配置：

| 动效 | iOS 起步方案 | 可调整部分 |
| --- | --- | --- |
| 根菜单 | 约 0.20s 分段展开、0.15s 收回 | 四到六档即可，回弹可省略 |
| 子菜单 | 约 0.18s 展开、0.14s 返回 | 同面板替换或关联面板 |
| 菜单行按压 | 色块与一格位移，立即反馈 | 光标可选，文本不缩放 |
| 公共按钮 | 按住下沉，松开复原 | 明暗翻转按按钮配方决定 |
| 开关 | 约 0.12–0.18s，少量位置阶梯 | 形状与尺寸按 iOS 调整 |
| 分段选择 | 轻微弹簧，绘制边界取整 | 复用现有 SwiftUI 弹簧 |
| Sheet | 系统呈现，内部使用像素主题 | 保留系统拖动和键盘处理 |
| 确认弹窗 | 独立的短缩放/淡入淡出 | 不强制沿用菜单的分段展开 |

### 8.3 动画结束与动作执行

使用系统动画完成回调，或由自定义动画驱动明确报告完成。SwiftUI 的 `withAnimation` 提供完成回调与完成条件；其含义见 [Apple withAnimation 文档](https://developer.apple.com/documentation/SwiftUI/withAnimation(_:completionCriteria:_:completion:))。

实际执行前仍需核对当前展示身份与 pendingAction 是否已消费。减少动态效果模式、动画未产生视觉变化或来源提前销毁时，也要保证存在完整的清理出口。

对于依赖父页面仍然存在的动作，建议 presenter 暂存“业务命令或路由意图”，清理菜单后交回仍有效的拥有者执行。不要让已经销毁的行闭包持有整个页面并继续呈现 Sheet。

### 8.4 无障碍与输入方式

自定义绘制不应丢失原生语义：

- 按钮、开关、选中项、禁用项和危险操作各自有正确标签与状态。
- 位图文字和装饰 Canvas 不重复成为可访问元素；实际行提供可读标题。
- VoiceOver 用户可通过“更多操作”等命名动作打开菜单，不依赖长按；参见 [accessibilityAction](https://developer.apple.com/documentation/swiftui/view/accessibilityaction(named:_:))。
- 菜单打开后管理焦点，退出后尽量回到触发入口；支持可访问性的关闭操作。
- 读取 `accessibilityReduceMotion`，减少展开位移和回弹，保留清楚的最终状态。参见 [Apple 减少动态效果环境值](https://developer.apple.com/documentation/swiftui/environmentvalues/accessibilityreducemotion)。
- 视觉控件可以很小，但常用点击目标应提供适合触控的范围；字体放大时优先增加行高或换行。

## 9. 如何迁移现有调用点

### 9.1 推荐的新入口

以下为建议调用形式，命名与参数需在实现时确定：

```swift
// 普通点击菜单：排序、过滤、更多。
AppMenuButton(entries: menuEntries) {
    Label("More", systemImage: "ellipsis")
}

// 行长按菜单：像素渲染器与原生渲染器共享 entries。
row.appContextMenu(entries: rowMenuEntries)

// 有选择集的列表：由页面把当前选择集转换为同一种菜单描述。
AppSelectionMenu(selection: selectedIDs, entries: makeSelectionEntries)
```

这些新入口应同时支持当前两类皮肤。旧的 `appContextMenu { ... }` 可以在迁移期间保留，但不能将旧入口的存在计入已完成的像素菜单覆盖率。

### 9.2 先完成一个普通菜单

建议先选不带拖拽的排序或过滤菜单作为试点：

1. 列出当前所有选项、选中状态、禁用条件和实际调用方法。
2. 提取菜单描述，让非像素分支仍显示原生菜单。
3. 接入像素面板、行反馈、外部点击关闭和叶子动作。
4. 选择某项后，确认列表顺序、持久化结果和菜单勾选全部正确。
5. 添加子菜单，再检查打开、返回与关闭后的状态。
6. 通过后再迁移有手势竞争的任务行和首页卡片。

### 9.3 长按与拖拽必须按现有手势所有权接入

首页卡片、任务行和跨屏拖拽已经有手势桥接。相关入口包括 `HomeCardTouch.swift`、`ListRowReorder.swift`、`ReminderRowActions.swift` 与 `CrossScreenDrag.swift`。部分代码依赖系统 `UIContextMenuInteraction` 与拖拽交接。

因此不能给所有行无条件叠加一个优先级更高的 `onLongPressGesture`，也不能只移除系统 contextMenu 而保留依赖它的拖拽接管逻辑。

接入前为每种来源明确规则：

| 情境 | 预期结果 |
| --- | --- |
| 普通轻点 | 保持原来的打开详情或编辑行为 |
| 停留长按 | 打开菜单一次 |
| 在长按成立前开始滚动 | 页面继续滚动，菜单不弹出 |
| 编辑模式中的卡片拖动 | 继续原有重排，不误开菜单 |
| 已有跨屏拖拽 | 使用原有拖拽数据和路由，不被菜单遮罩抢走 |
| 菜单内按住再移出 | 取消或依明确规则更新高亮，不触发错误行 |
| 来源离开页面或被删除 | 取消菜单并清理状态 |

第一阶段可以采用“长按打开，抬手后再点击菜单项”的简单交互。若后续需要“长按后同一根手指滑到选项并松开执行”，再单独实现跨层手势追踪、坐标换算、滚动与取消。两种交互都可符合本次目标，但需要明确记录实际支持哪一种。

`appContextMenu(forSelectionType:)` 还涉及多选列表。替换它时保留选择集和 primaryAction，不能自动把多选菜单降级为当前长按行的一项菜单。

### 9.4 设置页和表单的接入

建议新增公共的分组面板、设置行、表单行适配，而不是在每个 Form 上不断叠加全页 modifier。

已有可用片段可以继续组合，例如：

```swift
// 使用现有类型；仅说明外观组合，不代表完整设置页实现。
VStack(spacing: 0) {
    Toggle("Sound", isOn: $soundEnabled)
        .toggleStyle(.pixel)
        .padding()
    PixelDottedRule(color: px.inkDim.opacity(0.5))
    // 其他设置行继续调用原有业务 Binding。
}
.pixelPanel(.raised)
```

实际组件还需处理无障碍、禁用态、首末行边界和标题布局。开关行不要同时给父行和 Toggle 各加一次切换动作，否则可能双重切换。

菜单型 Picker 也需要明确迁移：如果要求弹出列表跟随像素风，使用同一套菜单描述或专用像素选择器；只改变 Picker 标签的背景不会改变其弹出内容。

## 10. 文件级实施建议

建议在 `Features/Pixel/` 与 `App/` 内按现有目录习惯新增小文件；以下列的是职责，不要求一次创建所有文件。

| 建议文件/区域 | 职责 | 主要依赖 |
| --- | --- | --- |
| `App/AppMenuModel.swift` | 菜单树、状态、角色、关闭策略 | SwiftUI 基本类型与业务动作 |
| `App/AppMenuPresenter.swift` | 展示状态、层级、关闭完成、待执行动作 | 当前呈现范围与菜单模型 |
| `App/AppMenuViews.swift` | 点击入口、长按入口、原生渲染分支 | 系统 Menu/contextMenu 与 presenter |
| `Features/Pixel/PixelMenuPanel.swift` | 面板、菜单行、子菜单标题、分隔线 | 现有 PixelShapes/PixelColors |
| `Features/Pixel/PixelMenuMotion.swift` | 动画配置、量化函数与动效适配 | SwiftUI 动画 |
| `Features/Pixel/PixelMenuHost.swift` | overlay、点击外部关闭、锚点解析 | 当前导航/Sheet 范围 |
| `Features/Pixel/PixelMenuLayout.swift` | 安全区域、方向、限高、子菜单位置 | 纯几何输入，方便独立验证 |
| `Features/Pixel/PixelFormRows.swift` | 设置行、表单行、分组表面 | 现有 Toggle/Button/Shape |
| `Features/Pixel/PixelAlert.swift` | 应用自有确认弹窗，可后续接入 | 菜单之外的独立呈现逻辑 |

优先扩展现有 `PixelButtonStyle`、`PixelToggleStyle` 和 `MenusSegmentedPicker`；不要重复定义第二个 `PixelColors`、`AppSkin` 或 `PixelPanel`。

## 11. 分阶段接入与页面覆盖

### 阶段 A：确认基线和公共菜单原型

- 确认两份 iOS 代码的合并策略与实际构建工程，建立可编译基线。
- 明确一个普通排序菜单的动作清单。
- 完成菜单描述、当前范围的 host、单层像素菜单与原生分支。
- 验收打开、关闭、选择、禁用、危险角色和主题切换。

交付标准：试点菜单在两种皮肤下执行同一业务动作；文档记录已经运行验证的环境。

### 阶段 B：子菜单、弹层内菜单和生命周期

- 接入子菜单路径与返回。
- 在系统 Sheet 内建立正确的菜单承载范围。
- 完成关闭后跳转、来源失效、旋转/分屏和快速重复打开的处理。
- 接入减少动态效果与基本 VoiceOver 操作。

交付标准：菜单不会出现在 Sheet 后面，不会因旧完成回调误操作新菜单。

### 阶段 C：公共控件与设置页

- 统一公共按钮、开关、分段控件的外观配方。
- 先迁移设置页的一组行，再扩展到其他表单。
- 接入分组面板、点状线、按压态、标题和选中态。
- 逐项标记保留系统实现的日期、颜色与文本编辑区域。

交付标准：换皮肤前后 Binding、保存结果和业务限制一致，表单编辑能力完整。

### 阶段 D：任务行与首页复杂手势

- 先阅读并保留现有重排、跨屏拖拽与多选逻辑。
- 分别迁移普通任务、子任务、首页清单卡片和小组件卡片菜单。
- 再决定是否增加同指拖选菜单项。

交付标准：长按菜单、编辑拖动、滑动操作和轻点的触发关系清楚，没有重复执行。

### 阶段 E：扩展覆盖与收尾

下表是建议的业务入口分组，文件中包含多个具体入口，不能把迁移一个文件视作该区域全部完成。

| 区域 | 重点入口 | 代表文件 |
| --- | --- | --- |
| 提醒事项主页 | 清单/分组卡片、移动分组、小组件操作 | `HomeView.swift`、`SidebarHomeView.swift`、`HomeWidget*.swift` |
| 任务列表 | 任务/子任务长按、排序、移动、批量选择 | `ReminderRowActions.swift`、`ListDetailView.swift`、`SmartListDetailView.swift` |
| 行内编辑与新建 | 日期、优先级、重复、提前提醒等选择入口 | `ReminderInlineEditCard.swift`、`ReminderEditorView.swift` |
| 清单与模板 | 新建、类型切换、模板与智能过滤 | `ListEditorView.swift`、`ListTemplatesView.swift`、`SmartListFiltersView.swift` |
| 日历 | 视图/日历选择、事件操作、事件编辑 | `CalendarRootView.swift`、`CalendarEventEditorView.swift`、`CalendarManagerSheet.swift` |
| 倒数日 | 过滤/显示、条目菜单、分组与编辑 | `CountdownRootView.swift`、`CountdownEditorView.swift` |
| 计时器 | 更多、预设、关联条目、模式/皮肤设置 | `TimerRootView.swift`、`TimerLinkViews.swift`、`TimerSkinSheet.swift` |
| 间隔训练 | 阶段/循环/步骤菜单、移动与新增 | `IntervalEditorView.swift`、`IntervalViews.swift` |
| 四象限 | 单项菜单、多选菜单、移动与分区 | `QuadrantRootView.swift` |
| 课程 | 课程详情、编辑、调课和设置 | `CourseDetailView.swift`、`CourseEditView.swift`、`CourseSettingsView.swift` |
| 设置与数据 | 账户、同步、备份、共享、诊断 | `AppUtilities.swift`、`Features/Data/` |

每个入口记录：触发方式、菜单描述来源、是否有子菜单、是否含 Picker、所在呈现范围、是否与拖拽竞争、当前接入状态、实际验证结果。

搜索结果只能生成候选入口，不能直接当作已确认缺陷或唯一菜单数量。建议在实施时维护一份覆盖表，而不是仅统计还有多少次 `Menu` 或 `contextMenu` 字符串。

## 12. 验证方案：以交互结果为主

### 12.1 公共状态与布局测试

有价值的自动化测试集中在容易出错的状态关系：

- 同一菜单动作在两种渲染器下指向相同的业务命令。
- 关闭完成回调重复到达时，动作仍至多执行一次。
- 旧展示完成后不会清除新展示；来源消失会取消动作。
- 子菜单返回只减少一层路径，不误执行父项动作。
- 给定不同锚点与可视范围，菜单不越界，超长内容进入可滚动区域。
- 禁用、只读、对象已删除等情况下，业务校验仍生效。

不需要为每个颜色常量、每个一格偏移或每个 View modifier 编写重复实现的测试。

### 12.2 UI 场景验收

| 场景 | 应检查的结果 |
| --- | --- |
| 工具栏点击菜单 | 锚点正确、能点选、能点外部关闭 |
| 长按任务 | 仅弹出一次，抬手不误触默认动作 |
| 打开子菜单并返回 | 父层选项和滚动位置合理保留 |
| 选择编辑/关联计时器 | 菜单先清理，再打开正确目的地 |
| 连续点击或快速切菜单 | 没有双重动作、残留遮罩与旧状态覆盖 |
| 菜单打开时目标被删除 | 收起或更新菜单，不能写回旧对象 |
| Sheet 内的选择菜单 | 显示在当前弹层上方，关闭不误关整个 Sheet |
| 开关/分段切换 | 外观立即反馈，保存值与实际选择一致 |
| 卡片编辑与跨屏拖拽 | 原有重排、缩放和投放仍正常 |
| 多选任务 | 命令作用于真实选择集，primaryAction 保持原义 |
| 明暗模式和皮肤切换 | 配色更新；活动菜单有明确关闭或重建行为 |
| 中文、英文、长标题、大字体 | 可读、不越界，必要时换行或滚动 |
| iPad 分屏、旋转、键盘出现 | 使用当前视口，菜单不被遮挡或定位到其他窗口 |
| VoiceOver、减少动态效果 | 可打开、选择、返回、关闭，信息不只靠动画表达 |

动画可以录屏检查起点、中间与终点，目的是确认反馈含义、内容清晰和中断恢复，不做逐像素截图差异验收。

### 12.3 构建与交付记录

在 Mac 上针对实际合并后的工程运行常规 iOS 构建，并至少验证一个可运行模拟器或真机版本。示例命令从 `Glasmio/ios/` 执行：

```sh
xcodebuild build \
  -project TodoReminders.xcodeproj \
  -scheme TodoReminders \
  -sdk iphonesimulator \
  -configuration Debug \
  CODE_SIGNING_ALLOWED=NO
```

命令与 SDK 需以当前工程和已安装 Xcode 为准；如果构建 ITD，先切换到 ITD 工程目录。编译成功只说明可构建，交互与手势仍需运行验证。

最终记录：修改文件、已迁移入口、保留系统控件的区域、构建工程与版本、实际设备/模拟器、通过场景和仍待验证项。未完成运行验证的部分应明确标注，不能用“已增加像素组件”代替“页面已接入”。

## 13. 实施时应避免的具体误差

1. **只改主题颜色就宣称菜单已接入。** 弹出内容、状态、关闭时序和子菜单都需核对。
2. **所有文字和动画采用同一种像素处理。** 安卓正文、计时器按钮、确认弹窗和工具栏本来就有不同规则。
3. **两种皮肤复制两份业务闭包。** 把动作描述集中起来，让渲染器选择外观。
4. **菜单挂在列表行的局部 overlay。** 它容易受行裁切、滚动和复用影响；由当前呈现范围的 host 承载。
5. **用全局屏幕坐标或任意窗口呈现。** 先统一当前 host 坐标与安全视口。
6. **为关闭后跳转到处写固定延迟。** 使用统一的动画完成与动作消费机制。
7. **长按改成新手势后忽略已有拖拽桥接。** 按任务行、卡片、选择列表分别确认所有权。
8. **在动画帧内修改业务值。** progress 只控制显示，业务操作只在确认时执行。
9. **把更换皮肤变成全量列表重写。** 优先复用原有滚动、编辑、输入与拖放能力。
10. **直接覆盖两份 iOS 目录。** 合并本次涉及文件，保留已存在的其他功能改动。

## 14. 证据与后续维护

本文依据安卓公共 UI、应用层皮肤入口、iOS 像素基础组件和实际菜单调用点整理。可重复执行的源码检查和带文件哈希的摘录位于本地研究目录：

- [检查脚本](../.local-research/pixel-parity/inspect.ps1)
- [源码证据与 iOS 候选入口](../.local-research/pixel-parity/inspection.json)

该目录按仓库约定由 Git 忽略，其他 checkout 中可能不存在；本文保留了必要的源码路径与行为说明，不依赖本地证据文件才能阅读。

后续修改安卓公共组件、iOS 菜单描述或呈现架构时，应同步更新本文对应部分；对未运行验证的建议继续保留“建议/待验证”标记。

## 15. 本次已落地的接入与验证状态

### 15.1 实际采用的接入方式

本次采用保留现有 SwiftUI 菜单内容的公共渲染封装。业务页面的 `Button` 动作、角色、禁用条件、标签与动态分支保持原样；`AppMenu` 在系统皮肤下交给原生 Menu，在像素皮肤下交给像素呈现层。

像素菜单利用公开的 `PrimitiveButtonStyle.Configuration.trigger()` 转发按钮原动作，统一在菜单关闭后触发。没有通过反射拆解任意 SwiftUI View，也没有新建第二套业务动作。该方式与第 7 节的 `AppMenuEntry` 数据描述方案属于不同的实现选择，本次没有创建那组示例类型。公开按钮配置接口可参考 [PrimitiveButtonStyleConfiguration.role](https://developer.apple.com/documentation/swiftui/primitivebuttonstyleconfiguration/role) 与 [trigger](https://developer.apple.com/documentation/swiftui/primitivebuttonstyleconfiguration/trigger())。

实际文件：

| 文件 | 本次作用 |
| --- | --- |
| [AppMenu.swift](../ios/TodoReminders/App/AppMenu.swift) | 皮肤自适应菜单、菜单分组/分隔、菜单内 Picker/标签，以及分享适配 |
| [AppContextMenu.swift](../ios/TodoReminders/App/AppContextMenu.swift) | 长按菜单入口、多选菜单的系统分支 |
| [PixelMenuPresenter.swift](../ios/TodoReminders/Features/Pixel/PixelMenuPresenter.swift) | 当前来源窗口内呈现、子菜单栈、退场完成、动作消费与分享 |
| [PixelMenuViews.swift](../ios/TodoReminders/Features/Pixel/PixelMenuViews.swift) | 六段展开、面板裁切、行按压、菜单开关项、无障碍关闭 |
| [PixelMenuGeometry.swift](../ios/TodoReminders/Features/Pixel/PixelMenuGeometry.swift) | 独立的展示生命周期、进度量化与视口定位计算 |
| [PixelContextMenu.swift](../ios/TodoReminders/Features/Pixel/PixelContextMenu.swift) | 来源锚点、长按/右键注册、拖拽桥接标记与行主操作 |
| [PixelFormRows.swift](../ios/TodoReminders/Features/Pixel/PixelFormRows.swift) | Section 行表面与按压反馈 |
| [PixelSurfaces.swift](../ios/TodoReminders/Features/Pixel/PixelSurfaces.swift) | 像素表单方形分组、方形裁切/填充、转场来源形状 |
| [AppToolbar.swift](../ios/TodoReminders/App/AppToolbar.swift) | 整组工具栏共用一个表面，菜单入口与普通按钮共用单元格样式 |
| [PixelControls.swift](../ios/TodoReminders/Features/Pixel/PixelControls.swift) | 按钮按下的明暗翻转、三步短动画开关与较大的触摸区域 |

呈现层选择了小范围 UIKit 适配：从触发视图所属的 window 找到当前呈现控制器，通过透明的 over-full-screen hosting controller 承载 SwiftUI 像素菜单。这样不需要把每个 Sheet 重写一遍，也不会依赖全局 key window 或另外创建 UIWindow。菜单传入来源环境，关闭 hosting controller 后再运行原动作。

### 15.2 已接入的入口与交互

- 两份 iOS 目录分别迁移现有普通 Menu 调用点，保留各自已有代码差异；新增公共文件按文件同步，没有整目录覆盖。
- 普通菜单与子菜单使用 `AppMenu`。iPhone/iPad 暂采用同一面板内的子菜单前进/返回，子菜单根据内容高度调整面板。
- 菜单中的 Picker 使用 `AppMenuPicker` 与 `appMenuTag`。默认贡献内联选项；原先明确指定 `.pickerStyle(.menu)` 的入口继续作为子菜单，避免重复增加一层“排序”菜单。
- 菜单叶子动作通过一次性关闭流程转发；旧的展开/退场完成回调不会误关闭新展示。
- 长按采用“停留后抬手打开，再点击菜单项”的交互，同时支持指针右键。长按明显移动或已有跨屏拖拽时取消打开请求；没有接入同指滑到菜单项并松开执行。
- 首页与倒数日的编辑模式菜单保留原有显示条件；原生拖拽桥接同时识别像素菜单的交互标记。实际手势竞争仍需真机验证。
- 四象限详情行根据真实选择集构造像素菜单；编辑模式保留 List 的选择手势，非编辑模式另接入主操作。系统皮肤继续使用原生选择菜单与 primaryAction。
- 菜单里的分享通过关闭后的源页面打开系统分享面板；ICS 文件使用独立临时目录，并在完成或取消时清理。
- 表单分组在原有 Section 上接入 `pixelFormSection()`。后续截图修复增加 `AppForm`：像素模式改用 grouped List，避免原生 inset-grouped Form 将方形行背景裁成圆角；系统模式继续使用 Form。输入、选择和重排仍使用系统控件，需验证两种容器的交互差异。
- 移除页面层统一的等宽字体设置，保留标题与正文的用途区分。
- 接入后台取消、减少动态效果、VoiceOver 菜单动作与关闭、键盘 Escape。

表单中的系统日期、颜色和常规输入选择控件，以及现有系统确认弹窗继续保留平台实现。本次没有新建 `PixelAlert`，也没有移植安卓玻璃 morph、父子面板并排展开或系统级分享界面外观。

### 15.3 检查与未完成的运行验证

本机已执行：

- 使用 Swift 语法树解析器检查新增与修改的 Swift 文件，对照本地改动前副本检查语法解析错误增量。
- 对原有 Button 动作闭包做前后比较，确认菜单迁移没有重写这些业务动作。
- 检查普通 Menu 是否仍有未封装的调用点、共享文件是否一致、文档相对链接与 Git 空白检查。

这些检查不能替代 Swift 编译、SwiftUI 类型检查和设备运行。

新增 [PixelMenus 测试](../ios/Tests/PixelMenus/main.swift)，覆盖旧回调隔离、重复关闭、打开中取消、分段进度、减少动态效果以及不同视口和锚点的布局。两份工程的现有 CI 已增加相应执行步骤。由于本机没有 Swift/Xcode，且当前 GitHub CLI 登录失效，**这些 Swift 测试和 iOS 构建尚未运行**。

Mac 上从对应工程目录执行：

```sh
swiftc TodoReminders/Features/Pixel/PixelMenuGeometry.swift \
  Tests/PixelMenus/main.swift -o /tmp/pixel-menu-tests
/tmp/pixel-menu-tests
```

随后执行第 12.3 节的 iOS 构建，并重点验证：编辑器内菜单、多选、长按与拖拽竞争、ICS 分享、键盘 Escape、皮肤切换，以及大字体下的菜单限高滚动。没有完成这些检查前，不能把本次代码接入视作已经验证的可安装版本。

## 16. 课程表接入

课程表保留现有周切换、课程出现时间计算、冲突排布、长按拖选、课程编辑和保存逻辑。新增 [CoursePixelStyles.swift](../ios/TodoReminders/Features/Courses/CoursePixelStyles.swift) 承担显示差异，分别接入两份 iOS 目录，未覆盖各自已有功能。

- 周标题使用像素数字/标题；中文保持可读的平滑文字。周翻页和业务状态更新仍走原有动作。
- 左右翻周按钮使用像素面板与按下反馈。`This Week` 在普通皮肤下使用两端半圆的胶囊形，底色与左右按钮同为 `Color.secondary.opacity(0.12)`，文字为自适应黑白的 primary。像素模式使用中性直角面板，标签本身至少宽 88、高 44 pt，左右按钮标签同为 44 × 44 pt；尺寸直接施加在样式内部的标签上，确保面板覆盖完整按钮，而非只撑大外层。
- 课表外框、星期表头、节次栏和课程块使用像素面板；课程颜色继续来自原课程。节次用像素数字，时间与课程正文保持普通文字；两种皮肤均不绘制节次间横线，拖选高亮使用方形框。课程列表、详情和图标选择中的图标色底统一为圆形。
- 编辑页面的星期/周次选择、数字增减、单双周分段选择、图标选择和关联行接入像素反馈。系统日期、颜色和输入控件继续使用平台实现。
- 分段选择复用现有网格对齐的选择背景；减少动态效果时关闭其动画。课表手势与滚动动画保持原实现，没有新增排课或手势算法。

课程模型和存储文件的前后哈希一致。仍需在设备上验证：切周边界、回到本周、拖选跨节次、冲突课程显示、课程编辑保存，以及明暗模式与大字体布局。

## 17. 截图反馈：方形容器与工具栏背景

截图中的圆角并非像素背景自身绘制，而是 Form 的原生 inset-grouped 容器继续裁切方形背景。只给行增加描边不能消除这一层裁切。`AppForm` 和 `appGroupedListStyle()` 在像素模式下使用 grouped List 及水平内容边距；系统皮肤保持原容器样式。显式圆角卡片的填充、边框、裁切和背景通过皮肤适配函数改为矩形，包括日历、倒数日、首页组件及编辑器中的相关表面。钟面图案与有语义的圆形图标没有全局替换。

工具栏现在由 `AppToolbarItemGroup` 绘制整组公共背景。`AppMenu` 的触发按钮不再自行绘制像素面板，只负责打开菜单与单元格按压反馈，因此三个点不会叠出第二层底框。iOS 26 的系统共享背景在像素工具栏分支隐藏。Timer 已有公共外框，使用 `pixelToolbarScope(cellWidth:)` 传递单元格语义，保留原有四个按钮的槽宽与加号展开逻辑，不再绘制第二个公共外框。

本次静态检查覆盖 133 个相关 Swift 文件，无新增解析错误；1,303 个原有按钮动作仍保留，数据页面另外出现的六个新动作单独记录。四个核心适配文件在两份目录一致，四份课程模型/存储文件哈希未变。可重复检查脚本与结果：[脚本](../.local-research/pixel-parity/validate-surfaces.cjs)、[结果](../.local-research/pixel-parity/surface-validation.json)。这些是源码检查，尚未通过 Swift 编译与设备截图验证。重点复查设置分组首尾、日历倒数日卡片、首页四工具共用背景、Timer 三点无叠底及 `This Week` 明暗配色。

## 18. Focus 返回与放弃编辑确认

课程详情的 Focus 原先通过 `linkedTimerScreen` 全屏打开裸 `TimerRootView`，缺少关闭入口，同时继承主页面的 `appChrome`。平板侧边栏按钮会修改被全屏盖住的主页面，因此看起来没有反应。

新增 [LinkedTimerPresentation.swift](../ios/TodoReminders/Features/Timer/LinkedTimerPresentation.swift)：向 TimerRootView 提供关闭动作，关闭时只清除来源的展示绑定，不停止或重置共享 TimerStore。弹出的计时器使用独立临时导航路径，不读写主 Timer 页的持久化路径；其 appChrome 设为 nil，不注册主页面的深度、返回和隐藏状态。模态内隐藏主页面侧栏按钮，提供顶部关闭与键盘 Escape；设置、同步与换肤由当前模态处理。课程、提醒事项、日历和倒数日共用该入口。

编辑确认参考安卓 `UserListContent.kt` 的 `DiscardChangesNavigation`：居中的 “Are you sure…” 问句，下方一个红色 “Discard Changes” 动作，点击外部保留草稿。iOS 原有公共 `discardChangesPopover` 已统一改为这个结构，删除 Keep Editing、旧标题和垃圾桶行；普通模式用灰色胶囊按钮，像素模式用方形按压面板。课程编辑和调课的脏状态判断、保存及放弃动作保持原样，其他使用公共入口的编辑器同步采用此结构。

静态检查结果：[Focus](../.local-research/focus-navigation/validation.json)、[编辑确认](../.local-research/discard-confirmation/validation.json)。尚未编译或运行。设备复查应覆盖：课程详情 → Focus → 关闭 → 课程详情；退出后展开平板侧栏；Focus 内设置/换肤、间隔计时详情和再次打开；有改动时点返回出现问句，点外部保留草稿，点 Discard Changes 退出；无改动时直接返回。
