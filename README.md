# FinAgent

FinAgent 是一个基于 Spring Boot 与 LangGraph 的财务数据审核 Agent 平台。项目采用 Java 业务平台与 Python Agent 服务分离的架构，围绕财务 Excel 文件实现可追踪、可恢复、可人工介入的审核流程。

> 当前阶段：Phase 0 — 工程骨架与开发环境。业务功能尚未开始实现，README 不展示任何未经实际测试的效果指标。

## 项目目标

- 使用 Spring Boot 管理用户、权限、文件版本、审核任务、人工复核和审计日志。
- 使用 FastAPI 与 LangGraph 实现受约束的 Agent 状态机和工具编排。
- 通过 HTTP 与 RabbitMQ 完成 Java、Python 服务协作。
- 使用合成数据评测工具选择、异常识别、失败恢复和人工介入效果。
- 提供可运行、可测试、可部署、可公开展示的完整求职作品。

## 计划技术栈

| 层次 | 技术 |
| --- | --- |
| Java 业务服务 | Java 21、Spring Boot 3、Spring Security、MySQL、Redis、RabbitMQ |
| Python Agent 服务 | Python 3.11+、FastAPI、LangGraph、pandas、openpyxl |
| 前端 | Vue 3、TypeScript、Vite |
| 部署 | Docker、Docker Compose |
| 测试 | JUnit 5、pytest、Vitest，后续加入 Testcontainers 与 Playwright |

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

当前工程骨架提供以下健康检查：

- Java：`GET http://localhost:8080/api/v1/health`
- Python：`GET http://localhost:8000/api/v1/health`
- Python Swagger：`http://localhost:8000/docs`
- RabbitMQ 管理界面：`http://localhost:15672`
- 前端：`http://localhost:5173`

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

MySQL、Redis和RabbitMQ容器已完成健康检查。应用镜像构建目前受本机Docker Hub DNS解析异常影响；Java、Python和前端已改用宿主机进程完成运行时冒烟测试。详细证据见开发记录。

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

Vue 前端：

```powershell
cd frontend
npm install
npm test
npm run build
```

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
