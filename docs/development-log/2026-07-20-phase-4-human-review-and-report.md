# Phase 4：制度检索、报告和人工恢复闭环

日期：2026-07-20

## 阶段目标

在 Phase 3 异步协作基础上补齐 `query_history`、`retrieve_policy`、`generate_explanation` 和 `generate_report`，并让高风险任务由 Java 权限接口提交复核决定、通过 RabbitMQ 恢复原 LangGraph checkpoint。最终报告必须有版本、摘要校验和结构化证据。

## 已完成功能

### Python Agent

- LangGraph stage 扩展到 `POLICY_CHECKED` 和 `REPORT_GENERATED`。
- 低风险路径跳过历史与制度工具，直接解释和生成报告。
- 中高风险路径执行 `query_history → retrieve_policy → generate_explanation → generate_report`。
- `query_history` 通过内部服务令牌查询 Java 已持久化的历史报告摘要，不持有 MySQL 账号。
- `retrieve_policy` 对仓库内合成报销制度分段检索，返回稳定引用 ID、标题、摘录和分数。
- `NarrativeProvider` 隔离生成模型；默认 mock 用于离线测试，另有 OpenAI-compatible HTTP 适配器。
- 报告包含 Markdown、SHA-256、行数、总金额、异常数、模型标识及异常/制度/历史/人工复核证据。
- 异常总数完整统计，但解释和单类证据最多展开前200条，Markdown和字段长度与Java存储上限对齐，避免大文件把RabbitMQ结果消息无限放大。
- RabbitMQ 消费者支持 `AUDIT_AGENT_RESUME_REQUESTED`，恢复命令和首次执行分别幂等。
- 新增 `GET /api/v1/agent/runs/{runId}/report`。

### Java 业务平台

- Flyway V6 新增 `human_reviews`、`audit_reports` 和 `audit_report_evidence`。
- Flyway V7 修正真实启动发现的报告 SHA 列类型不匹配。
- `POST /api/v1/audit-tasks/{taskId}/human-reviews` 受 `audit:review` 权限保护，并要求 `expectedVersion`。
- 人工决定与恢复 Outbox 在同一 MySQL 事务中落库；任务不会在消息实际执行前提前离开等待状态。
- Agent结果包含报告时，Java重新计算Markdown SHA-256后再持久化。
- `GET /api/v1/audit-tasks/{taskId}/reports/latest` 返回最新报告及证据。
- `GET /api/v1/internal/audit-history` 为Python提供受服务令牌保护的只读历史摘要。
- 结果监听器支持恢复后的状态推进和最终 `COMPLETED`。

## 动态请求链路

```text
Java派发任务
  -> Python解析、校验、清洗、规则检测
  -> HIGH风险：LangGraph interrupt(HIGH_RISK_REVIEW)
  -> Java记录WAITING_FOR_HUMAN
  -> 有audit:review权限的用户提交APPROVE/REJECT + expectedVersion
  -> 同一事务写human_reviews + integration_outbox
  -> RabbitMQ AUDIT_AGENT_RESUME_REQUESTED
  -> Python以原agentRunId恢复checkpoint
  -> APPROVE：query_history -> retrieve_policy
             -> generate_explanation -> generate_report
  -> Python回传报告和结构化证据
  -> Java校验报告SHA-256并持久化版本
  -> POLICY_CHECKED -> REPORT_GENERATED -> COMPLETED
```

`REJECT` 不执行后续工具，Run和Java任务进入 `CANCELLED`。低风险任务不会调用 `query_history` 和 `retrieve_policy`，可从 `agent_tool_calls` 直接验证。

## 自动化测试结果

Java：

```text
Tests run: 62
Failures: 0
Errors: 0
BUILD SUCCESS
```

Python：

```text
Ruff: All checks passed
Tests: 26 passed
Application coverage: 89%
```

Docker Compose 配置校验通过。

## 真实 MySQL/RabbitMQ 高风险验收

输入由 `scripts/e2e_phase4.py` 在内存中生成，只有一条金额为 15001 元的合成报销数据，不含真实企业或个人信息。

```text
fileVersionId: 4
auditTaskId: 3
requestMessageId: 0e3d589f-a336-43fa-9a4c-970249570254
agentRunId: 0e3d589f-a336-43fa-9a4c-970249570254
reviewCommandMessageId: 0fee74b0-38b4-4c20-9705-fec72b992df8
executionStatus: COMPLETED
stage: REPORT_GENERATED
riskLevel: HIGH
reportVersion: 1
reportSha256: 1d745579ec77527819b6bbe4cf4eec4d0a880d2d9d9992fcc53e6ed10c236c4e
evidenceCount: 5
```

实际工具轨迹：

```text
parse_excel
-> validate_schema
-> clean_data
-> detect_rule_anomalies
-> query_history
-> retrieve_policy
-> generate_explanation
-> generate_report
```

八次调用均为一次成功。Java状态历史实际为：

```text
UPLOADED -> PARSED -> VALIDATED -> ANALYZED
-> WAITING_FOR_HUMAN -> POLICY_CHECKED
-> REPORT_GENERATED -> COMPLETED
```

数据库和消息证据：

- Flyway V1至V7全部`success=1`。
- `human_reviews`保存`APPROVE`和恢复命令ID。
- `audit_reports`保存版本1、风险HIGH、模型标识和摘要。
- `audit_report_evidence`保存5条证据。
- 首次执行与人工恢复两条Outbox均为`PUBLISHED`，各发布1次。
- RabbitMQ请求/结果队列最终均`messages_ready=0`、`messages_unacknowledged=0`。

## 真实联调发现并修复的问题

V6最初把`audit_reports.content_sha256`定义为`CHAR(64)`，而JPA实体默认期望`VARCHAR(64)`。单元测试没有启动真实MySQL Schema Validation，因此没有发现；真实启动时Hibernate拒绝创建`EntityManagerFactory`。V6已经应用后保持不变，通过V7迁移调整为`VARCHAR(64)`，随后Flyway、Hibernate和端到端流程全部通过。

这再次说明单元测试、迁移验证和真实环境冒烟覆盖不同风险，不能互相替代。

## 当前边界与下一阶段

- 制度检索当前是小型本地段落检索，还不是Embedding/混合检索；后续通过既有工具接口替换为独立RAG服务。
- 真实LLM适配器已具备，但本阶段没有配置密钥，因此实际报告使用`mock/deterministic-template-v1`，不计入模型效果或成本指标。
- 历史查询读取已生成报告摘要，不执行模型生成SQL，也不直接开放数据库凭据。
- 目前一个任务只允许一次人工复核决定和一条Agent执行；正式重跑/多轮复核仍待设计。
- Outbox Publisher Confirms、死信队列和多实例`SKIP LOCKED`仍是可靠性增强项。

下一阶段进入 Vue 端到端界面：登录、上传、任务详情、工具轨迹、人工复核和报告预览。
