# Todo 数据导入与导出：开发方案

状态：已实现（备份格式 v1）。范围为 Android 本地 JSON 文件手动导入、导出，不包含局域网自动同步或图片文件。

## 1. 代码研判

- `todo/src/main/java/com/todo/app/MainActivity.kt` 的主页更多菜单依次为 Edit Lists、Templates、Settings。菜单使用 `GlasmioMenu`、`GlasmioMenuItem`，当前 `itemCount = 3`、`heightOverride = 164.dp`；Settings 等菜单关闭动画完成后再跳转。新增 Sync 于 Settings 正上方，检查数量、高度、分隔线和长按拖选命中区域，避免写死高度裁切。
- 同文件使用 `about` 路由进入 `AboutScreen`。设置页面在 `AboutScreens.kt` 中使用 `GlasmioPageBody`、`GlasmioGroupedList`、`GlasmioListRow`、`GlasmioSectionTitle` 和项目现有导航、滚动及玻璃背景。Sync 页面应复用相同能力；如 `AboutPageShell` 当前是 private，可提取共用外壳，保持现有设置页行为。
- `UserListStore` 在 `todo_user_lists` 的 `user_lists_payload` 中保存版本化 JSON，List 内嵌 Reminder、Section；Group 使用 `isGroup` 和 `parentGroupId`。同一 preferences 的其他键分别保存置顶顺序和 Smart List 偏好。`ListContentStore.kt` 定义并序列化 Reminder、Subtask、重复规则等，并单独保存 Templates。
- `RecentlyDeletedStore` 单独保存最近删除记录，并实施 30 天保留期；标签目录保存在 `reminder_tag_catalog`；Today 分组顺序保存在 `todo_smart_prefs`；Grocery 分类偏好位于 `GroceryDatabase.kt` 的 SQLite 表。导出前需再完整搜索全部持久化写入点，建立字段清单，不得假设此处为穷尽清单。
- `ListReminder.imageUris` 可包含本机图片路径；真实文件在私有目录。图片和本机路径不能进入备份，包含模板、子任务 details 与最近删除的嵌套提醒也要递归处理。分类词库是应用内可重建数据，不必导出；用户分类偏好需要导出。
- 部分内容使用 UUID；默认 List 的 ID 固定为 `reminders`，不同设备都可能有该 ID，不能仅凭此 ID 推断两个默认列表拥有相同来源。部分读取器遇到损坏 JSON 会返回默认值，因此备份导入不能直接依赖这些宽松兜底行为完成校验。
- `ReminderAlarmScheduler` 负责通知调度。导入后的数据、当前 Compose 内存状态与已注册的提醒必须一起协调，不能只写磁盘让首页继续显示旧状态。

## 2. 入口与页面

主页更多菜单顺序：Edit Lists → Templates → Sync → Settings。Sync 和 Settings 保持现有分组风格，具体分隔位置随现有菜单视觉调整。入口图标采用项目已有的线性图标能力，文字使用资源文件并提供英文、简体中文以及项目现有语言的回退。

点击时先执行 Glasmio 菜单关闭动画，再通过现有二级页面导航打开 Sync；支持系统返回和项目现有预测返回体验。页面采用现有大标题、顶部滚动遮罩、分组圆角列表、文字和图标，不重新实现一套组件，不改变首页和液态玻璃导航。

页面内容：

1. 标题：Sync / 同步。
2. Export Data / 导出数据：说明导出 JSON 备份，图片不包含在内。
3. Import Data / 导入数据：说明选择此前导出的文件，可替换或合并。
4. 页脚：这是手动文件备份，不会自动同步设备；JSON 可能包含私人内容，请妥善保存。

空闲、选择文件、读取/校验、预览、确认、写入、成功和失败均有清晰状态。页面内状态变换、弹窗与按钮采用现有 Glasmio 动画和主题；系统文件选择器由系统控制外观与过渡。处理中避免重复操作，较大文件显示可访问的进度状态。取消系统选择或取消确认应静默返回，无数据变化。

## 3. 系统文件选择器

- 导出：使用 Android Storage Access Framework，通过 `rememberLauncherForActivityResult` + `ActivityResultContracts.CreateDocument("application/json")` 请求系统创建文件；建议文件名 `Todo-Backup-yyyy-MM-dd.json`。用户选择位置，应用只通过 `ContentResolver` 的输出流写入 URI，不自行浏览文件夹，不要求全盘存储权限。
- 导入：使用 `ActivityResultContracts.OpenDocument()`，优先筛选 `application/json`，兼容可能把 JSON 标为 `text/plain` 或 `application/octet-stream` 的文件提供器；由解析内容而非扩展名判断格式。通过 `ContentResolver` 输入流读取，不拼接文件路径。
- 不依赖可持久化 URI 权限；操作在用户选取后完成。处理 provider 不可用、空流、无权限、写入中断、用户取消与无系统处理器。导出只有写入并成功关闭流之后才能显示成功；写入失败说明目标文件可能不完整，不误报成功。
- 以上是系统文档选择入口，不自制文件管理器；用户自行选择的云盘提供器可能联网，应用本身不主动上传。

## 4. 备份格式及边界

使用 UTF-8 JSON，顶层包含明确的格式标识、独立于现有内部存储的 `formatVersion`、导出时间、数据内容与图片排除声明。示意结构仅示意顶层，开发时须以实际持久化字段为依据：

```json
{
  "format": "todo-backup",
  "formatVersion": 1,
  "exportedAt": "2026-11-26T00:00:00Z",
  "mediaIncluded": false,
  "data": {
    "lists": [],
    "pinnedListIds": [],
    "smartListPreferences": [],
    "templates": [],
    "recentlyDeleted": [],
    "tagCatalog": [],
    "todaySectionOrder": [],
    "groceryPreferences": []
  }
}
```

准确保存已有实体字段、ID、引用及数组顺序，包含任务日期和时区、完成状态、优先级、Flag、URL、位置和联系人文本、重复规则等现有持久字段；导入不能虚称尚未实现的系统功能已实现。主机语言、主题等设备偏好默认不包含。模板和 Recently Deleted 中的图片同样排除，且备份不能暴露路径或 URI。导入前预览告知图片不含在文件中；替换会使现有任务的图片关联不再显示，但不主动删除本机图片文件。

导出时先取得一致的已提交状态快照；输入编辑尚未提交时先通过现有提交路径完成，避免导出旧内容。文件可读且未加密，在 UI 提示含私人信息。不要把 JSON 正文写入日志。

## 5. 导入交互与安全

1. 选择系统文件后在后台读取并严格校验：格式、版本、大小上限、字段类型、数量、嵌套深度、唯一 ID、重复引用、List/Group/Section/Subtask 关系和枚举。拒绝不支持的未来版本及结构损坏文件，展示具体且不泄露内容的错误。不能用静默默认值替换坏数据。
2. 展示文件日期、列表/任务数量、图片未包含等摘要；提供 **Replace Data / 替换现有数据**、**Merge Data / 合并数据** 和取消。读取或预览不能修改现有内容。
3. 替换必须显示二次确认，明确现有列表、任务、模板等将被备份内容替换，图片不会导入；默认取消。合并也应显示预估新增、重复和冲突副本数量，再确认。
4. 全部解析校验、计算导入计划与冲突后，才开始写入。记录持久化的导入事务/恢复日志和完整旧状态快照，处理 SharedPreferences 与 SQLite 无法共享同一事务的问题：冻结并串行化全部有关写入、校验快照确实持久化、持久化阶段标记；崩溃后启动时在读取 UI 数据或调度提醒前恢复旧状态，或在完整提交后完成收尾。不要将多个 `.apply()` 称为原子事务。恢复失败时停止自动覆盖并保留快照，向用户说明。
5. 导入完成后一次性更新当前 UI 状态与关联缓存，确保不被旧的 Compose 状态再次覆盖；取消旧的、不再有效的提醒，基于最终数据重新安排有效提醒和子任务提醒。通知权限或精确提醒权限不足时按当前调度策略处理并提示，不能虚报。
6. 成功后展示结果数量；失败时恢复之前的数据、确保后续启动可恢复，并说明未完成。导入处理放在后台，UI 动画不中断；限制并发操作。

内部恢复快照与用户导出的不含图片备份不同：应保留原有图片引用以便回滚，存放在应用私有目录，写入并确认恢复完成后安全清理，且不复制或删除图片文件。

## 6. 合并规则

目标是保留两侧数据，重复导入同一文件不产生无尽副本；不声称这是双向同步。由于目前没有可证明共同祖先及逐字段版本的信息，不以时间戳或同名判断哪条内容更新。

- 完全相同的已导入实体去重；不同 ID 的同名 List 不合并。
- 同 ID 且规范化内容相同：跳过。默认固定 ID `reminders` 不能当成来源证明；内容不同则视为冲突。
- 同 ID 且内容不同：保留现有版本，将导入版本及其必要的完整列表层级作为带明确“导入副本”标记的独立副本。为副本生成新 ID，并一致重映射 Group、List、Section、Reminder、Subtask、模板及所有相关引用；绝不按字段静默覆盖。保留两个版本的顺序和所属关系。先按完整依赖图制定可执行的映射，再写入；无法无损映射的记录应阻止导入并解释原因。
- 采用已持久化的来源 ID、源实体 ID、内容摘要到本地副本 ID 的映射，确保同一文件再次导入可识别先前的冲突副本；验证映射指向的副本仍存在且未被用户修改。若副本已编辑，不能覆盖；变化后的输入作为新的冲突处理。映射本身与导入结果一同纳入恢复机制。
- 不同来源的最近删除记录与活跃任务冲突时保留活跃任务，并将删除记录作为单独的可恢复副本，避免误删或静默复活；过期记录遵循现有 30 天策略，预览说明。禁止将备份删除记录当作同步删除命令。
- 置顶顺序保留当前顺序，追加导入中尚未包含且映射有效的列表。标签目录取并集；具体任务标签随各任务保留。Grocery 用户偏好按映射后的 List ID 和商品名关联：同键不同值保留当前值，并在结果中提示冲突，不覆盖；对于导入副本使用重映射 ID。Smart List 全局显示设置与 Today 全局顺序冲突时保留当前设置并提示；各用户创建的 Smart List 规则随对应 List 保留。
- 图片未导入；现有实体不因合并而清除已有图片。预览和结果明确列出保留当前值的设置冲突，不能宣称所有偏好已合并。

以上是可实现的保守规则，细节必须与真实数据模型和引用核对；测试未通过时不得提供可能丢数据的合并操作。

## 7. 验收与测试

- 首页菜单位置、菜单尺寸、手势拖选、关闭动画、Sync 页面进入/返回动画、浅色/深色、字体缩放、无障碍标签，以及系统选择器返回后页面状态正确。
- 使用系统选择器保存和打开真实 URI，覆盖取消、空文件、截断、无权限、提供器 I/O 失败及系统回收重建。
- 所有已审计的数据类型执行“构造数据 → 导出 → 清空测试环境 → 替换导入 → 完整比较”，检查顺序、关联和提醒调度；验证 JSON 不含图片内容、本机路径及 URI，包括所有嵌套层级。
- 保留本机带图片的数据后测试替换确认和合并；模拟写入中断、进程重启、跨 SharedPreferences/SQLite 故障、恢复及重复恢复，检查旧数据和图片引用。
- 合并测试同名不同 ID、固定默认 ID 冲突、嵌套引用重映射、Group/List/Section 冲突、标签与 Grocery 偏好冲突、最近删除冲突、同文件重复导入、导入副本被用户编辑后的再次导入。
- 测试损坏 JSON、非备份 JSON、未知未来版本、缺字段、超大和过深输入、无效关联；不得部分写入或静默清空数据。
- 编译并运行相关自动化测试，记录构建变体和结果；有条件时在 Android 真机测试系统选择器、系统返回、提醒通知及动画。未实测的项目明确标为未验证。

## 8. 建议开发顺序

1. 完成存储与字段清单，确定无损快照与恢复机制。
2. 实现备份模型、严格校验和递归排除图片，先用自动化测试完成往返。
3. 实现导入恢复、替换、提醒重排，再实现保守合并与冲突预览。
4. 接入系统文件选择器和 Glasmio Sync 页面，复用现有菜单及导航动画。
5. 测试中断恢复、冲突和真实设备体验；记录未验证事项。

## 9. 实现落点

- 数据模型与限额：`BackupModels.kt`；严格编解码：`BackupCodec.kt`（导出复用现有实体 writer，导入先做字段/枚举/引用/大小校验，再交给领域 reader）。
- 快照、文件 IO、预览与事务：`BackupStore.kt`；合并规划与副本重映射：`ImportMergePlanner.kt`；恢复日志：`RecoveryJournal.kt`。
- 事务前置恢复：`TodoApplication.kt` 在进程启动时执行，`ReminderBootReceiver` 与闹钟完成路径也会兜底调用。
- UI：`TodoSyncScreen.kt`；共用页面外壳提取为 `AboutPageShell.kt`；主页菜单第 3 项为 Sync（`itemCount = 4`、`heightOverride = 208.dp`）。
- 持久化扩展：各 store 增加 commit 版保存；Grocery 增加全量读写；闹钟增加 `cancelAll` / `scheduleAll`。
- 备份顶层新增 `sourceId`；合并映射单独存于 `todo_backup_merge`，副本编辑检测使用 `localDigest`。
- 验证：`BackupCodecTest`、`ImportMergePlannerTest`、`RecoveryJournalTest` 覆盖往返、图片剥离、损坏/未来版本、冲突副本、重复导入、副本编辑、最近删除冲突与恢复阶段；`todo:testDebugUnitTest` 全部通过，`todo:assembleDemo` 通过 R8 并安装到真机。
