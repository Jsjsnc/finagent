# FinAgent

FinAgent 是一个基于 Spring Boot 与 LangGraph 的企业费用报销合规预审 Agent。它接收现有报销系统导出的待审核 Excel，识别票据、时效、限额、日期、金额、重复及拆分报销风险，并把原始单元格、制度依据和人工复核结论组织成可审计报告。项目采用 Java 业务平台与 Python Agent 服务分离的架构，不负责员工申请、领导审批、付款或会计入账。

> 当前阶段：核心功能、三端全量测试、完整应用镜像构建和六服务 Compose 健康验收均已完成。系统演示视频已公开，新版真实业务截图已更新。评测器已保存 24 条案例、148 条工具调用及 148 条参数检查原始记录，所有指标均来自实际运行。公开作者名为陈逸林。

## 项目目标

- 使用 Spring Boot 管理用户、RBAC、组织制度、合规参数、文件版本、审核任务、人工复核和审计日志。
- 使用 FastAPI 与 LangGraph 实现受约束的 Agent 状态机和工具编排。
- 通过 HTTP 与 RabbitMQ 完成 Java、Python 服务协作。
- 对无有效发票、超期提交、分类限额、异常日期、非正金额、重复报销和疑似拆分报销进行可定位的规则预审。
- 使用合成数据评测工具选择、参数传递、异常识别、失败恢复和人工介入效果。
- 提供可运行、可测试、可部署、可公开展示的完整求职作品。

## 界面预览

以下截图于 2026-07-26 从本地真实 JWT 会话、Java API、MySQL 业务数据和 Python Agent checkpoint 中重新截取，不是静态设计稿。展示数据全部来自合成费用文件。

![FinAgent 审核工作台](docs/assets/screenshots/01-dashboard.png)

| Agent 真实工具轨迹 | 全屏人工复核工作台 |
| --- | --- |
| ![Agent 真实工具轨迹](docs/assets/screenshots/02-agent-trace.png) | ![全屏人工复核工作台](docs/assets/screenshots/03-human-review.png) |

![版本化审核报告](docs/assets/screenshots/04-audit-report.png)

## 演示视频

- [观看 FinAgent 系统演示视频（哔哩哔哩）](https://www.bilibili.com/video/BV1cv3E6HEa6/)
- 数据边界：视频只使用本地合成费用数据，不包含真实企业文件、个人财务信息、密码或密钥。

## 技术栈

| 层次 | 技术 |
| --- | --- |
| Java 业务服务 | Java 21、Spring Boot 3、Spring Security、MySQL、Redis、RabbitMQ |
| Python Agent 服务 | Python 3.11+、FastAPI、LangGraph、pandas、openpyxl |
| 前端 | Vue 3、TypeScript、Vue Router、Lucide、Vite |
| 部署 | Docker、Docker Compose |
| 测试 | JUnit 5、pytest、Vitest、固定合成评测集、真实浏览器验收 |

## 仓库结构

```text
finagent/
├─ java-service/        Spring Boot 业务平台
├─ agent-service/       FastAPI + LangGraph Agent 服务
├─ frontend/            Vue 3 管理界面
├─ data/                合成数据、制度样例和评测数据
├─ docs/                架构决策、开发记录和评测报告
├─ deploy/              部署相关配置
├─ compose.yaml         本地一键启动入口
└─ .env.example         环境变量示例
```

## 当前可用入口

当前已提供以下接口和开发入口：

- Java：`GET http://localhost:8080/api/v1/health`
- Java 登录：`POST http://localhost:8080/api/v1/auth/login`
- Java 当前用户：`GET http://localhost:8080/api/v1/auth/me`
- Java 新建财务文件：`POST http://localhost:8080/api/v1/files`
- Java 新建文件版本：`POST http://localhost:8080/api/v1/files/{fileId}/versions`
- Java 文件列表与详情：`GET http://localhost:8080/api/v1/files`
- Java 上传记录：`GET http://localhost:8080/api/v1/files/upload-attempts`
- Java 创建审核任务：`POST http://localhost:8080/api/v1/audit-tasks`
- Java 审核任务列表与详情：`GET http://localhost:8080/api/v1/audit-tasks`
- Java 任务状态迁移：`POST http://localhost:8080/api/v1/audit-tasks/{taskId}/transitions`
- Java 操作日志：`GET http://localhost:8080/api/v1/operation-logs`
- Java 发起 Agent 执行：`POST http://localhost:8080/api/v1/audit-tasks/{taskId}/agent-execution`
- Java 查询 Agent 执行：`GET http://localhost:8080/api/v1/audit-tasks/{taskId}/agent-execution`
- Java 查询 Agent 工具轨迹：`GET http://localhost:8080/api/v1/audit-tasks/{taskId}/agent-execution/tool-calls`
- Java 查询原始行与逐项复核上下文：`GET http://localhost:8080/api/v1/audit-tasks/{taskId}/agent-execution/review-context`
- Java 提交人工复核：`POST http://localhost:8080/api/v1/audit-tasks/{taskId}/human-reviews`
- Java 查询最新报告：`GET http://localhost:8080/api/v1/audit-tasks/{taskId}/reports/latest`
- Java 制度目录与版本：`GET/POST http://localhost:8080/api/v1/policies`、`POST /api/v1/policies/{policyId}/versions`
- Java 合规参数：`GET http://localhost:8080/api/v1/system-settings/compliance`、`PUT /api/v1/system-settings/compliance/{key}`
- Java 用户角色与权限矩阵：`GET http://localhost:8080/api/v1/access-management/users|roles`
- Java Swagger：`http://localhost:8080/swagger-ui.html`
- Python：`GET http://localhost:8000/api/v1/health`
- Python Excel 解析：`POST http://localhost:8000/api/v1/tools/parse-excel`
- Python 字段校验：`POST http://localhost:8000/api/v1/tools/validate-schema`
- Python 非破坏性清洗：`POST http://localhost:8000/api/v1/tools/clean-data`
- Python 规则检测：`POST http://localhost:8000/api/v1/tools/detect-rule-anomalies`
- Python 组合预览：`POST http://localhost:8000/api/v1/tools/audit-preview`
- Python 创建 Agent Run：`POST http://localhost:8000/api/v1/agent/runs`
- Python 查询 Agent Run：`GET http://localhost:8000/api/v1/agent/runs/{runId}`
- Python 恢复人工节点：`POST http://localhost:8000/api/v1/agent/runs/{runId}/resume`
- Python 工具调用轨迹：`GET http://localhost:8000/api/v1/agent/runs/{runId}/tool-calls`
- Python 查询生成报告：`GET http://localhost:8000/api/v1/agent/runs/{runId}/report`
- Python Swagger：`http://localhost:8000/docs`
- RabbitMQ 管理界面：`http://localhost:15672`
- 前端工作台：`http://localhost:5173`
- 前端品牌登录页：`http://localhost:5173/login`
- 前端高风险任务详情演示：`http://localhost:5173/tasks/3`

## 本地开发要求

- JDK 21
- Python 3.11 或 3.12
- Node.js 22 或 24
- Docker Desktop 与 Docker Compose

数据库、Redis 和 RabbitMQ 统一使用容器运行，不建议在 Windows 中重复安装。

## 快速启动

1. 复制 `.env.example` 为 `.env`，仅在本地填写真实配置。
2. 启动 Docker Desktop。
3. 执行：

```bash
docker compose up --build
```

2026-07-26 已重新执行 `docker compose up -d --build`：Java、Python、Vue 三个应用镜像全部构建成功，MySQL、Redis、RabbitMQ、Java、Python 和前端六个服务全部为 healthy。前端入口、前端到 Java 代理、Java Actuator/OpenAPI、Python 健康接口/OpenAPI 共六个入口均返回 HTTP 200。完整高风险异步业务 smoke 仍可使用下方脚本和本地管理员密码重复执行；2026-07-21/22 已保存的真实异步链路证据继续保留在仓库中。

首次创建本地管理员时，在未提交的 `.env` 中显式配置：

```dotenv
FINAGENT_BOOTSTRAP_ENABLED=true
BOOTSTRAP_ADMIN_USERNAME=admin
BOOTSTRAP_ADMIN_PASSWORD=请替换为本地强密码
```

管理员创建成功后可将 `FINAGENT_BOOTSTRAP_ENABLED` 改回 `false`。初始化器具备幂等检查，重复启动不会重复插入同名用户；密码只以 BCrypt 哈希保存。

文件上传默认支持 `xlsx`、`xls` 和 `csv`，单文件上限为 20 MiB。每次上传都会生成 SHA-256，原始内容使用随机存储键保存；新版本只新增记录和文件，不覆盖旧版本。容器部署通过独立 Volume 持久化原文件。

审核任务必须绑定一个明确且不可变的文件版本。新任务从 `UPLOADED` 开始，只能按照显式状态机迁移；迁移请求必须提交当前 `version` 作为 `expectedVersion`，过期请求返回 HTTP 409，防止并发覆盖。每次创建和迁移都会记录状态历史及带 `correlationId` 的操作日志，非法迁移同样保留失败日志。

当前状态主路径：

```text
UPLOADED -> PARSED -> VALIDATED -> ANALYZED
         -> POLICY_CHECKED -> REPORT_GENERATED -> COMPLETED
```

无异常任务在生成解释和报告后直接完成。发现合规异常时，Agent 先查询同组织历史审核、检索已发布制度并生成风险说明，再进入 `WAITING_FOR_HUMAN/COMPLIANCE_REVIEW_REQUIRED`；复核人必须查看只读 Excel 行与高亮单元格，对每项异常标记 `CONFIRMED` 或 `FALSE_POSITIVE`，提交后从 checkpoint 继续生成报告。前端状态机以持久化状态历史为准，不使用固定数组伪造执行顺序。需要补充数据时同样可以进入 `WAITING_FOR_HUMAN`；不可恢复错误和主动终止分别进入 `FAILED`、`CANCELLED`。

Python 数据工具当前只接受 `.xlsx`，单文件默认上限 10 MiB、单工作表默认上限 20,000 行。中文和英文表头会映射为稳定的内部字段；所有清洗在内存副本上完成，并保留原文件 SHA-256、来源行号和逐项变更记录。组合预览在结构校验失败时停止，不会继续执行清洗和异常检测。

Agent Run 会把上传文件保存为不可覆盖的内容寻址副本，LangGraph State 只保存受控文件引用和 SHA-256。数据依次经过解析、校验、非破坏性清洗和规则检测；缺失字段进入 `DATA_CORRECTION_REQUIRED`，上传修正版后从 checkpoint 恢复。无异常路径跳过历史查询和制度检索，直接生成解释与报告；存在异常时执行 `query_history → retrieve_policy → generate_explanation`，随后以 `COMPLIANCE_REVIEW_REQUIRED` 暂停，人工逐项复核后再执行 `generate_report`。可重试系统异常默认最多重试 2 次，结构或业务错误不重试。Java 任务状态仍是业务事实来源，Python Run 状态只描述工作流执行生命周期。

`retrieve_policy` 优先通过 Java 内部接口读取当前组织制度中心的已发布、不可变版本，并按异常类型返回条款级引用；Java 不可用时才使用仓库内合成制度作为本地开发回退。接口边界允许后续替换为独立 RAG 服务。解释与报告通过 `NarrativeProvider` 统一接口生成：默认 `mock` 是可复现的离线模板；配置 `LLM_PROVIDER=openai-compatible`、模型地址、密钥和模型名后才调用真实模型。mock 结果不会冒充大模型评测结果。

Java发起Agent执行时，会在同一数据库事务中写入`agent_executions`和`integration_outbox`。后台发布器把版本化请求事件发送到RabbitMQ；Python使用内部服务令牌从Java下载指定的不可变文件版本，校验SHA-256后运行LangGraph，并把结果事件发回Java。Java使用`integration_inbox`去重结果消息。高风险复核决定和恢复命令同样在一个 Java 事务中写入`human_reviews`与Outbox；Python从原 checkpoint 继续，最终报告按版本写入`audit_reports`与`audit_report_evidence`。消息采用至少一次投递语义，双方通过稳定消息ID实现幂等，而不是声称无法保证的绝对“只投递一次”。

完全合成的基础开发样例工作簿位于：

- [`data/synthetic/synthetic_expense_audit_cases.xlsx`](data/synthetic/synthetic_expense_audit_cases.xlsx)

Phase 6A 固定评测题库位于：

- 机器可读标准答案：[`data/evaluation/dataset-v1.json`](data/evaluation/dataset-v1.json)
- 人类可读审阅目录：[`data/evaluation/finagent-evaluation-dataset-v1.xlsx`](data/evaluation/finagent-evaluation-dataset-v1.xlsx)

评测题库使用固定种子 `20260721`，包含正常文件、字段缺失、格式错误、重复数据、异常金额、制度冲突、工具超时、数据库查询失败和高风险人工审核。业务异常与执行错误分别建模，故障由下一阶段 evaluator 在工具边界注入，不通过伪造 Excel 内容实现。题库只是评测输入和标准答案，不是效果指标。

## 分服务验证

Java 服务：

```powershell
cd java-service
.\mvnw.cmd verify
```

Python Agent 服务：

```powershell
cd agent-service
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -e ".[dev]"
.\.venv\Scripts\ruff.exe check app tests
.\.venv\Scripts\pytest.exe --cov=app
```

2026-07-26 当前实际全量结果：Java `68 tests` 全部通过；Python `40 tests` 全部通过且 Ruff 通过；前端 Vitest `11 tests` 全部通过，`vue-tsc` 与 Vite 生产构建成功。此前覆盖率运行结果为应用代码 `89%`，本阶段没有重新生成覆盖率数字，因此不把旧覆盖率冒充为当前结果。真实 MySQL/RabbitMQ 合规预审联调已完成：8 个工具全部成功，检出 9 个预设异常单元格并引用 3 条组织制度，9 条人工 finding 结论成功传入 checkpoint，任务到达 `COMPLETED/REPORT_GENERATED`。三个应用镜像已完成构建，六个 Compose 服务均通过健康检查。

Phase 6C 的独立部署验收使用单独 Compose 项目、端口和数据卷启动 MySQL 8.4、Redis 7.4 与 RabbitMQ 4，三项健康检查均为 healthy。前端入口、前端到 Java 代理、Java Actuator、Java OpenAPI、Python 健康接口和 Python OpenAPI 共 6 项检查均返回 HTTP 200。高风险合成文件通过 Outbox、RabbitMQ 和 LangGraph 到达 `WAITING_FOR_HUMAN`，批准后恢复至 `COMPLETED/REPORT_GENERATED`；7 个 Flyway 迁移成功，Outbox 4 条消息全部发布，Inbox 4 条消息完成去重落库，最终两条业务队列积压均为 0。结构化原始证据见 [`data/deployment/phase6c-host-smoke.json`](data/deployment/phase6c-host-smoke.json)。这次结果使用宿主机应用进程，不等同于完整应用镜像已验收。

Phase 6A 的实际验证结果：评测契约 `6 passed`；JSON 包含 24 个唯一案例并覆盖 9 类必选场景；Excel 的 4 项质量门禁均为 `PASS`；导出后重新导入确认 6 个工作表存在，公式错误扫描为 0，并完成逐表视觉检查。上述结果验证的是评测题库质量，不是 Agent 成功率或准确率。

最新实际 mock 基线（数据集 v1.1.0）：24/24 个案例终态匹配，24/24 条工具路径匹配，148/148 次工具参数检查通过；业务异常 TP=28、FP=0、FN=0；4/4 个故障案例达到预期结果，其中 2/2 个可恢复故障在限制内恢复；高风险人工介入 TP=12、TN=12、FP=0、FN=0。平均审核时间 588.854 ms，中位数 635.553 ms，P95 716.427 ms。外部计费模型调用 0，非计费模板叙事调用 31，模型成本为 ¥0。

这些 100% 数值只表示当前确定性实现与 24 条固定合成回归标准答案一致，不代表真实企业数据准确率、未知数据泛化能力或真实大模型推理准确率。本次耗时只覆盖本地 Python Agent 工作流，不包含 Java、RabbitMQ、容器网络和外部模型延迟。原始结果和完整口径见 [`docs/evaluation/mock-baseline-v1.md`](docs/evaluation/mock-baseline-v1.md)。

复现完整评测：

```powershell
cd agent-service
.\.venv\Scripts\python.exe -m app.evaluation `
  --output-dir ..\outputs\evaluation\local-rerun
```

前端 2026-07-26 的实际验证结果：Vitest `11 passed`；`vue-tsc` 类型检查与 Vite 生产构建成功；生产包 JavaScript `202.46 kB`（gzip `72.30 kB`）、CSS `84.81 kB`（gzip `16.79 kB`）。新增回归测试覆盖报告尚未生成时保留复核上下文、逐项判定后自动前进和仅看未处理；浏览器完成 `1440 × 900` 与 `720 × 900` 登录页视觉检查，控制台无 warning/error。此前真实链路验收覆盖 JWT 登录、制度中心、8 项合规设置、ADMIN 10 项权限、8 条工具轨迹、Excel 只读预览、异常单元格高亮、Agent 风险/制度说明和可打印报告。页面展示的数据来自本地合成业务运行，不等同于生产环境指标。

真实高风险联调可在服务启动后复现：

```powershell
$env:FINAGENT_E2E_PASSWORD='你的本地管理员密码'
.\agent-service\.venv\Scripts\python.exe .\scripts\e2e_phase4.py
```

部署级健康检查和高风险异步链路可一并复现：

```powershell
$env:FINAGENT_E2E_PASSWORD='你的本地管理员密码'
.\agent-service\.venv\Scripts\python.exe .\scripts\deployment_smoke.py `
  --output .\outputs\deployment\smoke.json
```

脚本不会把密码写入结果文件。宿主机启动前端且 Java 不在默认 `8080` 端口时，可通过 `VITE_DEV_PROXY_TARGET` 指定开发代理目标；生产容器仍由 Nginx 代理到 Compose 内的 `java-service:8080`。

Vue 前端：

```powershell
cd frontend
npm install
npm test
npm run build
```

前端使用统一 HTTP 客户端访问 Java API，JWT 仅保存在浏览器 `sessionStorage`；HTTP 401 会清除会话并由路由守卫返回登录页。Agent 工具轨迹和逐项复核上下文都通过 Java 的组织权限校验门面查询 Python，避免浏览器直接接触内部 Agent 接口。制度中心支持首次建档和新增不可变版本；任务详情提供全屏双栏人工复核台，左侧独立滚动并高亮 Excel 原始行和单元格，右侧逐条展示异常原因与制度依据，判定后自动前进，底部固定总体意见和报告提交入口。最终报告支持打印或另存 PDF。演示视频及新版截图均已回填；推送后还需在 GitHub 页面复核 Mermaid、图片和相对链接的实际渲染效果。

## 开发原则

- 原始财务文件只读保存，任何清洗和报告均生成新版本。
- Java 服务是业务任务状态的事实来源。
- Agent 只能使用白名单工具和结构化参数，不执行模型生成的任意 SQL。
- 高风险任务必须进入人工审核节点。
- 所有密钥通过环境变量注入，仓库只提交 `.env.example`。
- 所有效果指标必须来自可复现的真实评测。

## 文档

- [总体架构](docs/architecture/overview.md)
- [开发路线图](docs/roadmap.md)
- [Windows 开发环境](docs/setup/windows.md)
- [服务边界 ADR](docs/adr/0001-service-boundaries.md)
- [开发记录](docs/development-log/2026-07-17-phase-0.md)
- [认证链路开发记录](docs/development-log/2026-07-20-phase-1-authentication.md)
- [文件版本开发记录](docs/development-log/2026-07-20-phase-1-file-versions.md)
- [审核任务与状态历史开发记录](docs/development-log/2026-07-20-phase-1-audit-tasks.md)
- [报销数据契约 v1](docs/design/expense-data-contract-v1.md)
- [Python 数据工具开发记录](docs/development-log/2026-07-20-phase-2-data-tools.md)
- [Agent 工作流设计](docs/design/agent-workflow-mvp.md)
- [LangGraph Agent 工作流开发记录](docs/development-log/2026-07-20-phase-2-agent-workflow.md)
- [异步消息契约 v1](docs/design/async-agent-message-contract-v1.md)
- [Java/Python 异步协作开发记录](docs/development-log/2026-07-20-phase-3-async-integration.md)
- [制度检索、报告和人工恢复开发记录](docs/development-log/2026-07-20-phase-4-human-review-and-report.md)
- [前端体验设计](docs/design/frontend-experience.md)
- [前端高保真静态体验开发记录](docs/development-log/2026-07-21-phase-5-frontend-showcase.md)
- [前端真实 API 接入与联调开发记录](docs/development-log/2026-07-21-phase-5-api-integration.md)
- [专项评测数据集 v1](docs/design/evaluation-dataset-v1.md)
- [可复现评测数据集开发记录](docs/development-log/2026-07-21-phase-6a-evaluation-dataset.md)
- [Mock Baseline v1 评测报告](docs/evaluation/mock-baseline-v1.md)
- [批量评测执行器开发记录](docs/development-log/2026-07-21-phase-6b-evaluation-runner.md)
- [Docker Compose 部署与验收](docs/deployment/docker-compose.md)
- [部署验收开发记录](docs/development-log/2026-07-21-phase-6c-deployment-verification.md)
- [数据库 ER 设计](docs/architecture/database-er.md)
- [演示视频脚本](docs/demo/video-script.md)
- [求职作品证据摘要](docs/release/portfolio-evidence.md)
- [公开发布清单](docs/release/github-release-checklist.md)
- [公开展示收尾开发记录](docs/development-log/2026-07-21-phase-6d-public-showcase.md)
- [费用报销合规预审增强开发记录](docs/development-log/2026-07-22-phase-7-expense-compliance.md)
- [人工复核工作台与视觉差异化开发记录](docs/development-log/2026-07-26-phase-7b-review-workbench.md)

## 使用许可

本仓库采用自定义 source-available 许可，仅允许个人学习、审阅和非商业本地运行。未经书面许可，不得用于商业用途，不得将本项目或其衍生版本作为他人的求职作品、课程作业、毕业设计或学术成果提交。详见 [LICENSE](LICENSE) 与 [NOTICE](NOTICE)。
