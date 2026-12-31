# 倒计时 / 正计时 关联事件：完整方案

> 范围：Timer（倒计时）和 Stopwatch（正计时）两个模式增加"关联"入口，第一期做日历**事件**，数据模型同时支持**提醒事项**，第二期只需接上选择器即可。Interval 和倒数日不在本期。

## 1. 现状（代码里已有的）

| 位置 | 现状 | 对本方案的意义 |
|---|---|---|
| `TimerScreen.kt` `TimerHostState` | 倒计时、正计时、间歇计时的运行状态都挂在这里，切 tab / 切模式不丢 | 关联信息也放这里，跟运行状态同生命周期 |
| `TimerScreen.kt` `TimerStage(header = …)` | 有 `header` 槽位，`StandardTimerContent` 目前没用 | 关联入口直接放进 `header`，宽屏双栏布局里会自动出现在按钮上方 |
| `IntervalModels.kt` `StopwatchState` | 只有 `running / elapsedMs`，没有开始时间、分段 | 需要补"本次会话开始时间"和分段记录 |
| `CalendarEventRow.kt` 长按菜单 `customMenuItems` | 目前只有"打开链接" | 加"开始计时"入口 |
| `CalendarEvent` | 有 `id`、`repeatRule`、`externalUid`；订阅日历刷新时按 `externalUid` 保留原 `id` | 关联用 `eventId` 即可稳定；重复事件还要记哪一次 |
| `MainActivity.kt` `timerHost = remember { … }` | 计时状态不持久化，进程被杀就没了 | 记录时长后这会丢数据，第 7 节处理 |
| `BackupModels.kt` / `CloudSyncMerge.kt` | 已备份日历、事件、倒数日 | 新的计时记录要一起进备份和同步 |

## 2. 用户能做什么

1. **在计时页关联**：倒计时 / 正计时页面表盘上方有一个胶囊按钮"＋ 关联事件"，点开选择事件，计时结束后用时记到这个事件上。
2. **从事件发起**：日历里长按事件 →「开始计时」→ 选「倒计时」或「正计时」，直接跳到计时页并已关联好。
3. **回看用时**：事件行显示"⏱ 45 分钟"；事件详情里有"计时记录"一节，能看每次记录、总用时、计划时长 vs 实际用时，能删除单条记录。

## 3. 计时页入口（关联胶囊）

放在 `StandardTimerContent` 传给 `TimerStage` 的 `header` 里，表盘上方居中，玻璃胶囊样式，像素皮肤下用 `PixelText` 版本。

**三种状态**

| 状态 | 显示 | 点击 |
|---|---|---|
| 未关联 | `＋ 关联事件`（次要色） | 打开选择器 |
| 已关联 | 日历色圆点 · 事件标题 · `14:00–15:00` · ✕ | 打开菜单：查看事件 / 更换 / 取消关联 |
| 事件已删除 | 灰色圆点 · 原标题 · "已删除" | 只能取消关联；已有记录保留 |

- 标题单行截断，胶囊最大宽度 = 按钮行宽度（`236.dp * timerUiScale()`）。
- 正计时运行中且超过事件结束时间：胶囊右侧加一个小字 `+12 分`，不自动停止。
- 倒计时和正计时**各有各的关联**（`host.countdownLink` / `host.stopwatchLink`），切模式时胶囊跟着换；跟两边计时互不影响的现有逻辑一致。
- 全屏模式（`LocalTimerFullscreen`）下隐藏胶囊，只保留标题小字，避免干扰。

## 4. 选择器（底部 Sheet）

用现有 `IosSheets` 的半高 sheet。

```
┌ 关联到 ──────────────── 完成 ┐
│ [ 事件 | 提醒事项 ]  (第二期) │
│ 🔍 搜索                        │
│ 正在进行                       │
│   ● 写周报      14:00–15:00   │
│ 今天稍后                       │
│   ● 健身        18:30–19:30   │
│ 今天早些时候                   │
│   ● 站会        09:30–09:45   │
│ 全天                           │
│   ● 出差                       │
│ ─ 不关联 ─                     │
└───────────────────────────────┘
```

- 数据：只取**今天**的事件实例（重复事件展开为当天那一次），按"正在进行 → 稍后 → 稍早 → 全天"分组；搜索时放开到前后 7 天。
- 隐藏的日历（`isVisible = false`）不出现。
- 订阅日历（只读）**可以**关联：关联记录单独存，不写回事件本身。
- 当前已关联项打勾；选中即关闭 sheet。

## 5. 关联后的默认行为

### 倒计时
- 只在 **Setup** 阶段关联时预填表盘：
  - 事件正在进行 → `事件结束时间 − 现在`（向上取整到分钟）
  - 事件还没开始 → 事件时长
  - 全天事件 / 超出表盘上限 → 不改表盘
- 预填后表盘有一次轻微动画 + 一次 `CLOCK_TICK` 触感，让用户知道被改了；用户随后可照常拨动。
- 运行中 / 暂停中更换关联：不改剩余时间，只改记到哪里（见下面"分段"）。

### 正计时
- 不预填，开始即计。
- 运行中更换关联：在切换那一刻把前面的时长结算给旧事件，之后的算新事件。

## 6. 什么时候算"一次记录"

| 模式 | 触发 | 记录多少 |
|---|---|---|
| 倒计时 | 到点（`Done`） | `configuredSeconds` |
| 倒计时 | 中途取消 | 实际走过的 `configured − remaining`，**少于 1 分钟不记** |
| 正计时 | 点"重置" | `elapsedMs`，少于 1 分钟不记 |
| 两者 | 运行中更换 / 取消关联 | 已走过部分结算给旧关联 |

记录后底部弹一个轻提示：`已记录 25 分钟到「写周报」  撤销`，5 秒内可撤销。未关联时什么都不记，行为跟现在完全一样。

## 7. 数据模型

```kotlin
internal enum class TimerLinkKind { Event, Reminder }

/** 计时关联的目标。标题和颜色存快照，事件被删后仍能显示。 */
internal data class TimerLink(
    val kind: TimerLinkKind,
    val targetId: String,          // CalendarEvent.id 或 ListReminder.id
    val occurrenceStartAt: Long?,  // 重复事件的那一次；普通事件 = startAt
    val containerId: String,       // calendarId 或 listId
    val titleSnapshot: String,
    val colorArgb: Int,
)

/** 一次计时记录。 */
internal data class TimeLogEntry(
    val id: String = newContentId(),
    val link: TimerLink,
    val mode: TimerMode,           // Countdown / Stopwatch
    val startedAt: Long,           // 本次第一次开始的时刻
    val endedAt: Long,
    val activeMs: Long,            // 不含暂停
    val createdAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,   // 软删除，方便同步合并
)
```

**`TimerHostState` 新增**
```kotlin
var countdownLink by mutableStateOf<TimerLink?>(null)
var stopwatchLink by mutableStateOf<TimerLink?>(null)
var countdownSessionStartedAt = 0L
var stopwatchSessionStartedAt = 0L
```
`StopwatchState` 补 `sessionStartedAt`，并提供 `splitAt(now): Long` 返回到现在为止的时长并清零基准，用于运行中更换关联。

**存储 `TimeLogStore`**（新文件 `TimeLogStore.kt`，写法照 `CountdownStore`）
- `SharedPreferences("todo_time_logs")`，JSON 数组，统一在 `TodoPersistenceLock` 下读写。
- 查询：`totalFor(kind, targetId, occurrenceStartAt?)`、`entriesFor(...)`。
- 加进 `BackupModels`（新增 `timeLogs` 字段 + `hasTimeLogs` 兼容旧备份），`CloudSyncMerge` 按 `id` 合并，`deletedAt` 较新者胜。

**防进程被杀丢记录**
运行中的关联和会话开始时间写到 `todo_timer_active`（每次开始 / 暂停 / 更换时写一次，不是每帧）。冷启动时如果发现有未结束的会话：
- 倒计时：已过 `endAtMs` → 直接按完整时长记录；未过 → 恢复为暂停态。
- 正计时：恢复为暂停态，时长算到被杀前最后一次写入的时刻。

## 8. 日历侧

- **事件行** `CalendarEventRow`：有记录时在时间下方加一行 `⏱ 45 分钟`（次要色、小号）。重复事件只算当次。
- **事件长按菜单** `customMenuItems`：加「开始计时」级联子菜单 →「倒计时」「正计时」。点后：
  1. `timerModeKey = mode.key`，切到计时 tab；
  2. 若该模式空闲：设置关联并按第 5 节预填；
  3. 若该模式正在跑别的关联：弹确认"结束当前计时并改为「xx」？"，确认后先结算旧的。
- **事件详情** `NewEventContent`（编辑态）：底部新增"计时记录"分组：总计、计划 vs 实际（`实际 / 计划` 百分比）、记录列表（时间段 + 时长 + 模式图标），左滑删除。只读订阅事件也显示。
- 事件被删除：记录保留，进"最近删除"随事件一起恢复；彻底删除事件时一并删除其记录。

## 9. 提醒事项（第二期，模型已就绪）

- 选择器打开"提醒事项"分段：今天到期 + 已标旗 + 搜索。
- `ReminderDetailsContent` 显示总用时；长按提醒菜单同样加「开始计时」。
- 可选开关："倒计时结束时将提醒标为完成"（默认关）。

## 10. 改动清单

| 文件 | 改动 |
|---|---|
| `TimeLogStore.kt`（新） | `TimerLink`、`TimeLogEntry`、存取、查询 |
| `IntervalModels.kt` | `StopwatchState` 加会话开始时间、`splitAt` |
| `TimerScreen.kt` | `TimerHostState` 加关联字段；`StandardTimerContent` 传 `header`；在 Done / 取消 / 重置处结算记录 |
| `TimerLinkChip.kt`（新） | 胶囊 + 像素版本 |
| `TimerLinkPickerSheet.kt`（新） | 选择器 |
| `CalendarEventRow.kt` | 用时小字、「开始计时」菜单 |
| `NewEventContent.kt` | 计时记录分组 |
| `MainActivity.kt` | 把事件列表传给计时页；处理"从事件开始计时"跳转；冷启动恢复 |
| `BackupModels.kt` / `BackupCodec.kt` / `CloudSyncMerge.kt` | 备份与同步 |
| `RecentlyDeletedStore.kt` | 删事件时带上记录 |

## 11. 分期

1. **P1 核心**：模型 + 存储 + 计时页胶囊 + 选择器 + 结算 + 撤销提示。
2. **P2 日历侧**：事件行用时、长按「开始计时」、详情页记录。
3. **P3 稳健性**：进程恢复、备份、同步、最近删除。
4. **P4 提醒事项**：选择器第二分段、提醒详情、完成联动。

## 12. 测试

- 单元：结算规则（<1 分钟不记、取消按实际、Done 按完整）、运行中更换关联的分段、重复事件按次统计、同步合并（软删除胜出）、旧备份解码。
- 界面（`androidTest`）：从事件菜单跳转后模式和胶囊正确；倒计时预填（进行中 / 未开始 / 全天）；切模式胶囊各自独立；像素皮肤与全屏下的显示。

## 13. 待你拍板

1. 中途取消倒计时是否记录实际时长（本方案：记，≥1 分钟）。
2. 最短记录阈值 1 分钟是否合适。
3. 正计时超出事件结束是否需要提醒（本方案：只显示 `+N 分`，不响铃）。
