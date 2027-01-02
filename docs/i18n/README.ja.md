<p align="center">
  <img src="../images/chrono/reminders.png" width="128" height="128" alt="">
  <img src="../images/chrono/notes.png" width="128" height="128" alt="">
  <img src="../images/chrono/calendar.png" width="128" height="128" alt="">
  <img src="../images/chrono/photos.png" width="128" height="128" alt="">
</p>

<h1 align="center">AirDone</h1>

<p align="center">
  <strong>Apple のリマインダーと同じ UI で Android から編集し、Apple デバイスですぐに確認できます。</strong>
</p>

<p align="center"><a href="../../README.md">English</a> · <a href="README.zh-CN.md">简体中文</a> · <a href="README.zh-TW.md">繁體中文</a> · <strong>日本語</strong> · <a href="README.es.md">Español</a> · <a href="README.ko.md">한국어</a> · <a href="README.it.md">Italiano</a> · <a href="README.fr.md">Français</a> · <a href="README.ar.md">العربية</a> · <a href="README.nl.md">Nederlands</a> · <a href="README.de.md">Deutsch</a></p>

<p align="center">
  <img src="https://img.shields.io/badge/built%20with-Kotlin%20%C2%B7%20Rust-2e9ef7?style=flat-square&logo=rust&logoColor=white&labelColor=1d1f21" alt="built with Kotlin · Rust">
  <a href="https://github.com/lingqi0001/AirDone/releases/latest"><img src="https://img.shields.io/github/v/release/lingqi0001/AirDone?style=flat-square&color=2e9ef7&labelColor=1d1f21&label=release" alt="release"></a>
  <img src="https://img.shields.io/badge/platforms-Android%20%C2%B7%20Wear%20OS-2e9ef7?style=flat-square&labelColor=1d1f21" alt="platforms Android · Wear OS">
  <a href="../../LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-2e9ef7?style=flat-square&labelColor=1d1f21" alt="license GPL-3.0"></a>
</p>

<p align="center">
  <a href="https://github.com/lingqi0001/AirDone/releases/download/v0.1.1/chrono-reminders-0.1.1-10010.apk"><img src="../images/chrono/download-android.svg" width="40%" alt="Android 版をダウンロード（APK）"></a>
  <a href="https://github.com/lingqi0001/AirDone/releases/latest/download/Reminders-Wear-OS.apk"><img src="../images/chrono/download-wear-os.svg" width="40%" alt="Wear OS 版をダウンロード（APK）"></a>
  <br>
  <sub>APK · Android 10+ &nbsp; · &nbsp; Wear OS 3+</sub>
</p>

<table align="center">
  <tr>
    <td align="center" width="33%"><img src="../images/chrono/demo-home-scroll.webp" width="220" alt="ホーム画面とタグ"><br><sub>ホームとタグ</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-list-reorder.webp" width="220" alt="リストのドラッグ並べ替え"><br><sub>リスト並べ替え</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-grid-reorder.webp" width="220" alt="スマートリストの並べ替え"><br><sub>グリッド並べ替え</sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="../images/chrono/demo-task-drag.webp" width="220" alt="セクション間ドラッグ"><br><sub>セクション間移動</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-indent-swipe.webp" width="220" alt="インデントとスワイプ操作"><br><sub>インデント＆スワイプ</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-context-menu.webp" width="220" alt="コンテキストメニュー"><br><sub>長押しメニュー</sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="../images/chrono/demo-inline-edit.webp" width="220" alt="インライン編集カード"><br><sub>クイック編集</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-details-picker.webp" width="220" alt="詳細・カレンダー・繰り返し"><br><sub>詳細＆ピッカー</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-smart-sort.webp" width="220" alt="スマートリストの並べ替え"><br><sub>スマート並べ替え</sub></td>
  </tr>
</table>

## Android でできること

### リマインダーの追加と管理

| 種類 | 機能 | 対応状況 |
| --- | --- | :---: |
| リマインダー | リマインダーの作成、編集、完了、未完了に戻す、削除 | ✅ |
| 詳細 | タイトルとメモの編集、URL の追加 | ✅ |
| フラグと優先順位 | フラグの設定・解除、優先順位（高・中・低）の設定 | ✅ |
| 写真 | 写真の撮影、ギャラリーからの添付、削除 | ✅ |
| 書類 | 書類を直接スキャンしてリマインダーに添付 | ❌ |
| サブタスク | サブタスクの追加、編集、展開、折りたたみ | ✅ |
| サブタスク | ドラッグでの並び替え、親タスクへのインデント、トップレベルへの移動 | ✅ |
| 一括編集 | 複数のリマインダーの日付・時刻・タグ・フラグ・優先順位をまとめて設定 | ✅ |
| 一括操作 | 選択したリマインダーを別のリストやセクションに移動、完了、削除 | ✅ |
| 完了済み | 完了済みリマインダーの表示、非表示、消去 | ✅ |
| 最近削除した項目 | 過去 30 日間に削除した項目を確認し、個別または一括で復元・完全削除 | ✅ |
| ホーム画面ウィジェット | リストを選択してホーム画面でリマインダーを表示・チェック | ✅ |
| プリント | リストとリマインダーをプリント | ✅ |

### 日時、繰り返し、場所

| 種類 | 機能 | 対応状況 |
| --- | --- | :---: |
| 日付と時刻 | 期限日、特定の時刻、終日リマインダーの設定 | ✅ |
| タイムゾーン | リマインダー設定時にタイムゾーンを選択 | ✅ |
| 事前リマインダー | 期限の数分前・数時間前・数日前に通知 | ✅ |
| 緊急リマインダー | 期限にアラームを鳴らし、スヌーズ・完了・停止を選択 | ✅ |
| 繰り返し | 毎時、毎日、毎週、毎月、毎年、平日、週末の繰り返し | ✅ |
| カスタム繰り返し | 間隔、曜日の指定、終了日の設定 | ✅ |
| カスタム繰り返し | 毎月の日付、毎年の月、「毎月の最終平日」などのルール指定 | ✅ |
| 場所 | 場所を検索して到着・出発・乗車・降車の条件を設定 | ✅ |
| 場所 | 到着・出発・乗降時に Android で通知をトリガー | ❌ |
| メッセージの送信時 | 連絡先を選び、メッセージ送信時に通知を受け取る | ❌ |

緊急アラートには Android のアラームと通知の権限が必要です。場所の条件は iCloud に送信できます。到着・出発通知を利用する場合は、Apple デバイス側で位置情報アクセスとリマインダー設定を確認してください。

### リスト、セクション、テンプレート

| 種類 | 機能 | 対応状況 |
| --- | --- | :---: |
| マイリスト | リストの作成、名前変更、削除、カラーとアイコンの選択 | ✅ |
| 外観 | クイック絵文字の選択、またはキーボードから任意の絵文字をリストアイコンに設定 | ✅ |
| マイリスト | ドラッグでのリスト並び替え、ピン留め・ピン留め解除 | ✅ |
| グループ | グループの作成、名前変更、削除、リスト同士をドラッグしてグループ化 | ✅ |
| セクション | セクションの作成、名前変更、並び替え、削除、展開・折りたたみ | ✅ |
| 表示 | リスト表示とカラム表示の切り替え | ✅ |
| 並び替え | ドラッグでの手動並び替え、または期限・作成日・優先順位・タイトルでの昇順/降順並び替え | ✅ |
| 買い物 | 買い物リストの作成、または標準リストからの変換 | ✅ |
| 買い物カテゴリ | 買い物項目を自動でカテゴリ分類し、手動修正を記憶 | ✅ |
| テンプレート | 完了済み項目を含める・含めないを選んでリストをテンプレート保存 | ✅ |
| テンプレート | テンプレートからリストを作成、テンプレートの編集と削除 | ✅ |

### 検索、タグ、スマートリスト

| 種類 | 機能 | 対応状況 |
| --- | --- | :---: |
| 検索 | すべてのリストまたは現在のリスト内でタイトル、メモ、タグ、URL を検索 | ✅ |
| 検索 | 検索結果に完了済みリマインダーを含める・隠す | ✅ |
| タグ | 複数タグの追加、名前変更、項目からの削除、タグ自体の削除 | ✅ |
| タグブラウザ | タグ付きリマインダーの一覧表示、選択したタグでの絞り込み | ✅ |
| 内蔵スマートリスト | 今日、今後、すべて、フラグ付き、緊急、完了済み | ✅ |
| 内蔵スマートリスト | すべての買い物リストの項目を 1 つの「買い物」スマートリストに集約 | ❌ |
| 今日と今後 | 「今日」で当日期限と期限切れを確認、「今後」で日付別に予定を確認 | ✅ |
| ホーム | 内蔵スマートリストとピン留めリストを統一された 2 列グリッドで表示・非表示・並び替え | ✅ |
| カスタムスマートリスト | タグ、日付、時間帯、場所、フラグ、優先順位、リストで絞り込み | ✅ |
| 複合フィルタ | いずれかまたはすべての条件に一致、特定のタグやリストの包含・除外 | ✅ |
| 日付フィルタ | 特定の日付、範囲、相対期間、日付なしのリマインダーを指定 | ✅ |
| リストの変換 | デフォルト・共有以外のリストをスマートリストへ変換し、リマインダー移動と自動タグ付けを実行 | ✅ |

## iCloud に反映される変更

この表は **Android → iCloud** の同期を対象としています。たとえば、スマートフォン上でカラム表示に切り替えたりテンプレートを保存したりしても、それらはローカルにとどまり Mac には引き継がれません。✅ はアップロード対応済み、❌ は未対応または不安定であることを示します。コードに基づいた内容であり、一部は実際の iCloud アカウントでの検証が必要です。

| 種類 | 機能 | 対応状況 |
| --- | --- | :---: |
| リマインダー | 作成、編集、完了、未完了に戻す、削除、iCloud リスト間の移動 | ✅ |
| 詳細 | タイトル、メモ、タグ、フラグ、優先順位、緊急ステータス | ✅ |
| 添付ファイル | URL（1件）の追加・編集・削除、画像の追加・削除 | ✅ |
| 日時と繰り返し | 期限日、時刻、終日設定、繰り返しルール、終了日 | ✅ |
| タイムゾーン | 時刻指定リマインダーのタイムゾーン設定・変更・解除と iCloud 同期 | ✅ |
| 事前リマインダー | 既存の事前通知からアカウント識別子を読み取った後の設定・解除 | ✅ |
| 場所 | 場所と到着・出発条件、または乗降トリガーの保存 | ✅ |
| サブタスク | サブタスクの作成・編集、親タスクの変更、トップレベルへの移動 | ✅ |
| リスト | 作成、名前変更、削除、ピン留め・解除とピン留め順の変更、標準/買い物リスト切り替え | ✅ |
| 外観 | プリセットカラー、対応シンボル、絵文字アイコン（未対応のローカルアイコンはクラウド側を維持） | ✅ |
| グループ | グループの作成・名前変更・削除、グループ間の標準リスト移動 | ✅ |
| セクション | セクションの作成・名前変更・削除・並び替え、セクション間の項目移動 | ✅ |
| スマートリスト | カスタムスマートリストの作成・編集・削除、標準/買い物リストからの変換、フィルタと並び順の更新 | ✅ |
| 並び順 | 既存リストの並び替え、並び替えモードの変更、未完了リマインダー・サブタスク・新規項目の手動順同期 | ✅ |
| 並び順 | 新規作成したリストのサイドバー上の正確な位置を保持 | ❌ |
| 最近削除した項目 | リマインダーの復元と完全削除 | ✅ |
| テンプレート | iCloud 経由でのテンプレート同期と共有 | ❌ |
| 共同作業 | iCloud の共有リストバッジ表示には対応（共同編集者の招待、割り当て、「自分に割り当て」表示は未対応） | ❌ |

カラム表示、セクションの折りたたみ状態、内蔵スマートリストの表示設定は端末ローカルに保存されますが、ピン留めリストとその順番は iCloud に同期されます。テンプレートから作成したリストは iCloud に同期できますが、テンプレート自体は同期されません。

## iCloud との接続方法

1. アプリを初めて開いたときに、セットアップ案内に従って設定します。
2. 後から設定する場合は、**設定 → iCloud リマインダー**で Apple Account にサインインします。サインインは SRP を用いて Apple のサーバーに直接接続し（パスワードが平文で送信されることはありません）、セッション認証情報は第三者サーバーを経由せず端末内に暗号化保存されます。認証後、まもなく iCloud のリストとリマインダーが表示されます。
3. **双方向**、**ダウンロードのみ**、**アップロードのみ**のいずれかを選択します。

サインイン前に大切なローカルリストがある場合は、**設定 → デバイス間で同期 → バックアップと復元**からバックアップをエクスポートし、**ローカルリマインダーと統合**を選択してください（既存のローカルリストは自動アップロードされず、同期画面からいつでも移行できます）。

オフライン中に行った編集は端末に保持され、再接続時に再試行されます。同期がオフまたは**ダウンロードのみ**の間の変更や新規リストもアカウント単位でローカルにキュー保存され、同期を再度有効にするか**双方向**／**アップロードのみ**に切り替えると自動的にアップロードされます。未送信や失敗した変更は**保留中・失敗した変更**で確認できます。

**注意:** iCloud のリマインダーをローカル専用リストへ移動すると、iCloud 上の元の項目が削除されることがあります。ローカルにコピーを残したい場合は、元の項目をそのままにしてローカルリストに新しく作成してください。

[既知の同期の問題と修正計画（中国語）](../icloud-reminders-upload-plan.zh-CN.md)

<details>
<summary>Apple 公式機能ガイド</summary>

- [リマインダーの詳細](https://support.apple.com/ja-jp/guide/iphone/iphec7a1de82/ios) · [日付と繰り返し](https://support.apple.com/ja-jp/guide/reminders/remnd4b206fb/mac) · [場所と車のアラート](https://support.apple.com/ja-jp/guide/reminders/remndc729e28/mac) · [完了とウィジェット](https://support.apple.com/ja-jp/guide/iphone/iph3fb74d597/ios) · [最近削除した項目](https://support.apple.com/ja-jp/guide/iphone/iph51b488c05/ios)
- [リストとグループ](https://support.apple.com/ja-jp/guide/iphone/iph2c6cf708e/ios) · [一括編集・セクション・並び替え](https://support.apple.com/ja-jp/guide/iphone/iph82596cb20/ios) · [買い物リスト](https://support.apple.com/ja-jp/guide/iphone/iph80ba26e1f/ios) · [テンプレート](https://support.apple.com/ja-jp/guide/iphone/iph3735c6147/ios) · [プリント](https://support.apple.com/ja-jp/guide/iphone/iph46445b490/ios)
- [検索](https://support.apple.com/ja-jp/guide/iphone/iphd82e33605/ios) · [タグとアイコン](https://support.apple.com/ja-jp/119953) · [スマートリスト](https://support.apple.com/ja-jp/guide/iphone/iphe882772ed/ios) · [共有と割り当て](https://support.apple.com/ja-jp/guide/iphone/iph2a8f9121e/ios)

</details>

## ソースからのビルド

Reminders は Android 10 以降の ARM64 および x86_64 デバイスで動作します。JDK 21、Android SDK 37、NDK 27.1.12297006、CMake 3.22.1、安定版 Rust をインストールし、`ANDROID_HOME` を設定したうえでリポジトリのルートから次のコマンドを実行します。

```sh
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.1.12297006"
rustup target add aarch64-linux-android x86_64-linux-android
cargo install cargo-ndk --locked
./gradlew :todo:assembleDebug :wear:assembleDebug
```

- [Android](../../todo/) · `todo/build/outputs/apk/debug/todo-debug.apk`
- [Wear OS](../../wear/) · `wear/build/outputs/apk/debug/wear-debug.apk`

## クレジット

[Android アプリ](../../todo/)は Kotlin、Jetpack Compose、[Glasmio](../glasmio.md) で構築されています。[iCloud 同期エンジン](../../rust/crates/quince-mobile/README.md)は [Skykeep](https://github.com/YashwanthKamireddi/Skykeep) をベースにしています。Reminders は [Apple の非公開 Web エンドポイント](../../rust/crates/quince-icloud/README.md)を介して iCloud に接続する独立したサードパーティ製アプリです。エンドポイントの変更により同期に影響が出る場合があります。

[リポジトリライセンス（GPL-3.0）](../../LICENSE) · [Glasmio ライセンス（Apache-2.0）](../../licenses/Apache-2.0.txt) · [サードパーティ表記](../../THIRD_PARTY_NOTICES.md)
