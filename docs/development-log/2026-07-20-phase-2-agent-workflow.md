# Phase 2：LangGraph Agent 工作流 MVP 与失败恢复

日期：2026-07-20

## 目标与验收范围

将已验证的 `parse_excel`、`validate_schema`、`clean_data` 和 `detect_rule_anomalies` 编排为可以暂停、恢复、重试和审计的 LangGraph 工作流。本阶段不接真实 LLM、Java/RabbitMQ、历史查询、制度 RAG 或报告生成。

## 已完成功能

- 显式 `AgentState`，区分执行 `status` 与处理 `stage`。
- 基于 LangGraph 条件边选择继续、重试、失败或人工节点。
- SQLite checkpoint，以 `thread_id` 保存中断现场，服务重启后仍可恢复。
- `run_id` 作为对外 API 标识，`thread_id` 只承担工作流 checkpoint 标识。
- 缺失字段进入 `DATA_CORRECTION_REQUIRED`，支持上传修正版后重新解析。
- 高风险进入 `HIGH_RISK_REVIEW`，支持人工批准或拒绝。
- 瞬时系统异常有限重试；输入、结构和业务错误不进行无意义重试。
- 原始文件内容寻址保存且不覆盖；Graph State 只保存引用与 SHA-256。
- 每个工具结果单独保存为 JSON 制品。
- `agent_runs` 保存当前 Run 快照，`agent_tool_calls` 保存工具顺序、尝试次数、耗时和错误。
- 新增创建、查询、恢复和工具轨迹 4 组 FastAPI 接口。
- 补充 Docker Volume 与环境变量配置。
- 修复损坏 `.xlsx` 抛出的 `BadZipFile` 未被工具转换为结构化错误的问题。

## 请求链路

```text
POST /api/v1/agent/runs (multipart .xlsx)
  -> 创建 runId / threadId
  -> 保存不可覆盖的源文件并计算 SHA-256
  -> 建立 agent_runs 元数据
  -> LangGraph.invoke(thread_id)
  -> parse_excel -> validate_schema
       -> 校验失败：checkpoint + WAITING_FOR_HUMAN
       -> 校验通过：clean_data -> detect_rule_anomalies
            -> HIGH：checkpoint + WAITING_FOR_HUMAN
            -> LOW/MEDIUM：COMPLETED
  -> 同步最新 Graph State 到 agent_runs
  -> 返回结构化 AgentRunResponse
```

恢复链路：

```text
POST /api/v1/agent/runs/{runId}/resume
  -> 校验 Run 必须处于 WAITING_FOR_HUMAN
  -> 根据 waitReason 校验允许的 action
  -> REPLACE_FILE：保存新输入，不覆盖旧输入
  -> LangGraph.invoke(Command(resume=...))
  -> 从中断节点继续并再次到达中断或终态
```

## 关键设计原因

### 为什么不让 LLM 决定所有节点

字段、日期和金额规则必须可重复测试。首版用确定性路由建立正确的工程骨架，后续只在语义任务中加入模型，避免模型波动破坏流程正确性。

### 为什么状态里只放引用

把 10 MiB Excel 或 20,000 行完整数据反复写入 checkpoint 会放大 SQLite、序列化和恢复成本。源文件与节点输出单独存储，状态只保存引用，既能恢复也能审计。

### 为什么区分业务错误和系统错误

缺列不会因为重试而自动出现；超时则可能在下一次调用恢复。只有 `retryable=true` 的系统错误消耗重试次数，结构问题进入补数节点，高风险进入人工复核。

### 为什么 Java 状态与 Python 状态分离

Java 任务服务负责权限、组织、业务状态和最终审计事实；Python Run 负责一次 Agent 执行现场。下一阶段通过事件同步必要状态，不能让两个服务同时成为同一业务状态的事实来源。

## 实际测试结果

执行命令：

```powershell
cd D:\finagent\agent-service
.\.venv\Scripts\ruff.exe check app tests
.\.venv\Scripts\pytest.exe --cov=app --cov-report=term-missing

cd D:\finagent
docker compose --env-file .env.example config -q
```

实际结果：

```text
Ruff: All checks passed
Tests: 21 passed in 7.09s
Application coverage: 93%
Docker Compose config: passed
```

新增 10 条 Agent 专项测试覆盖：低风险自动完成、结构错误暂停、替换文件恢复、高风险人工批准、服务重启恢复、损坏文件不重试、瞬时超时恢复、重试耗尽、Run/轨迹 API 和非法人工操作。

Docker 镜像构建已尝试两次，但本机当前无法连接 `auth.docker.io:443`，因此没有把镜像构建记为成功。这是外部网络阻断，不影响本地 Python 测试与 Compose 配置校验；网络恢复后需补做镜像构建和容器 HTTP 冒烟。

## 当前遗留问题

- API 当前同步运行，尚未通过 RabbitMQ 接收 Java 审核任务。
- Python Agent API 尚未校验 Java 服务身份，不能直接公开部署。
- SQLite 适合单机 MVP；后续多实例并发时需重新评估持久化方案。
- 当前工作流仅有本地规则异常检测，尚未实现 `query_history`、`retrieve_policy`、解释和报告工具。
- 人工信息目前保存在 checkpoint，下一阶段需要由 Java 用户身份与操作日志承接正式审计记录。
- 尚未完成 Agent 专项评测数据集和成功率等指标统计。

## 下一阶段

进入 Phase 3 跨服务异步协作：定义 Java/Python 消息契约，通过 RabbitMQ 触发 Agent Run，加入消息幂等、有限重试、结果回传和 Java 任务状态同步。先完成最小端到端链路，再加入 Outbox 和异常恢复增强。
