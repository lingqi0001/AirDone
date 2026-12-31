# 晨序清单的 iCloud 同步还差什么？

先修两个可能丢数据的问题。把提醒移到本地清单时，要保住 iCloud 上的原件。关掉同步后再打开，也要能找回这段时间做的修改。

**选了联系人，为什么还提醒不了？** 现在从通讯录选人时，晨序清单只拿到了姓名。上传时，程序把不含 `@` 的内容当成电话号码，所以有可能把“张三”填进电话栏。要让用户选具体的号码或邮箱，旧记录里只有姓名的也要让用户重新选。

[Skykeep 的 README](https://github.com/YashwanthKamireddi/Skykeep#reminders) 提到 Android 通讯录同步。把通讯录同步到手机，和给某条提醒选联系人是两件事。

下面按处理顺序列出同步计划与当前进展（部分条目已由代码实现，待真机账号回归验证）。苹果文档可以确认哪些功能在官方应用里有。晨序清单走的是 [iCloud 网页接口](../rust/crates/quince-icloud/README.md)，能否把改动写进去，还要单独验证。

## 先修可能丢数据、漏提醒的问题

| 问题 | 谁的功能 | 必要性 | 难度 | 要改什么，怎么验证 |
| --- | --- | --- | --- | --- |
| 移到本地清单可能误删云端原件 | 晨序清单的本地和云端清单 | 必须 | 高 | 移动前说明会保留原件，给本地副本和子任务分配独立编号。重启、移回后检查两边都没丢内容，也没多出副本。 |
| 关闭同步或仅下载时，修改可能没记下来（✅ 代码已实现） | 晨序清单的同步模式 | 必须 | 高 | 已在首次同步确认后将“记录修改”与“发送修改”分离：关闭同步或仅下载期间的修改、新建本地清单及最近删除恢复均按账号继续记入 `ICloudJournal` / `ICloudTrashJournal`（永久删除仍保持只读保护），拉取合并时保护待上传变更，重新开启或切回双向/仅上传后自动补传。待用真实账号验证模式切换、重启与换号。 |
| 发信息时提醒 | [苹果](https://support.apple.com/guide/iphone/iphec7a1de82/ios) | 必须 | 中 | 分开保存姓名和号码或邮箱。测试同名联系人、一人多个号码、拒绝授权和清除联系人。 |
| 修改时区后，两台设备可能显示不同时间（✅ 代码已实现） | [苹果有时区设置](https://support.apple.com/en-us/102484) | 必须 | 中 | 已在 `ICloudUpload` 和 Rust `REdit` 中支持上传和清除时区，待用真实账号测试只改时区、跨夏令时和定时改全天。 |
| 第一次设置提前提醒可能失败 | [苹果](https://support.apple.com/guide/iphone/iphec7a1de82/ios) | 必须 | 中 | 当前写入需要到期日和已有提前提醒中的账号标识。缺少时说明原因，保留修改，拿到标识后重试。测试首次设置、修改和取消。 |
| 到达、离开和上下车时提醒 | [苹果地点提醒](https://support.apple.com/zh-cn/guide/reminders/remndc729e28/mac) | 必须 | 高 | 目前可以设置条件并上传，Android 端还没有相应的自动通知。分别测试到达、离开、连接和断开车载设备，核对权限关闭时的提示。 |

## 跨设备使用和共享

| 问题 | 谁的功能 | 必要性 | 难度 | 要改什么，怎么验证 |
| --- | --- | --- | --- | --- |
| 新清单的位置和置顶顺序（置顶同步与顺序 ✅ 代码已实现） | [苹果](https://support.apple.com/guide/iphone/iph2c6cf708e/ios) | 建议 | 高 | 已有清单重排，以及置顶、取消置顶和置顶顺序同步均已实现（含防回滚合并与秒级时间戳间隔）。新增清单的精确侧边栏插入位置仍需等云端登记后再排。 |
| 事项和子任务排序（✅ 代码已实现） | [苹果](https://support.apple.com/guide/iphone/iph82596cb20/ios) | 建议 | 高 | 已通过 `openOrderIds` 与 `insertedBeforeExisting` 同步主任务、子任务及新事项的手动顺序，并支持自定义智能清单排序上传；待真机验证换父项和整组移动。 |
| 普通清单转智能清单（✅ 代码已实现） | [苹果](https://support.apple.com/guide/iphone/converting-a-list-to-a-smart-list-apd6daa0d16e/ios) | 必须防止误转 | 高 | 已锁定编辑页类型下拉框（智能清单不可转回，普通和购物清单仅可互转），并在「显示列表信息」底部接入单向「转换为智能列表」确认弹窗，自动迁移事项、拆平子任务、打标签并创建新智能清单。 |
| 智能清单筛选条件丢失 | [苹果智能清单](https://support.apple.com/zh-cn/guide/iphone/iphe882772ed/ios) | 必须 | 中 | 筛选引用的清单尚未上传时，保留原条件并说明原因。验证组合筛选、包含和排除，防止其他设备上多出不相关的事项。 |
| 图标、表情和颜色（✅ Emoji 与防覆盖已实现） | [苹果](https://support.apple.com/en-gb/119953) | 建议 | 中 | 已支持常用及自定义 Emoji 图标选择、渲染和同步，且未映射本地图标不再覆盖清空云端图标；颜色仍按 12 种预设色取近似色。 |
| 新增事项的时间和顺序 | [苹果按创建日期排序](https://support.apple.com/zh-cn/guide/iphone/iph82596cb20/ios) | 建议 | 中 | 同一批事项在两台设备上按创建日期排序，核对前后顺序。检查离线勾选后是否显示为已完成，重复事项是否进入下一次。 |
| 清单共享和分配（部分实现） | [苹果共享清单](https://support.apple.com/zh-cn/guide/iphone/iph2a8f9121e/ios) | 建议 | 高 | 已支持读取并展示 iCloud 共享清单标记（共享图标与人数元数据），尚未支持邀请、撤销、分配任务和「分配给我」。 |

## 视图、模板和内置智能清单

前五项先在两台 Apple 设备上验证。改一台，观察另一台是否跟着变。如果设置只对本机生效，晨序清单也可以只在本机保存。

| 项目 | 谁的功能 | 必要性 | 难度 | 先验证什么 |
| --- | --- | --- | --- | --- |
| 列表和分栏视图 | [苹果](https://support.apple.com/guide/iphone/iph82596cb20/ios) | 可选 | 高 | 同一张清单换成分栏后，另一台设备是否也变成分栏。 |
| 显示已完成 | [苹果](https://support.apple.com/en-us/102484) | 可选 | 高 | 只切换显示开关，确认不会改变事项的完成状态。 |
| 折叠分区 | [苹果](https://support.apple.com/guide/iphone/iph82596cb20/ios) | 可选 | 高 | 分别测试普通分区和「其他」分区。 |
| 内置智能清单的显隐和位置 | [苹果支持显隐](https://support.apple.com/guide/reminders/remnd854fc47/mac) | 可选 | 高 | 分别测试「今天」等卡片的顺序和显隐。 |
| 清单模板 | [苹果](https://support.apple.com/guide/iphone/iph3735c6147/ios) | 可选 | 高 | 区分模板和用模板创建的清单。先验证私有模板的新增、修改和删除，避免把模板公开分享出去。 |
| 日常采购智能清单 | [苹果内置智能清单](https://support.apple.com/zh-cn/guide/iphone/iphe882772ed/ios) | 建议 | 中 | 确认如何识别购物清单。在两张购物清单和一张普通清单里分别添加商品，汇总页只显示前两张清单的商品。 |

## 代码依据

这份计划基于 `d7c4cb1` 和审查时的本地改动，尚未用真实 iCloud 账号逐项验证。

- [上传哪些修改](../todo/src/main/java/com/todo/app/ICloudUpload.kt) · [什么时候记录修改](../todo/src/main/java/com/todo/app/UserListStore.kt) · [变更记录](../todo/src/main/java/com/todo/app/ICloudJournal.kt) · [同步和合并](../todo/src/main/java/com/todo/app/ICloudRemindersBridge.kt)
- [通讯录选人](../todo/src/main/java/com/todo/app/ReminderDetailsContent.kt) · [智能筛选和图标](../todo/src/main/java/com/todo/app/ICloudMappings.kt) · [移动端接口](../rust/crates/quince-mobile/src/reminders.rs)
- [时区和联系人](../rust/crates/quince-icloud/src/reminders.rs) · [提前提醒](../rust/crates/quince-icloud/src/reminders_details.rs) · [清单和分组](../rust/crates/quince-icloud/src/reminders_sidebar.rs) · [排序](../rust/crates/quince-icloud/src/mergeable.rs)
