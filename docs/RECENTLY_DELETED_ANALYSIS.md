# Recently Deleted（最近删除）全套功能与 UI 复刻分析文档

> 本文档基于 7 张参考截图与当前工程源码（`Glasmio/todo` 及 `glasmio-*` UI 库）整理，涵盖全部界面拆解、交互状态机、现有组件复用映射、数据持久化方案以及全 App 删除入口统一收口设计。

---

## 1. 目标与核心原则

1. **1:1 复刻全部界面与交互**：完整还原参考图 1–7 中的所有页面、弹窗、菜单与 Sheet，全面适配**深色模式（Dark）与浅色模式（Light）**。
2. **最大化复用现有 UI 库与业务组件**：优先使用 `glasmio-ui`、`glasmio-glass`、`glasmio-scaffold`、`glasmio-icons` 及 `todo` 模块已实现的组件（如 `GlasmioNavigationScaffold`、`GlasmioAlertDialog`、`GlasmioMenu`、`GlasmioBottomSheet`、`ListSelectionPage`、`GlasmioBottomSearchBar` 等）。
3. **点击圆点触发 Recover 弹窗**：在 `Recently Deleted` 普通浏览模式下，点击提醒事项左侧圆点（或行内容）**不标记完成**，而是弹出 **Recover 确认 Alert**（图 3），确认后将提醒事项恢复至**默认列表**。
4. **全 App 删除统一进入 Recently Deleted**：App 内任意位置删除 Reminder（单条左滑/菜单删除、多选批量删除、清除已完成等）均先移入 `Recently Deleted` 保留 **30 天**，超时自动永久清理；仅在 `Recently Deleted` 页面内执行 `Delete` / `Delete All` 时才真正永久删除。

---

## 2. 全套界面拆解（对应 7 张参考图）

### 2.1 首页 `My Lists` 底部入口（图 7）

- **位置**：首页 `My Lists`（我的列表）卡片底部（`MainActivity.kt` 中 `UserListsGroupedCard` 区域）。
- **视觉结构**：
  - 顶部分隔线与上方列表项对齐。
  - 左侧图标：圆形浅灰背景（浅色 `#E5E5EA` / 深色 `#2C2C2E`）+ 居中灰色垃圾桶图标（`trash`）。
  - 中间标题：`Recently Deleted`（中文：`最近删除`）。
  - 右侧指示：当前最近删除条目总数（如 `2`）+ 右箭头 `>`。
- **交互**：
  - 点击跳转至路由 `"recently-deleted"`。
  - **编辑列表模式（`isEditingLists`）**：`Recently Deleted` 为系统内置虚拟列表，不可编辑、不可重排、不可删改、不可固定（Pin）。
  - **可见性（已确认）**：**空数据时隐藏入口**，即仅当 `recentlyDeleted.isNotEmpty()` 时在 `My Lists` 底部展示 `Recently Deleted` 行；当数量为 0 时隐藏。

---

### 2.2 `Recently Deleted` 主界面 — 浅色 & 深色模式（图 6、图 3 背景）

- **顶部导航栏（复用 `GlasmioNavigationScaffold`）**：
  - 左侧：圆形玻璃返回按钮 `<`。
  - 右侧：合并玻璃胶囊按钮组（`GlasmioToolbarActionStyle.Merged`），包含 `...`（More）与 `🔍`（Search）。
- **页面头部**：
  - 大标题：`Recently Deleted`（石板灰蓝色调，约 `#5C6B77` / `#6C7883`，支持深浅色自适应）。
  - 副标题（2 行说明文案，次级灰）：
    > `Reminders are available here for 30 days. After that time, reminders will be permanently deleted.`
    > （中文：`提醒事项在此保留 30 天。之后将被永久删除。`）
- **列表区域**：
  - 每行展示提醒事项标题（如 `Show test`、`Sub1`）及必要的日期/备注摘要（若有）。
  - 左侧为空心圆点（22dp–24dp 描边圆），点击有按压态反馈（如图 6 中 `Show test` 左侧圆点呈浅灰填充态）。
  - **无左滑/右滑操作（已确认）**：`Recently Deleted` 页面中的提醒事项行**不支持**滑动出现 Info / 删除图标等快捷操作。
- **搜索交互**：
  - 点击右上角 `🔍` 激活底部搜索栏（复用 `GlasmioBottomSearchBar`），实时过滤当前 `Recently Deleted` 中的提醒事项。

---

### 2.3 点击圆点 / 行触发 Recover 确认弹窗（图 3）

- **触发方式**：在普通浏览模式下，点击任意提醒事项左侧圆点（或点击该行）。
- **弹窗实现（复用 `GlasmioAlertDialog`）**：
  - **Title**：`Recently Deleted Reminder`（中文：`最近删除的提醒事项`）
  - **Message**：`To edit a recently deleted reminder, you'll need to recover it. Recovering this reminder will move it to the default list.`（中文：`若要编辑最近删除的提醒事项，需要先将其恢复。恢复此提醒事项会将其移至默认列表。`）
  - **Buttons**（左右并排）：
    - 左：`Cancel`（`GlasmioAlertButtonRole.Cancel`）—— 关闭弹窗，不做任何修改。
    - 右：`Recover`（默认角色）—— 从 `Recently Deleted` 移除该条目，并将其还原至**默认列表**（`id == "reminders"`，若不存在则取第一个非分组 `UserList`）。若该提醒带有未过期定时且未完成，需重新注册提醒闹钟（`ReminderAlarmScheduler.scheduleReminder`）。

---

### 2.4 右上角 `...` 菜单（图 5）

- **触发方式**：点击右上角 `...` 按钮。
- **菜单实现（复用 `GlasmioMenu` + `glasmioMenuAnchor` + `GlasmioMenuItem`）**：
  - 从 `...` 锚点形变展开（`morphFromAnchor = true`），包含两项：
    1. `Select Reminders`（图标：`checkmark.circle` / 对勾圆环）—— 切换至多选模式（Selection Mode）。
    2. `Delete All`（图标：`trash`，`destructive = true` 红色 `#FF3B30`）—— 当列表非空时可用，点击弹出确认框（`GlasmioAlertDialog`）确认后永久清空全部最近删除项。

---

### 2.5 多选模式界面（图 4）

- **触发方式**：从 `...` 菜单点击 `Select Reminders`。
- **顶部导航栏**：
  - 左侧：圆形玻璃返回按钮 `<`（点击退出并清空选择，或返回上一页）。
  - 右侧：独立圆形蓝色高亮按钮 `✓`（`Color(0xFF0A84FF)`，白色对勾图标），点击退出多选模式并清空选中集合。
- **大标题（动态）**：
  - 选中 0 项：`Select Reminders`（中文：`选择提醒事项`）
  - 选中 N 项：`N Selected`（如 `1 Selected`、`2 Selected`；中文：`已选择 N 项`）
- **列表区域**：
  - 副标题保持不变（30 天提示）。
  - 列表项包裹在圆角分组卡片容器中；每行：
    - 左侧选择圆点：未选中为空心圆；选中为蓝色实心圆 `#0A84FF` + 白色 `✓`（或带按压/单选高亮态，如图 1/图 4）。
    - 右侧显示三横线图标 `≡`（与 iOS Reminders 多选行视觉一致）。
  - 点击整行或圆点均可切换该项的选中状态。
- **底部悬浮操作栏（复用 `SelectionToolbarOverlay` 底部胶囊风格）**：
  - 左侧玻璃胶囊按钮：`Move`（移动）
  - 右侧玻璃胶囊按钮：`Delete`（删除）
  - 当选中数量为 0 时，两个按钮处于禁用/半透明不可点击状态；选中 ≥ 1 项时激活。

---

### 2.6 多选模式下点击 `Delete` 确认气泡（图 1）

- **触发方式**：在多选模式下选中 ≥ 1 项后，点击底部右下角 `Delete` 按钮。
- **气泡实现（复用 `SelectionToolbarOverlay.kt` 中 `GlasmioMenu` 锚定确认气泡模式）**：
  - 锚定在 `Delete` 按钮上方（`menuAnchorState` + `morphFromAnchor = true`）：
  - **提示文案**：
    - 单选（`count == 1`）：`This reminder will be deleted. This action can't be undone.`（中文：`此提醒事项将被删除。此操作不可撤销。`）
    - 多选（`count > 1`）：`These $count reminders will be deleted. This action can't be undone.`（中文：`这 $count 项提醒事项将被删除。此操作不可撤销。`）
  - **操作按钮**：
    - 红色胶囊按钮 `Delete`（`#FF3B30`）：永久删除所有选中项，并退出多选模式（若全部删完则回到空状态或保留在页面）。

---

### 2.7 多选模式下点击 `Move` 目标列表选择 Sheet（图 2）

- **触发方式**：在多选模式下选中 ≥ 1 项后，点击底部左下角 `Move` 按钮。
- **Sheet 实现（直接复用 `SelectionToolbarOverlay.kt` 的 `GlasmioBottomSheet` + `GlasmioSheetTopToolbar` + `ListSelectionPage`）**：
  - **顶部工具栏**：
    - 左侧：`✕` 关闭按钮（`GlasmioSheetToolbarButton`）。
    - 右侧：`✓` 确认按钮（未选目标列表时置灰禁用，选中后呈蓝色 `#009DFF` / `#0A84FF` 实心按钮）。
  - **内容区（复用 `ListSelectionPage`）**：
    - 分组标题（如账户/设备名 `iCloud` / 本地设备名称）。
    - `GlasmioGroupedList` 卡片列出所有可选用户列表（`!it.isGroup`），每行展示彩色圆标、列表名称、共享状态副标题（如 `This list is shared`、`Shared with Unknown`）以及右侧选中 `✓`。
  - **确认动作**：
    - 将所有选中的最近删除项从 `Recently Deleted` 移除，清空 `sectionId`，追加至目标列表 `targetListId` 中，重新计算目标列表 `count`，按需恢复定时闹钟，关闭 Sheet 并退出多选模式。

---

## 3. 现有 UI 库与组件复用映射表

| 目标界面元素 | 复用组件 / 文件 | 所在模块 |
| :--- | :--- | :--- |
| 页面导航容器、`<` 返回、右上角合并/独立按钮 | `GlasmioNavigationScaffold` / `GlasmioHeaderAction` / `GlasmioToolbarActionStyle` | `glasmio-scaffold` / `MainActivity.kt` |
| 右上角 `...` 下拉菜单 | `GlasmioMenu` / `GlasmioMenuItem` / `glasmioMenuAnchor` | `glasmio-ui` / `glasmio-glass` |
| 居中 Recover / Delete All 确认弹窗 | `GlasmioAlertDialog` / `GlasmioAlertButtonSpec` / `GlasmioAlertButtonRole` | `glasmio-ui` |
| 底部 `Delete` 锚定确认气泡 | `GlasmioMenu`（参考 `SelectionToolbarOverlay.kt` L802–850） | `glasmio-ui` / `todo` |
| 底部 `Move` 目标列表选择弹窗 | `GlasmioBottomSheet` + `GlasmioSheetTopToolbar` + `ListSelectionPage` | `glasmio-ui` / `ReminderSubpages.kt` |
| 分组圆角卡片容器 | `GlasmioGroupedList` + `glasmioGroupedListBackground` | `glasmio-ui` |
| 底部搜索栏 | `GlasmioBottomSearchBar` | `todo` |
| SF Symbols 图标 | `SfIcon`（`trash`、`checkmark.circle`、`ellipsis`、`magnifyingglass`、`checkmark`、`xmark`） | `glasmio-icons` |

---

## 4. 数据模型与持久化设计

### 4.1 数据结构（建议新增或放入 `ListContentStore.kt`）

```kotlin
internal data class DeletedReminder(
    val reminder: ListReminder,
    val deletedAt: Long = System.currentTimeMillis(),
    val originalListId: String? = null,
)
```

- **30 天自动清理常量**：`30L * 24L * 60L * 60L * 1000L`（`2_592_000_000L` ms）。
- 每次从存储加载（`RecentlyDeletedStore.load(context)`）或进入首页/最近删除页面时，自动过滤掉 `now - item.deletedAt >= RETENTION_MILLIS` 的过期条目并回写存储。

### 4.2 存储方案（`RecentlyDeletedStore`）

- 采用与 `UserListStore` 相同的 `SharedPreferences` + `JSONObject`/`JSONArray` 版本化持久化方案：
  - `PREFS_NAME = "todo_recently_deleted"`
  - `KEY_PAYLOAD = "recently_deleted_payload"`
- 复用 `ListContentStore.kt` 中已有的 `readReminders(...)` 与 `writeReminders(...)`（或抽取单条 `readReminder` / `writeReminder` 辅助函数），完整保留提醒的标题、备注、日期时间、重复规则、提前提醒、标签、旗标、紧急状态、URL、图片、子任务等全部字段。

### 4.3 恢复与永久删除规则

- **单个恢复（图 3 Recover）**：
  - 目标列表为默认列表：`userLists.firstOrNull { it.id == "reminders" && !it.isGroup } ?: userLists.firstOrNull { !it.isGroup }`。
  - 将 `reminder.copy(sectionId = null)` 插入目标列表（去重 `id`），更新列表 `count`。
- **批量移动恢复（图 2 Move）**：
  - 移入用户在 `ListSelectionPage` 中选中的 `targetListId`，同样清除 `sectionId = null`。
- **闹钟重调度**：
  - 恢复到正常列表后，若 `!reminder.completed && reminder.dateEnabled && reminder.dueAtMillis != null`，调用 `ReminderAlarmScheduler.scheduleReminder(context, reminder, targetListId)`。
- **永久删除（图 1 Delete / 图 5 Delete All）**：
  - 直接从 `RecentlyDeletedStore` 移除，不进入任何其他存储。

---

## 5. 全 App 删除入口统一收口清单

为保证**“整个 App 删除的 Reminders 都应该进入 Recently Deleted”**，需在状态层（`MainActivity.kt` 或统一 Helper）提供集中式的删除回调/方法，例如：

```kotlin
fun moveRemindersToRecentlyDeleted(items: List<Pair<String?, ListReminder>>)
```

（在移入前统一执行 `ReminderAlarmScheduler.cancelReminder(context, rem.id)` 及子任务闹钟取消，并写入 `RecentlyDeletedStore`。）

逐一排查并接入以下所有现有删除入口：

| 所在文件 | 删除场景 | 当前实现位置 | 改造方式 |
| :--- | :--- | :--- | :--- |
| `UserListContent.kt` | 单条提醒左滑删除 / 菜单删除 | `pendingDeleteReminder` 确认回调（约 L2063–2076） | 移出原列表的同时写入 `RecentlyDeletedStore` |
| `UserListContent.kt` | 列表内多选删除 / Clear Completed | `clearStep` / `deleteSelected`（约 L1866、L2036） | 被清除/删除的提醒写入 `RecentlyDeletedStore` |
| `SmartListDetailContent.kt` | 智能列表（Today / Scheduled / All / Flagged / Urgent / Completed）单条左滑/菜单删除 | `deleteEntryWithAnimation`（约 L195–210） | 移出对应列表的同时写入 `RecentlyDeletedStore` |
| `SmartListDetailContent.kt` | 智能列表内 Clear Completed | `clearStep` 清除已完成（约 L1358–1385） | 被清除的提醒写入 `RecentlyDeletedStore` |
| `SelectionToolbarOverlay.kt` | 全局/列表/智能列表多选工具栏点击 Delete | `showDeleteConfirm` 确认回调（约 L834–838） | 在非 Recently Deleted 模式下，将选中项写入 `RecentlyDeletedStore` |
| `MainActivity.kt` | 删除整个 UserList 或 Group | `pendingDeleteList` 确认弹窗（约 L1117–1160） | （可选/推荐）将被删列表内尚未删除的 reminders 一并移入 `RecentlyDeletedStore` |
| `HomeSearchResultsContent.kt` | 搜索结果页若触发删除 | 检查/接入统一回调 | 若存在删除入口，同样写入 `RecentlyDeletedStore` |

> **注意**：
> - 全 App 现有删除确认弹窗文案与交互**暂不改变，保留原版**，仅在用户确认删除后将对应的 `ListReminder` 写入 `RecentlyDeletedStore`。
> - `InlineSubtaskRows.kt` 中的 `pendingDeleteSubtask` 删除的是子任务（`ReminderSubtask`），非顶层 `ListReminder`；子任务随所属父 `ListReminder` 一起进入或恢复。

---

## 6. 建议实施步骤

1. **数据层与持久化**：新增 `DeletedReminder` 与 `RecentlyDeletedStore`（含 30 天自动清理、增删查、恢复写入辅助方法），并补充单元测试。
2. **全 App 删除收口**：在 `MainActivity.kt` 持有 `recentlyDeleted` 状态并向 `UserListContent`、`SmartListDetailContent`、`SelectionToolbarOverlay` 注入 `onMoveToRecentlyDeleted` 回调，确保所有删除路径统一进入回收站。
3. **首页入口与路由**：在 `MainActivity.kt` 的 `My Lists` 分组卡片底部添加 `Recently Deleted` 入口行，注册 `"recently-deleted"` 路由并接入 `GlasmioNavigationScaffold` 顶栏（普通态 `...` + `🔍`，多选态 `Select Reminders` / `N Selected` + 蓝色 `✓`）。
4. **Recently Deleted 页面与交互复刻**：新建 `RecentlyDeletedContent.kt`，完整实现：
   - 主列表（深/浅色自适应、30 天副标题、空心圆点、搜索过滤）
   - 点击圆点/行弹出 `Recently Deleted Reminder` Recover `GlasmioAlertDialog`（图 3）
   - `...` 菜单（`Select Reminders` / `Delete All` + 清空确认）（图 5）
   - 多选模式（`N Selected`、选中态圆点 + `≡` 图标、底部 `Move` & `Delete` 胶囊栏）（图 4）
   - `Delete` 锚定确认气泡（图 1）与 `Move` `ListSelectionPage` Sheet（图 2）
5. **构建与界面验证**：编译 APK 并使用测试/真机截图对比 7 张参考图，验证深浅色模式及全部删除/恢复/移动链路。
