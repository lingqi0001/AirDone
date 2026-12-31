# Grocery Categorizer 数据来源与授权审查报告

## 1. 仓库信息与审查结论

- **目标仓库**: `https://github.com/julianpoy/grocery-categorizer`
- **检出 Commit**: `f9d9562c7aad5d3fd87af28d34adbe4bc49038d9`
- **代码授权 (`LICENSE`)**: **GNU Affero General Public License v3.0 (AGPL-3.0)**
- **模型与标签归属 (`NOTICE`)**:
  - 推理模型基于 `google/embeddinggemma-300m` 微调并量化为 int8 ONNX。
  - `base_labels.tsv`（以及由其生成的 `train.tsv`）的基础分类标签由 `google/gemma-4-12B-it` 生成，受 **Gemma Terms of Use** 与 **Gemma Prohibited Use Policy** 约束，下游分发需附带 `NOTICE` 并传递 Gemma 使用限制。

### 合规结论（闭源商业 App 不可直接嵌入）
由于原仓库采用 **AGPL-3.0** 强传染性开源协议，且 `base_labels.tsv` / `train.tsv` 明确标注为 Gemma 模型衍生输出并受 Gemma Terms of Use 约束，**不得将 `train.tsv`、`base_labels.tsv`、`real_test.txt`、`multilingual_eval.txt` 或其 ONNX 模型直接嵌入闭源商业 App**。

因此，本项目的最终方案为：
1. 仅保留本调研报告与离线分析脚本（[analyze_grocery_categorizer.py](file:///c:/Users/moss/Desktop/Todo/Glasmio/docs/scripts/analyze_grocery_categorizer.py)），用于记录数据结构、状态规则、规范化方法与分类体系设计。
2. 应用内置 SQLite 词库与规则引擎采用**完全独立编写（Clean-Room）的中英文商品词库与本地翻译映射**，不引入任何 AGPL-3.0 代码或 Gemma 生成数据文件。

---

## 2. 原仓库数据统计（实际文件实测）

通过 [analyze_grocery_categorizer.py](file:///c:/Users/moss/Desktop/Todo/Glasmio/docs/scripts/analyze_grocery_categorizer.py) 实测结果如下：

| 文件 | 非空行数 | 有效样本数 | 去重后唯一词条 | 说明 |
|---|---:|---:|---:|---|
| `train.tsv` | 90,262 | 90,262 | 90,262 | 格式：`text \t aisle \t state \t weight` |
| `base_labels.tsv` | 89,186 | 89,186 | 89,186 | 格式：`text \t aisle` |
| `real_test.txt` | 1,148 | 1,147 | 1,147 | 1 条 `#` 注释头；格式：`aisle____item` |
| `multilingual_eval.txt` | 173 | 143 | — | 30 条 `#` 注释；覆盖多语言混合格式 |

### 标签与状态分布
- **`train.tsv` 12 类基础标签分布**：
  - `produce`: 28,393 | `grocery`: 11,083 | `condiments`: 9,695 | `dairy`: 8,645
  - `spices`: 8,228 | `baking`: 6,010 | `meat`: 5,649 | `nonfood`: 4,338
  - `bakery`: 2,699 | `beverages`: 1,941 | `liquor`: 1,830 | `seafood`: 1,751
- **`train.tsv` 保存状态分布**：`none`: 76,073、`frozen`: 5,928、`canned`: 8,261
- **`base_labels.tsv` 无法识别词条**：`unknown`: 66 条
- **`multilingual_eval.txt` 文字系统覆盖**：Latin (105)、CJK (17)、Cyrillic (10)、Korean (4)、Arabic (4)、Greek (3)

### 关键规则借鉴（仅方法论）
1. **`text_norm.py`**：NFKC 规范化、去除价格（`$\d+`）、前导列表符号、Unicode 分数（`½⅓¼` 等）、数字与度量单位；保留 `can/cans/jar/jars` 用于状态识别，但在基础词条查表时剥离。
2. **`state_utils.py`**：`frozen` 优先级高于 `canned`；拉丁语系使用整词匹配（避免子串误判），CJK 等无空格文字使用关键词匹配。

---

## 3. 原 14 类到 Apple Groceries 22 类 + Other 的映射体系

禁止简单 1 对 1 硬编码映射。实际映射规则如下：

| 原 14 类 (`aisle_map.py`) | 细分目标类别（22 类 + Other） | 区分依据 |
|---|---|---|
| `frozen` | **Frozen Foods** | 优先判定冷冻状态词（`frozen`, `冷冻`, `速冻` 等）及固有冷冻品（如 `ice cream`） |
| `canned` | **Canned Foods & Soups** | 判定罐装/瓶装状态词（`canned`, `tinned`, `can`, `jar`, `罐装`, `罐头`）及汤品 |
| `produce` | **Produce** | 生鲜果蔬、香草（fresh herbs） |
| `dairy` | **Dairy, Eggs & Cheese** | 牛奶、酸奶、黄油、奶油、鸡蛋、各类奶酪（`frozen yogurt`/`ice cream` 归 Frozen） |
| `meat` | **Meat** / **Deli** | 生肉禽类归 `Meat`；火腿/培根/熟食切片/熟烤肉归 `Deli` |
| `seafood` | **Seafood** | 鱼类、虾蟹贝类 |
| `bakery` | **Bakery** / **Breads & Cereals** | 蛋糕/派/羊角包/甜点归 `Bakery`；切片吐司/贝果/燕麦/麦片归 `Breads & Cereals` |
| `baking` | **Baking Items** | 面粉、糖、发酵粉、酵母、可可粉、香草精、巧克力豆 |
| `spices` | **Spices & Seasonings** | 盐、胡椒、干香草、香料粉 |
| `condiments` | **Oils & Dressings** / **Sauces & Condiments** | 橄榄油/植物油/醋/沙拉酱归 `Oils & Dressings`；番茄酱/蛋黄酱/芥末/酱油归 `Sauces & Condiments` |
| `beverages` | **Beverages** / **Coffee & Tea** | 咖啡豆/速溶咖啡/茶包/抹茶归 `Coffee & Tea`；水/果汁/汽水/运动饮料归 `Beverages` |
| `liquor` | **Wine, Beer & Spirits** | 葡萄酒、啤酒、烈酒、鸡尾酒基酒 |
| `grocery` | **Pasta, Rice & Beans** / **Breads & Cereals** / **Snacks & Candy** | 意面/米/干豆归 `Pasta, Rice & Beans`；麦片/燕麦归 `Breads & Cereals`；薯片/坚果/糖果/饼干/巧克力归 `Snacks & Candy`；信息不足则标记待核验或归 `Other` |
| `nonfood` | **Household Items** / **Personal Care & Health** / **Pet Care** / **Baby Care** | 纸巾/清洁剂/垃圾袋归 `Household Items`；洗护/牙膏/药品归 `Personal Care & Health`；猫粮/狗粮/猫砂归 `Pet Care`；纸尿裤/婴儿湿巾/奶粉归 `Baby Care` |
| `unknown` / 歧义 | **Other** | 无法可靠细分时不强行猜测，归入 `Other` |
