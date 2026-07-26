# FinAgent 求职作品证据摘要

本页用于快速回答“你实际做了什么、证据在哪里、哪些话不能说”。数字均来自截至 2026-07-26 已保存的测试、评测或端到端验收结果。

## 可验证工程成果

| 能力 | 实现证据 | 实际验收 |
| --- | --- | --- |
| Java 企业后端 | JWT、RBAC、组织隔离、制度版本、合规设置、文件版本、状态机、Outbox/Inbox、逐项复核、报告版本 | JUnit 68/68 通过 |
| Python Agent | FastAPI、LangGraph、8 个白名单工具、报销合规规则、checkpoint、有限重试、人工恢复 | pytest 40/40，Ruff 通过 |
| 跨服务协作 | Java 事务 Outbox、RabbitMQ、Python 消费、HTTP 文件下载、Java Inbox 去重 | 高风险任务端到端完成，队列最终积压 0 |
| 前端全栈 | Vue 3、TypeScript、JWT 会话、制度/设置/RBAC 页面、Excel 异常高亮、双栏逐项复核与可打印报告 | Vitest 11/11，生产构建成功，真实浏览器控制台无 warning/error |
| 数据与评测 | 固定种子合成题库、故障注入、逐调用参数检查、JSONL 原始结果、SHA-256 manifest | 24 条案例、148 条调用、148 条参数检查 |
| 部署 | Compose 健康依赖、持久化卷、部署 smoke test | 三个应用镜像构建成功，六服务 healthy，6 个入口 HTTP 200；此前真实异步人工恢复链路完成 |

## 评测数字及边界

- 案例终态匹配：24/24。
- 工具路径匹配：24/24。
- 工具参数检查：148/148。
- 异常识别：TP=28、FP=0、FN=0。
- 故障结果符合预期：4/4；可恢复故障恢复：2/2。
- 高风险人工介入：TP=12、TN=12、FP=0、FN=0。
- 平均 588.854 ms，中位数 635.553 ms，P95 716.427 ms。
- 外部计费模型调用 0，模型成本 ¥0。

边界：固定合成回归集、确定性规则与 mock 叙事 provider。不能把这些数字描述为真实企业数据准确率、未知数据泛化率或真实大模型推理准确率。

## 简历安全表述示例

1. 设计并实现 Spring Boot 与 LangGraph 分离的费用报销合规预审 Agent，通过事务 Outbox、RabbitMQ 和消费幂等连接 Java 业务状态与 Python 工具编排，支持发现异常后补齐历史/制度证据、人工中断和 checkpoint 恢复。
2. 实现不可变财务文件与制度版本、组织级合规参数、Excel 原始单元格定位、逐项人工结论、SHA-256 完整性校验和版本化报告证据，保证预审过程可追踪、可恢复、可审计。
3. 构建 24 条合成案例的可复现评测集与批量执行器，保存 148 次真实工具调用及参数检查；固定回归集上终态和工具路径均 24/24 匹配，并明确区分 mock 结果与真实模型效果。

面试时应主动补充“24 条固定合成回归集”的限定，比只说“准确率 100%”更可信。

## 已知限制

- 制度检索当前读取 Java 制度中心的 Markdown 条款，并保留本地合成制度回退，不是独立向量 RAG 服务；接口已保留替换边界。
- 规则、结构验证和高风险阈值由确定性代码控制，默认 mock provider 不代表真实 LLM 质量。
- Python checkpoint 使用 SQLite，适合单机 MVP；多实例需要共享 checkpoint 存储。
- 2026-07-26 已完成完整应用镜像构建、六服务健康检查和六入口 HTTP 验证；使用当前镜像重新执行需要登录的高风险业务 smoke test仍需本地管理员密码。
- 系统演示视频已公开，新版真实业务截图已回填 README。

## 证据索引

- 原始评测：`data/evaluation/results/mock-baseline-v1/`
- 评测报告：`docs/evaluation/mock-baseline-v1.md`
- 部署证据：`data/deployment/phase6c-host-smoke.json`
- 部署记录：`docs/development-log/2026-07-21-phase-6c-deployment-verification.md`
- UI 截图：`docs/assets/screenshots/`
- 演示视频：[哔哩哔哩 BV1cv3E6HEa6](https://www.bilibili.com/video/BV1cv3E6HEa6/)
- 全阶段开发记录：`docs/development-log/`
