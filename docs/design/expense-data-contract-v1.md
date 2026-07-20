# FinAgent 报销数据契约 v1

本契约定义 Python 数据工具和后续 LangGraph Agent 使用的稳定字段。Excel 可以使用中文或英文表头，解析后统一转为英文内部字段，避免工作流节点依赖展示名称。

## 字段定义

| 内部字段 | 常见中文表头 | 必填 | 类型 | 说明 |
| --- | --- | --- | --- | --- |
| `expense_id` | 报销单号、报销编号 | 是 | 字符串 | 单次报销业务标识 |
| `employee_id` | 员工编号、员工工号 | 是 | 字符串 | 合成数据中不使用真实人员编号 |
| `department` | 部门、所属部门 | 是 | 字符串 | 报销所属部门 |
| `expense_date` | 费用日期、发生日期 | 是 | 日期 | 费用实际发生日期 |
| `submission_date` | 提交日期、报销日期 | 否 | 日期 | 用于检查时间顺序 |
| `expense_type` | 费用类型、报销类型 | 是 | 字符串 | 交通、住宿、办公等分类 |
| `amount` | 金额、金额（元）、报销金额 | 是 | 十进制金额 | 清洗后输出两位小数字符串 |
| `invoice_number` | 发票号码、发票号 | 是 | 字符串 | 用于识别疑似重复报销 |
| `merchant` | 商户名称、商家名称 | 否 | 字符串 | 交易对方或供应商 |
| `currency` | 币种、货币 | 否 | 字符串 | 缺失时默认 `CNY` |
| `description` | 备注、说明 | 否 | 字符串 | 补充业务说明 |

未识别列不会被删除，解析工具按原表头保留，同时返回 `UNMAPPED_COLUMN` 警告。

## 严重级别

| 级别 | 含义 | 当前组合预览处理 |
| --- | --- | --- |
| `INFO` | 说明性信息 | 继续 |
| `WARNING` | 可以继续，但需要关注 | 继续并计入风险判断 |
| `ERROR` | 行级数据不合法或规则冲突 | 结构校验阶段停止；规则阶段判定不通过 |
| `BLOCKER` | 缺列等无法继续处理的问题 | 立即停止在 `validate_schema` |

## 第一版确定性规则

| 规则编码 | 条件 | 级别 |
| --- | --- | --- |
| `MISSING_REQUIRED_COLUMN` | 缺少必填列 | `BLOCKER` |
| `MISSING_REQUIRED_VALUE` | 某行缺少必填值 | `ERROR` |
| `INVALID_AMOUNT_FORMAT` | 金额无法转换为十进制数 | `ERROR` |
| `INVALID_DATE_FORMAT` | 日期无法解析 | `ERROR` |
| `DUPLICATE_EXPENSE_ID` | 报销单号重复 | `ERROR` |
| `DUPLICATE_INVOICE_NUMBER` | 有效发票号码重复 | `ERROR` |
| `NON_POSITIVE_AMOUNT` | 金额小于或等于 0 | `ERROR` |
| `HIGH_AMOUNT` | 金额大于默认阈值 10,000 元 | `WARNING`，风险等级提升为 `HIGH` |
| `EXPENSE_AFTER_SUBMISSION` | 费用日期晚于提交日期 | `ERROR` |
| `UNKNOWN_EXPENSE_TYPE` | 费用类型不在首版枚举中 | `WARNING` |

阈值通过环境变量 `HIGH_AMOUNT_THRESHOLD` 配置，不写死在工作流节点中。

## 清洗约束

- 原始文件只读，解析和清洗均在内存中处理。
- 每行保存 Excel 来源行号，第一条数据通常是第 2 行。
- 输出保留输入文件 SHA-256。
- 文本只执行去除首尾空格、合并多余空白和必要的标识符大写。
- 金额统一为两位小数字符串，避免二进制浮点直接参与财务判断。
- 日期统一为 ISO `YYYY-MM-DD`。
- 每次变化记录 `row_number、field、before、after、reason`。
- 清洗不会删除原始行，也不会自动修复无法安全推断的值。

## 当前边界

- 当前只支持 `.xlsx`；旧版 `.xls` 和 CSV 在后续按真实需求增加。
- 当前规则是作品集演示规则，不代表任何真实企业制度。
- 后续 LangGraph 只能根据结构化结果决定路径，不能绕过工具校验直接修改数据。
