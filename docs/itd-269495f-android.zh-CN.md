# ITD 269495f 与安卓实现对照

对比范围为 ios-integration 的 dd4ca6c 到 269495f。安卓代码位于 todo/src/main/java/com/todo/app。

| ITD 变化 | 安卓处理 | 主要代码 |
| --- | --- | --- |
| 设置入口、显示、标签栏和启动选项 | 系统日历与跨设备同步置顶，语言归入显示，标签数量直接可调，提供通知和闹钟权限入口 | AboutScreens.kt |
| 同步首页、最近备份时间 | 局域网和云同步卡片在本页展开，保留 Wear OS 和网页同步。仅在文件导出成功后更新本机时间 | TodoSyncScreen.kt |
| 局域网连接 | 连接限时 12 秒，握手读取限时 15 秒，支持主动关闭会话。取消不会回滚已完成的写入 | LanSyncManager.kt、LanSyncSection.kt |
| 课程、调色、四象限、导航 | 课程分组及相对日期、带名称的 13 组颜色、按视口分配高度、二级页收起底栏 | CourseScreens.kt、UnifiedColorPicker.kt、QuadrantScreen.kt、MainActivity.kt |
| 封面、卡片背景和四周背景 | 卡片背景保存在每个样式的底层，四周背景按条目共享。间歇计时在编辑页选背景，保留接收的装饰层 | CardBackgrounds.kt、CountdownCardEdit.kt、CountdownDetail.kt、IntervalScreens.kt、ZineEditor.kt |
| 海报和手记 | 封面显示皮肤菜单，顶部海报读取同一份背景，圆形贴纸按底板比例缩放 | HomePosterCarousel.kt、CountdownJournal.kt |
| 分享和返回动画 | 沿用 Android 系统分享及已有的海报交接动画。动画单测不覆盖真机合成效果 | CountdownDetail.kt、PosterHandoverTest.kt |

## 跨设备数据约定

- 倒数日使用既有样式名。间歇计时使用 interval，四周背景使用 surround。三个入口共用 countdownOverlays 及局域网媒体传输。
- card-bg 是保留的照片层 ID，排列在装饰之前。更换或清除时保留其他层及其顺序。四周背景照片层的 ID 为 surround。
- 开启图片同步才会传输照片和配套动态视频。原图模式使用已有 LiveMotion 播放器，滤镜模式保留静态效果。
- 旧版安卓 cardDesk 数据可读取。编辑时写入通用背景记录。CardDeskTest 覆盖键名、旧数据、纸张颜色及装饰顺序。

## 实机验收

1. 安卓与 iOS 各创建一张倒数日卡片和一个间歇计时，选不同的背景与四周背景，开图片同步，双向同步后重启核对。再只清除卡片背景，确认贴纸和四周背景仍在。
2. 尝试在连接及配对确认时取消，随后重连。对端挂起时检查等待提示和恢复。
3. 在手机、平板上检查设置分组、色系滚动及换行、四象限滚动、二级页返回、海报收起和图片分享。
4. 分别完成和取消一次文件备份，检查最近导出时间只在成功后更新。

## 平台差异

苹果日历和提醒事项、iCloud、Mac、WatchOS、签名与 App Store 更新检查不直接移植。安卓仍使用系统日历、原有云同步与 Wear OS。没有引入新的安卓商店版本来源。Zine 翻页渲染与媒体哈希缓存未按 Swift 实现重写。
