# 共享文案

当前接入用户确认的 25 项文案选择，并保留“从未同步”和模板“包含”两个独立用途，共 26 个文案 ID。第 13、14 项统一为同一个“详情”文案。选择记录在 `localization/shared.json` 的 `approvedChoices`，译文及平台资源映射在 `messages`。

## 修改与检查

只编辑 `localization/shared.json` 中的译文，然后运行：

```sh
node scripts/sync_localizations.mjs --write
node --test scripts/test_localizations.mjs
node scripts/sync_localizations.mjs --check
```

生成的 Android 资源在 `todo/src/main/res/values*/shared_strings.xml`。已经接入的条目不再保留在手工维护的 `strings.xml` 中。Compose 页面使用 `stringResource`，不在 Compose 中的格式化路径使用 `SharedText.string`，由应用启动时初始化。

iOS 开发目录为工作区下的 `ITD/TodoReminders`，Android 开发目录为 `Glasmio/todo`。共享文案源仍只有 `Glasmio/localization/shared.json` 一份。生成命令从 Glasmio 执行，默认直接写入旁边 ITD 工程各语言 `Localizable.strings` 的生成区块，不再写入 `Glasmio/ios`。ITD 的 Swift 页面直接修改，禁止用整个旧目录覆盖它。

iOS 现有英文 key 保留为兼容映射，另外生成 `Shared.<文案 ID>`。英文 key 是资源标识，实际英文与中文都由共享文案文件管理。ITD 原有英文资源文件中的内容会保留。单独检出 Android 仓库的 CI 使用 `--android-only`；本地同时更新两端时不要添加此选项。

生成器保留未接入的资源及现有 key；不修改用户保存的标题、筛选枚举原始值、备份字段或食材识别数据。CI 的 Shared localization 检查会发现共享文件与平台资源不一致的问题。

## 按用途分开

- 第 7 项 `filters.include` 为列表筛选选项“包括”，第 8 项 `groups.included_lists` 为分组页面标题“包含的列表”。它们不是从一个完整句子里截出的同一个词。iOS 现有分组使用创建弹窗，没有 Android 同样的“包含的列表”子页面，因此第 8 项在 iOS 只提供资源，不凭空新增页面。模板共享标题继续用独立的 `template.include`“包含”。
- 第 2 项按选择将智能列表和倒数日 Upcoming 都设为“未来”，并覆盖 iOS 智能列表实际使用的 `SmartList.Upcoming`。
- “永不重复”与“从未同步”分别使用 `repeat.never` 和 `sync.never`，iOS 同步时间显示改用 `Sync.Never`。
- 第 17 项“完成提醒”用于提醒完成操作。计时结束状态保留自己的 `Complete` 文案，避免变成“完成提醒”。
- 第 11 项相对日期单位使用 `Filters.Day`，不把日视图名称和数量单位绑在一起。
- 原始筛选值 `Include`、`Day` 等保持不变，只改变显示用的 key。

## 增加语言

在 `locales` 添加语言及平台目录映射，并为每个 message 补充该语言的译文，运行同一生成命令即可产生两端资源。现阶段仅支持本批无参数短文案；带参数、复数的句子会拒绝生成，需要先扩展参数与复数的结构，不能直接按中英文拼接方式复制到其他语言。

本次尚未迁移全 App。正式新增语言还需要完成其余页面的资源迁移，更新 Android `AppLanguage`、iOS 语言选择及工程语言声明，并检查通知、小组件、长文本和从右往左布局。生成器测试通过第三种语言的双端生成，不代表 App 已完整支持该语言。
