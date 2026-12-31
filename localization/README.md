# Chrono 多语言规则（给改文案 / 加语言的 AI）

你在给 Chrono（iOS 仓库 ITD + 安卓仓库 Glasmio）加语言或改文案。规则：

1. 所有界面文字只改 `Glasmio/localization/strings.json`，不要直接改 Localizable.strings / .stringsdict / InfoPlist.strings / res/values*/*.xml。改完运行 `python Glasmio/scripts/l10n.py apply`，再运行 `python Glasmio/scripts/l10n.py check`，必须全部 differs 0。
2. 加新语言：在 `"locales"` 里加一项，例如 `{"tag":"ja","ios":"ja","android":"values-ja"}`，然后给每行 `"text"` 加 `"ja"`。没翻的行自动回退英文。iOS 还要在 `ITD/TodoReminders.xcodeproj/project.pbxproj` 的 knownRegions 里加 `ja`。
3. 占位符：text 里写 `{1}` `{2}`，不要写 `%@` / `%1$s` / `%lld`，生成器按平台自动换。可以调整顺序，例如 `"{2} 的 {1}"`。
4. 复数：行带 `"kind":"plural"`，text 写成 `{"one":"{1} stage","other":"{1} stages"}`，按该语言的 CLDR 分类写（zero/one/two/few/many/other，中日韩只写 other）。数组 `"kind":"array"`：text 是列表，顺序不能变。
5. 一行可能同时有 `"ios"`、`"ios_widget"`（小组件）、`"ios_plist"`（系统权限弹窗文字）、`"android"`，改这一行的 text 就是同时改这些地方，不要拆行。`"text"` 里带 `ios:xx` / `android:xx` 前缀的是平台单独写法；`"raw"` 是原样保留的特殊句子。翻译新语言时直接写普通 `"xx"`。
6. 食材分类、关键词识别不在总表：
   - 食材词典：`Glasmio/todo/src/main/resources/grocery_lexicon.json` 与 `ITD/TodoReminders/Models/GroceryLexicon.json`
   - 匹配词（科目图标、节假日、学期、食材后缀/单位/冷冻罐头词等）：`Glasmio/todo/src/main/resources/match_terms.json` 与 `ITD/TodoReminders/Models/MatchTerms.json`

   两组文件两端必须逐字节相同，改一份就复制覆盖另一份。新语言只需往对应数组加该语言的词，不要改代码。
7. 禁止在 Swift/Kotlin 代码里写任何界面文字或某种语言的词。需要新文字就在总表加一行（新 key），再运行 apply。
8. 不要打 tag、不要打包、不要推送，除非用户明确说"打包"。
