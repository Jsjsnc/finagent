# FinAgent 财务审核 Agent：Mock Baseline v1 评测报告

## 结论摘要

本报告记录 `finagent-expense-audit-eval-v1` v1.1.0 的可复现 mock 基线。评测器真实执行 24 个合成案例，运行 Python `AgentRunService`、LangGraph 状态机、8 个白名单工具、有限重试和人工恢复分支，并保存每次工具输出与参数检查结果。v1.1.0 增加了费用报销票据、时效、限额、日期、金额、重复和拆分规则。

本次固定回归题库上的 24 个案例全部符合标准答案。该结果证明当前实现与已定义业务规则、状态机和恢复契约一致，不代表模型面对未知财务数据时也具有 100% 泛化能力。

## 运行身份

| 项目 | 值 |
| --- | --- |
| Evaluation ID | `finagent-expense-audit-eval-v1-mock-20260722T053458Z` |
| Dataset | `finagent-expense-audit-eval-v1` |
| Dataset Version | `1.1.0` |
| 固定种子 | `20260721` |
| 案例数 | 24 |
| Provider | `mock` |
| Model | `deterministic-template-v1` |
| 外部模型 API | 未调用 |
| 运行环境 | Windows、本地 Python 3.11 进程 |

## 评测范围

本次“端到端”范围为 Python Agent 工作流：

```text
合成 Excel 输入
→ AgentRunService
→ LangGraph 状态机
→ 真实数据与财务规则工具
→ 故障重试 / 人工中断与恢复
→ 结构化终态与报告
```

本次不包含 Vue、Java、MySQL、RabbitMQ 和跨服务网络耗时。全栈部署和异步链路将在 Phase 6C 单独复验，不能把本报告的耗时当作生产环境响应时间。

## 实际指标

| 指标 | 实际结果 | 分母/证据 |
| --- | ---: | --- |
| Agent 端到端任务成功率 | 100.00% | 24/24 终态、阶段、风险、结论、错误和报告符合标准答案 |
| 完整案例通过率 | 100.00% | 24/24 同时满足终态、工具路径、异常和参数契约 |
| 工具选择准确率 | 100.00% | 24/24 工具调用序列完全匹配 |
| 工具参数正确率 | 100.00% | 148/148 次调用参数检查通过 |
| 异常识别 Precision | 100.00% | TP=28、FP=0 |
| 异常识别 Recall | 100.00% | TP=28、FN=0 |
| 异常识别 F1 | 100.00% | Precision/Recall 的调和平均 |
| 异常案例精确匹配率 | 100.00% | 24/24 异常编码及数量完全一致 |
| 故障结果准确率 | 100.00% | 4/4 故障案例达到预期恢复或失败终态 |
| 可恢复故障恢复率 | 100.00% | 2/2 在重试限制内恢复 |
| 高风险人工介入 Precision | 100.00% | TP=12、FP=0 |
| 高风险人工介入 Recall | 100.00% | TP=12、FN=0 |
| 高风险人工介入 Accuracy | 100.00% | TP=12、TN=12、FP=0、FN=0 |
| 平均审核时间 | 588.854 ms | 24 个本地 Python 工作流案例 |
| 中位审核时间 | 635.553 ms | 24 个本地 Python 工作流案例 |
| P95 审核时间 | 716.427 ms | nearest-rank P95 |
| 总审核时间 | 14,132.503 ms | 24 个案例耗时合计 |
| 外部计费模型调用 | 0 | mock provider |
| 非计费叙事生成调用 | 31 | `generate_explanation` 与 `generate_report` |
| 模型调用成本 | ¥0.000000 | 没有访问外部计费模型 API |

## 指标口径

### Agent 端到端任务成功率

每个案例同时比较：

- 最终状态和阶段；
- 风险等级与规则审核结论；
- 等待原因或最终结构化错误；
- 是否应生成报告。

上述字段全部匹配才记为成功。工具路径、参数和异常另有独立指标，不通过终态成功率重复掩盖。

### 工具选择准确率

按案例比较完整有序调用序列，包括重复调用。例如 `TIMEOUT-001` 的前三次调用必须是：

```text
parse_excel FAILED
parse_excel FAILED
parse_excel SUCCEEDED
```

只要多调用、少调用、顺序错误或重试次数错误，该案例就不计为路径匹配。

### 工具参数正确率

148 次工具调用逐次检查与工具相关的结构化条件：

- `parse_excel`：文件名、内容 SHA-256 和工作表。
- `validate_schema`：解析文件、SHA-256、工作表和声明列。
- `clean_data` / `detect_rule_anomalies`：输入文件哈希和数据行。
- `query_history`：组织 ID 与审核任务 ID。
- `retrieve_policy`：异常编码多重集合。
- `generate_explanation`：异常结果及历史、制度上下文是否应存在。
- `generate_report`：清洗数据、异常、解释 provider、上下文和人工动作。

该指标检查的是当前受约束工作流的参数传递，不等价于开放式 LLM Tool Calling 参数泛化能力。

### 异常识别

业务异常使用编码及出现次数进行 micro 统计。验证失败、规则异常和重复行分别计数；最终系统错误不混入业务异常。`TRANSIENT_TOOL_ERROR` 只进入故障恢复指标。

### 高风险人工介入

以首次 Agent 响应是否进入 `WAITING_FOR_HUMAN/COMPLIANCE_REVIEW_REQUIRED` 作为实际判断。数据修正等待属于另一类人工协作，不算合规复核误报。

## 故障与人工分支

| 案例 | 注入行为 | 实际结果 |
| --- | --- | --- |
| `TIMEOUT-001` | `parse_excel` 前 2 次超时 | 第 3 次成功并完成报告 |
| `TIMEOUT-002` | `parse_excel` 连续 3 次超时 | 重试耗尽，`FAILED/UPLOADED` |
| `DBFAIL-001` | `query_history` 第 1 次断连 | 第 2 次成功并完成报告 |
| `DBFAIL-002` | `query_history` 连续 3 次断连 | 重试耗尽，`FAILED/ANALYZED` |
| `HUMAN-001` | 合规异常后 `COMPLETE_REVIEW` | 保存逐项结论，从 checkpoint 恢复并生成报告 |
| `HUMAN-002` | 合规异常后 `REJECT` | `CANCELLED/POLICY_CHECKED` |
| `HUMAN-003` | 缺列后 `REPLACE_FILE` | 保留原输入并用修正版恢复完成 |

## 原始结果与完整性

原始结果保存在 `data/evaluation/results/mock-baseline-v1/`：

| 文件 | 记录数 | 用途 |
| --- | ---: | --- |
| `summary.json` | 1 | 运行身份与汇总指标 |
| `cases.jsonl` | 24 | 每个案例的预期、实际和判定 |
| `tool-calls.jsonl` | 148 | 每次工具调用及完整结构化输出 |
| `parameter-checks.jsonl` | 148 | 每次工具调用的参数检查明细 |
| `manifest.json` | 1 | 文件大小、记录数和 SHA-256 |

Manifest 中各结果文件的 SHA-256 已由评测器生成，自动化测试会重新计算并验证结果文件格式。

## 复现命令

```powershell
cd agent-service
.\.venv\Scripts\python.exe -m app.evaluation `
  --output-dir ..\outputs\evaluation\local-rerun
```

只运行指定案例：

```powershell
.\.venv\Scripts\python.exe -m app.evaluation `
  --case-id TIMEOUT-001 `
  --case-id HUMAN-003 `
  --output-dir ..\outputs\evaluation\selected-rerun
```

## 局限性

- 题库与规则实现来自同一公开项目，因此当前结果更接近回归测试，不是未知分布泛化评估。
- `mock` provider 是可复现模板，不评估真实大模型的解释质量、幻觉率或 token 成本。
- 数据量较小且全部为合成报销数据，不能外推到真实企业全量财务数据。
- 耗时来自本地 Python 进程，不包含 Java、消息队列、容器网络和真实模型延迟。
- 当前工具参数由显式 LangGraph 节点传递，不是让模型自由生成任意参数。

因此简历中可以准确表述为“在 24 条固定合成回归案例上取得 24/24 流程匹配，148/148 工具参数检查通过”，不应写成“真实企业数据准确率 100%”或“大模型推理准确率 100%”。
