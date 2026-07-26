# Phase 7：企业费用报销合规预审增强

> 后续状态：2026-07-26 的 Phase 7B 已将“历史数据影响判断”从人工复核界面移除，改为全屏双栏逐项复核工作台，并完成三个应用镜像构建和六服务健康复验。本文件中的界面描述、前端 9 项测试和 Docker Hub 限制是 2026-07-22 当时的阶段记录，不代表当前版本。

日期：2026-07-22
作者：陈逸林

## 目标定义

把 FinAgent 从通用“财务数据审核 Agent”收窄为一个可以向招聘方讲清楚真实价值的“企业费用报销合规预审 Agent”。系统接收现有报销系统导出的待审核 Excel，在不覆盖原文件的前提下定位合规异常、补充历史和制度证据，并在人工逐项复核后生成可审计报告。

本阶段明确不实现员工申请、领导审批、付款、会计入账、OCR、税务验真和多附件管理，避免把作品集扩展成无法完成的完整报销系统。

## 完成内容

### Python Agent

- 增加无有效发票、超期提交、费用类型限额、费用日期晚于提交日期、非正金额、重复发票和疑似拆分报销规则。
- 每个异常保存稳定 `finding_id`、工作表、原始行号、单元格、关联行、原值和制度要求。
- 无异常任务直接生成报告；存在异常时调用 `query_history`、`retrieve_policy` 和 `generate_explanation`，再以 `COMPLIANCE_REVIEW_REQUIRED` 暂停。
- 新增 `review-context`，返回只读原始数据、异常定位、历史对比和制度引用。
- 支持逐项 `CONFIRMED/FALSE_POSITIVE` 和总体 `COMPLETE_REVIEW`，从同一 LangGraph checkpoint 继续生成报告。
- `retrieve_policy` 优先读取 Java 制度中心的已发布版本，本地 Markdown 只作为开发回退。

### Java 业务平台

- Flyway V8 增加人工逐项结论持久化，V9 增加制度、制度版本、合规设置和权限数据。
- 制度正文按不可变版本保存；新增版本不会覆盖旧版本。
- 增加 8 项组织级可执行合规参数，更新使用乐观锁版本号。
- 增加 `policy:read/manage` 与 `setting:read/manage`，并提供用户角色分配接口。
- Java 代理 Agent `review-context`，浏览器仍然只访问 Java，组织隔离和 RBAC 在业务边界统一校验。
- 人工复核和恢复命令仍通过同一事务写入业务表与 Outbox，再由 RabbitMQ 驱动 Python 恢复。

### Vue 前端

- 增加制度中心、系统设置和权限管理页面；制度中心支持首次建档及新增不可变版本。
- 任务详情增加 Excel 只读预览、原始行号、异常行筛选和异常单元格高亮。
- Agent 决策说明只展示业务需要的三类信息：识别到的风险、影响判断的历史数据、引用的财务制度。
- 人工复核可以在查看原始异常单元格后逐项确认或标记误报。
- 最终报告展示风险、异常定位、历史、制度和人工复核记录，并支持浏览器打印或另存 PDF。

### 合成数据与评测

- 重建公开合成演示文件 `data/synthetic/synthetic_expense_audit_cases.xlsx`。
- 将固定评测数据集升级到 v1.1.0，保留 24 个案例和 9 类场景。
- 保存 `cases.jsonl`、`tool-calls.jsonl`、`parameter-checks.jsonl`、`summary.json` 和带 SHA-256 的 manifest。
- Excel 评测工作簿完成公式错误扫描、重新导入和全部工作表视觉检查。

## 真实请求链路

```text
Vue 上传合成 Excel / 创建任务
→ Java 保存不可变 file_version 与 audit_task
→ Java 在事务中写 agent_execution + integration_outbox
→ RabbitMQ 投递 AUDIT_AGENT_REQUESTED
→ Python 用内部令牌下载指定文件版本并校验 SHA-256
→ LangGraph: parse → validate → clean → detect
→ 有异常: query_history → retrieve_policy → generate_explanation
→ Python 返回 WAITING_FOR_HUMAN / COMPLIANCE_REVIEW_REQUIRED
→ Java 持久化状态，Vue 展示原始行、异常单元格和三类决策说明
→ 人工逐项复核，Java 写 human_review + Outbox
→ RabbitMQ 投递 AUDIT_AGENT_RESUME_REQUESTED
→ Python 从相同 checkpoint 恢复并 generate_report
→ Java Inbox 去重，持久化报告版本和证据，任务进入 COMPLETED
```

## 关键设计原因

1. 规则判断使用确定性代码，解释和报告才走可替换 provider。金额、日期和重复规则必须可测试，不能把合规结论完全交给大模型。
2. Java 是业务事实来源。Python checkpoint 负责恢复执行现场，但用户权限、任务状态、制度版本和最终报告必须由 Java 统一治理。
3. 原文件和制度版本都不可覆盖。审计系统最重要的是能够回答“当时审核的是哪份数据、引用的是哪版制度”。
4. 人工复核面向 finding，而不是只点“同意 Agent”。复核人需要看到原始单元格和证据，结论才能被追踪和解释。
5. 合规参数与制度正文分开。参数是 Agent 可直接执行的阈值，制度是解释这些阈值的业务依据，二者变更频率和审计方式不同。

## 实际验收结果

### 自动化测试

- Java：68 tests，0 failure，0 error。
- Python：40 tests 全部通过，Ruff 全部通过。
- Vue：Vitest 9 tests 全部通过；`vue-tsc` 与 Vite 生产构建成功。
- 当前生产包：JavaScript 200.07 kB（gzip 71.74 kB），CSS 64.33 kB（gzip 12.73 kB）。

### 固定 mock 评测

- 24/24 终态匹配，24/24 工具路径匹配。
- 148/148 工具参数检查通过。
- 异常 TP=28、FP=0、FN=0。
- 4/4 故障结果符合预期，2/2 可恢复故障成功恢复。
- 人工介入 TP=12、TN=12、FP=0、FN=0。
- 平均 588.854 ms，中位数 635.553 ms，P95 716.427 ms。
- 外部计费模型调用 0，mock 模型成本 ¥0。

这些结果只证明确定性实现与固定合成回归集一致，不代表真实企业数据准确率或真实大模型效果。

### 真实 Java + RabbitMQ + Python + 浏览器验收

- Flyway V1–V9 在真实 MySQL 全部成功。
- 合成 Excel 检出 9 个预设异常单元格：`D6`、`E4`、`G5`、`G7`、`G10`、`G11`、`H3`、`H8`、`H9`。
- Agent 调用 8 个工具，并引用制度中心 `E2E-EXPENSE-POLICY#S1/#S5/#S4`。
- 9 条人工 finding 结论从 Java 的 camelCase 消息正确转换为 Python snake_case，并写入最终报告。
- 浏览器确认制度中心、8 项设置、ADMIN 10 项权限、Excel 高亮、三类决策说明和打印报告入口均可用，控制台无 warning/error。

## 验收中发现并修复的问题

首次浏览器验收发现最终报告中的逐项复核显示为 `None：CONFIRMED`。根因是顶层 Pydantic alias 生成器不会递归转换 `list[dict]` 中的 `findingId`。修复方式是把 finding 结论定义为显式嵌套模型，在 RabbitMQ 消息反序列化时完成 camelCase → snake_case 转换，并在进入 AgentRunService 前输出普通 snake_case 字典。新增契约测试后重新运行真实异步任务，9 个 finding ID 均正确出现在报告中。

## 剩余问题

- 当前默认仍是 `mock / deterministic-template-v1`，真实模型解释质量、token 成本和幻觉率尚未评测。
- 制度检索是 Java 制度中心的条款级文本检索，不是向量 RAG；接口已保留替换边界。
- 跨月份、跨文件的发票级重复识别仍需增强；当前重复规则重点覆盖本批 Excel，历史任务只作为风险上下文。
- Python checkpoint 使用 SQLite，适合单机作品集；多实例部署需要共享 checkpoint 存储。
- Docker Hub TLS 握手超时导致完整应用镜像复验尚未完成；当前真实验收使用容器基础设施加宿主机应用进程。
- 仍需由作者本人录制演示视频并回填公开链接。

## 面试复盘问题

1. 为什么要把 Java 任务状态和 Python Agent 状态分开？
2. Outbox/Inbox 分别解决什么问题，为什么仍然是至少一次投递？
3. 如何保证原始 Excel、制度版本和报告可以在事后复现？
4. 为什么规则检测不用大模型，模型适合放在哪个环节？
5. `WAITING_FOR_HUMAN` 如何保存和恢复现场？
6. camelCase 嵌套消息为什么会丢失 finding ID，测试应放在哪一层？
7. 当前 24/24 和 148/148 能证明什么，不能证明什么？
