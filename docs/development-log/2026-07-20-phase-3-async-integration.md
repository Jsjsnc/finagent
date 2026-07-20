# Phase 3：Java/Python RabbitMQ异步协作 MVP

日期：2026-07-20

## 阶段目标

让Java审核任务通过RabbitMQ异步触发Python LangGraph Run，并将结果可靠地回传Java。范围包括事务Outbox、基础幂等、内部文件下载、结果状态同步和真实本地联调；不包括历史查询、制度RAG、报告生成和Java端人工恢复命令。

## 已完成功能

### Java服务

- 新增`agent_executions`保存请求消息、Agent Run、状态、stage、风险和错误。
- 新增`integration_outbox`，派发命令与业务执行记录在同一MySQL事务中落库。
- Outbox后台发布器支持指数退避和最大尝试次数。
- 新增`integration_inbox`，重复结果消息不重复迁移审核任务。
- RabbitMQ Topic Exchange、请求队列、结果队列及绑定配置。
- `POST /api/v1/audit-tasks/{taskId}/agent-execution`发起执行。
- `GET /api/v1/audit-tasks/{taskId}/agent-execution`查询执行状态。
- 同一审核任务重复派发返回已有执行，不新建Outbox消息。
- 内部文件版本接口使用独立服务令牌，并按`fileVersionId`返回原始内容和SHA-256。
- Agent结果按显式状态机逐步写入`task_state_history`，actor类型为`AGENT`。
- Flyway V4创建集成表；真实启动发现UUID列类型不匹配后，用不可变的V5迁移修正。

### Python服务

- 引入`aio-pika`并实现RabbitMQ异步消费者。
- 消费前设置`prefetch_count=1`，完成结果发布后才确认请求消息。
- 使用受保护的Java HTTP接口下载不可变文件版本。
- 校验消息摘要、HTTP响应摘要与实际文件SHA-256。
- 使用请求`messageId`作为确定性LangGraph Run ID。
- `integration_results`持久化确定性结果消息，重复投递不重复运行工具。
- 结果事件回传Run状态、stage、风险、拒答/人工原因和结构化错误。
- RabbitMQ默认在本地直接运行FastAPI时关闭，在Docker Compose中显式开启。

## 完整请求链路

```text
用户调用Java派发接口
  -> MySQL事务写agent_executions(PENDING)
  -> 同事务写integration_outbox(PENDING)
  -> OutboxPublisher发送AUDIT_AGENT_REQUESTED
  -> RabbitMQ finagent.agent.requests
  -> Python消费者校验消息契约
  -> Java内部文件接口下载fileVersionId
  -> SHA-256完整性校验
  -> LangGraph create_run(external_run_id=messageId)
  -> Python保存integration_results
  -> 发布AUDIT_AGENT_RESULT
  -> RabbitMQ finagent.agent.results
  -> Java Inbox按结果messageId去重
  -> 更新agent_executions
  -> 审核任务状态机和历史同步
```

## 自动化测试结果

Java：

```text
Tests run: 60
Failures: 0
Errors: 0
BUILD SUCCESS
```

Java新增测试覆盖派发与Outbox同命令、状态限制、Outbox成功/失败、结果状态同步、结果Inbox去重、内部令牌和接口权限。

Python：

```text
Ruff: All checks passed
Tests: 25 passed in 5.10s
Application coverage: 90%
```

Python新增测试覆盖消息camelCase契约、文件下载失败结构化、重复请求只运行一次和外部Run ID幂等。

Docker Compose配置校验通过。

## 真实MySQL/RabbitMQ端到端结果

测试输入为仓库合成文件，不包含真实企业或个人数据：

```text
fileVersionId: 3
auditTaskId: 2
requestMessageId: 48561e47-5303-45cc-a86b-27e018e8f385
agentRunId: 48561e47-5303-45cc-a86b-27e018e8f385
resultMessageId: e3ba9cfe-ae13-5846-8d93-c2cc9b67ac61
executionStatus: COMPLETED
stage: ANALYZED
riskLevel: LOW
auditPassed: true
```

Java任务历史实际产生：

```text
UPLOADED -> PARSED -> VALIDATED -> ANALYZED
```

数据库证据：

- Flyway V1至V5全部`success=1`。
- `agent_executions`为1条，状态`COMPLETED/ANALYZED`。
- Outbox为1条，状态`PUBLISHED`，发布尝试1次。
- Java Inbox结果消息为1条。
- 重复调用Java派发接口后，执行记录和Outbox仍各1条。
- 手工重复投递相同RabbitMQ请求后，Python工具调用仍为4条，`integration_results`仍为1条，Java Inbox仍为1条。
- 请求和结果队列最终`messages_ready=0`、`messages_unacknowledged=0`。

Java与Python应用使用宿主机进程，MySQL、Redis和RabbitMQ使用Docker容器完成联调。应用镜像仍因Docker Hub网络连接失败未能构建，因此没有把“全容器部署成功”写入结果。

## 联调中发现并修复的问题

V4最初使用`CHAR(36)`保存UUID，而JPA实体默认期望`VARCHAR(36)`。单元测试没有启动真实MySQL Schema Validation，因此未发现。真实启动时Hibernate拒绝启动；保留已经应用的V4不变，新增V5迁移把相关列调整为`VARCHAR(36)`，随后Flyway和Hibernate验证均成功。

这个问题说明单元测试、Schema迁移测试和真实环境冒烟各自覆盖不同风险，不能互相替代。

## 当前遗留问题

- Outbox发布尚未启用Publisher Confirms，多实例竞争也尚未加入`SKIP LOCKED`领取机制。
- Java人工审核尚未通过异步命令恢复Python checkpoint。
- Python内部服务令牌是共享密钥，后续可升级为短期服务JWT或mTLS。
- 当前一个审核任务只允许一条Agent执行记录，尚未设计正式重跑版本。
- 尚未实现RabbitMQ死信队列和消费重试次数上限。
- 尚未实现`query_history`、`retrieve_policy`、解释和报告工具。

## 下一阶段

Phase 4补齐业务Agent能力：先实现Java受限历史查询接口和Python`query_history`，再实现小型财务制度库、`retrieve_policy`、结构化异常解释和审核报告。高风险人工恢复将与Java用户身份和操作日志正式打通。
