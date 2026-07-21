# Phase 6C：部署审计与全链路验收

日期：2026-07-21

## 目标定义

审计三个应用镜像、Compose 依赖、环境变量、持久化卷和健康检查，在独立环境中启动完整依赖，并用可重复脚本验证前端入口、OpenAPI、登录、文件上传、异步 Agent、人工复核和报告落库。

验收要求是不影响已有 Docker 数据，因此使用独立 Compose 项目名、独立宿主机端口和独立命名卷，不执行 `down -v`。

## 已完成内容

- 审计 Java 多阶段 Maven/JRE 镜像、Python非 root 镜像和 Vue/Nginx 多阶段镜像。
- 验证 Compose 配置可解析，服务依赖使用健康条件，文件与 checkpoint 使用独立 Volume。
- 启动独立 MySQL 8.4、Redis 7.4 和 RabbitMQ 4，三项均达到 healthy。
- 使用宿主机 Java、Python、Vue 连接独立容器基础设施，避免污染默认开发环境。
- 为 Vite 增加 `VITE_DEV_PROXY_TARGET`，支持非默认 Java 端口联调。
- 新增 `scripts/deployment_smoke.py`，统一检查 6 个入口并复用真实高风险 E2E 流程。
- 保存不含密码和 JWT 的结构化验收证据及 SHA-256。

## 请求链路

```text
Browser / deployment_smoke.py
→ Vue/Vite or Nginx /api proxy
→ Spring Security JWT login
→ immutable file version + SHA-256
→ audit task + integration_outbox (same MySQL transaction)
→ RabbitMQ request queue
→ Python consumer downloads exact version from Java internal API
→ LangGraph + 8 allow-listed tools
→ WAITING_FOR_HUMAN checkpoint
→ Java human review + resume outbox event
→ Python resumes from checkpoint and publishes result
→ Java integration_inbox deduplication
→ task/report/evidence persistence
→ frontend polling and report query
```

## 实际验收结果

- Frontend root：HTTP 200。
- Java via frontend proxy：HTTP 200。
- Java Actuator 与 OpenAPI：HTTP 200。
- Python health 与 OpenAPI：HTTP 200。
- 高风险任务：`WAITING_FOR_HUMAN → POLICY_CHECKED → REPORT_GENERATED → COMPLETED`。
- 两次独立运行最终产生 2 个完成任务、2 次人工复核、2 份版本化报告和 11 条证据。
- Flyway：V1 到 V7 共 7 个迁移全部成功。
- Outbox：4 条消息全部为 `PUBLISHED`；Inbox：4 条去重记录。
- RabbitMQ：`finagent.agent.requests` 与 `finagent.agent.results` 的 ready/unacknowledged 均为 0。
- 结构化证据：`data/deployment/phase6c-host-smoke.json`。
- 证据 SHA-256：`096C906D14F54E2ABBE5FC8DCCFFCDCD3ED6AF2C28344976342B4D5AD2A9A242`。

这些结果来自独立容器基础设施和宿主机应用进程。它们验证跨进程、跨数据库和跨消息队列链路，不代表应用镜像已经通过容器内运行验收。

## 最终测试结果

- Java：`64 tests`，失败 0，错误 0，`BUILD SUCCESS`。
- Python：`34 passed`。
- Ruff：应用、测试和部署 smoke 脚本全部通过。
- Vue：Vitest `9 passed`。
- Vue 生产构建：TypeScript 检查和 Vite 构建成功；JS 177.02 kB（gzip 64.49 kB），CSS 51.79 kB（gzip 10.73 kB）。
- `docker compose --env-file .env.example config --quiet`：通过。
- `git diff --check`：无空白错误，仅显示 Windows LF/CRLF 提示。

## 未完成项与外部阻塞

执行 `docker compose -p finagent-phase6c --env-file .env.example build` 两次，以及串行执行 `docker pull python:3.11-slim`，均在访问 `https://registry-1.docker.io` 时出现 TLS handshake timeout。本机没有 Python、Maven、Temurin、Node 和 Nginx 基础镜像缓存，因此无法离线构建三个应用镜像。

网络恢复后仍需：

1. 构建三个应用镜像。
2. 让六个服务全部以容器形式达到 healthy。
3. 对全容器入口重新运行 `deployment_smoke.py`。
4. 保存新的结构化证据，并明确替换本次“宿主机应用进程”限定。

## 关键设计原因

1. 独立 Compose 项目比复用默认项目安全：容器名、网络和 Volume 均隔离，既能真实迁移数据库，也不会覆盖已有演示数据。
2. 健康检查覆盖“进程可用”，smoke test 覆盖“业务可用”：只看到容器 running 不能证明登录、消息派发和人工恢复能工作。
3. 密码只通过环境变量传给脚本：原始证据保存消息 ID、哈希和状态，不保存凭证。
4. 前端只代理 Java：浏览器不直接调用 Python，组织权限和内部服务令牌边界保持一致。
5. 不把网络失败包装成构建成功：可公开项目的部署声明必须能被命令和原始证据复验。

## 面试讲解要点

- `depends_on: condition: service_healthy` 解决启动顺序，但不保证运行期永不掉线，因此 RabbitMQ 消费、Outbox 发布和数据库操作仍要设计重试与幂等。
- Outbox 解决“数据库提交成功但消息未发送”的双写问题；Inbox 通过稳定消息 ID 处理至少一次投递下的重复消息。
- Volume 保存原文件和 checkpoint，镜像保持无状态；原文件版本只新增不覆盖。
- Smoke test 为什么必须跑业务链路：它同时暴露 JWT、multipart、数据库迁移、内部下载、消息路由、checkpoint 和结果持久化的集成错误。
- 如何诚实解释部署限制：业务链路已在容器基础设施上验证，但完整应用镜像因外部仓库不可达仍是明确待办。

## 下一阶段

先在 Docker Hub 网络恢复时补齐 Phase 6C 的全容器验收。之后进入 Phase 6D：演示截图、视频脚本、最终项目说明、许可证和公开仓库清理。
