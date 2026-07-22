# FinAgent LangGraph 工作流 MVP 设计

## 设计目标

Agent 使用确定性条件路由控制状态、工具、失败恢复和人工协作。金额计算、字段校验和异常规则始终由普通代码完成；只有解释和报告表述经过可替换的 `NarrativeProvider`。默认 `mock` 供离线测试，OpenAI-compatible 适配器用于真实模型，二者的结果必须在评测中分开统计。

Java 审核任务状态与 Python Agent Run 状态保持分离：

- Java 状态描述业务任务的事实进度，是最终事实来源。
- Python `status` 描述一次工作流执行是运行、等待、完成、失败或取消。
- Python `stage` 描述该次执行已经产出到 `UPLOADED`、`PARSED`、`VALIDATED`、`ANALYZED`、`POLICY_CHECKED` 或 `REPORT_GENERATED` 哪一阶段。

## 状态图

```mermaid
stateDiagram-v2
    [*] --> ParseExcel
    ParseExcel --> ValidateSchema: 解析成功
    ParseExcel --> ParseExcel: 可重试系统错误且未超限
    ParseExcel --> Failed: 业务错误或重试耗尽

    ValidateSchema --> CleanData: 结构校验通过
    ValidateSchema --> DataCorrection: 缺列、缺值或格式错误
    ValidateSchema --> ValidateSchema: 可重试系统错误且未超限
    ValidateSchema --> Failed: 重试耗尽

    DataCorrection --> ParseExcel: 人工上传修正版
    DataCorrection --> Cancelled: 人工拒绝

    CleanData --> DetectRuleAnomalies: 清洗成功
    CleanData --> CleanData: 可重试系统错误且未超限
    CleanData --> Failed: 重试耗尽

    DetectRuleAnomalies --> GenerateExplanation: 无异常，跳过历史与制度检索
    DetectRuleAnomalies --> QueryHistory: 存在合规异常
    DetectRuleAnomalies --> DetectRuleAnomalies: 可重试系统错误且未超限
    DetectRuleAnomalies --> Failed: 重试耗尽

    QueryHistory --> RetrievePolicy: 历史查询成功
    RetrievePolicy --> GenerateExplanation: 制度检索成功
    GenerateExplanation --> ComplianceReview: 存在合规异常
    GenerateExplanation --> GenerateReport: 无异常
    ComplianceReview --> GenerateReport: 逐项复核完成
    ComplianceReview --> Cancelled: 人工拒绝
    GenerateReport --> Completed: 报告和证据生成成功

    QueryHistory --> QueryHistory: 可重试系统错误且未超限
    QueryHistory --> Failed: 重试耗尽
    RetrievePolicy --> Failed: 检索失败
    GenerateExplanation --> Failed: 生成失败
    GenerateReport --> Failed: 生成失败
```

## Checkpoint State

Graph State 只保存可序列化的小型状态和制品引用，禁止保存 Excel 二进制：

| 字段 | 作用 |
| --- | --- |
| `run_id` / `thread_id` | API 标识与 LangGraph checkpoint 标识 |
| `status` / `stage` | 执行生命周期与已完成阶段 |
| `file_ref` / `file_sha256` | 受控源文件引用与完整性校验 |
| `parsed_ref` / `cleaned_ref` / `anomaly_ref` | 数据处理节点 JSON 制品引用 |
| `history_ref` / `policy_ref` | 历史查询和制度证据引用 |
| `explanation_ref` / `report_ref` | 解释和最终报告引用 |
| `audit_task_id` / `organization_id` | Java 业务上下文；直接运行 Python API 时可为空 |
| `attempts` | 各工具在整个 Run 中的累计调用次数 |
| `retry_counts` | 当前连续可重试错误次数，成功后归零 |
| `wait_reason` | `DATA_CORRECTION_REQUIRED` 或 `COMPLIANCE_REVIEW_REQUIRED` |
| `last_error` | 结构化错误码、消息和 `retryable` 标记 |

## 持久化

SQLite 同时保存 LangGraph checkpoint 和面向 API 查询的元数据：

- `agent_runs`：Run 标识、当前状态、文件摘要、风险、错误和时间。
- `agent_tool_calls`：调用顺序、工具名、尝试次数、输入/输出引用、耗时及错误。
- LangGraph 自有 checkpoint 表：保存每个 `thread_id` 的节点状态和中断现场。

上传文件按 `SHA-256 + 原文件名` 保存到 Run 独立目录，只创建、不覆盖。解析、清洗和检测结果写入独立 JSON 制品；替换文件会生成新的输入对象，旧输入仍保留。

## 重试语义

工具执行成功与审核通过是两个不同概念：

- `ToolResult.success=false` 且 `error.retryable=true`：系统异常，可以有限重试。
- `ToolResult.success=false` 且不可重试：文件损坏或输入不支持，直接失败。
- `ToolResult.success=true` 但校验不通过：工具正常完成，进入人工补数，不重试。
- 规则检测成功但发现合规异常：先补齐历史与制度上下文，再进入逐项人工复核，不视为系统失败。

默认 `AGENT_MAX_RETRIES=2`，表示首次调用失败后最多再执行两次。

## API

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/v1/agent/runs` | 上传 `.xlsx` 并同步执行到终态或人工中断点 |
| GET | `/api/v1/agent/runs/{runId}` | 查询 Run、stage、风险、尝试次数和制品引用 |
| POST | `/api/v1/agent/runs/{runId}/resume` | 批准、拒绝或上传修正版恢复中断 |
| GET | `/api/v1/agent/runs/{runId}/tool-calls` | 查询按顺序保存的工具调用轨迹 |
| GET | `/api/v1/agent/runs/{runId}/review-context` | 查询原始行、异常单元格、历史和制度说明 |
| GET | `/api/v1/agent/runs/{runId}/report` | 查询报告、摘要、SHA-256 和证据 |

直接调用 Python API 时仍同步执行到终态或人工中断点。正式业务链路由 Java 创建任务，通过 RabbitMQ 异步触发；Java 提交高风险复核后发送恢复命令，Python 使用相同 `thread_id` 从 SQLite checkpoint 继续。
