# Timetable 页面：Android 与 iOS 布局、交互及像素风差异

核查日期：2026-12-06。范围：课程表主页面、周切换、星期/日期栏、节次栏、课程网格、课程块及其操作、下方课程列表、像素风模式。

第 1–14 节保留对齐前的源码核查快照。安卓后续实现进度见第 15 节。

## 1. 对照版本与结论边界

本次逐段核查当前工作区代码，未修改应用实现，未运行 APK/IPA，也未做同设备尺寸截图叠图。下面的尺寸是源码中的 Android dp / SwiftUI pt，不能直接称为物理像素差。字体实际高度、系统菜单最终尺寸、滚动帧率和真机遮挡仍需实机验证。

工作区有两份 iOS 实现，而且并不一致：

| 标识 | 位置 | 本文用途 |
|---|---|---|
| A：Android | `Glasmio/todo/src/main/java/com/todo/app/CourseScreens.kt` | 安卓当前实现 |
| I：iOS 打包工程 | `ITD/TodoReminders/Features/Courses/CourseHomeView.swift` | 主要视觉和交互参照，已有用户提到的吸顶、三面板、Week 菜单 |
| S：iOS 开发源 | `Glasmio/ios/TodoReminders/Features/Courses/CourseHomeView.swift` | 额外检查同步情况，不能当作与 I 完全相同的版本 |

`Glasmio/ios/README.md` 和 `ITD/README.md` 约定 `Glasmio/ios` 为唯一开发源，再同步到 ITD；当前课表页存在反向分叉：部分新版行为只在 ITD 中。后续对齐前应先明确保留 ITD 的这些改动，避免用较旧的开发源覆盖掉。

本文“安卓缺少”默认指相对 I 的当前实现；“建议”属于后续对齐要求，不代表已实现。

## 2. 差异总表

| 项目 | Android 当前 | iOS 打包工程当前 | 判断 |
|---|---|---|---|
| Mon / Tue 等星期栏吸顶 | 随整个网格向上滚走 | 根据列表和网格位置偏移，停在导航栏下方 | 安卓缺少 |
| 顶部、左侧、课程区三个矩形 | 一块整体底板 | 三块独立底板，中间有 4pt 间隔 | 安卓缺少 |
| 左上角空白 | 整体底板中的空白格 | 页面底色，星期底板从课程列起点开始 | 结构不同 |
| 点击 Week 标题选周 | 标题仅显示，无点击动作 | 弹出全部教学周菜单 | 安卓缺少 |
| 周菜单日期范围和选中标记 | 无菜单 | 每周名称、日期范围、当前周选中态 | 安卓缺少 |
| 左右翻周 | 按钮和横向分页均有 | 按钮和横向分页均有 | 已有，尺寸/动画不同 |
| 返回本周 | 英文 `Today`，无底板的强调色文字 | `This Week`，中性胶囊/像素立体按钮 | 文案和样式不同 |
| 节次之间横线 | 课程区每 54dp 一条 0.5dp 横线 | 没有对应横线 | 安卓多出 |
| 按星期分列的竖线 | 没有 | 没有 | 不属于缺失 |
| 普通星期文字颜色 | 次要文字色 | 主文字色 | 安卓更弱 |
| 像素风今日底块 | 无，只有红字和星期加粗 | 额外有切角强调色底块 | 安卓缺少 |
| 像素风课表面板 | 单块平面切角底板 | 三块 raised 立体像素面板 | 结构和质感都不同 |
| 像素风新建选区 | 半透明平面切角块 | 半透明切角块加强调色描边 | 安卓缺少描边 |
| 课程块长按 | 直接打开调整上课页 | 先出详情/停课/调课/补课菜单 | 交互层级不同 |
| 课程列表图标 | 固定 `book.fill` | 使用课程自选图标或学科匹配图标 | 安卓未呈现课程图标差异 |

## 3. 固定顶部 Mon / Tue：实际固定的是哪一层

### 3.1 iOS 打包工程

星期/日期栏使用 `TimetableHeaderPin` 与 `PinnedTimetableHeader`，不是把整个 Week 控制区固定住。

1. 在列表顶部安全区放一个零高度标记，记录导航栏下方的 `listTop`。
2. 记录周分页网格的全局顶部 `gridTop`。
3. 星期栏偏移量为 `min(max(listTop - gridTop, 0), max(limit, 0))`。
4. `limit = 54 × (max(节次数, 1) - 1)`，所以它不会无限停留；代码意图是在网格末段随最后一行离开。
5. 星期栏 `zIndex(1)`，下方加 4pt 间隔，并用不透明页面底色承接，避免滚动课程透出来。

Week 标题、日期范围、This Week 和左右箭头仍是列表中的普通行，会向上滚走。左侧节次栏也没有独立的纵向吸顶处理。

### 3.2 Android

`CourseHomePage` 用 `LazyColumn` 放 header、整个 grid、课程列表。星期栏只是 `TimetableGrid` 内的普通 `Row`；没有 `stickyHeader`、位置计算或独立覆盖层。

结果：页面标题工具栏虽然在外层固定，Mon / Tue 仍会随网格离开可视区域，查看较后节次时失去星期参照。

### 3.3 对齐要求

- 单独固定星期/日期栏，吸附位置对齐页面工具栏下缘。
- 固定层覆盖课程块并使用不透明页面底色；左侧空白也要正确遮挡滚动内容。
- 到课程网格结束时解除固定，不要继续压在下方 Courses 列表上。
- 横向换周时，固定栏的星期、日期、今日标记与所显示的周一致。
- 不应把 Week 控制行、整个左侧节次栏一起误做成吸顶。

依据：A `CourseHomePage:567`、`TimetableGrid:738`；I `CourseHomeView:103–160`、`TimetableHeaderPin:312`、`PinnedTimetableHeader:321`、`TimetableGrid:361–384`。

## 4. 顶部 / 左侧 / 课程区域三个矩形

这里的“三个矩形”指星期日期底板、节次时间底板、课程内容底板，不是最上方工具栏。

### 4.1 结构示意

Android 当前：

```text
┌─────────────────────────────────────┐
│ 空白 │ Mon  Tue  Wed  Thu  Fri  Sat  Sun │
│      │ 日期 日期 日期 日期 日期 日期 日期 │
│  1   │ 课程区（含节次横线）            │
│ 时间 │                               │
│  2   │                               │
└─────────────────────────────────────┘
             同一块背景
```

iOS 打包工程当前：

```text
        ┌─────────────────────────────┐
        │ Mon Tue Wed Thu Fri Sat Sun │  星期/日期面板
        └─────────────────────────────┘
                    4pt 间隔
┌────┐  ┌─────────────────────────────┐
│ 1  │  │                             │
│时间│  │          课程面板            │
│ 2  │  │                             │
└────┘  └─────────────────────────────┘
 节次栏   左右面板间隔 4pt
```

示意仅表达分组关系，不按比例绘制。

### 4.2 几何参数

| 参数 | Android | iOS 打包工程 |
|---|---|---|
| 每节高度 | 54dp | 54pt |
| 节次栏宽度 | 34dp | 34pt |
| 星期栏高度 | 文字自然高度 + 上下各 6dp，未固定为 40dp | 固定 40pt |
| 节次栏到课程区 | 0 | 4pt |
| 星期栏到课程区 | 无独立面板间隔 | 4pt |
| 星期栏相对网格起点 | 先留 34dp 空白 | 左侧留 34 + 4 = 38pt |
| 课程列宽 | `(网格总宽 - 34dp) / 7` | `(网格总宽 - 38pt) / 7` |
| 整体高度 | 星期栏自然高度 + 54dp × 节次数 | 40 + 4 + 54pt × 节次数，外层计算至少按一节 |
| 普通模式底板圆角 | 整体一块 12dp | 三块底板默认 10pt，课程区另做裁切 |

因此即使两端都使用 54/34，课程列起点和列宽也不一致。同样的课程在横向位置、文字换行和边缘留白上会有差异。

Android 外层 `calendarChip` 包住整个星期栏、节次栏和课程区；I 分别给三个区域应用 `CourseTimetablePanel()`。左上角在 I 中是页面底色，并非第四块面板。

依据：A `PeriodRowHeight:518`、`PeriodLabelWidth:519`、`TimetableGrid:738–760`；I `TimetableGrid:344–350, 361–426`；I `CoursePixelStyles.swift` 的 `CourseTimetablePanel`。

## 5. 点击 Week 的菜单切换

### 5.1 iOS 打包工程已有

- Week 标题与下方日期范围一起作为 `AppMenu` 的触发区域，`contentShape(Rectangle())` 扩展标签命中形状。
- 列出 `1...weekCount`，顺序固定。
- 每项为 `Week N`，附该教学周的起止日期。
- 使用绑定 `week == w` 的 `Toggle` 呈现选中状态，点击后以 `.snappy` 动画更新周数，并联动 `TabView(selection: $week)`。
- 普通模式走系统 `SwiftUI.Menu`；像素模式走 `PixelMenuPresenter`。
- 像素菜单的 Toggle 用 `PixelCheckBox`，不能把系统菜单勾选与像素菜单复选框当成同一种绘制。

### 5.2 Android 缺失

Week 只是 `CalendarText`，没有点击处理、菜单锚点、周列表、日期副标题或选中态。现有选周渠道只有左右箭头和横向 `HorizontalPager`。

### 5.3 对齐要求

- 点击 Week/日期区域弹出所有教学周，显示周数、范围和当前选中标记。
- 选周、左右箭头、横向翻页、返回本周共享同一周状态。
- 首周/末周正确禁用箭头；长学期菜单能滚动到末周。
- 日期范围遵循学期 `weekStartDay`，周日起始时不能仍按周一算副标题。
- 安卓已接入全局像素菜单样式，可复用现有菜单基础设施，不必另做一套无主题菜单。
- 像素菜单中的双行标签、长日期、选中态和弹出位置需要实机核验；源码表达了两段 Text，不代表已完成视觉验收。

依据：A `CourseHomePage:535–541, 571–588`；I `header:186–227`、`weekRange:229`；I `AppMenu.swift:6–44`、`PixelMenuViews.swift:235–248`。

## 6. This Week 按钮、左右箭头与翻周

### 6.1 返回本周

| 细节 | Android | iOS 打包工程 |
|---|---|---|
| 显示条件 | 当前周数不等于学期计算的今日周数 | 相同逻辑 |
| 英文文案 | `Today` | `This Week` |
| 中文文案 | 回到本周 | 本周 |
| 点击目标 | 限制到合法教学周的 `todayWeek` | 同样限制到合法教学周 |
| 普通样式 | 强调色文字，左右 6dp / 上下 4dp 内边距，无背景 | 主文字色，左右 12pt，34pt 高的中性胶囊 |
| 像素样式 | 文字像素化，但仍是无面板的文字动作 | 中性 raised 像素按钮，左右 14pt，最小 88×44pt |

共同边界：初始化和返回目标会把学期外日期截到第 1 周/末周，而 `isThisWeek` 用未截断的学期周数判断。因此学期开始前/结束后，回到边界周后按钮仍可能保留。这是两端共同逻辑，不能列为安卓独有问题。

### 6.2 左右箭头

- Android 始终 34×34dp；普通模式为圆形浅底，像素模式改成矩形浅底并使用 `PixelSymbol`，没有调用 raised 像素按钮面板。
- iOS 普通模式 34×34pt；像素模式扩大为 44×44pt，并应用 `PixelButtonStyle(tone: .panel)`。
- 两端都在第 1 周禁用上一周、末周禁用下一周，但禁用颜色来自不同的主题/样式。
- Android 箭头之间显式留 8dp；iOS HStack 默认该行间距为 8pt。

### 6.3 翻页及标题

- Android：`HorizontalPager`，页间距 12dp，切换调用 `animateScrollToPage`。
- iOS：`TabView(.page)`，隐藏页码指示器，周状态更新使用 `.snappy`。
- iOS 普通 Week 标题有 `.numericText()`；像素 Week 标题显式关闭自身文本动画。
- Android Week 用普通/像素通用的 `CalendarText`，字号 22sp，没有对应的数字内容过渡。
- 两端仅切换学期 ID 时重新定位本周；当前源码没有专门订阅“午夜日期变化”来自动跳周。跨日表现需另外验证。

依据：A `RowAction:452–456`、`WeekArrow:662–670`、`CourseHomePage:535–592`；I `header:186–227`、`weekArrow:234–244`；I `CoursePixelStyles.swift` 的 `CourseWeekTitle`、`CourseWeekReturnButtonStyle`、`CourseControlButtonStyle`。

## 7. 内容区域线条与边界

### 7.1 网格内部横线

Android 在课程区内对 `1 until periods.size` 逐条绘制：

```kotlin
offset(y = PeriodRowHeight * r)
height(0.5.dp)
background(colors.secondaryContent.copy(alpha = .15f))
```

这些线只在课程内容区，不跨左侧节次栏；首行顶部和网格底部没有由这个循环补画的边线。

iOS 当前 ZStack 只放长按层、选区和课程块，没有对应的节次横线循环。对齐 I 的目标应是去掉安卓这些额外线条。

### 7.2 星期分列竖线

两端都没有显式绘制七天之间的竖向分隔线。课程列靠几何计算与课程色块定位区分。不要把“没有竖线”误记为安卓缺少 iOS 功能。

### 7.3 像素模式下的线条

- 安卓网格横线没有像素分支，仍画 0.5dp 细实线，与像素底板混在一起；这里也没有调用已有的 `PixelDottedRule`。
- iOS 没有网格内部横线；像素面板和课程块的 outline / 高光 / 阴影边缘是另一类线条，不是节次分隔线。
- 如果产品决定保留网格线，那是新增共同规范；应明确像素模式的整格线宽/虚线规则，不能称为按当前 iOS 对齐。

### 7.4 下方课程列表的分隔线

这与网格横线应分开核查：Android 普通列表使用组件分隔线，像素模式切换到 `pixelTopRule`，起点 inset 为 60dp。iOS 像素课程行使用 `listPixelRowRule(inset: 12)`。两者传入的缩进不同，实际落点还取决于行内容和 modifier 的布局范围，需截图验证。

依据：A `TimetableGrid:784–786`、`CourseHomePage:636–637`；I `TimetableGrid:395–425`；I `CoursePixelStyles.swift` 的 `CoursePixelListRow`。

## 8. 星期栏、节次栏与课程块细节

### 8.1 星期和日期

- 两端都是七列，按 `weekStartDay` 排列；显示周日起始时会把 Sun 放到第一列，不固定为 Mon 起始。
- Android 普通日期/星期用次要文字色；I 普通日期/星期用主文字色。
- 两端今天均用红色、今天的星期加粗。I 像素模式另有 `courseTodayHeader` 切角底块，填充 `px.accent.opacity(0.15)`，左右留 2pt；安卓未加同类底块。
- Android 日期固定字符串 `月/日`；iOS 使用本地化日期格式。不同语言环境中的长度、字符和换行可能不同。
- I 星期/日期采用 1pt 垂直间距、固定 40pt 栏高；安卓没有同等固定高度，像素字体行高可能进一步拉开差别。

### 8.2 左侧节次和时间

- 两端均显示节次编号及开始时间，宽 34、高 54。
- iOS 像素模式的节次编号明确使用 `PixelDigits(cell: 1.5)`；时间仍是 9pt 系统等宽数字文本。
- Android 的编号和时间均走 `CalendarText`，像素模式都会变为位图文字；并非 iOS 两项都已使用位图字体。

### 8.3 课程块

- 普通模式两端课程底色均为课程色的约 0.85 alpha；日历叠加事件为约 0.14 alpha；课程圆角均为 6。
- 每块在所属区域四周约留 1.5，内部文字再留 3；标题最多三行、教室最多两行。
- 两端均按 `luma > 0.72` 判断浅色课程，普通模式使用深色文字；这项已存在，不应再写成安卓缺少浅色适配。
- Android 普通标题显式 `lineHeight=13sp`，教室 `12sp`；iOS 未指定相同行高，VStack 内间距为 1pt，换行后总高度可能不同。
- 同一天课程重叠时两端都分 lane 并排；现有 lane 总数按整天算，某个时段不冲突的课也可能保留较窄宽度。这是共同算法特点。
- 非课程日历事件在 I 中 `allowsHitTesting(false)`；安卓仍给所有块加 `pointerInput`，但无课程 occurrence 时点击/长按动作为空。安卓是否吞掉下方长按新建手势，需要实机确认。

### 8.4 课程块长按

I 弹出四个明确动作：Course Info、Cancel Class、Move Class、Make-up Class，并把 cancel / move / makeup 模式传给后续页面；像素模式通过 `appContextMenu` 走像素菜单。

Android 长按立即调用 `onReschedule(eventId, day)` 打开调整上课页，当前调用没有传入这四项菜单选择。不能简单记作“安卓不支持停课/补课”，后续调整页已有相关功能；缺的是课程块上的快捷菜单入口和直达模式。

### 8.5 空白区域长按拖选

两端都能长按后沿节次拖选并打开新建课程，星期取按下时所在列，节次范围支持向上/向下拖动。

I 自定义 `UILongPressGestureRecognizer`，阈值 0.4 秒，允许移动 10pt，长按成立后锁住祖先滚动视图；安卓用 `detectDragGesturesAfterLongPress`，阈值随平台配置。应实测快速纵向滚动、横向换周和长按选区的竞争，而不能直接声称安卓采用相同 0.4 秒参数。

依据：A `TimetableGrid:704–834`；I `TimetableGrid:354–563`、`TimetableLongPressOverlay:570`。

## 9. 像素风模式：已具备、缺失与双端差异

### 9.1 安卓已具备，不能重复列为缺失

- 顶层已提供 `LocalCalendarPixel`、`LocalGlasmioPixelMenu`、`LocalGlasmioPixelControls` 和 `LocalGlassPixelSkin`。
- 全局主题将页面背景、面板、文字、分隔色映射到像素调色板，因此不能说安卓课表整个页面仍固定白底。
- Week、日期、节次、课程名、教室等通过 `CalendarText` 使用位图文字。
- 网格整体、课程块、选区、标签经 `calendarChip → pixelChip` 变成平面切角形状。
- 翻周箭头已使用 `PixelSymbol`，课程列表也已有像素分隔线。
- 通用玻璃表面在 `LocalGlassPixelSkin` 存在时会转到 `PixelGlassSurface`，所以不能仅因调用 `GlasmioSheetToolbarButton` 就认定工具栏按钮仍是玻璃。

### 9.2 安卓相对 iOS 的实际缺失/不一致

| 编号 | 对象 | Android 当前 | iOS 当前 | 对齐方向 |
|---|---|---|---|---|
| PX-01 | 三面板 | 一块平面切角底板 | 三块 raised 面板 | 分成三块，再补立体边缘 |
| PX-02 | Mon / Tue 固定层 | 无 | 有，不透明 track 底色 | 与普通模式共用固定逻辑 |
| PX-03 | 今日标记 | 红字、星期加粗 | 另有切角半透明底块 | 补今日底块 |
| PX-04 | This Week | 位图文字动作 | 最小 88×44 raised 按钮 | 补按钮面板、尺寸与文案 |
| PX-05 | 左右箭头 | 34×34 矩形浅底 | 44×44 raised 按钮 | 补尺寸和立体反馈 |
| PX-06 | 课程块底板 | 课程色 0.85 的平面切角块 | raised 像素面板，课程填充直接使用课程色 | 对齐材质与填充透明度 |
| PX-07 | 叠加日历事件 | 次要色 0.14 的平面块 | `px.panelShade` raised 面板 | 对齐主题色与边缘 |
| PX-08 | 拖选区域 | 强调色约 0.3 的平面切角块 | 强调色 0.25，额外强调色描边 | 补描边并统一透明度 |
| PX-09 | 网格线 | 保留 0.5dp 细实线 | 无节次横线 | 按 iOS 参照移除 |
| PX-10 | Week 选周菜单 | 无入口 | 像素弹出菜单及选中框 | 补入口及完整选周联动 |
| PX-11 | 页面标题 | 通用工具栏文本 | `menusPixelPage` 提供 PixelChromeText 标题 | 补课表像素标题呈现 |
| PX-12 | 文字色 | 课程文字按浅/深色规则取色 | 像素课程用 `color.pixelOn`，事件用 `px.inkDim` | 按调色板验证对比度 |

`pixelChip` 只画切角填充，可选左色条，不会自动带上 raised 面板的 outline、高光和阴影。把普通圆角换成方角，无法自动达到 iOS 面板效果。

### 9.3 不应直接当成缺陷的字体差异

iOS 的像素风并非所有文字都是位图：Week 主标题和节次编号明确位图化，星期/日期、课程标题、教室、日期副标题和返回本周标签仍有原生 Text。Android 课表则更广泛地使用位图 `CalendarText`。

因此“iOS 像素风所有文字都已像素化，安卓缺少”不符合当前源码。如果要逐项对齐，应先确定目标是保持 iOS 当前的混合排字，还是两端统一全位图。

依据：A `CalendarPixel.kt:120–130, 154–177`、`CourseScreens.kt:737–834`、`MainActivity.kt:1905–1925, 3241–3253`；I `CoursePixelStyles.swift`；`GlassSurface.kt:1018–1020`。

## 10. 页面工具栏和下方 Courses 列表

### 10.1 页面工具栏

- Android 主页面为外层固定工具栏，标题 Timetable，右侧设置和新增；网格内 Week 行属于下方滚动列表。页内容左右 16dp，底部预留 110dp。
- iOS 使用导航栏，右侧同样有设置和新增；作为弹出课程页时还有关闭按钮。列表使用 `appGroupedListStyle()`，边距取决于该样式和系统布局，不能把它直接等同于 Android 固定 16dp。
- I 已对工具栏 group 应用 `pixelHidesGlass()`，普通新增按钮 tint 为 primary；S 仍有新增按钮 accent tint 等旧逻辑。
- Android 标题经过 `GlasmioToolbarTitle` 的普通 Text 路径，课表没有传入像素标题；设置/新增仍调用 `SfIcon`，没有课表专用的 `PixelSymbol` 分支。按钮表面有全局像素适配，字形是否统一像素化要与表面适配分开处理。

### 10.2 下方课程列表

- 两端都有课程名称、下一次上课的日期/时间、进入详情、置顶、侧滑操作、长按菜单和拖动排序。
- I 用 `CourseIconTile(color: course.color, icon: course.displayIcon)`，支持课程自选图标/学科匹配；Android 当前列表固定显示 `book.fill`。
- I 显式在置顶课程行显示橙色 `pin.fill`；Android 课表行自定义 trailing 只放下一次时间和进入箭头。继续核查 `SwipeableListRow` 后，`pinned` 用于侧滑操作的取消置顶字形，没有给普通课程行补常驻图钉，因此安卓缺少这项行内提示。
- Android 下一次时间普通模式为主文字色，I 也已经调整为 primary，二者不应继续按 S 的 secondary 文本认定有差异。
- I 行末箭头为 tertiary，Android 课表显式使用 content，安卓更突出。
- Android 课程列表图标通过 `calendarChip` 进入像素切角样式；I 当前 `CourseIconTile` 的背景仍明确使用 `Circle()`。这是反方向差异，不能把 iOS 该图标圆底写成已像素化。

依据：A `CourseMainScreen:281–313`、`CourseHomePage:596–640`、`ListSwipeActions.kt:96–125, 485–505`；I `CourseNavigator:20–46`、`courseRow:246–296`；I `SubjectGlyphs.swift:217–229`、`CourseModels.swift:240`。

## 11. iOS 两份源码的同步差异

| 项目 | ITD 打包工程 I | Glasmio/ios 开发源 S |
|---|---|---|
| 星期栏吸顶 | 有 `TimetableHeaderPin` | 无 |
| 三块独立课表面板 | 有 `panelGap=4` | 仍是一块整体面板 |
| Week 标题菜单 | 有 `AppMenu` 和周列表 | 普通显示 VStack |
| 星期普通文本 | primary | secondary |
| 课程列表图标 | `CourseIconTile` / `displayIcon` | 固定 book 图标 |
| 下一次时间颜色 | primary | secondary |
| 普通浅色课程块深色字 | 已有 luma 判断 | 仍为普通课程白字路径 |
| 工具栏 | 额外隐藏像素模式玻璃、新增按钮 primary | 缺少这些局部调整 |

注意：像素专用 `CoursePixelStyles.swift` 两个目录都存在；不能因为 S 缺少吸顶、三面板和菜单，就说 S 完全没有课表像素模式。

建议把需要保留的 ITD 改动回收到约定的开发源，再做 Android 对齐和打包同步。本次仅记录问题，不执行源码合并。

## 12. 建议处理顺序

| 优先级 | 工作 | 完成标准 |
|---|---|---|
| P0 | 确认并统一 iOS 参照版本 | 吸顶、三面板、菜单不会在同步时丢失 |
| P1 | Android 拆分三面板及 4dp 间距 | 星期列和课程列起点一致，左上角露页面底色 |
| P1 | 星期/日期栏吸顶 | 中后段节次可见星期，网格结束后正常退出 |
| P1 | Week 菜单 | 可直选任意周，有日期范围和选中态 |
| P1 | This Week 和翻周按钮 | 文案、普通/像素外观、触控尺寸与联动一致 |
| P1 | 课程区横线 | 按当前 iOS 目标移除安卓额外细线 |
| P2 | 像素面板/选区/今日底块 | 对齐 raised 边缘、主题色、描边和层级 |
| P2 | 课程块快捷菜单 | 可直接进入详情/停课/调课/补课 |
| P2 | 课程列表图标和排字 | 显示课程图标，对齐文字色、行高、分隔线 |
| P3 | 边界及可访问性 | 学期外日期、长学期、空数据、大字体均可用 |

## 13. 实机验收清单（尚未执行）

以下为后续验收项，不代表本次已通过：

- [ ] 普通模式与像素模式分别检查浅色/深色主题，使用相同学期、课程和屏幕可用宽度。
- [ ] 从顶部滚到中间和末节，观察星期栏吸附、覆盖关系、左上角遮挡、退出位置。
- [ ] 在星期栏吸顶时横向翻周、点箭头和选 Week 菜单，检查日期/课程/今日标记同步。
- [ ] 菜单覆盖第 1 周、当前周和末周；教学周较多时能滚动、选中，关闭后页码正确。
- [ ] 周一/周日起始均检查列起点、日期范围、长按新建的星期映射。
- [ ] 在非本周点 This Week，检查返回、按钮显隐、动画、英文/中文长度和像素按钮占位。
- [ ] 检查 34 宽节次栏、4 间距、40 高星期栏、54 高节次，以及三面板圆角/切角。
- [ ] 放大截图确认课程区无多余横线/竖线，区分面板描边和网格线。
- [ ] 检查像素模式三面板、课程块、事件块、选区描边、今日底块、箭头禁用态。
- [ ] 浅色/深色课程、调课/补课标签、长课程名、两行教室、重叠课程均保持可读。
- [ ] 长按课程出现预期操作；长按空格拖选与快速横纵滚动互不误触；事件叠加块不吞手势。
- [ ] 检查课程列表图标、侧滑、长按、排序、置顶状态及分隔线位置。
- [ ] 检查无课程、最少节次、学期开始前/结束后、跨午夜、长日期和大字体。
- [ ] 检查主 Tab 入口及从日历等位置打开的课程弹页，顶部安全区和吸顶位置均正确。

## 14. 源码索引

行号以本次核查时工作区为准，后续修改可能漂移。

| 引用 | 文件与定位 |
|---|---|
| A | [Android CourseScreens.kt](../todo/src/main/java/com/todo/app/CourseScreens.kt)：`CourseMainScreen` 260；`CourseHomePage` 522；`WeekArrow` 662；`TimetableGrid` 689 |
| A-Pixel | [CalendarPixel.kt](../todo/src/main/java/com/todo/app/CalendarPixel.kt)：`pixelChip` 120；`CalendarText` 154；`calendarChip` 175 |
| A-Theme | [MainActivity.kt](../todo/src/main/java/com/todo/app/MainActivity.kt)：全局像素主题提供 1905–1925；课程主页面入口 3241–3253 |
| A-Toolbar | [IosToolbars.kt](../glasmio-ui/src/main/java/io/github/neoruaa/glasmio/ui/IosToolbars.kt)：`GlasmioToolbarTitle` 133；`GlasmioSheetTopToolbar` 354；`GlasmioSheetToolbarButton` 373 |
| A-Surface | [GlassSurface.kt](../glasmio-glass/src/main/java/io/github/neoruaa/glasmio/glass/GlassSurface.kt)：`PixelGlassSurface` 分支 1018–1020 |
| A-Swipe | [ListSwipeActions.kt](../todo/src/main/java/com/todo/app/ListSwipeActions.kt)：`SwipeableListRow` 96；`pinned` 与侧滑取消置顶字形 502 |
| I | [ITD CourseHomeView.swift](../../ITD/TodoReminders/Features/Courses/CourseHomeView.swift)：`header` 186；`TimetableHeaderPin` 312；`TimetableGrid` 334；`blockView` 506；长按层 570 |
| I-Pixel | [ITD CoursePixelStyles.swift](../../ITD/TodoReminders/Features/Courses/CoursePixelStyles.swift)：周标题、返回按钮、节次编号、面板、选区、课程底板、今日标记 |
| I-Menu | [ITD AppMenu.swift](../../ITD/TodoReminders/App/AppMenu.swift)：菜单普通/像素分支；[PixelMenuViews.swift](../../ITD/TodoReminders/Features/Pixel/PixelMenuViews.swift)：`PixelMenuToggleStyle` 235 |
| I-Chrome | [ITD MenusPixel.swift](../../ITD/TodoReminders/Features/Pixel/MenusPixel.swift)：像素页面背景和工具栏标题 |
| I-Icon | [ITD SubjectGlyphs.swift](../../ITD/TodoReminders/Views/Home/SubjectGlyphs.swift)：`CourseIconTile` 217；[CourseModels.swift](../../ITD/TodoReminders/Features/Courses/CourseModels.swift)：`displayIcon` 240 |
| S | [Glasmio/ios CourseHomeView.swift](../ios/TodoReminders/Features/Courses/CourseHomeView.swift)：与 ITD 的差异见第 11 节 |
| 开发源约定 | [Glasmio/ios README](../ios/README.md)、[ITD README](../../ITD/README.md)：“唯一开发源”一节 |

## 15. 安卓对齐实现记录（2026-12-06）

已按 ITD 的页面结构修改安卓实现，iOS 两份代码保持原状。

- 星期/日期栏固定为 40dp，下方间隔 4dp；顶部、左侧节次、课程区域拆为独立底板。课程列相对页面内容起点为 34 + 4 = 38dp。
- 星期栏在周分页内部偏移并提高绘制层级，吸附到工具栏下缘；到最后一节时随网格退出。保留原有分页和列表的手势祖先关系，无需额外覆盖一份不同步的星期栏。
- Week 标题增加选周菜单，含所有教学周、起止日期和当前选中标记，长菜单可滚动。选周、箭头、横向翻页和返回本周共同驱动原有 PagerState。
- 返回按钮统一为 `This Week / 本周`，普通模式为 34dp 高中性胶囊；像素模式最小 88×44dp，像素翻周按钮为 44×44dp。
- 去掉课程区域原来的 0.5dp 节次横线，没有新增竖线。
- 像素模式补齐三块 raised 面板、课程/事件块立体边缘、今日切角底块、选区描边、页面位图标题和工具栏位图图标。课程色块使用不透明课程色，事件块使用主题 panelShade，选区为 0.25 alpha；课程字色按 iOS 像素规则判断。
- 星期/日期、节次时间、课程名与教室采用 iOS 当前的混合排字方式：保留 Week、节次数字及工具栏像素风，正文保持原生文字便于阅读。
- 长按课程先显示详情/停课/调课/补课菜单，并直接把相应模式传给已有调整页面；普通日历事件块不再附加空点击手势。
- 课程列表补充常驻置顶图钉，降低进入箭头的颜色权重；列表和详情使用对应课程图标。
- 移植 iOS 的 30 个学科矢量图标及同序名称匹配规则。编辑页可自选图标或恢复自动匹配；可选 icon 字段参与原有课程 JSON 读写，旧数据继续自动匹配。

实现入口：

- [CourseScreens.kt](../todo/src/main/java/com/todo/app/CourseScreens.kt)：页面、网格、课程菜单和编辑状态。
- [CourseTimetableUi.kt](../todo/src/main/java/com/todo/app/CourseTimetableUi.kt)：面板、周菜单、返回按钮、星期栏和图标选择。
- [CourseSubjectIcons.kt](../todo/src/main/java/com/todo/app/CourseSubjectIcons.kt)：学科矢量图标与名称匹配。
- [CourseModels.kt](../todo/src/main/java/com/todo/app/CourseModels.kt)：可选图标字段的兼容读写。

验证范围：以源码核查、Debug 构建和课程相关单元测试为准。26 项测试覆盖既有排课逻辑、吸顶边界、周日起始/跨年日期范围、图标匹配优先级和图标数据往返。未完成第 13 节的界面视觉验收；后续按用户要求不再使用模拟器。

本节不代表所有平台细节已做到物理像素一致。系统字体渲染、系统导航栏、通用列表分隔线缩进、完整通用图标库及大字体适配仍按各端现有基础组件处理。
