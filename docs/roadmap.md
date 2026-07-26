# FinAgent 开发路线图

## Phase 0：工程骨架与开发环境

- Java、Python、Vue 最小服务
- Docker Compose 基础设施
- 健康检查和基础测试
- README、架构决策和开发记录

退出条件：三个工程能独立构建；Docker 可用时整套服务能够启动。

## Phase 1：Spring Boot 业务 MVP

- Flyway 数据库迁移
- 用户、JWT 和 RBAC
- 文件上传和不可变版本
- 审核任务、状态历史和操作日志
- 统一异常响应和接口测试

退出条件：用户能够登录、上传文件、创建任务并查看状态历史。

## Phase 2：Python Agent MVP（已完成）

- AgentState 和 LangGraph 状态图
- `parse_excel`、`validate_schema`、`clean_data`
- `detect_anomaly` 初版规则
- 工具注册、参数校验和节点级测试

退出条件：命令行或 API 可以对合成 Excel 完成基础审核流程。

## Phase 3：跨服务异步协作（MVP 已完成）

- RabbitMQ 请求及结果事件
- Outbox、消费幂等、超时和有限重试
- Java 不可变文件版本内部下载 API
- Agent 状态快照和失败现场

退出条件：Java 创建任务后可异步驱动 Python Agent 并持久化全过程。

## Phase 4：制度检索、解释和人工审核（已完成）

- `query_history`、`retrieve_policy`
- `generate_explanation`、`generate_report`
- 高风险人工审核和中断恢复
- 报告版本及证据引用

退出条件：高风险任务必须人工确认，批准后能够从中断点继续。

## Phase 5：前端和端到端体验（已完成）

- [x] 视觉系统、信息架构和品牌登录页
- [x] 工作台、文件、任务列表、任务详情和审计日志高保真静态页
- [x] Agent 执行轨迹、异常证据、人工审核与报告预览
- [x] 桌面端浏览器视觉验收、Vitest 和生产构建
- [x] JWT 会话、路由守卫、统一 HTTP 客户端和错误状态
- [x] 接入登录、文件、任务、执行、复核、报告与日志真实 API
- [x] 完成前后端端到端演示验收

退出条件：核心演示流程无需手工调用 API。

## Phase 6：专项评测与公开发布

- [x] Phase 6A：固定种子、24 个案例、9 类场景和机器可读标准答案
- [x] Phase 6A：Pydantic 评测契约、自动化测试和 6 工作表 Excel 审阅目录
- [x] Phase 6B：批量 evaluator、故障注入、人工动作和原始运行结果
- [x] Phase 6B：成功率、工具准确率、异常识别率、恢复率、耗时和成本统计
- [x] Phase 6C：Compose 配置、健康检查、环境变量和持久化卷审计
- [x] Phase 6C：独立容器基础设施 + 宿主机应用全链路 smoke test
- [x] Phase 6C：可重复部署检查脚本和结构化原始证据
- [x] Phase 6C：2026-07-26 完成 Java、Python、Vue 应用镜像构建与六服务容器健康复验
- [ ] Phase 6C：使用当前应用镜像和本地管理员密码重新保存完整高风险业务 smoke 结果
- [x] Phase 6D：真实页面截图、数据库 ER 图和演示视频脚本
- [x] Phase 6D：公开指标证据摘要、许可声明和 GitHub 发布清单
- [x] Phase 6D：本人完成系统演示视频录制
- [x] Phase 6D：上传演示视频并回填公开 URL
- [x] Phase 7B：重新截取新版审核工作台、Agent 轨迹、人工复核台和审核报告

退出条件：所有公开指标均可由仓库命令重新生成，并保存原始结果。

## Phase 7：企业费用报销合规预审增强（已完成）

- [x] 将业务边界收窄为接收现有报销系统导出的待审核 Excel，不覆盖申请、审批、付款和入账。
- [x] 增加有效发票、提交时效、费用类型限额、日期、非正金额、重复发票和疑似拆分规则。
- [x] 增加 Java 制度中心、不可变制度版本、8 项组织级合规参数和 RBAC 管理页面。
- [x] 增加 Excel 原始行只读预览、异常单元格高亮，以及风险/历史/制度三类 Agent 说明。
- [x] 增加逐项 `CONFIRMED/FALSE_POSITIVE` 人工复核、checkpoint 恢复和报告复核记录。
- [x] 报告增加原始单元格、历史对比、制度引用，并支持打印或另存 PDF。
- [x] 更新合成数据集至 v1.1.0，保存 24 条案例与 148 次工具参数检查结果。
- [x] 完成 Flyway V1–V9、真实 Java/RabbitMQ/Python 链路和浏览器页面验收。

退出条件：一份公开合成报销 Excel 能被真实异步链路检出 9 个预设异常，人工可在原始行上逐项复核，最终报告保留完整证据链。
