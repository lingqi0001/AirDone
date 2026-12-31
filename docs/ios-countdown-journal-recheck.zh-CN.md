# iOS 倒数日手账与计时器复核

复核日期为 2026 年 12 月 11 日。审查 `ITD` 工作区基线 `b11efb6` 上的最新未提交改动，以 [安卓交接](android-countdown-journal-timer-handoff.zh-CN.md) 及 [上一轮核对](ios-countdown-journal-review.zh-CN.md) 为对照。本文的通过项属于代码核对，视觉与手势结论以 iOS 设备验收为准。本轮只写审查文档。

## 结论

**功能主体已齐，主布局已接上，当前还不能验收通过。** 有一处可从 SwiftUI API 签名确认的编译阻塞。移除该阻塞后，还需修正已知的手势坐标差和过期收回落点，再用真机确认照片、胶带、标题与玻璃控件的过渡。

| 检查面 | 本轮结论 |
| --- | --- |
| 功能 | 已接入手账切换和持久化、两个分区、点击详情、手账来源返回、长按菜单、系统取消回弹、封面异步升级以及无障碍焦点流程。无障碍 Escape 的写法目前阻塞编译。 |
| 布局 | 手账从问候语、活跃便签，到导入区、历史区的顺序正确。纸面与贴件外框已分层，胶带和照片有伸出预留。来源布局尺寸、滚动视口已分开记录。收回时仍可能用到已经过期的矩形，长按预览边角需真机检查。 |
| 动画 | 文字、画面、胶带、拍立得仍由同一个便签副本整体开合。默认封面根据预览标题实际可见度交接，取消手势有恢复分支。卡面左侧存在一段可从代码算出的手势空区，收回交接尚无这一版的连续帧证据。 |
| 计时器 | 竖屏标题行、横屏两组、正计时无加号、倒计时有加号和模式条满宽均已接入。横屏交给原生工具栏处理动作增删，竖屏仍使用自定义插拔过渡。空闲间歇的展开在 iOS 中仍被禁用。 |

## P0　Escape 回调的返回类型导致编译阻塞

`CountdownJournalZoomOverlay` 给 SwiftUI `View` 调用 `.accessibilityAction(.escape)`，闭包体先调用 `controller.close()`，随后 `return true`。这个 SwiftUI 重载的闭包类型是 `() -> Void`。当前调用应只执行关闭，删除 `return true` 后再跑 Xcode 编译。本次是在 Windows 上对照 API 签名确认类型冲突，没有实际运行 Xcode。见 [冲突代码](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L689)、[仓库中已有的 Escape 调用](../../ITD/TodoReminders/Features/Pixel/PixelMenuViews.swift#L88) 和 [Apple 官方签名](https://developer.apple.com/documentation/swiftui/view/accessibilityaction%28_%3A_%3A%29?changes=_7)。

## 手账逐项复核

### 本轮已补上的功能

- **来源与视口。** `JournalSourceRecord` 同时保留来源矩形和 `GeometryProxy.size` 给出的布局尺寸。`journalList` 上报扣除安全区后的滚动视口，控制器用相交范围判定可见。飞行便签重排使用记录的原始布局宽度。见 [列表视口](../../ITD/TodoReminders/Features/Countdown/CountdownRootView.swift#L378)、[来源记录](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L226)、[飞行宽度](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L291)。
- **拖动恢复。** 现在有 `@GestureState` 和应用场景状态变化的收尾路径。系统打断且拖动模式仍活动时可恢复预览。向下收回改用实际拖动速度与距离，使用交接里的 `900 pt/s` 和 `140 pt` 阈值。见 [取消及退后台](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L743)、[实测速度判定](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L1028)。
- **无障碍。** 打开预览后隐藏底层 `NavigationStack` 的无障碍节点，遮罩、氛围层和飞行副本也从无障碍树隐藏。预览请求将焦点送到返回按钮，收回后按项目 ID 请求恢复来源焦点。Escape 的类型问题见上一节。见 [底层隔离及回焦](../../ITD/TodoReminders/Features/Countdown/CountdownRootView.swift#L108)、[覆盖层焦点](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L698)。
- **飞行副本和封面。** 点击时保存项目、日期和 `300` 像素封面，飞行副本按冻结数据绘制。`1400` 像素封面通过 `loadImage` 在后台解码，详情可以先用小图。列表仍允许在缓存未命中时同步读取小图，所以带大量封面的长列表仍值得验证滚动性能。这轮主要关闭了打开详情时大图同步解码的问题。见 [点击保存来源](../../ITD/TodoReminders/Features/Countdown/CountdownRootView.swift#L414)、[冻结便签](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L385)、[后台加载](../../ITD/TodoReminders/Features/Countdown/CountdownStore.swift#L744)。

### P1　左边缘退出和分页使用不同坐标，留下手势空区

外层预览在宿主视图的本地 `x < 24` 时处理向右边缘返回，卡片内部的分页同时在**它自己的本地** `x < 24` 时放弃向右分页。稳定打开时，卡面宽度为宿主宽度减 `32 pt`，居中后卡面的左边比宿主左边多 `16 pt`。因此分页约在宿主 `x < 40` 处放弃，而边缘返回只管宿主 `x < 24`。在手机稳定打开的布局下，从屏幕左侧约 `24–40 pt` 开始向右拖动，两个判断会同时拒绝。应将两个判定统一到同一宿主坐标，或者让已判定胜出的边缘返回主动占用手势。验收时在 `20 pt`、`30 pt` 和卡片中间各试一次。见 [外层边缘判定](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L998)、[卡片尺寸与位置](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L799)、[分页滤掉左边缘](../../ITD/TodoReminders/Features/Countdown/CountdownPreviewPager.swift#L170)。

### P1　真实来源已经离开视口时仍可能回到旧位置

`close()` 判断实时来源不可见后，如果行的记录依然存在，而且打开时的旧矩形还和当前视口相交，就把这次退场当作正常回落。`currentTargetSourceRecord()` 此时也会选旧矩形。实际行已经挪到视口外、但仍保留在懒加载列表中时，就会走出“飞回旧位置，结束后那里没有对应便签”的路径。可区分“本帧尚未拿到实时测量”和“已经拿到实时测量且确认不可见”，后一种直接使用无来源退场。测试到点改分区、旋转后位置移动，以及过滤后来源消失。见 [目标矩形回退](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L263)、[关闭时的回退条件](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L462)。

### P2　落点和长按的贴合仍有两个几何细节

- 飞行副本用原始 `layoutSize.width` 重排，这是正确的方向。但 `snapshotScale` 仍拿 `outerRect.width` 除以原始宽度，`outerRect` 的来源位置来自转换后的轴对齐矩形。若该矩形已经包含倾斜造成的外扩，`p = 0` 时副本仍会稍微放大，并会再施加一次正确的槽位倾角。建议用未旋转坐标的中心或原点定义 `p = 0` 的单位变换，让最后一帧精确贴回来源。当前只能确认两类尺寸仍有混用，尚无真机最后一帧的对比。见 [来源尺寸转换](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L226)、[飞行缩放](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L827)。
- 长按仍复用纸面、文字、胶带与拍立得的完整便签。更新来源 `frame` 的回调却把 `noteWidth` 写成 `newFrame.width`，而布局尺寸变化的回调写的是 `newSize.width`。两路状态会让原生预览宽度依赖最近到达的回调，应始终采用布局宽度。长按还保留 `16 pt` 圆角预览轮廓，需要实机确认贴件角落和投影回收阶段。见 [长按宽度与轮廓](../../ITD/TodoReminders/Features/Countdown/CountdownRootView.swift#L1574)。

### 文字、胶带和图片的动画结论

默认封面用预览标题的可见比例交接，非默认预览样式按预览卡透明度近似，和安卓基准一致。飞行层使用冻结的便签数据，纸张、句子、数字、日期、胶带与拍立得共用位移、缩放、倾斜和透明度。大封面在详情层独立升级。**从代码可以确认贴件属于同一份开合与长按副本，边缘每一帧是否有裁切、标题是否出现短暂闪空需要实机画面。** 见 [标题交接与贴件透明度](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L809)、[飞行层](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L874)。

## 计时器复核

- **规则和主布局正确。** 竖屏按标题、皮肤和加号胶囊、独立展开的顺序呈现。三段模式条仍单独占一行。横屏用两组 `AppToolbarItemGroup`，皮肤与加号在第一组，展开在第二组；支持的系统上由 `ToolbarSpacer` 分隔。正计时无加号，倒计时有加号，空闲间歇相关按钮保持原有规则。顶部三点和搜索已移除。正常皮肤竖屏加号走 `plus`、`17 pt`、Medium。见 [横屏工具栏](../../ITD/TodoReminders/Features/Timer/TimerRootView.swift#L118)、[竖屏标题](../../ITD/TodoReminders/Features/Timer/TimerRootView.swift#L393)、[模式与加号规则](../../ITD/TodoReminders/Features/Timer/TimerRootView.swift#L194)。
- **横屏改回了原生工具栏。** 上次的 `reservePlusSlot`、380 ms 延时和以单个导航项包整个按钮条的做法已移除。普通皮肤 `AppToolbarItemGroup` 落到 SwiftUI `ToolbarItemGroup`。横屏按正确实现路径接入，实际形变及两组边界仍要看设备。见 [ToolbarItemGroup 包装](../../ITD/TodoReminders/App/AppToolbar.swift#L23)。
- **竖屏插拔动画仍和最终要求有差距。** `TimerInlineActionBar` 用 `if addEnabled` 插拔按钮，自设 `.scale + .opacity` 与 `.spring` 推动宽度，液态玻璃负责外壳和按压反馈。用户指定要复用玻璃控件自带的增删过渡，当前竖屏仍由页面决定这段动画。减少动态效果已接入。应确认竖屏现有的共享玻璃过渡接口，或在产品上明确接受平台特定的回退。见 [竖屏动作的手写动画](../../ITD/TodoReminders/Features/Timer/TimerRootView.swift#L462)、[胶囊材质](../../ITD/TodoReminders/Features/Timer/TimerRootView.swift#L519)。
- **空闲间歇的全屏差异仍在。** iOS 横竖屏都禁用空闲间歇的展开。当前 Android 的计时器页展开入口没有该禁用条件。保留与否需要按 iOS 产品约定判断。见 [iOS 禁用条件](../../ITD/TodoReminders/Features/Timer/TimerRootView.swift#L143)、[安卓展开入口](../todo/src/main/java/com/todo/app/TimerScreen.kt#L1004)。

## 验收和出包前的顺序

1. 先去掉 Escape 回调中的布尔返回，用 Xcode 构建 `ITD` 的应用 target，确认最新工作区和待出包源码一致。`Glasmio/ios` 依旧没有这批手账实现，`ITD` 有三个新增 Swift 文件未跟踪。
2. 在 iPhone 确认无图置顶、有图置顶、有图未置顶各一次点击打开、点击收回、下拉收回和长按，重点看胶带上半截、照片斜角、文字换层、最后一帧与原行位置。再测滚动边缘、来源不可见退场、切后台打断拖动、横竖屏及 VoiceOver 焦点恢复。
3. 在竖屏和横屏分别快速往返正计时与倒计时，核对加号与皮肤同组、展开独立、模式条宽度固定，观察加号退出时是否立即跳空，以及液态玻璃触摸形变。补一次减少动态效果开启的检查。

当前已执行 `git diff --check`，通过。工作区没有发现本轮 iOS 手账的 Xcode 构建结果、专用测试或真机帧序列，本机也没有 Swift 或 Xcode。本文给出静态判定和验收清单。
