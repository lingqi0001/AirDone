<p align="center">
  <img src="../images/chrono/reminders.png" width="128" height="128" alt="">
  <img src="../images/chrono/notes.png" width="128" height="128" alt="">
  <img src="../images/chrono/calendar.png" width="128" height="128" alt="">
  <img src="../images/chrono/photos.png" width="128" height="128" alt="">
</p>

<h1 align="center">AirDone</h1>

<p align="center">
  <strong>在 Android 上用和蘋果「提醒事項」一樣的介面編輯，所有內容即時同步到你的 Apple 裝置。</strong>
</p>

<p align="center"><a href="../../README.md">English</a> · <a href="README.zh-CN.md">简体中文</a> · <strong>繁體中文</strong> · <a href="README.ja.md">日本語</a> · <a href="README.es.md">Español</a> · <a href="README.ko.md">한국어</a> · <a href="README.it.md">Italiano</a> · <a href="README.fr.md">Français</a> · <a href="README.ar.md">العربية</a> · <a href="README.nl.md">Nederlands</a> · <a href="README.de.md">Deutsch</a></p>

<p align="center">
  <img src="https://img.shields.io/badge/built%20with-Kotlin%20%C2%B7%20Rust-2e9ef7?style=flat-square&logo=rust&logoColor=white&labelColor=1d1f21" alt="built with Kotlin · Rust">
  <a href="https://github.com/lingqi0001/AirDone/releases/latest"><img src="https://img.shields.io/github/v/release/lingqi0001/AirDone?style=flat-square&color=2e9ef7&labelColor=1d1f21&label=release" alt="release"></a>
  <img src="https://img.shields.io/badge/platforms-Android%20%C2%B7%20Wear%20OS-2e9ef7?style=flat-square&labelColor=1d1f21" alt="platforms Android · Wear OS">
  <a href="../../LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-2e9ef7?style=flat-square&labelColor=1d1f21" alt="license GPL-3.0"></a>
</p>

<p align="center">
  <a href="https://github.com/lingqi0001/AirDone/releases/download/v0.1.1/chrono-reminders-0.1.1-10010.apk"><img src="../images/chrono/download-android.svg" width="40%" alt="下載 Android 安裝檔（APK）"></a>
  <a href="https://github.com/lingqi0001/AirDone/releases/latest/download/Reminders-Wear-OS.apk"><img src="../images/chrono/download-wear-os.svg" width="40%" alt="下載 Wear OS 安裝檔（APK）"></a>
  <br>
  <sub>APK · Android 10+ &nbsp; · &nbsp; Wear OS 3+</sub>
</p>

<table align="center">
  <tr>
    <td align="center" width="33%"><img src="../images/chrono/demo-home-scroll.webp" width="220" alt="首頁捲動與標籤"><br><sub>首頁與標籤</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-list-reorder.webp" width="220" alt="拖曳重排清單"><br><sub>清單重排</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-grid-reorder.webp" width="220" alt="拖曳重排首頁卡片"><br><sub>卡片重排</sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="../images/chrono/demo-task-drag.webp" width="220" alt="跨分區拖曳提醒"><br><sub>跨分區拖曳</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-indent-swipe.webp" width="220" alt="右滑縮排與左滑操作"><br><sub>縮排與側滑</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-context-menu.webp" width="220" alt="液態玻璃串聯長按選單"><br><sub>長按選單</sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="../images/chrono/demo-inline-edit.webp" width="220" alt="內嵌快捷編輯卡片"><br><sub>快捷編輯卡片</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-details-picker.webp" width="220" alt="詳情頁日曆時間與重複規則"><br><sub>詳情與選擇器</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-smart-sort.webp" width="220" alt="智慧清單即時排序"><br><sub>智慧排序</sub></td>
  </tr>
</table>

## Android 版能做什麼？

### 新增與管理提醒事項

| 類型 | 細項功能 | 是否支援 |
| --- | --- | :---: |
| 提醒事項 | 新增、編輯、完成、取消完成和刪除 | ✅ |
| 詳細資訊 | 編輯標題與備註，加入網址 | ✅ |
| 旗標與優先順序 | 加入或移除旗標，設定高、中、低優先順序 | ✅ |
| 照片 | 拍照、從相簿加入圖片和移除圖片 | ✅ |
| 文件 | 直接掃描紙本文件作為附件 | ❌ |
| 子任務 | 新增、編輯、展開和收合子任務 | ✅ |
| 子任務 | 拖曳調整順序，縮排為子任務或移回頂層 | ✅ |
| 批次編輯 | 一次為多筆提醒設定日期、時間、標籤、旗標和優先順序 | ✅ |
| 批次操作 | 多選後移動到其他列表或分區、標記完成或刪除 | ✅ |
| 已完成 | 顯示、隱藏和清除已完成的提醒事項 | ✅ |
| 最近刪除 | 檢視近 30 天刪除的提醒，單筆或批次還原和永久刪除 | ✅ |
| 主畫面小工具 | 選擇列表，在主畫面檢視和勾選提醒 | ✅ |
| 列印 | 列印列表和其中的提醒事項 | ✅ |

### 時間、重複與地點

| 類型 | 細項功能 | 是否支援 |
| --- | --- | :---: |
| 日期與時間 | 設定截止日期、具體時間或全天提醒 | ✅ |
| 時區 | 設定提醒時選擇時區 | ✅ |
| 提前提醒 | 在到期前幾分鐘、幾小時或幾天收到通知 | ✅ |
| 緊急提醒 | 到點響鈴，在鬧鐘畫面選擇稍後提醒、完成或停止 | ✅ |
| 重複 | 每小時、每天、每週、每月、每年、工作日或週末重複 | ✅ |
| 自訂重複 | 設定重複間隔、每週哪幾天重複和結束日期 | ✅ |
| 自訂重複 | 指定每月的日期、每年的月份，或按「每月最後一個工作日」等規則重複 | ✅ |
| 地點 | 搜尋並選擇地點，設定抵達、離開、上車或下車時提醒 | ✅ |
| 地點 | 由 Android 手機在抵達、離開或上下車時自動發出通知 | ❌ |
| 傳送訊息時提醒 | 選擇聯絡人，在傳送訊息給對方時自動收到提醒 | ❌ |

緊急提醒需要 Android 的鬧鐘與通知權限。地點條件可以傳送至 iCloud。如果你依賴抵達或離開通知，請在 Apple 裝置上確認定位權限和提醒設定。

### 列表、分區與範本

| 類型 | 細項功能 | 是否支援 |
| --- | --- | :---: |
| 我的列表 | 建立、重新命名和刪除列表，選擇顏色和圖示 | ✅ |
| 列表外觀 | 選擇常用 Emoji 或從鍵盤輸入自訂 Emoji 作為列表圖示 | ✅ |
| 我的列表 | 拖曳排序列表，置頂和取消置頂 | ✅ |
| 群組 | 建立、重新命名和刪除群組，或將一個列表拖曳到另一個上方來建立群組 | ✅ |
| 分區 | 建立、重新命名、排序、刪除、展開和收合分區 | ✅ |
| 檢視方式 | 在列表檢視與分欄檢視之間切換 | ✅ |
| 排序 | 手動拖曳排序，或依截止日期、建立日期、優先順序或標題正反排序 | ✅ |
| 購物列表 | 建立購物列表，或將現有的一般列表轉換為購物列表 | ✅ |
| 購物分類 | 自動依類別整理商品，並記住手動調整的分類偏好 | ✅ |
| 範本 | 將列表儲存為範本，可選擇是否包含已完成項目 | ✅ |
| 範本 | 從範本建立列表，編輯和刪除範本 | ✅ |

### 搜尋、標籤與智慧型列表

| 類型 | 細項功能 | 是否支援 |
| --- | --- | :---: |
| 搜尋 | 在所有列表或單一列表中搜尋標題、備註、標籤和網址 | ✅ |
| 搜尋 | 在搜尋結果中顯示或隱藏已完成項目 | ✅ |
| 標籤 | 加入多個標籤、重新命名、從項目移除或刪除標籤 | ✅ |
| 標籤瀏覽器 | 瀏覽所有帶標籤的提醒，或依所選標籤篩選 | ✅ |
| 內建智慧型列表 | 今天、即將到來、全部、旗標、緊急和已完成 | ✅ |
| 內建智慧型列表 | 在單一「購物」智慧型列表中彙整所有購物列表的商品 | ❌ |
| 今天與即將到來 | 在「今天」檢視今天到期和已逾期的提醒，在「即將到來」依日期瀏覽排程 | ✅ |
| 主頁 | 以統一兩欄格線顯示、隱藏和拖曳重排內建智慧型列表與置頂列表 | ✅ |
| 自訂智慧型列表 | 依標籤、日期、時段、地點、旗標、優先順序和列表篩選 | ✅ |
| 組合篩選 | 符合任一或全部條件，包含或排除指定標籤和列表 | ✅ |
| 日期篩選 | 指定某日、日期範圍、相對時間段或無日期的提醒 | ✅ |
| 轉換列表 | 將非預設、非共享的一般或購物列表單向轉換為智慧型列表，遷移提醒並自動加標籤 | ✅ |

## 哪些變更會傳回 iCloud？

本表僅涵蓋 **Android → iCloud**。例如，你可以在手機上切換分欄檢視或儲存範本，但這些只保留在本機，不會同步到 Mac。✅ 表示已實作上傳支援，❌ 表示尚未支援或不可靠。結果依據程式碼核對，部分項目仍需以實際 iCloud 帳號逐項測試。

| 類型 | 細項功能 | 是否支援 |
| --- | --- | :---: |
| 提醒事項 | 建立、編輯、完成、取消完成、刪除，以及在 iCloud 列表之間移動 | ✅ |
| 詳細資訊 | 標題、備註、標籤、旗標、優先順序和緊急狀態 | ✅ |
| 附件 | 加入、編輯或移除一個網址，加入或移除圖片 | ✅ |
| 日期與重複 | 截止日期、時間、全天狀態、重複規則和結束日期 | ✅ |
| 時區 | 設定、變更或清除定時提醒的時區並同步至 iCloud | ✅ |
| 提前提醒 | 設定或清除提前提醒（需先從同一帳號讀取一筆已有的提前提醒識別碼） | ✅ |
| 地點 | 儲存地點與抵達、離開或上下車觸發條件 | ✅ |
| 子任務 | 建立與編輯子任務、更換父任務或移回頂層 | ✅ |
| 列表 | 建立、重新命名、刪除、置頂、取消置頂及調整置頂順序，切換一般和購物列表 | ✅ |
| 列表外觀 | 預設顏色、支援的符號和 Emoji 圖示（未對應的本機圖示會保留雲端原圖示） | ✅ |
| 群組 | 建立、重新命名和刪除群組，在群組之間移動一般列表 | ✅ |
| 分區 | 建立、重新命名、刪除和排序分區，在分區之間移動項目 | ✅ |
| 智慧型列表 | 建立、編輯和刪除自訂智慧型列表，將一般或購物列表轉換為智慧型列表，更新篩選條件與排序方式 | ✅ |
| 排序 | 調整現有列表順序、變更排序模式，同步未完成提醒、子任務與新項目的手動順序 | ✅ |
| 排序 | 保留新建列表在側邊欄中的精確位置 | ❌ |
| 最近刪除 | 還原和永久刪除提醒事項 | ✅ |
| 範本 | 透過 iCloud 同步和分享範本本身 | ❌ |
| 共享與協作 | 顯示來自 iCloud 的共享列表標記，但暫不支援邀請協作者、指派提醒或檢視「指派給我」 | ❌ |

分欄檢視、收合分區與內建智慧型列表的顯示設定只保留在手機本機，置頂列表與置頂順序則會同步至 iCloud。從範本建立的列表可以同步至 iCloud，範本本身不會同步至 iCloud。

## 如何連接 iCloud？

1. 首次開啟應用程式時，依照引導提示完成設定即可。
2. 也可以之後在「**設定 → iCloud 提醒事項**」中登入 Apple 帳號。登入過程透過 SRP 協定直連 Apple 伺服器（密碼絕不以明文傳送），工作階段憑證僅加密儲存在本機裝置上，不經過任何第三方伺服器。驗證完成後，你的 iCloud 列表和提醒很快就會顯示。
3. 依需求選擇「**雙向同步**」、「**僅下載**」或「**僅上傳**」。

若登入前本機已有重要列表，建議先在「**設定 → 跨裝置同步 → 備份與還原**」匯出備份，並選擇「**與本機提醒合併**」（原有的本機列表不會自動上傳，之後可隨時在同步頁面手動遷移）。

離線期間的編輯會保留在本機，重新連線後自動重試。在關閉同步或處於「**僅下載**」模式期間的新修改與新建列表，也會依目前帳號排隊暫存在本機，重新開啟同步或切回「**雙向同步**」或「**僅上傳**」後自動補傳。可在「**待同步與失敗變更**」查看尚未完成或失敗的項目。

**注意：** 將 iCloud 提醒移動到純本機列表可能會刪除 iCloud 上的原件。如果想保留本機副本，請保留原件，另外在本機列表中新建一筆提醒。

[查看已知同步問題與修復計畫（簡體中文）](../icloud-reminders-upload-plan.zh-CN.md)

<details>
<summary>蘋果官方功能指南</summary>

- [提醒事項詳細資訊](https://support.apple.com/zh-tw/guide/iphone/iphec7a1de82/ios) · [日期與重複](https://support.apple.com/zh-tw/guide/reminders/remnd4b206fb/mac) · [地點與車輛提醒](https://support.apple.com/zh-tw/guide/reminders/remndc729e28/mac) · [完成項目與小工具](https://support.apple.com/zh-tw/guide/iphone/iph3fb74d597/ios) · [最近刪除](https://support.apple.com/zh-tw/guide/iphone/iph51b488c05/ios)
- [列表與群組](https://support.apple.com/zh-tw/guide/iphone/iph2c6cf708e/ios) · [批次編輯、分區與排序](https://support.apple.com/zh-tw/guide/iphone/iph82596cb20/ios) · [購物列表](https://support.apple.com/zh-tw/guide/iphone/iph80ba26e1f/ios) · [範本](https://support.apple.com/zh-tw/guide/iphone/iph3735c6147/ios) · [列印](https://support.apple.com/zh-tw/guide/iphone/iph46445b490/ios)
- [搜尋](https://support.apple.com/zh-tw/guide/iphone/iphd82e33605/ios) · [標籤與圖示](https://support.apple.com/zh-tw/119953) · [智慧型列表](https://support.apple.com/zh-tw/guide/iphone/iphe882772ed/ios) · [共享與指派](https://support.apple.com/zh-tw/guide/iphone/iph2a8f9121e/ios)

</details>

## 從原始碼建置

Reminders 支援 Android 10 及以上的 ARM64 與 x86_64 裝置。請先安裝 JDK 21、Android SDK 37、NDK 27.1.12297006、CMake 3.22.1 與穩定版 Rust，設定好 `ANDROID_HOME`，並在專案根目錄執行以下指令。

```sh
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.1.12297006"
rustup target add aarch64-linux-android x86_64-linux-android
cargo install cargo-ndk --locked
./gradlew :todo:assembleDebug :wear:assembleDebug
```

- [Android](../../todo/) · `todo/build/outputs/apk/debug/todo-debug.apk`
- [Wear OS](../../wear/) · `wear/build/outputs/apk/debug/wear-debug.apk`

## 致謝

[Android 應用程式](../../todo/) 使用 Kotlin、Jetpack Compose 與 [Glasmio](../glasmio.zh-CN.md)。[iCloud 同步引擎](../../rust/crates/quince-mobile/README.md) 基於 [Skykeep](https://github.com/YashwanthKamireddi/Skykeep) 開發。Reminders 是獨立的第三方應用程式，透過 Apple 的[非公開網頁端點](../../rust/crates/quince-icloud/README.md)連接 iCloud，端點變動可能會影響同步功能。

[專案授權條款（GPL-3.0）](../../LICENSE) · [Glasmio 授權條款（Apache-2.0）](../../licenses/Apache-2.0.txt) · [第三方聲明](../../THIRD_PARTY_NOTICES.md)
