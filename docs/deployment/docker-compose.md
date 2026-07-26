# Docker Compose 部署与验收

## 部署边界

FinAgent 使用一个 Compose 文件管理 MySQL、Redis、RabbitMQ、Spring Boot、FastAPI/LangGraph 和 Vue/Nginx。它不是 Kubernetes 或微服务平台；目标是让求职演示环境能够一条命令启动，同时保留清楚的服务边界。

## 首次启动

复制环境变量示例并只在本地填写密码和随机密钥：

```powershell
Copy-Item .env.example .env
```

至少需要修改：

- `MYSQL_PASSWORD` 与 `MYSQL_ROOT_PASSWORD`
- `RABBITMQ_DEFAULT_PASS`
- `JWT_SECRET`
- `INTERNAL_SERVICE_TOKEN`
- 首次初始化时的 `BOOTSTRAP_ADMIN_PASSWORD`

真实 `.env` 已被 `.gitignore` 排除。初始化管理员时设置 `FINAGENT_BOOTSTRAP_ENABLED=true`；确认账号创建后可改回 `false`。

先检查变量解析结果，再构建和启动：

```powershell
docker compose --env-file .env config
docker compose --env-file .env up -d --build
docker compose --env-file .env ps
```

不要在仍需保留演示数据时执行 `docker compose down -v`，因为 `-v` 会删除数据库、消息队列和文件存储卷。

## 健康检查

| 服务 | 容器内检查 | 默认宿主机入口 |
| --- | --- | --- |
| MySQL | `mysqladmin ping` | `localhost:3306` |
| Redis | `redis-cli ping` | `localhost:6379` |
| RabbitMQ | `rabbitmq-diagnostics ping` | `localhost:5672` / `localhost:15672` |
| Java | `/actuator/health` | `http://localhost:8080` |
| Python | `/api/v1/health` | `http://localhost:8000` |
| Vue/Nginx | `/health` | `http://localhost:5173` |

Java 只会在 MySQL、Redis、RabbitMQ 健康后启动；Python 等待 Java 和 RabbitMQ；前端等待 Java 和 Python。依赖顺序用于减少启动期误报，不替代应用自身的重连和幂等设计。

## 部署级 smoke test

所有服务健康后执行：

```powershell
$env:FINAGENT_E2E_PASSWORD='你的本地管理员密码'
.\agent-service\.venv\Scripts\python.exe .\scripts\deployment_smoke.py `
  --output .\outputs\deployment\smoke.json
```

脚本会验证前端、前端 API 代理、Java Actuator/OpenAPI、Python 健康接口/OpenAPI，然后运行真实的合规异常审核：登录、上传不可变文件版本、创建任务、Outbox 派发、RabbitMQ 消费、历史/制度查询、LangGraph 暂停、逐项人工复核、checkpoint 恢复、结果回传和报告查询。输出包含消息 ID、状态历史、异常单元格、制度引用、报告哈希和健康检查耗时，但不包含登录密码或 JWT。

## 非默认宿主机端口

本地已有服务占用默认端口时，可以在未提交的 `.env` 中修改 `MYSQL_PORT`、`REDIS_PORT`、`RABBITMQ_AMQP_PORT`、`RABBITMQ_MANAGEMENT_PORT`、`JAVA_SERVICE_PORT`、`AGENT_SERVICE_PORT` 和 `FRONTEND_PORT`。容器间通信仍使用服务名和容器端口，不随宿主机端口改变。

宿主机运行 Vite 时可覆盖开发代理：

```powershell
$env:VITE_DEV_PROXY_TARGET='http://127.0.0.1:18080'
npm run dev -- --port 15173
```

## 2026-07-21 验收状态

- `docker compose config`：通过。
- 独立 Compose 项目的 MySQL、Redis、RabbitMQ：全部 healthy。
- 宿主机 Java、Python、Vue 连接上述独立基础设施：6 个入口均为 HTTP 200。
- 两次高风险异步审核：均完成暂停、人工批准、恢复和报告持久化。
- MySQL：7 个 Flyway 迁移成功；2 个任务和 2 个 Agent execution 均完成。
- RabbitMQ：请求与结果队列最终 ready/unacknowledged 均为 0。
- 完整应用镜像构建：未完成。Docker daemon 访问 `registry-1.docker.io` 时多次发生 TLS handshake timeout，包括串行 `docker pull python:3.11-slim`。

因此当前证据证明业务部署链路可运行，但不声称三个应用镜像已经构建并在容器内通过测试。网络恢复后需要重新执行 `up -d --build` 和同一个 smoke test，替换本阶段证据中的宿主机运行限定。

## 2026-07-22 费用合规增强验收

- Flyway V1–V9 均已在真实 MySQL 8.4 执行成功；制度文档、不可变制度版本、合规参数和逐项复核字段已落库。
- Java、RabbitMQ 与 Python 真实链路检出 9 个异常单元格：`D6`、`E4`、`G5`、`G7`、`G10`、`G11`、`H3`、`H8`、`H9`。
- Agent 从 Java 制度中心引用 `E2E-EXPENSE-POLICY#S1/#S5/#S4`，并读取 8 个组织级合规参数。
- 人工提交 `COMPLETE_REVIEW` 和 9 条 finding 结论后，任务从 checkpoint 恢复到 `COMPLETED/REPORT_GENERATED`。
- 最终报告包含异常、历史、制度和人工复核证据；浏览器验收确认 Excel 只读预览、9 个高亮单元格、三类 Agent 说明和“打印 / 保存 PDF”入口可用，控制台无 error/warn。
- 当日 Docker Hub TLS 超时限制仍然存在，因此该阶段采用“容器基础设施 + 宿主机应用进程”的验收口径；该镜像构建限制已在下方 2026-07-26 复验中解除。

## 2026-07-26 完整应用镜像复验

- 执行 `docker compose up -d --build` 成功，Java、Python 和 Vue/Nginx 三个应用镜像全部构建完成。
- MySQL、Redis、RabbitMQ、Java、Python 和前端六个服务全部进入 `healthy`。
- 前端入口、前端到 Java 代理、Java Actuator、Java OpenAPI、Python 健康接口和 Python OpenAPI 共六个入口均返回 HTTP 200。
- Java JUnit 68/68、Python pytest 40/40、Ruff 和前端 Vitest 11/11 全部通过；前端 `vue-tsc` 与 Vite 生产构建成功。
- 本地环境将 Java 宿主机端口覆盖为 `18080`，不改变容器内部 `java-service:8080` 通信。
- 本次没有从未提交配置中取得管理员明文密码，因此没有重新执行需要登录的完整高风险业务 smoke；2026-07-21/22 已保存的真实异步暂停、人工恢复和报告持久化证据继续有效。公开表述必须区分“当前镜像及健康入口已验收”和“当前镜像的登录业务 smoke 待复跑”。
