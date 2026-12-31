# iOS 手账移植核对与待补项

核对日期为 2026 年 12 月 11 日。对照 [安卓实现交接](android-countdown-journal-timer-handoff.zh-CN.md)，审查 Windows 工作区中的 `ITD`，基线是 `b11efb6`，包含尚未提交的 Swift 与语言资源改动。也核对了同一批提交范围内修改的 iOS 计时器页面。本次交付为代码审查，未修改 iOS 实现。

## 目前已经接上的部分

- 手账入口和偏好保存已经接入 `CountdownRootView`。普通皮肤可切换列表与手账，像素皮肤沿用普通列表。已经有问候语、活跃项目、「来自日历和提醒事项」及「已经走过的」。两个分区标题复用 `CountdownJournalSectionTitle`。活跃置顶、未置顶导入、历史项目、按日期间距和末尾留空均有实现。见 [根视图及分区](../../ITD/TodoReminders/Features/Countdown/CountdownRootView.swift#L330)。
- `CountdownJournalNote` 同时负责列表、开合动画和长按预览。它有纸面、正文、突出的大数字、日期、无图圆形图标、拍立得和置顶胶带。有封面预留顶部 24 pt、尾侧 14 pt，无图置顶预留顶部 10 pt。就代码而言，**文字、纸面、胶带和拍立得在同一个飞行副本内，一起做位移、缩放、倾角恢复和淡入淡出**。大预览的照片由预览层独立绘制。见 [便签组件](../../ITD/TodoReminders/Features/Countdown/CountdownJournalView.swift#L178)、[飞行图层](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L773)。
- 默认封面页已经有实际标题矩形的回报通道。`CountdownDetailCard` 报告标题在卡内的位置，`overlayBody` 用标题可见度驱动便签淡出，并在收回时反向交接。约束、进度曲线、背景提前淡出及无来源退场都已写入。见 [标题测量](../../ITD/TodoReminders/Features/Countdown/CountdownDetailView.swift#L317)、[标题交接曲线](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L717)。
- 长按已有 SwiftUI 原生 `.contextMenu`，传入的是同一张 `CountdownJournalNote`，预览内容包含胶带和照片。这里采用 iOS 原生提升方式，Android 的具体放大倍率和遮罩曲线不构成缺项。实际外轮廓是否完整需要设备画面确认。见 [原生长按预览](../../ITD/TodoReminders/Features/Countdown/CountdownRootView.swift#L1565)。

## 倒数日优先补的部分

### P1　手势被系统取消时，预览没有确定的恢复路径

`dismissGesture()` 只在 `.onEnded` 判断是否收回、是否调用 `cancelGestureToOpen()`。已经下拉后，`updateGesture()` 会停止 `CADisplayLink`、设 `isDragging` 和 `liveGestureActive`，后续依赖手势结尾来收尾。当前手账手势没有对系统取消单独清理 `activeDragMode` 或清空实时偏移。如果手势取消时没有进入 `.onEnded`，预览可能停在缩小、偏移的中间帧，来源便签继续隐藏。分页自己的手势已经用 `@GestureState` 重置处理取消，可以复用该做法。

建议增加手势取消收尾，只有仍处于实时拖动且退出还未提交时才调用回弹，避免与完成退出竞争。实测进入控制中心、来电式中断或切后台，再回到页面时的行为。见 [手账拖动状态](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L459)、[退出手势](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L888)、[分页取消处理](../../ITD/TodoReminders/Features/Countdown/CountdownPreviewPager.swift#L177)。

### P1　收回落点仍需把可见范围和未旋转尺寸校准

`JournalNoteRowView` 保存 `geo.frame(in: .named("countdownJournalHost"))`，同时取得本地 `geo.size.width`。长按预览使用本地宽度，飞行副本却用转换后的 `sourceRect.width` 重排，并另外应用便签倾角。当前来源只保存一个矩形，没有独立携带未旋转的布局尺寸、纸面原点和贴件完整边界。要验证单靠转换后的矩形能否准确复原原便签。在列表滚到一半、接近导航堆叠边缘时尤其重要。

控制器当前以整个 `hostSize` 判断相交，未接收实际滚动视口或被导航栏遮住的范围。一个仍在 `LazyVStack` 中挂载、已经滑到导航区域下方的来源仍可能被判为可见。建议分别保留完整便签布局矩形、真实可视裁切范围和旋转信息。收回只有真实来源仍可见时才交换回原行。验收覆盖照片与胶带的边缘、最后一帧的位置和便签宽度。这是代码能定位的几何风险，当前没有逐帧证据证明已经发生裁切。见 [来源测量](../../ITD/TodoReminders/Features/Countdown/CountdownRootView.swift#L1549)、[来源矩形和可见判定](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L216)、[收回选点](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L420)、[飞行宽度与旋转](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L734)。

### P1　自定义预览层缺少无障碍模态隔离

手账预览叠在 `NavigationStack` 上，`.allowsHitTesting(controller.isActive)` 管的是覆盖层的普通触控。根视图当前没有在预览打开时隐藏底层导航与便签的无障碍节点，也没有将焦点送到预览标题或返回按钮，关闭时也没有恢复到来源便签。覆盖层有一个标注为返回的按钮，但没有独立的无障碍 Escape 回调。

建议以预览状态隔离底层节点，提供 Escape 关闭，并建立焦点进入与返回流程。用 VoiceOver 验证打开后只在预览中导航，收回后能找到原便签。见 [预览层挂载](../../ITD/TodoReminders/Features/Countdown/CountdownRootView.swift#L79)、[覆盖层触控](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L629)、[返回按钮](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L832)。

### P2　冷缓存封面仍同步进入动画渲染路径

`CountdownCoverStore.image` 缓存未命中时同步打开 ImageIO 数据并生成缩略图。列表行查询 `300` 像素封面来定边距，便签组件再读取同一档；打开详情时 `overlayBody` 首先在渲染路径取 `1400` 像素封面，失败才退回 `300`。安卓的手账先使用可用的小图并异步解码大图。iOS 这里的高分辨率冷解码会增加打开首帧的工作量，有图卡片刚进入时尤其需要测帧率。

此外，飞行副本每帧从 `currentItem` 渲染，项目数据和照片可以在当前呈现期间变化，而来源矩形来自此前测量。建议点击时冻结飞行用的便签数据与缩略图，预览优先用现有小图且在后台升级大图，关闭时明确以哪份贴件状态落地。验收包含冷缓存大图、封面被替换或缺失、详情期间项目到期。见 [同步缩略图缓存](../../ITD/TodoReminders/Features/Countdown/CountdownStore.swift#L731)、[来源封面状态](../../ITD/TodoReminders/Features/Countdown/CountdownRootView.swift#L1541)、[预览读取大图](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L687)。

### P2　缺少几个会影响动画验收的边界覆盖

- **可见文字的交接范围。** 默认封面已有标题矩形，其他预览样式明确用卡片透明度近似，这是 Android 也有的行为。iOS 仍需实测长标题换两行、先保存非默认样式后重新打开、切页后立即收回，避免交接时两层文字同时难以读取。当前单份 `titleRectInCard` 在切换活动项目时清零，若快速重开且标题几何相同，要确认报告通道会再次送出测量。见 [活动项目和样式恢复](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L650)、[样式选面](../../ITD/TodoReminders/Features/Countdown/CountdownPreviewPager.swift#L223)。
- **贴件与原生长按预览。** `.contextMenuPreview` 指定 16 pt 圆角，长按副本宽度采用 `noteWidth`，未测得时用 320 pt。共同组件已含两种贴件，代码不能证明系统提升、投影和回收各帧均保留它们。要补无图置顶、有图置顶、有图未置顶和靠边行的长按录像，观察胶带上半截、拍立得的上角与尾侧、原单元格正反切换和菜单关闭。见 [长按形状和预览](../../ITD/TodoReminders/Features/Countdown/CountdownRootView.swift#L1569)。
- **拖动阈值与分页协调。** `dismissVelocityThreshold = 900` 有声明，实际 `onEnded` 用预测额外位移 `280 / −90` 判定。计时不能直接等价为速度。自定义左边缘后退与预览分页自己的水平手势也在同一区域生效。需要明确左边缘只有返回取得所有权，卡面正常横扫只切页，并同时核对慢-长、快-短与松手取消。见 [拖动常量](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L164)、[完成判定](../../ITD/TodoReminders/Features/Countdown/CountdownJournalZoom.swift#L917)、[预览分页拖动](../../ITD/TodoReminders/Features/Countdown/CountdownPreviewPager.swift#L157)。

## 同批 iOS 计时器改动

已有竖屏标题行、横屏右上角两组布局，皮肤与加号在第一组，展开单独在第二组，模式条保持整行。三点与搜索从计时器页移除。正计时不显示加号，倒计时显示新建快捷计时器，间歇未运行时显示新建间歇计时器。正常皮肤的加号为系统 SF Symbol `plus`，`17 pt`、Medium。`glassOrPixel()` 在液态玻璃配置下提供交互玻璃。见 [加号规则](../../ITD/TodoReminders/Features/Timer/TimerRootView.swift#L189)、[竖屏标题行](../../ITD/TodoReminders/Features/Timer/TimerRootView.swift#L411)、[加号与玻璃胶囊](../../ITD/TodoReminders/Features/Timer/TimerRootView.swift#L635)、[原生交互材质](../../ITD/TodoReminders/Support/ReminderGlass.swift#L175)。

1. **按钮的增删过渡仍由页面手写。** iOS 26 工具栏显式隐藏导航栏共享背景，`TimerTrailingGlassBar` 再用 `showPlus`、`reservePlusSlot`、手写弹簧、裁切和 380 ms 延时维护另一套过渡。原生玻璃负责材质与按压，槽位的显隐、保宽和收缩仍依赖这组定时状态。上一轮确定的要求是沿用已有工具栏的增删动画。应确认可以复用哪条 iOS 工具栏过渡路径，并实测快速正计时 → 倒计时 → 正计时的中断恢复。老系统的回退也采用自定义弹簧，未读取同类减少动态效果设置。见 [横屏工具栏项](../../ITD/TodoReminders/Features/Timer/TimerRootView.swift#L271)、[原生材质外的手动状态](../../ITD/TodoReminders/Features/Timer/TimerRootView.swift#L572)、[旧系统回退](../../ITD/TodoReminders/Features/Timer/TimerRootView.swift#L507)。
2. **空闲间歇的展开入口与 Android 行为有差异。** iOS 显式传入 `fullscreenDisabled: store.mode == .interval && !store.interval.active`，所见 Android 当前标题行的展开按钮直接调用 `onEnterFullscreen`。这可能是 iOS 原先就有的限制，本轮已延续到竖屏，应由产品决定是否保持平台差异。见 [iOS 禁用条件](../../ITD/TodoReminders/Features/Timer/TimerRootView.swift#L423)、[Android 展开入口](../todo/src/main/java/com/todo/app/TimerScreen.kt#L1004)。
3. **没有可核对的画面与手势验收。** 代码可确认加号走 Medium 字重，没有依据认定实际画面偏瘦或间隙偏大。补竖屏与横屏、分别在有无加号时的静态对照和一次实际切换录像；同时确认展开不跟着移动，模式条保持宽度，皮肤按压有玻璃反馈。

## 交付和验收状态

- `ITD` 工作区的 `CountdownJournalView.swift`、`CountdownJournalZoom.swift`、`CountdownPreviewPager.swift` 仍是未跟踪文件，另外有已修改的代码和语言资源。审查时 `Glasmio/ios` 还没有对应的手账文件和入口。项目使用 Xcode 文件系统同步组，没发现需要手动新增单个文件引用的证据。交付构建前要确认这批文件都进入同一份 iOS 改动来源，并明确由哪个工作区出包。见 [Xcode 文件系统同步组](../../ITD/TodoReminders.xcodeproj/project.pbxproj#L39)。
- 已核对待改动的 Swift 与资源没有 `git diff --check` 错误，11 个语言的 `.stringsdict` 都可以作为 XML 解析，各有 3 个手账复数键。当前 Windows 环境无 Swift/Xcode，未核对 Xcode 编译、Foundation 运行时复数和真机帧序列。仓库 `Tests` 目录也未发现手账专用用例。
- 建议下一份验收至少记录三种便签组合的打开初帧、文字交接、收回末帧和长按浮起；另补一次手势取消、一次来源滚出视口，以及一组计时器快速往返切换。以上验证通过后，再判断动画是否达到 Android 交接文档的效果。
