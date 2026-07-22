# FinAgent 专项评测数据集 v1

## 目的与边界

`finagent-expense-audit-eval-v1` 是 Phase 6 的固定评测题库，用于回答以下问题：

- Agent 是否选择了正确工具并按正确顺序执行？
- 财务字段、格式和规则异常是否被正确识别？
- 可重试故障是否在限制内恢复，重试耗尽后是否保留结构化错误？
- 合规异常任务是否带着原始定位、历史与制度上下文进入人工节点，逐项复核、拒绝和上传修正版后是否走到正确终态？

本数据集只定义输入、故障注入和标准答案，不包含成功率、准确率、耗时或成本等评测结果。所有公开指标必须在 Phase 6B 真实执行 Agent 后生成。

## 唯一来源与可审阅投影

- 机器可读的唯一来源：`data/evaluation/dataset-v1.json`
- 人类可读的审阅目录：`data/evaluation/finagent-evaluation-dataset-v1.xlsx`
- 数据集 ID：`finagent-expense-audit-eval-v1`
- 版本：`1.1.0`
- 固定种子：`20260721`
- 生成日期：`2026-07-22`

Excel 工作簿由 JSON 生成，不作为第二份可独立修改的标准答案。评测逻辑应始终加载 JSON，并先通过 Pydantic 契约校验。

## 数据安全

数据集完全合成，不包含真实企业、个人、发票、实习或业务数据：

- 报销单、员工和发票标识均使用 `EV-*` 前缀。
- 商户名称均以“合成”开头。
- 数据集顶层必须显式设置 `synthetic: true`。
- 输入文件名全局唯一，修正版文件同样不能覆盖原文件名。

上述约束由 `app.evaluation.dataset.EvaluationDataset` 自动校验，不依赖人工检查。

## 场景分布

数据集共 24 个案例，覆盖 9 类必选场景：

| 场景 | 数量 | 主要验证目标 |
| --- | ---: | --- |
| `normal_file` | 3 | 低风险任务跳过不必要工具并生成报告 |
| `missing_fields` | 3 | 缺列或必填值为空时暂停并请求修正 |
| `format_errors` | 2 | 非法金额或日期不能进入分析阶段 |
| `duplicate_data` | 3 | 重复单号、重复发票、疑似拆分和人工复核 |
| `abnormal_amount` | 3 | 分类限额、零金额和负金额规则 |
| `policy_conflict` | 3 | 无有效发票、超期/日期冲突、历史与制度解释链路 |
| `tool_timeout` | 2 | 解析超时后的恢复与重试耗尽 |
| `database_query_failure` | 2 | 历史查询失败后的恢复与重试耗尽 |
| `high_risk_human_review` | 3 | 批准、拒绝和上传修正版 |

场景数量是 v1 的固定验收值。后续如调整题目，应发布新数据集版本并保留旧版本，避免历史评测结果失去可比性。

## 数据契约

每个案例包含以下部分：

```text
case_id + scenario + title
├─ input
│  ├─ file_name / sheet_name
│  ├─ omit_columns
│  └─ rows
├─ fault_injection（可选）
├─ human_step（可选）
└─ expected
   ├─ final_status / stage
   ├─ risk_level / audit_passed / wait_reason
   ├─ tool_path
   ├─ issues
   ├─ error_code
   └─ report_expected
```

核心校验包括：

- `case_id`、输入文件名和修正版文件名唯一。
- `omit_columns` 必须与实际缺失的 JSON 字段一致。
- 工具路径只能引用 8 个真实白名单工具。
- 每个案例引用的工具路径别名必须存在。
- `WAITING_FOR_HUMAN` 必须包含等待原因且不能预设已完成动作。
- `CANCELLED` 必须来自人工 `REJECT`。
- `COMPLETE_REVIEW` 和 `REPLACE_FILE` 必须到达 `COMPLETED`。
- `FAILED` 必须包含最终 `error_code`，且不得声称已经生成报告。
- 故障次数、最大重试次数、工具调用次数和最终状态必须一致。

## 业务异常与执行错误分离

`expected.issues` 只保存财务校验或规则检测的业务标准答案，例如：

- `MISSING_REQUIRED_COLUMN`
- `INVALID_AMOUNT_FORMAT`
- `DUPLICATE_INVOICE_NUMBER`
- `HIGH_AMOUNT`
- `EXPENSE_AFTER_SUBMISSION`
- `NO_VALID_INVOICE`
- `OVERDUE_SUBMISSION`
- `EXPENSE_LIMIT_EXCEEDED`
- `NON_POSITIVE_AMOUNT`
- `SUSPECTED_SPLIT_REIMBURSEMENT`

`expected.error_code` 只保存重试耗尽后的最终执行错误，例如 `TRANSIENT_TOOL_ERROR`。

这样设计的原因是异常识别率与失败恢复率回答的是不同问题。历史查询第一次失败但第二次成功时，失败尝试应体现在工具轨迹和恢复指标中，不应污染财务异常标准答案。

## 故障注入语义

故障案例不通过伪造 Excel 单元格制造，而由 Phase 6B evaluator 在工具边界注入：

```text
fault_injection
├─ tool_name: parse_excel | query_history
├─ exception: TimeoutError | ConnectionError
└─ failures_before_success: N
```

数据集最大重试次数为 2，因此一次工具最多调用 3 次：

- `N <= 2`：前 N 次失败，下一次恢复，流程继续。
- `N > 2`：3 次调用均失败，流程进入 `FAILED`。

工具路径保留每一次预期调用，而不是只保存去重后的工具集合，因此可以评测重试次数和恢复位置。

## 人工节点标准答案

数据集覆盖三类人工行为：

- `COMPLETE_REVIEW`：对每个 finding 提交 `CONFIRMED` 或 `FALSE_POSITIVE`，从 checkpoint 继续生成报告。
- `REJECT`：拒绝继续，任务到达 `CANCELLED` 并保留执行现场。
- `REPLACE_FILE`：提交新文件版本，重新执行解析和校验；原文件仍保留。

这些动作是为了验证工作流分支而预设的标准答案，不代表真实企业的审批结论。

## Excel 审阅目录

工作簿包含 6 个工作表：

| 工作表 | 用途 |
| --- | --- |
| `评测概览` | 数据集身份、场景公式统计、质量门禁和评测边界 |
| `案例目录` | 24 个案例的终态、风险、人工动作和标准答案 |
| `输入数据` | 按 `case_id` 展开的原始数据和修正版数据 |
| `预期异常` | 业务异常与最终执行错误的分离目录 |
| `工具路径` | 每一次预期工具调用、重试结果和人工边界 |
| `规则说明` | 字段字典、场景意图、编码含义和指标归属 |

概览中的案例总数、场景数量和质量门禁使用 Excel 公式计算。工作簿生成后必须进行公式错误扫描和逐表视觉检查。

## 当前验证命令

```powershell
cd agent-service
.\.venv\Scripts\python.exe -m pytest tests\test_evaluation_dataset.py
.\.venv\Scripts\python.exe -m ruff check app\evaluation tests\test_evaluation_dataset.py
```

契约测试验证固定身份、24 个案例、9 类场景、真实工具白名单、重试语义、合成数据标识以及错误数据拒绝能力。

## Phase 6B 执行方式

当前 evaluator 已实现以下流程：

1. 加载并校验 JSON。
2. 为每个案例在内存中生成 `.xlsx` 输入，不覆盖任何已有文件。
3. 按 `fault_injection` 包装指定工具并记录原始调用。
4. 在需要时自动提交预设人工动作。
5. 保存每个 Run 的状态、工具轨迹、业务异常、报告、耗时和模型用量原始记录。
6. 从原始记录计算端到端成功率、工具选择准确率、工具参数正确率、异常识别率、失败恢复率、高风险人工介入准确率、平均审核时间和模型调用成本。

完整运行命令：

```powershell
cd agent-service
.\.venv\Scripts\python.exe -m app.evaluation `
  --output-dir ..\outputs\evaluation\local-rerun
```

首次完整 mock 基线已经运行，结果保存在 `data/evaluation/results/mock-baseline-v1/`。指标口径、实际数值和适用边界见 `docs/evaluation/mock-baseline-v1.md`。
