# iOS 桌面小组件基础与分工

状态：共用基础已接入开发源。用户已明确授权只派发第 1–2 项（单个倒数日、倒数日列表），两项布局已完成并经过本机源码检查，仍待 Xcode 编译与真机验证；**第 3–6 项不得启动，需等待新的明确授权。** Android 不在此次范围内。

## 统一外观

- 普通主屏幕 `.fullColor`：保留现有卡片渐变、配色和封面。配色由 `HomeCardPalette` 输出，不在扩展重复计算。
- 主屏幕选择清透或色调后：读取 `widgetRenderingMode`，由 WidgetKit 替换背景、渲染原生 Liquid Glass 或系统色调。
- 背景只由 `DesktopWidgetSurface.containerBackground(for: .widget)` 管理。功能视图不得再加铺满组件的不透明底、截图壁纸、自绘玻璃、`.glassEffect` 或禁止背景移除。
- 内容使用 `@Environment(\.desktopWidgetInk)` 的 primary / secondary / dim / track。清透和色调下使用系统适配的内容分组；不要在功能视图硬编码一套黑白颜色。
- 组件支持 `.systemSmall`、`.systemMedium`、`.systemLarge`。遵循系统内容边距和圆角，不直接照搬应用内网格尺寸。
- 不制作单张组件的“原色 / Liquid Glass”开关。此次需求明确跟随**主屏幕清透外观**。

## 数据与行为合同

源代码位于 `ios/`，暂不把整个开发目录覆盖到 ITD。ITD 目前有独立的未提交改动；后续集成需合并工程、App Group 权限和现有信息文件，不能覆盖。

| 层 | 位置 | 职责 |
| --- | --- | --- |
| Foundation 合同 | `DesktopWidgetShared/` | 稳定组件 ID、原子快照读写、路径验证、URL 路由、刷新日期 |
| 应用导出 | `TodoReminders/DesktopWidgets/` | 监听数据变更、使用现有计算规则、缩小并共享封面、请求重载 |
| 原有计算规则 | `TodoReminders/Views/Home/HomeWidget{Countdown,Agenda,Course}.swift` | 同一份倒数日短语、筛选排序、重复日程、课程合并和当前状态 |
| 扩展公共层 | `TodoDesktopWidgets/Foundation/` | AppIntent 时间线、状态兜底、原色和清透适配、字号与行数约定 |
| 功能目录 | `TodoDesktopWidgets/Features/<Name>/` | 每个 agent 只制作自己负责的布局和局部视图 |

各功能都从 `DesktopWidgetEntry.card` 和 `entry.state` 取数：

- `card.id` 沿用 `w:countdown:<id>`、`w:countdowns`、`w:agenda`、`w:course`、`w:timer:<id>`、`w:interval:<id>`。导入项目保留完整 ID，不拆掉来源前缀。
- `state.date` 为该状态的计算时刻；`title/subtitle/value/unit/progress/start/end/remainingSeconds/rows` 都由应用导出。
- 倒数日的 `state.dateText`、`state.isRepeating` 以及行上的 `dateText/isPinned/isRepeating` 为可选字段；日期文字直接沿用 `CountdownFormat.rowDate`，保留项目时区与时间开关。旧快照缺少时直接省略这些辅助内容，不重新推断。
- 计时器的 `progress` 是剩余比例（与应用内环形方向一致）；间歇计时的 `progress` 是总体已完成比例，`phaseProgress` 是当前阶段已完成比例。`currentRowIndex` 指向当前阶段，行上提供秒数、轮次和阶段总数，不要从显示字符串反解析时间。
- 倒数日沿用 `CountdownWidgetText` 与 `RepeatEngine`，列表沿用 `homeUpcomingCountdowns`；导入来源、隐藏、置顶、已结束规则保持一致。
- 日程沿用 `AgendaBuilder`：仅可见日历、展开重复、排除课程、加入未完成的当日提醒；全天与跨日裁切保持一致。
- 课程沿用 `classBlocks` 和 `CourseHomeWidget.state`：相邻课程合并、教室、假期、下一上课日和课程颜色保持一致。课程行 `value/unit` 分别为起止节次。
- 普通计时由原有 `TimerStore` 导出绝对结束时间与暂停剩余时长；间歇计时在原有 `IntervalRunState` 的副本上调用 `tick` 预演，不写第二套阶段推进器。
- `timer.running`、`interval.running` 可用系统 `Text(timerInterval:countsDown:)` 显示动态秒数。不得启动 `Timer`、逐秒 `TimelineView` 或逐秒请求重载。进度显示须以绝对时间和当前阶段为依据。
- `rows` 保留必要的时间、颜色、图标。列表最多导出 24 行，日程最多 80 行；布局用 `DesktopWidgetLayout.rowLimit` 控制可见数量，不把全部行塞进小尺寸。
- 单个倒数日、计时器和间歇活动的长按“编辑小组件”已提供各自类型的内容选择，不跨类型混选。
- 选中的内容删除后显示缺失状态，**不自动换成另一项目**。缺少 App Group、快照损坏、未知版本、时区变化或超出有效期均有公共兜底。
- 点击使用已有 `entry.route`；详情、计时器预览和 `startsImmediately` 继续调用原来的页面和操作。不要从扩展另写一份计时状态。

### 更新边界

快照预演本地未来 7 天，首日提供 15 分钟粒度并加入事件、课程、重复倒数日和间歇阶段的关键边界。时间线每次最多 120 条，始终保留到期条目。密集重复或超长间歇的预演最多 512 次，到达上限时提前使该卡片过期。

应用启动、回到前台、进入后台及相关数据变化后重新导出；多次关联写入合并 500 毫秒。计时器的逐帧剩余时间变化不会触发导出。WidgetKit 只负责读取已有快照，重载请求不保证精确执行；超过有效期提示打开应用更新。真正的到点通知继续由原应用调度，不依赖组件刷新。

扩展没有脱离应用无限重算未来日程的能力。若需要更长的离线有效期，必须由基础负责人统一扩展共享计算层，禁止各 agent 私自补一套规则。

## 签名与工程

`TodoReminders` 已依赖并嵌入 `TodoDesktopWidgets.appex`；`DesktopWidgetShared` 同时属于两个 target，应用业务文件不属于扩展 target。

`WidgetSettings.xcconfig` 集中配置 `TODO_WIDGET_APP_GROUP`，默认 `group.com.todo.app.ios`。两个 target 必须使用同一开发团队，并在 Apple Developer 中拥有同一个已授权的 App Group。真机构建 / IPA 重签名必须同时保留宿主和扩展的匹配 App Group 权限；无权限时不退回应用私有目录伪装共享成功。

宿主 URL scheme 为 `todo-widget`，只接受合同中的六类路由与完整卡片 ID。

## Agent 分工与授权范围

共 6 个互不重叠的任务。本轮仅第 1–2 项已授权并完成布局，第 3–6 项保持基础展示，不派发，也不由主 agent 代为制作。

| 任务名 | 唯一写入目录 | 交付与专属验收 |
| --- | --- | --- |
| `ios_widget_countdown` | `Features/Countdown/` | 单个倒数日三种尺寸；长标题、3 位以上数字、封面、导入项目、今天、过去和重复日期 |
| `ios_widget_countdown_list` | `Features/CountdownList/` | 倒数日列表三种尺寸；置顶排序、空列表、隐藏来源、超出行数处理 |
| `ios_widget_agenda` | `Features/Agenda/` | 今日日程三种尺寸；全天 / 定时、跨日、进行中、已结束、提醒事项与空日程 |
| `ios_widget_course` | `Features/Course/` | 课程表三种尺寸；上课中、下节课、今日结束、无课、假期、教室和合并节次 |
| `ios_widget_timer` | `Features/TimerShortcut/` | 普通计时三种尺寸；未开始、运行、暂停、完成、动态秒数、长标题和预设选择 |
| `ios_widget_interval` | `Features/Interval/` | 间歇计时三种尺寸；预备 / 工作 / 休息 / 放松、等待推进、暂停、结束、多阶段与预设选择 |

### 给每个 agent 的共同指令

1. 先读本文、共享合同和自己对应的应用内 `HomeWidget*.swift`。只编辑自己负责的功能目录。
2. 保留现有 Widget 类型名、kind、Intent、Provider、Surface 和路由，只把 `*DesktopContent` 从基础展示替换成完整布局，可在本目录增加局部视图。
3. 逻辑只消费公共 `entry.state`。若合同缺字段、状态有误或需要修改公共配色 / 路由，向主 agent 报告所需变更，不自行修改公共文件。
4. 不修改工程、权限、共享合同、快照导出、Bundle 注册、其他功能目录或 Android；不提交、推送、同步 ITD、打包或发布。
5. 验证小 / 中 / 大尺寸、普通浅色 / 深色、清透浅色 / 深色、色调、超长文本、缺失选择、无数据与过期数据。真机不可用时明确写出未验证项，不把语法检查称为设备验证。
6. 最终汇报修改文件、支持的状态、实际验证结果、待基础负责人处理的问题。

主 agent 保留公共文件所有权，合并公共修改、统一审查六种布局并执行最终构建与真机检查。公共本地化也由主 agent 统一整合，避免同时修改一个字符串文件。

### 第 1–2 项交付

- 单个倒数日：完成三种尺寸，包含短语、日期、描述、进度和重复标识；主数字按长度缩小，单位可换行，大尺寸按实际高度调整字号和描述行数。另提供三个 Xcode 预览入口。
- 倒数日列表：完成三种尺寸，按实际高度和公共行数上限展示导出顺序；支持空状态、剩余数量提示，大尺寸显示日期，中大尺寸显示置顶与重复标记。
- 公共整合：直接输出应用内格式化日期和重复标记，单个背景使用同一 `resolvedArgb`，图库示例只用于预览；两项新增中文文案已统一加入扩展资源。
- 本机检查证据：`.local-research/widget-countdown/result.json`、`.local-research/widget-countdown-list/result.json`、`.local-research/widget-validation/result.json`。旧 Swift 语法解析器不支持 `#Preview`；公共检查只将宏名转为普通表达式以检查代码块结构，**没有执行宏展开或 Xcode 类型检查**。

## 验证

Windows 本机只能完成工程结构、配置和源码语法检查。Xcode 编译和系统清透效果必须在 Mac / iPhone 上继续验证；新增的 `ios-widgets.yml` 在代码之后被推送到仓库时才会执行，本轮不推送。

在 Mac 上从 `ios/` 执行：

```sh
swiftc DesktopWidgetShared/DesktopWidgetContract.swift DesktopWidgetShared/DesktopWidgetStorage.swift Tests/DesktopWidgets/main.swift -o /tmp/desktop-widget-tests
/tmp/desktop-widget-tests
xcodebuild build -project TodoReminders.xcodeproj -scheme TodoReminders -sdk iphonesimulator -configuration Debug CODE_SIGNING_ALLOWED=NO
```

共享合同测试覆盖完整导入 ID 与特殊字符的 URL 往返、恶意路由拒绝、删除选择不替换、DST 午夜、时间线条目上限及到期状态、快照原子读写、损坏 / 未知版本和封面路径限制。

原生清透实现依据：[WidgetKit Liquid Glass](https://developer.apple.com/documentation/widgetkit/optimizing-your-widget-for-accented-rendering-mode-and-liquid-glass)、[可配置小组件](https://developer.apple.com/documentation/widgetkit/making-a-configurable-widget)。本地检查证据保存在 `.local-research/widget-validation/`。
