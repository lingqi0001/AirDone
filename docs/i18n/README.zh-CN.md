<p align="center">
  <img src="../images/chrono/reminders.png" width="128" height="128" alt="">
  <img src="../images/chrono/notes.png" width="128" height="128" alt="">
  <img src="../images/chrono/calendar.png" width="128" height="128" alt="">
  <img src="../images/chrono/photos.png" width="128" height="128" alt="">
</p>

<h1 align="center">AirDone</h1>

<p align="center">
  <strong>在 Android 上用和苹果「提醒事项」一样的界面编辑，所有内容即时同步到你的 Apple 设备。</strong>
</p>

<p align="center"><a href="../../README.md">English</a> · <strong>简体中文</strong> · <a href="README.zh-TW.md">繁體中文</a> · <a href="README.ja.md">日本語</a> · <a href="README.es.md">Español</a> · <a href="README.ko.md">한국어</a> · <a href="README.it.md">Italiano</a> · <a href="README.fr.md">Français</a> · <a href="README.ar.md">العربية</a> · <a href="README.nl.md">Nederlands</a> · <a href="README.de.md">Deutsch</a></p>

<p align="center">
  <img src="https://img.shields.io/badge/built%20with-Kotlin%20%C2%B7%20Rust-2e9ef7?style=flat-square&logo=rust&logoColor=white&labelColor=1d1f21" alt="built with Kotlin · Rust">
  <a href="https://github.com/lingqi0001/AirDone/releases/latest"><img src="https://img.shields.io/github/v/release/lingqi0001/AirDone?style=flat-square&color=2e9ef7&labelColor=1d1f21&label=release" alt="release"></a>
  <img src="https://img.shields.io/badge/platforms-Android%20%C2%B7%20Wear%20OS-2e9ef7?style=flat-square&labelColor=1d1f21" alt="platforms Android · Wear OS">
  <a href="../../LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-2e9ef7?style=flat-square&labelColor=1d1f21" alt="license GPL-3.0"></a>
</p>

<p align="center">
  <a href="https://github.com/lingqi0001/AirDone/releases/download/v0.1.1/chrono-reminders-0.1.1-10010.apk"><img src="../images/chrono/download-android.svg" width="40%" alt="下载 Android 安装包（APK）"></a>
  <a href="https://github.com/lingqi0001/AirDone/releases/latest/download/Reminders-Wear-OS.apk"><img src="../images/chrono/download-wear-os.svg" width="40%" alt="下载 Wear OS 安装包（APK）"></a>
  <br>
  <sub>APK · Android 10+ &nbsp; · &nbsp; Wear OS 3+</sub>
</p>

<table align="center">
  <tr>
    <td align="center" width="33%"><img src="../images/chrono/demo-home-scroll.webp" width="220" alt="主页滚动与标签"><br><sub>主页与标签</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-list-reorder.webp" width="220" alt="拖动重排清单"><br><sub>清单重排</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-grid-reorder.webp" width="220" alt="拖动重排主页卡片"><br><sub>卡片重排</sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="../images/chrono/demo-task-drag.webp" width="220" alt="跨分区拖动提醒"><br><sub>跨分区拖动</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-indent-swipe.webp" width="220" alt="右滑缩进与左滑操作"><br><sub>缩进与侧滑</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-context-menu.webp" width="220" alt="液态玻璃级联长按菜单"><br><sub>长按菜单</sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="../images/chrono/demo-inline-edit.webp" width="220" alt="内联快捷编辑卡片"><br><sub>快捷编辑卡片</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-details-picker.webp" width="220" alt="详情页日历时间与重复规则"><br><sub>详情与选择器</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-smart-sort.webp" width="220" alt="智能清单实时排序"><br><sub>智能排序</sub></td>
  </tr>
</table>

## Android 版能做什么？

### 添加和处理提醒

| 类型 | 细分项目 | 是否支持 |
| --- | --- | :---: |
| 提醒事项 | 新建、修改、完成、取消完成和删除 | ✅ |
| 详细信息 | 编辑标题和备注，添加网址 | ✅ |
| 标记 | 添加或移除旗标，设置高、中、低优先级 | ✅ |
| 照片 | 拍照、从相册添加图片和移除图片 | ✅ |
| 文稿 | 直接扫描纸质文稿作为附件 | ❌ |
| 子任务 | 添加和编辑子任务，展开或收起子任务 | ✅ |
| 子任务 | 拖动调整顺序，缩进为子任务或移回顶层 | ✅ |
| 批量编辑 | 一次给多条提醒改日期和时间、加标签或旗标、设优先级 | ✅ |
| 批量操作 | 多选后移动到其他清单或分区、标为完成和删除 | ✅ |
| 已完成 | 显示、隐藏和批量清除已完成事项 | ✅ |
| 最近删除 | 查看近 30 天删除的提醒，单条或批量恢复和永久删除 | ✅ |
| 桌面小组件 | 选择清单，在桌面查看和勾选提醒 | ✅ |
| 打印 | 打印清单和其中的提醒事项 | ✅ |

### 时间、重复和地点

| 类型 | 细分项目 | 是否支持 |
| --- | --- | :---: |
| 日期和时间 | 设置截止日期、具体时间和全天提醒 | ✅ |
| 时区 | 选择时区来设置提醒时间 | ✅ |
| 提前提醒 | 在到期前几分钟、几小时或几天收到通知 | ✅ |
| 紧急提醒 | 到点响铃，在闹钟界面选择稍后提醒、完成或停止 | ✅ |
| 重复 | 按小时、天、周、月或年重复，也可只选工作日或周末 | ✅ |
| 自定义重复 | 设置重复间隔、每周哪几天重复和结束日期 | ✅ |
| 自定义重复 | 指定每月的日期、每年的月份，或按“每月最后一个工作日”这样的规则重复 | ✅ |
| 地点 | 搜索并选择地点，设置到达、离开、上车或下车时提醒 | ✅ |
| 地点 | 由 Android 手机在到达、离开或上下车时自动发出通知 | ❌ |
| 发信息时提醒 | 选定联系人，在给对方发信息时自动收到提醒 | ❌ |

紧急提醒需要 Android 的闹钟和通知权限。地点条件可以传给 iCloud。如果你需要到达或离开时收到通知，请在 Apple 设备上确认定位权限和提醒设置。

### 清单、分区和模板

| 类型 | 细分项目 | 是否支持 |
| --- | --- | :---: |
| 我的列表 | 新建、重命名和删除清单，选择颜色和图标 | ✅ |
| 清单外观 | 选择常用 Emoji 或从表情键盘输入自定义 Emoji 作为清单图标 | ✅ |
| 我的列表 | 拖动清单排序，置顶和取消置顶 | ✅ |
| 群组 | 创建、改名和删除群组，也可以把一个清单拖到另一个上面来建组 | ✅ |
| 分区 | 新建、重命名、排序和删除分区，展开或折叠分区 | ✅ |
| 视图 | 在列表视图和分栏视图之间切换 | ✅ |
| 排序 | 手动拖动排序，或按截止日期、创建日期、优先级和标题排序，可反转顺序 | ✅ |
| 购物清单 | 新建购物清单，或把已有的普通清单改成购物清单 | ✅ |
| 购物分类 | 自动按类别整理商品，手动调整后记住分类偏好 | ✅ |
| 模板 | 把清单存为模板，可选择是否包含已完成事项 | ✅ |
| 模板 | 从模板新建清单，编辑和删除模板 | ✅ |

### 搜索、标签和智能清单

| 类型 | 细分项目 | 是否支持 |
| --- | --- | :---: |
| 搜索 | 在所有清单或当前清单中搜索标题、备注、标签和网址 | ✅ |
| 搜索 | 在搜索结果中显示或隐藏已完成事项 | ✅ |
| 标签 | 添加多个标签，重命名、移除和删除标签 | ✅ |
| 标签浏览器 | 查看所有带标签的事项，或按所选标签筛选 | ✅ |
| 内置智能清单 | 今天、未来、全部、旗标、紧急和已完成 | ✅ |
| 内置智能清单 | 在「日常采购」里汇总所有购物清单的商品 | ❌ |
| 今天和未来 | 在「今天」查看今天到期和已经逾期的提醒，在「未来」按日期查看安排 | ✅ |
| 首页 | 以统一两列顺序显示、隐藏和拖拽重排内置智能清单与置顶清单 | ✅ |
| 自定义智能清单 | 按标签、日期、时段、地点、旗标、优先级和所属清单筛选 | ✅ |
| 组合筛选 | 匹配任一或全部条件，包含或排除指定标签和清单 | ✅ |
| 日期筛选 | 指定某天、日期范围、未来几天或没有日期的提醒 | ✅ |
| 转换清单 | 把非默认、非共享的普通或购物清单单向转换为智能清单，迁移事项并自动加标签 | ✅ |

## 哪些修改能传回 iCloud？

例如，你可以在手机上切换分栏视图或保存清单模板，但这些设置只保留在本机，不会同步到 Mac。下表只看 **Android → iCloud**。✅ 表示已实现上传，❌ 表示还不能可靠同步。结果来自代码核对，尚未用真实账号逐项测试。

| 类型 | 细分项目 | 是否支持 |
| --- | --- | :---: |
| 提醒事项 | 新建、修改、完成、取消完成和删除，在 iCloud 清单之间移动 | ✅ |
| 详细信息 | 标题、备注、标签、旗标、优先级和紧急标记 | ✅ |
| 附件 | 添加、修改或移除一个网址，添加和删除图片 | ✅ |
| 日程 | 日期、时间、全天、重复规则和重复结束日期 | ✅ |
| 时区 | 设置、修改或清除定时提醒的时区并传回 iCloud | ✅ |
| 提前提醒 | 设置和取消提前提醒（需先从同一账号读取一条已有的提前提醒） | ✅ |
| 地点 | 上传地点、到达或离开条件，以及上车或下车条件 | ✅ |
| 子任务 | 新建和编辑子任务，更换或移除父任务 | ✅ |
| 清单 | 新建、改名、删除，置顶、取消置顶及调整置顶顺序，切换普通和购物清单 | ✅ |
| 清单外观 | 预设颜色、已适配图标和 Emoji 图标（未映射本地图标不会覆盖云端图标） | ✅ |
| 群组 | 新建、改名和删除群组，调整普通清单所属的群组 | ✅ |
| 分区 | 新建、改名、删除和排列分区，移动事项到其他分区 | ✅ |
| 智能清单 | 新建、修改和删除自定义智能清单，单向转换普通或购物清单为智能清单，更新筛选条件和排序方式 | ✅ |
| 排序 | 调整已有清单顺序，修改清单排序方式，同步主任务、子任务及新事项的手动顺序 | ✅ |
| 排序 | 保留新建清单在侧边栏中的插入位置 | ❌ |
| 最近删除 | 恢复和永久删除提醒事项 | ✅ |
| 模板 | 通过 iCloud 同步和共享模板本身 | ❌ |
| 共享与协作 | 显示来自 iCloud 的共享清单标识，但暂不支持邀请协作、分配任务和查看「分配给我」 | ❌ |

分栏视图、分区折叠和内置智能清单的显隐排序保存在本机，置顶清单与置顶顺序会同步到 iCloud。用模板新建的清单可以同步，模板本身不会传给 iCloud。

## 怎么连接 iCloud？

1. 首次打开应用时，跟随提示完成配置即可。
2. 如需之后再设置，可打开「设置 → iCloud 提醒事项」并登录 Apple 账号。登录通过 SRP 协议直连 Apple 官方服务器（密码不以明文传输），会话凭证仅加密保存在本机，不经过任何第三方服务器。稍等片刻即可查看从 iCloud 获取的清单和提醒。
3. 可按需选择「双向同步」「仅从 iCloud 下载」或「仅上传到 iCloud」。

首次登录若本机已有重要清单，建议先在「设置 → 跨设备同步 → 备份与恢复」导出备份，并按提示选择「与本地提醒合并」（不会自动上传旧的本地清单，之后可在同步页手动迁移）。

断网期间的修改会保存在本机并在联网后重试；关闭同步或处于「仅从 iCloud 下载」期间的新修改和新建清单也会按当前账号暂存在本机，重新开启同步或切回「双向同步」/「仅上传到 iCloud」后会自动补传。可在同步页的「待同步与失败明细」查看排队或失败的修改。

**注意：** 把提醒从 iCloud 清单移到纯本地清单时，云端原件也可能被删除。想在本地留副本，请保留原件，另建一条。

[查看已知同步问题和修复计划](../icloud-reminders-upload-plan.zh-CN.md)

<details>
<summary>苹果官方功能说明</summary>

- [提醒详情](https://support.apple.com/zh-cn/guide/iphone/iphec7a1de82/ios) · [时间和重复规则](https://support.apple.com/zh-cn/guide/reminders/remnd4b206fb/mac) · [地点和车辆提醒](https://support.apple.com/zh-cn/guide/reminders/remndc729e28/mac) · [完成事项和小组件](https://support.apple.com/zh-cn/guide/iphone/iph3fb74d597/ios) · [最近删除](https://support.apple.com/zh-cn/guide/iphone/iph51b488c05/ios)
- [清单和群组](https://support.apple.com/zh-cn/guide/iphone/iph2c6cf708e/ios) · [批量编辑、分区和排序](https://support.apple.com/zh-cn/guide/iphone/iph82596cb20/ios) · [购物清单](https://support.apple.com/zh-cn/guide/iphone/iph80ba26e1f/ios) · [模板](https://support.apple.com/zh-cn/guide/iphone/iph3735c6147/ios) · [打印](https://support.apple.com/zh-cn/guide/iphone/iph46445b490/ios)
- [搜索](https://support.apple.com/zh-cn/guide/iphone/iphd82e33605/ios) · [标签和图标](https://support.apple.com/zh-cn/119953) · [智能清单](https://support.apple.com/zh-cn/guide/iphone/iphe882772ed/ios) · [共享和分配](https://support.apple.com/zh-cn/guide/iphone/iph2a8f9121e/ios)

</details>

## 从源码安装

支持 Android 10 及以上的 ARM64 和 x86_64 设备。准备好 JDK 21、Android SDK 37、NDK 27.1.12297006、CMake 3.22.1 和稳定版 Rust，设置好 `ANDROID_HOME`，在项目根目录运行以下命令。

```sh
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.1.12297006"
rustup target add aarch64-linux-android x86_64-linux-android
cargo install cargo-ndk --locked
./gradlew :todo:assembleDebug :wear:assembleDebug
```

- [Android](../../todo/) · `todo/build/outputs/apk/debug/todo-debug.apk`
- [Wear OS](../../wear/) · `wear/build/outputs/apk/debug/wear-debug.apk`

## 项目来源

[Android 应用](../../todo/) 使用 Kotlin、Jetpack Compose 和 [Glasmio](../glasmio.zh-CN.md)。[iCloud 同步引擎](../../rust/crates/quince-mobile/README.md)基于 [Skykeep](https://github.com/YashwanthKamireddi/Skykeep) 开发。Reminders 是第三方应用，通过 Apple 的[非公开网页接口](../../rust/crates/quince-icloud/README.md)连接 iCloud。接口变化可能影响同步。

[仓库许可证（GPL-3.0）](../../LICENSE) · [Glasmio 许可证（Apache-2.0）](../../licenses/Apache-2.0.txt) · [第三方声明](../../THIRD_PARTY_NOTICES.md)
