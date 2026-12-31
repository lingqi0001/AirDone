# 安卓倒数日手账动画与计时器交接

记录日期为 2026 年 12 月 11 日。前半部分供 iOS 手账实现对照，后半部分记录同一轮安卓计时器修改。数值和函数名来自当前安卓实现，验证范围见文末。

## 一、倒数日手账

### 页面入口和分区

`CountdownListStyle` 定义 `List` 与 `Journal`，通过 `countdown_list_style` 偏好保存，默认普通列表。`rememberCountdownListStyle()` 读取选择，`CountdownListStyleMenu()` 显示切换菜单。`TodoCountdownScreen()` 在 `listStyle == Journal` 且没有像素皮肤时进入手账分支，进入手账时会退出普通列表的编辑模式。页面继续使用可滚动的单列列表，页底留出 `150.dp`，让最后一张手账纸能滚过悬浮按钮。

`TodoCountdownScreen()` 先把数据整理为 `CountdownEntry(item, imported)`，手账分支按下面的顺序渲染。

| 顺序 | 内容和规则 |
| --- | --- |
| 开场字句 | 有可见数据时展示 `CountdownJournalGreeting()`。统计接下来 31 天内的项目，包括有效的日历和提醒事项导入项目。计数使用最近一项的强调色。 |
| 接下来的便签 | 活跃置顶项目优先，沿用已整理的置顶顺序。其后是未置顶的自建项目，按目标时间从近到远排序。无目标日期的项目排在有日期的项目后面。 |
| 来自日历和提醒事项 | 未置顶的导入项目按目标时间排列。有项目时才显示分区标题。处于活跃状态的置顶导入项目在前面的置顶位置显示。 |
| 已经走过的 | 已结束的置顶项目和列表整理出的已结束自建项目。有项目时才显示分区标题。 |

`CountdownJournalSectionTitle()` 同时负责「来自日历和提醒事项」和「已经走过的」。两处使用同一套 `15.sp` 粗体、75% 墨色透明度和 `start 10 / top 22 / bottom 2 dp` 内边距，并通过本地化资源取文案。`importedCountdowns()` 在上游把符合来源筛选条件的日历事件和到期提醒事项转换成只读倒数行，已关联到自建倒数日的提醒事项由关联项展示。`rememberCountdownNow()` 每 30 秒刷新一次当前时间，列表借此重新计算到期状态和分区。

主要入口见 [CountdownJournal.kt](../todo/src/main/java/com/todo/app/CountdownJournal.kt#L49)、[CountdownScreen.kt 手账分支](../todo/src/main/java/com/todo/app/CountdownScreen.kt#L485)、[SourceFilters.kt 导入逻辑](../todo/src/main/java/com/todo/app/SourceFilters.kt#L205)。

### 一张便签如何排版

`CountdownJournalNote()` 是唯一的便签外观入口。列表行、预览飞行副本和长按浮起副本都调用它。`bare = true` 去掉列表专用的边距、旋转和来源测量，纸张、文字、照片和胶带的内部排版继续使用同一套代码。

| 元素 | 当前 Android 实现 |
| --- | --- |
| 纸张与墨色 | `CountdownJournalColors` 提供纸面背景、偏亮便签和墨色，日间和夜间各一套。纸张四角 `16 / 18 / 15 / 17 dp`，纸张阴影高度 `8.dp`。只给纸张本体做这些圆角裁切。 |
| 列表倾斜 | `index % 5` 选槽位。角度依次为 `−0.8°、0.6°、−0.4°、0.9°、−0.6°`。起始边距为 `6、24、2、18、10 dp`，结束边距为 `14、2、20、6、12 dp`。导入分区重新从索引 0 开始，历史分区用 `i + 2`。 |
| 行间距 | 基础上下间距各 `10.dp`。`journalSpaceAbove()` 用相邻目标的相差天数除以 6，限制在 `0–28.dp`。接下来分区的未置顶项目和导入分区内部使用这个间距，置顶之间、分区第一项和历史区使用基础间距。 |
| 主句和数字 | `countdownStyleData()` 按项目时区或系统时区计算本地日历日。没有后续发生时间的已结束项目可以用原到期日生成历史句子。按本地化句式插入标题与绝对天数。正文 `17.sp`，标题加粗，数字 `34.sp` 特粗并使用强调色。由 `BasicText` 按每一行实际最高字形排版，适应长标题与大数字换行。有目标日期时下方另排一行本地化完整日期，`12.5.sp`，已过去时使用对应日期句式。 |
| 无封面 | 使用正文内的 `26.dp` 圆形图标，图标字形 `15.dp`，占位按 `32 × 26 sp` 分配。置顶时，纸边顶部同时显示黄色胶带。 |
| 有封面 | `rememberCountdownCover(imagePath, maxDim = 300)` 提供小图。照片打印框宽 `92.dp`，图像裁成高 `84.dp`，白边上 `6.dp`、下 `18.dp`、左右 `6.dp`。打印框朝结束侧偏 `6.dp`、向上偏 `14.dp`，顺时针倾斜 `6°`。正文结束侧内边距增至 `104.dp`，为照片留白。 |
| 胶带 | 仅置顶项目显示。有封面的置顶项目同时有照片和胶带。胶带为 `56 × 16 dp`，顶部居中，上移 `7.dp`，逆时针倾斜 `3°`，颜色 `#FFD678`，日间透明度 55%，夜间 30%。它在照片之后绘制。 |

便签外框先记录 `sourceModifier`，再旋转纸面组合。外框包含贴件的伸出区域，外层列表边距扣除相应空间，避免凭空叠加一段间距。有封面时预留顶部 `24.dp` 和结束侧 `14.dp`，无封面且置顶时预留顶部 `10.dp`。预留依据实际加载出来的封面位图，封面缺失或加载失败时走无图排版。动画副本使用相同的预留规则。

见 [便签布局和飞行副本](../todo/src/main/java/com/todo/app/CountdownJournal.kt#L119)、[预览样式数据](../todo/src/main/java/com/todo/app/CountdownPreviewStyles.kt#L193)、[封面缓存和解码](../todo/src/main/java/com/todo/app/CountdownDetail.kt#L195)。

### 点开和收回的完整流程

1. `JournalRow()` 通过 `onGloballyPositioned` 记录根视图中的便签外框，并用 `fluidZoomSource()` 按项目 ID 注册。点击时把 `id → 槽位索引` 写入 `JournalZoomSource.slots`，再走自建或导入项目对应的打开回调。普通列表、手账行、首页小组件可以通向同一个详情页，详情根据来源选择不同的飞行副本。`CountdownDetailScreen()` 离开组合时清理手账槽位记录。
2. `GlasmioFluidZoomState.open()` 保留来源矩形，`currentFrame()` 计算动画进度、移动中的 `outerRect`、圆角以及拖动比例。`GlasmioFluidZoomHost()` 在飞行期间隐藏原便签，用动画层接管显示，并用随进度变化的外壳轮廓裁切这一层。稳定打开后解除移动外壳的裁切。列表布局和固定导航由后层继续持有。
3. `JournalFlyingSnapshot()` 以来源宽度重排同一张 `CountdownJournalNote(bare = true)`，将它的左上角对准 `outerRect` 左上角。缩放是 `max(1, outerRect.width / sourceWidth)`，X、Y 一致。便签的列表倾角按 `tilt × (1 − smoothstep(0, 0.42, p))` 回正，收回时反向恢复倾角。照片和胶带各自的内部小角度保持在便签内部。
4. `CoverDetailScreen()` 另外绘制页面氛围光和竖版预览卡。预览卡沿纵向从来源外框底边滑到正常位置，点击打开时卡本身以固定尺寸移动，下拉时跟随拖动比例。其显示透明度按 `smoothstep(0.08, 0.56, p)` 增长。手账来源的氛围背景再乘一个 `smoothstep(0.06, 0.40, p)`，收回末段尽早露出轮廓之外的纸面背景。预览样式分页另由 `CountdownPreviewStyle`、`CountdownPreviewStyleStore` 和 `CoverStylePages` 负责。
5. `LocalCoverTitleReveal` 把预览标题的可见程度传给飞行副本。默认封面页用卡片透明度乘上标题落在外壳里的比例，比例分子为可见外壳底边减去标题顶边。标题尚未测得位置或切到其余封面样式时，用卡片透明度作为近似。`handoverSnapshotAlpha()` 根据这个值决定整张便签何时淡出。
6. 返回按钮、系统预测返回及向下拖动达到阈值都可触发 `close()`。它从当前屏幕矩形和已显示的进度开始，优先收向仍在视口内的来源。未达阈值的拖动或取消预测返回会恢复预览。常规收回到 `p = 0` 后清除活动 ID，原列表便签随即接回显示。如果来源已移除或不可见，走独立的缩小淡出，手账飞行副本保持隐藏。

`p` 是有效进度，列表端为 0，预览端为 1。`smoothstep(a, b, x)` 先把 `(x − a) / (b − a)` 限制在 0 到 1，再算 `t²(3 − 2t)`。手账飞行副本的透明度如下，常规收回按同一函数反向推进。

```text
alphaNote = 1 − max(smoothstep(0.10, 0.90, titleReveal),
                    smoothstep(0.30, 0.85, p))
```

**文字、胶带和照片是同一个飞行图层。** 主句、数字、日期、圆形图标、纸张、照片和胶带一起移动、缩放、恢复倾斜和淡入淡出。手机上看到的文字交接来自便签句子和预览标题两层的重叠变化。展开稳定后由预览自己的标题、数值和封面样式接管。拍立得装饰跟着便签淡出，大预览图由预览卡独立绘制。收回时，拍立得与黄色胶带随着便签副本重新出现，并和文字一起回到列表落点。

本轮修复前，无图置顶便签的来源边界从纸张顶边开始，胶带伸出的上半截落在动画裁切范围外。原便签恢复显示时才补出上半截。有图版原来的顶部和结束侧预留也偏小。当前实现把无图胶带、倾斜照片纳入列表来源和飞行副本共同使用的外框。文字交接由早期固定淡出改为上面的预览标题可见度逻辑。

动画默认值为进入弹簧阻尼 `0.88`、刚度 `160`，退出弹簧阻尼 `1.0`、刚度 `195`。`MainActivity` 对倒数日宿主给出来源圆角 `0.dp`、移动中的附加圆角 `18.dp`。默认向下拖动距离阈值 `140.dp`，速度阈值约 `900.dp/s`，拖动映射范围 `240.dp`。iOS 可以使用原生弹簧，验收以视觉行为和手势连续性为准。

见 [JournalRow](../todo/src/main/java/com/todo/app/CountdownScreen.kt#L388)、[JournalFlyingSnapshot](../todo/src/main/java/com/todo/app/CountdownJournal.kt#L343)、[CountdownDetailScreen](../todo/src/main/java/com/todo/app/CountdownDetail.kt#L475)、[预览标题可见度](../todo/src/main/java/com/todo/app/CountdownDetail.kt#L687)、[透明度交接](../todo/src/main/java/com/todo/app/CountdownDetail.kt#L1224)、[GlasmioFluidZoomTransition.kt](../glasmio-ui/src/main/java/io/github/neoruaa/glasmio/ui/GlasmioFluidZoomTransition.kt)。

### 长按时谁会浮起来

长按走独立的上下文菜单状态。`JournalRow.showMenu` 使用测得的原便签外框生成 `UserListMenuData`，其 `content` 再绘制一次 `CountdownJournalNote(bare = true)`。`MainActivity` 在页面上方显示 `UserListContextOverlay()`。菜单层的副本从原外框位置浮起，整体基本放大到 `1.06×`，窄屏按空间限制最大倍率。副本纸张保持正立，照片和胶带继续保留各自的小角度。底层原便签留在原处，被菜单遮罩压暗。开场字句、分区标题和邻近便签留在背景层。

浮起的是一整张便签副本，包含纸面、主句、数字、日期、无图图标或照片，以及置顶时的胶带。外层菜单预览容器仍有一个 `16.dp` 圆角裁切，因此紧贴预览角落的阴影等像素受该轮廓约束。便签内部保留前述贴件留白。浮起层上方有点击遮罩，点副本会关闭菜单。浮起层和详情缩放分别管理透明度、手势和生命周期。

菜单有独立的透明度和缩放，从 `0.88×` 到 `1×`，优先放在便签下方，空间不足时放到上方，再限制在屏幕安全范围内。遮罩暗度日间约 25%，夜间约 55%。浮起弹簧阻尼 `0.8`、刚度 `385.5`，收回阻尼 `0.85`、刚度 `280`。点空白、副本或按返回会关闭。选操作时先完成收回，再执行置顶、编辑、删除或隐藏，以及菜单中提供的加入提醒事项主界面操作。自建与导入项目沿用各自的回调。

见 [UserListContextOverlay.kt](../todo/src/main/java/com/todo/app/UserListContextOverlay.kt#L34) 和 [MainActivity 菜单层](../todo/src/main/java/com/todo/app/MainActivity.kt#L4776)。

### 给 iOS 实现的落地顺序

1. 在 `CountdownRootView` 增加列表与手账的选择，复用现有倒数数据、导入和置顶规则。先做便签组件、同样式的两个分区标题和稳定的项目 ID。已存在的预览分页继续由 `CountdownPreviewPager` 管理。
2. 让便签自身输出可测量的完整外框。纸面有自己的圆角，拍立得和胶带位于纸面裁切之外、完整便签外框之内。用完整外框记录点击和长按的来源。以同一组件渲染普通行、飞行副本和浮起副本，统一照片加载结果、字号和留白。
3. 在预览的呈现状态保留 `itemID`、来源矩形、槽位倾角和必要的封面状态。预览拥有飞行图层时隐藏原便签，收回到底再交换可见性。若 iOS 采用自定义交互呈现，手势取消应从当前帧连续回弹，并继续维护来源隐藏状态。
4. 让预览标题的实际可见度驱动交接。标题进入裁切窗口时，便签句子才逐渐让位。点击返回和手势返回共用反向交接。使用通用无来源退场处理删除、过滤和滚出视口的情况。
5. 长按保持独立的上下文预览。浮起的视图引用完整便签，菜单独立出现。验收时同时观察胶带、照片、文字、纸面和背后的原行，特别留意顶部圆角及短暂重叠。

现有 iOS 入口见 [CountdownRootView.swift](../ios/TodoReminders/Features/Countdown/CountdownRootView.swift)、[CountdownRowViews.swift](../ios/TodoReminders/Features/Countdown/CountdownRowViews.swift)、[CountdownDetailView.swift](../ios/TodoReminders/Features/Countdown/CountdownDetailView.swift) 和 [CountdownPreviewPager.swift](../ios/TodoReminders/Features/Countdown/CountdownPreviewPager.swift)。

## 二、计时器本轮修改

### 调整经过

1. 将展开移到竖屏标题行，移除页面顶部的三点与搜索。皮肤和加号曾放在三段模式条右侧，加号出现时模式条同步收窄。横屏从这一步起保留右上角的两组布局。
2. 真机进入计时器闪退后，修复固定标题的玻璃背景采样递归。
3. 按确认的布局，将皮肤和加号移到标题行的展开按钮左边，模式条恢复原先满宽。随后修正倒计时的加号来源，让实际显示的计时模式驱动可用动作。正计时保持只有皮肤按钮。
4. 把标题内的皮肤和加号接到原导航工具栏，恢复原加号的字形、分组规则、玻璃交互与按钮增删动画。

### 最终布局与路由

| 场景 | 布局与交互 |
| --- | --- |
| 手机竖屏 | 左侧显示「计时器」标题或活跃快捷计时器名称，右侧依次是皮肤、按模式出现的加号、独立的展开按钮。皮肤和加号共用一个工具栏玻璃胶囊。标题下一行恢复原来的整行三段模式控件，模式控件宽度与加号的出现和收回解耦。 |
| 横屏 | 沿用导航层右上角的工具栏位置。第一组是皮肤与加号，第二组是独立展开。横屏与竖屏共享皮肤和加号的组定义。 |
| 宽屏或带侧边栏 | 保留宽屏模式轨道 `TimerModeRail()`，三种模式纵向排列。有效宽达到 `600.dp`，或有侧栏且剩余宽度达到 `820.dp` 时进入轨道布局。原轨道宽 `184.dp`。侧边栏需要导航工具栏时继续保留顶部空间。 |
| 全屏 | 保留原有的全屏与退出入口。计时器内容进入全屏，普通标题、模式导航和与之同组的皮肤、加号随之隐藏。系统栏由 `TimerFullscreenSystemBars()` 管理。 |

页面顶部的三点和搜索入口已移除，相应的计时器三点菜单状态、锚点和弹层也已清理。加号规则仍为正计时隐藏，倒计时显示并打开新建快捷计时器，间歇计时未运行时显示并打开新建间歇计时器。`timerAppearanceActions()` 接收当前显示的 `TimerMode` 和运行中的间歇状态。`MainActivity.openTimerAdd` 显式接收触发时的模式，分别设置快捷计时器草稿或打开间歇编辑器。此前真机进入倒计时仍缺加号，代码以外层选中页和路由状态推导是否传入回调。现以正在显示的模式决定需要哪些操作，详情只接收创建回调。

`TodoTimerScreen()` 负责标题与模式行排版。窄竖屏 `topBarHeight` 为 `12.dp`，横屏、全屏或预留侧栏导航时为 `72.dp`。这些值在状态栏安全区之上另行计算。`AboutPageShell()` 用它排标题和列表，`LocalTimerContentTop` 将计算出的内容起点交给 `TimerStage()`，使表盘、关联项目和运行中的间歇页沿用对应的顶部空间。横向模式条使用原来的 `TimerModeSwitch()`，普通皮肤高 `36.dp`、像素模式高 `40.dp`，下方还有 `8.dp` 间距。

见 [计时器页面](../todo/src/main/java/com/todo/app/TimerScreen.kt#L873)、[模式控件](../todo/src/main/java/com/todo/app/TimerScreen.kt#L1103)、[内容舞台](../todo/src/main/java/com/todo/app/TimerScreen.kt#L1174)、[横屏导航分组](../todo/src/main/java/com/todo/app/MainActivity.kt#L3105)、[皮肤选择弹层](../todo/src/main/java/com/todo/app/TimerFaces.kt#L595)。

### 恢复原加号与玻璃增删动画

早期把皮肤和加号从导航工具栏移到页面内时，先用过通用玻璃容器包裹独立点击区域，后换成普通图标按钮组。页面内显式使用 `20.dp` 的加号，走普通 SF 符号的字体权重和尺寸拟合，造成加号显得偏细、偏小。条件移除这个按钮时，原实现只增删子组件，工具栏自身的增删动效没有参与。最终版本恢复 `GlasmioHeaderAction` 的 `SfIcon("plus", null)`，与移动前的导航工具栏走同一条符号渲染路径。

`timerAppearanceActions()` 在横竖屏生成同一个合并玻璃组。`timer-actions` 是组 ID，皮肤和加号使用稳定的 `timer-skin`、`timer-add` 动作 ID。加号以 `plus` 作为视觉 ID，在倒计时和未运行的间歇计时之间保留同一外观，点击回调与辅助功能标签按当前模式更新。竖屏的 `GlasmioInlineHeaderGroup()` 把这个分组交给共用的 `HeaderGroup()`，横屏仍由导航本身调用 `HeaderGroup()`。

`HeaderGroup()` 在绘制前提供 `LocalSfToolbarSymbols`，`SfIcon()` 据此使用原工具栏默认的 `24.dp` 槽位、以 `17.sp` 为基准的符号字号和 Medium 字重。原工具栏按钮最小 `44.dp`，横向内边距 `10.dp`，组内槽位间距 `8.dp`。胶囊和加号按原工具栏这套尺寸呈现。`GlasmioToolbarActionHost()` 接管合并玻璃材质、触摸高光和按压形变。

在正计时与倒计时之间切换，分组的动作列表变化触发现有 `HeaderGroupPresentation`。其签名由动作 ID 和视觉 ID 组成，动画同时推进组宽、按钮位置、旧字形和新字形的可见度，带原工具栏的弹簧、缩放和支持时的模糊过渡。移除时保留退出字形到过渡结束；关闭系统动画时按系统时长比例直接到目标态。计时器页面的内容切换继续走自己的预览淡入和位移，三个模式的选择条保持原尺寸。

见 [timerAppearanceActions](../todo/src/main/java/com/todo/app/TimerScreen.kt#L1069)、[GlasmioInlineHeaderGroup 和共用 HeaderGroup](../glasmio-scaffold/src/main/java/io/github/neoruaa/glasmio/scaffold/GlasmioNavigationScaffold.kt#L843)、[HeaderGroupPresentation](../glasmio-scaffold/src/main/java/io/github/neoruaa/glasmio/scaffold/GlasmioNavigationScaffold.kt#L624)、[SF 符号规则](../glasmio-icons/src/main/java/io/github/neoruaa/glasmio/icons/SfSymbol.kt#L120)、[玻璃工具栏宿主](../glasmio-glass/src/main/java/io/github/neoruaa/glasmio/glass/IosToolbarActionGroup.kt#L415)。

### 闪退与背景采样修复

首次把展开按钮放进固定标题行后，真机进入计时器会退出。设备日志指向 `RenderThread` 的 `SIGSEGV`，`RenderNode::prepareTreeImpl` 与 `SkiaDisplayList::prepareListAndChildren` 反复调用，系统报告疑似栈溢出。固定标题原来继承外层背景，该背景有机会录入固定标题自身。标题里的玻璃按钮重放这个背景时形成渲染递归。

`AboutPageShell()` 现在把固定标题与固定控件一起绑定到单独的 `pageBackdrop`。这个采样源由旁边的 `GlasmioPageBody()` 记录，固定标题和固定控件绘制在它的外面。内联玻璃工具栏也使用这个安全的采样范围。最终签名包已保留数据覆盖安装到手机，安装后核对了 APK 哈希，并实际打开了计时器页面。

见 [固定标题的采样范围](../todo/src/main/java/com/todo/app/AboutPageShell.kt#L253) 和 [GlasmioPageBody 的独立采样层](../glasmio-scaffold/src/main/java/io/github/neoruaa/glasmio/scaffold/GlasmioNavigationScaffold.kt#L557)。

## 三、验证记录与后续对照

- 安卓应用正式版构建通过，最新版已覆盖安装。真机记录显示倒计时加号与皮肤同组，模式条满宽。接回原工具栏渲染后的新版截图记录了间歇计时的标题行和原工具栏加号。两份都是静态截图。真机系统限制 ADB 自动点击，最新版本的正计时与倒计时切换、按住玻璃时的形变和横屏过渡没有做逐帧录像验收。证据见 [倒计时标题行](../.local-research/timer-add-final-header.png)、[新版原工具栏截图](../.local-research/timer-native-add-header.png)。
- `CountdownFluidZoomTest.pinnedJournalNoteWithoutPhoto_keepsTapeVisibleWhileOpeningAndClosing()` 在 Android 17 模拟器上抓取打开初段和收回末段的图像，核对两个方向都画出足够高度的黄色胶带，测试通过。单独构建该用例以避开完整测试套件已有的编译错误。另一个普通列表旧手势用例在模拟器超时。照片边角与长按浮起内容本轮按代码核对，暂无对应逐帧截图。证据见 [自动化用例](../todo/src/androidTest/java/com/todo/app/CountdownFluidZoomTest.kt#L47)、[胶带用例运行日志](../.local-research/journal-zoom-pinned-test.log)。
- iOS 对照时建议优先验证无图置顶、有图置顶和有图未置顶三个组合。每个组合分别检查打开初段、标题交接中段、收回最后一帧和长按浮起。另查长标题换行、来源不可见时的退场，以及下拉中途放手恢复。计时器对照时先在正计时、倒计时之间往返，观察工具栏胶囊宽度与加号的过渡，三个模式应始终占据原宽度。
