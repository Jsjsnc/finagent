# FinAgent Java/Python异步消息契约 v1

## 目标

本契约定义Java业务服务与Python Agent服务之间的最小异步边界。消息只传递标识、摘要和执行结果，不传Excel二进制、JWT或数据库连接信息。

RabbitMQ拓扑：

| 类型 | 名称 |
| --- | --- |
| Topic Exchange | `finagent.audit` |
| Agent请求队列 | `finagent.agent.requests` |
| Agent结果队列 | `finagent.agent.results` |
| 请求Routing Key | `audit.agent.requested.v1` |
| 结果Routing Key | `audit.agent.result.v1` |

名称均可通过环境变量覆盖，但Java与Python必须使用相同配置。

## Agent执行请求

事件类型：`AUDIT_AGENT_REQUESTED`

```json
{
  "schemaVersion": "1.0",
  "messageId": "48561e47-5303-45cc-a86b-27e018e8f385",
  "eventType": "AUDIT_AGENT_REQUESTED",
  "occurredAt": "2026-07-20T12:06:44Z",
  "correlationId": "e2e-agent-001",
  "auditTaskId": 2,
  "fileVersionId": 3,
  "organizationId": 1,
  "requestedBy": 1,
  "originalFileName": "synthetic_expense_audit_cases.xlsx",
  "fileSha256": "e52a607279f3c52810ebf9629db3ec107d256665ab716bd260346efccd4ef0b5"
}
```

`fileVersionId`绑定Java中的不可变版本。Python收到消息后调用：

```text
GET /api/v1/internal/file-versions/{fileVersionId}/content
X-Internal-Service-Token: <environment secret>
```

下载后必须同时校验消息中的`fileSha256`、HTTP响应头`X-File-SHA256`和实际文件摘要。

## Agent执行结果

事件类型：`AUDIT_AGENT_RESULT`

```json
{
  "schemaVersion": "1.0",
  "messageId": "e3ba9cfe-ae13-5846-8d93-c2cc9b67ac61",
  "eventType": "AUDIT_AGENT_RESULT",
  "occurredAt": "2026-07-20T12:06:46Z",
  "correlationId": "e2e-agent-001",
  "requestMessageId": "48561e47-5303-45cc-a86b-27e018e8f385",
  "commandMessageId": "48561e47-5303-45cc-a86b-27e018e8f385",
  "auditTaskId": 2,
  "organizationId": 1,
  "agentRunId": "48561e47-5303-45cc-a86b-27e018e8f385",
  "status": "COMPLETED",
  "stage": "REPORT_GENERATED",
  "riskLevel": "LOW",
  "auditPassed": true,
  "waitReason": null,
  "error": null,
  "report": {
    "title": "expenses.xlsx 财务审核报告",
    "executiveSummary": "本次审核共检查 3 条记录，风险等级为 LOW，发现 0 项异常。",
    "riskLevel": "LOW",
    "auditPassed": true,
    "rowCount": 3,
    "totalAmount": 1012.3,
    "anomalyCount": 0,
    "markdown": "# expenses.xlsx 财务审核报告\n...",
    "contentSha256": "64位SHA-256",
    "evidence": [],
    "provider": "mock",
    "model": "deterministic-template-v1"
  }
}
```

`commandMessageId`表示本次触发命令；首次执行时等于`requestMessageId`。恢复人工节点时，`requestMessageId`仍指向原始执行，`commandMessageId`改为复核恢复命令ID，因此Java既能定位同一`agent_executions`，又能对每次结果独立去重。报告到达Java后会再次校验Markdown的SHA-256。

## Agent人工恢复请求

事件类型：`AUDIT_AGENT_RESUME_REQUESTED`

```json
{
  "schemaVersion": "1.0",
  "messageId": "0fee74b0-38b4-4c20-9705-fec72b992df8",
  "eventType": "AUDIT_AGENT_RESUME_REQUESTED",
  "occurredAt": "2026-07-20T12:41:40Z",
  "correlationId": "review-001",
  "requestMessageId": "0e3d589f-a336-43fa-9a4c-970249570254",
  "auditTaskId": 3,
  "organizationId": 1,
  "agentRunId": "0e3d589f-a336-43fa-9a4c-970249570254",
  "action": "COMPLETE_REVIEW",
  "reviewerId": 1,
  "reviewerName": "系统管理员",
  "comment": "已逐项核对合成报销明细",
  "findingDecisions": [
    {
      "findingId": "NO_VALID_INVOICE:待审核报销明细:H3",
      "decision": "CONFIRMED",
      "comment": "已查看原始发票号码单元格"
    }
  ]
}
```

Java在同一事务中写入`human_reviews`和Outbox。任务仍保持`WAITING_FOR_HUMAN`，直到Python恢复成功并返回结果，避免消息尚未执行时提前显示完成。

失败时`error`结构为：

```json
{
  "code": "JAVA_FILE_DOWNLOAD_TIMEOUT",
  "message": "Timed out while downloading the immutable file version",
  "retryable": true
}
```

## 状态映射

Python `status`描述一次Run的生命周期，`stage`描述已执行到的节点。Java仍是业务任务状态的事实来源。

| Python结果 | Java处理 |
| --- | --- |
| `COMPLETED + REPORT_GENERATED` | 顺序记录进度，保存报告和证据，再进入`COMPLETED` |
| `WAITING_FOR_HUMAN + VALIDATED + DATA_CORRECTION_REQUIRED` | 记录`PARSED → WAITING_FOR_HUMAN` |
| `WAITING_FOR_HUMAN + POLICY_CHECKED + COMPLIANCE_REVIEW_REQUIRED` | 记录`PARSED → VALIDATED → ANALYZED → POLICY_CHECKED → WAITING_FOR_HUMAN` |
| `FAILED` | 先同步已完成stage，再进入`FAILED` |
| `CANCELLED` | 先同步已完成stage，再进入`CANCELLED` |

## 幂等与投递语义

RabbitMQ采用至少一次投递：

- Java派发接口对`task_id`唯一，同一任务重复调用返回原执行记录。
- Java请求事件先写`integration_outbox`，后台发布成功后标记`PUBLISHED`。
- Python使用请求`messageId`作为外部`run_id`，同一消息只生成一条LangGraph Run。
- Python将结果保存在`integration_results`，重复请求直接返回相同结果消息。
- 结果`messageId`由当前`commandMessageId`确定性生成。
- 人工恢复命令拥有新的`messageId`，但继续使用原`requestMessageId`和`agentRunId`。
- Java使用`integration_inbox.message_id`去重结果消息。

如果发布成功但进程在更新Outbox前退出，消息可能重复发布；幂等消费者用于处理这一正常情况。当前MVP尚未启用RabbitMQ Publisher Confirms，因此不宣称实现严格Exactly Once。

## 安全边界

- 内部服务令牌仅通过环境变量注入。
- 内部文件接口不接受任意存储路径，只接受数据库`fileVersionId`。
- Python不接触Java文件存储Volume和MySQL账号。
- 消息不包含真实密码、JWT或文件内容。
- `organizationId`、`auditTaskId`和`requestMessageId`在Java结果消费时会交叉校验。
