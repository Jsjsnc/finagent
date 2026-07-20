# Phase 1：审核任务、显式状态历史与操作日志

日期：2026-07-20

## 本阶段目标

在接入 Python Agent 和 RabbitMQ 前，先让 Java 服务成为审核任务状态的事实来源：任务必须绑定不可变文件版本，状态变化必须受约束、可并发控制、可追踪、可审计。

## 已完成内容

- 基于 `fileVersionId` 创建审核任务，初始状态固定为 `UPLOADED`。
- 创建任务时验证文件版本属于当前 JWT 中的组织，跨组织资源统一表现为不存在。
- 实现状态枚举和集中式状态机，不允许客户端任意跳转状态。
- 支持正常流程、人工介入、失败和取消状态。
- 使用 `audit_tasks.version` 和 `expectedVersion` 实现乐观并发控制。
- 创建任务和状态迁移均写入 `task_state_history`。
- 成功操作与业务失败均写入 `operation_logs`。
- 失败日志使用 `REQUIRES_NEW`，主业务事务回滚后仍可保留失败原因。
- 操作日志保存 `correlationId` 和 MySQL JSON 详情，供后续 Java/Python/RabbitMQ 链路关联。
- 查询接口按组织隔离任务和操作日志。
- 统一返回参数校验、非法枚举、业务冲突和乐观锁冲突错误。

## API

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| POST | `/api/v1/audit-tasks` | `audit:create` | 基于不可变文件版本创建任务 |
| GET | `/api/v1/audit-tasks` | `audit:read` | 查询当前组织任务 |
| GET | `/api/v1/audit-tasks/{taskId}` | `audit:read` | 查询任务和完整状态历史 |
| POST | `/api/v1/audit-tasks/{taskId}/transitions` | `audit:create` | 使用预期版本号迁移状态 |
| GET | `/api/v1/operation-logs` | `audit:read` | 查询当前组织最近 100 条操作日志 |

创建请求示例：

```json
{
  "fileVersionId": 2,
  "taskName": "2026 年 7 月合成报销数据审核"
}
```

状态迁移请求示例：

```json
{
  "targetState": "PARSED",
  "expectedVersion": 0,
  "reasonCode": "FILE_PARSED",
  "detail": "Excel 解析完成"
}
```

## 请求链路

```text
Bearer JWT
  -> Spring Security 校验 audit:create / audit:read
  -> 从 JWT 构造 userId + organizationId
  -> 验证文件版本或任务属于当前组织
  -> 校验 expectedVersion 和状态机迁移规则
  -> 同一事务更新 audit_tasks、写入 task_state_history
  -> 同一事务写入成功 operation_logs
  -> 返回任务快照和完整状态历史
```

业务校验失败时，主事务回滚，失败操作日志通过独立事务保存；日志失败不会覆盖原始业务异常。

## 状态规则

正常低风险主路径：

```text
UPLOADED -> PARSED -> VALIDATED -> ANALYZED
         -> POLICY_CHECKED -> REPORT_GENERATED -> COMPLETED
```

- `PARSED`、`VALIDATED`、`ANALYZED`、`POLICY_CHECKED` 和 `REPORT_GENERATED` 可以按业务规则进入 `WAITING_FOR_HUMAN`。
- `WAITING_FOR_HUMAN` 可以根据补充数据或复核结果恢复到适当阶段。
- 处理中状态可以进入 `FAILED` 或 `CANCELLED`。
- `COMPLETED`、`FAILED` 和 `CANCELLED` 是当前阶段的终止状态。

当前状态机只管理 Java 业务状态。LangGraph 的节点执行、重试和检查点将在 Python Agent 阶段实现，不能用 Java 状态枚举代替 LangGraph 的执行现场。

## 关键设计

### 为什么任务绑定 fileVersionId

如果任务只绑定逻辑文件，文件新增版本后就无法确认 Agent 当时审核的是哪份数据。绑定不可变版本能保证报告、异常结论和输入文件一一对应。

### 为什么使用显式状态机

数据库中的字符串只能说明“当前是什么”，状态机还说明“允许怎么变化”。集中维护迁移规则能防止 `UPLOADED` 直接跳到 `COMPLETED`，也便于单元测试和面试解释。

### 为什么使用乐观锁

任务状态更新很短、冲突不是常态，不需要长时间持有数据库行锁。客户端提交 `expectedVersion`，服务端再配合 JPA `@Version`，既能提前给出易懂的 409，也能防住两个请求在校验后同时提交的竞态。

### 状态历史和操作日志的区别

- `task_state_history` 是领域事实，只记录任务从什么状态变到什么状态、原因和操作者。
- `operation_logs` 是系统审计，记录创建或迁移是否成功、关联请求编号和结构化错误详情。

两者不能合并：失败的状态迁移不会产生新的领域状态，但仍应产生失败操作日志。

## 自动测试结果

执行：

```powershell
cd D:\finagent\java-service
.\mvnw.cmd test
```

实际结果：

```text
Tests run: 50
Failures: 0
Errors: 0
Skipped: 0
BUILD SUCCESS
```

本阶段新增测试覆盖：

- 正常状态主路径。
- 人工介入及恢复路径。
- 跳过状态和终止状态迁移拒绝。
- 同组织文件版本创建任务。
- 跨组织文件版本隐藏。
- 状态历史和成功操作日志写入。
- 过期 `expectedVersion` 返回冲突并记录失败日志。
- Controller 权限、参数校验和非法枚举结构化响应。

## 真实 MySQL 与 HTTP 冒烟结果

- Spring Boot 使用 MySQL 8.4 启动成功，Flyway 校验 3 个迁移，Hibernate Schema Validation 通过。
- 基于合成 Excel 的 `file_version_id=2` 创建 `audit_task_id=1`。
- 状态按 `UPLOADED -> PARSED -> VALIDATED -> ANALYZED` 迁移。
- `audit_tasks.version` 实际从 0 增加到 3。
- `task_state_history` 实际保存 4 条记录，包含 `TASK_CREATED`、`FILE_PARSED`、`SCHEMA_VALIDATED` 和 `RULE_ANALYSIS_COMPLETED`。
- 状态迁移响应实际返回上述 4 条完整历史，而不是只返回本次事件。
- 使用过期版本号返回 HTTP 409，错误码 `AUDIT_TASK_VERSION_CONFLICT`。
- 从 `VALIDATED` 直接跳到 `COMPLETED` 返回 HTTP 409，错误码 `INVALID_AUDIT_STATE_TRANSITION`。
- `operation_logs.detail_json` 成功保存并查询以上两个失败错误码。

这些数据只用于当前本地冒烟，不作为 Agent 效果评测指标。

## 遗留问题

- 当前状态迁移接口临时使用 `audit:create`，后续 Python Agent 需要独立的服务身份和内部接口权限。
- 当前人工介入只有状态，没有复核意见、审批人、领取和超时模型。
- 风险等级字段尚未由规则或 Agent 写入。
- RabbitMQ 投递、幂等键、任务重试和 LangGraph checkpoint 尚未实现。
- 操作日志只覆盖当前审核任务命令，后续需要扩展到文件下载、人工复核和管理操作。
- 尚未加入 Testcontainers；真实 MySQL 验证目前通过本地 Docker 冒烟完成。

## 下一阶段

先实现 Python Agent 服务的最小工具闭环：`parse_excel`、`validate_schema`、`clean_data` 和确定性规则检测，并让 LangGraph 保存自己的执行状态；随后再设计 Java 任务派发和 RabbitMQ 异步协作。
