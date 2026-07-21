# Phase 6D：公开展示与仓库收尾

日期：2026-07-21

## 目标定义

把已经可运行、可评测的项目整理成招聘者能快速理解和复验的公开作品：保留真实页面截图，补齐 ER 图、演示叙事、指标边界、许可声明和发布检查清单。

## 已完成内容

- 使用真实 JWT 登录和现有合成业务数据完成浏览器验收。
- 验证工作台显示 3 个任务、1 个高风险任务和真实完成率。
- 验证高风险任务完整 8 步状态历史、8 个工具调用、5 条证据和版本化报告。
- 保存工作台、Agent 工具轨迹、审核报告 3 张真实页面截图。
- 新增 MySQL 与 Python SQLite ER 图，说明 Outbox/Inbox 无外键的解耦原因。
- 新增 6–7 分钟演示视频逐段脚本和录制安全检查。
- 新增求职证据摘要，给出可安全写入简历的表述与禁止夸大的边界。
- 新增自定义 source-available 许可、数据与评测 NOTICE、GitHub 发布清单。

## 浏览器真实验收

验收页面来自 Vue 开发服务器、Java 真实 API、MySQL 持久化数据和 Python checkpoint。浏览器控制台最终无 warning/error。

过程中发现两个环境问题：

1. `5173` 和 `5174` 同时被其他 Vite 进程占用或复用。通过监听进程命令行和备用 loopback 地址精确选择 FinAgent，没有结束来源不明的进程。
2. Java 任务 3 的 Python 现场位于 `storage/phase4-e2e`，默认 checkpoint 无法返回工具轨迹。重启本阶段 Python 进程并指向正确现场后，页面恢复 8 个真实工具调用。

这说明展示验收不能只看静态页面：运行目录、反向代理、持久化 checkpoint 和业务数据库必须对应同一批数据。

## 截图内容

- `01-dashboard.png`：真实组织任务指标与最近高风险任务。
- `02-agent-trace.png`：显式状态机与 LangGraph 工具轨迹。
- `03-audit-report.png`：持久化报告、风险结论和证据元数据。

当前 Windows 150% 显示缩放会让内置浏览器截图裁掉右侧区域，因此选择的截图优先保证核心业务叙事完整；没有通过修改业务数据或使用静态 mock 页面美化结果。

## 最终测试结果

- Java：64 项测试全部通过，`BUILD SUCCESS`。
- Python：34 项测试全部通过；Ruff 通过。
- Vue：9 项测试全部通过；TypeScript 与 Vite 生产构建成功。
- Compose 配置：`config --quiet` 通过。
- Markdown：根 README 与 `docs` 共 30 个文件的相对链接检查通过。
- 秘密检查：只发现允许提交的 `.env.example`，未发现本地演示密码、Phase 6C 临时令牌、私钥或 `sk-` 模式密钥。
- Git：`git diff --check` 无空白错误，仅有 Windows LF/CRLF 提示。

## 关键设计原因

1. 证据摘要与 README 分离：README 保持可读，证据页集中列数字、来源和限制。
2. 演示脚本先讲业务链路再讲技术：招聘者能理解为什么要有版本、人工复核和 Outbox，而不是只看到技术名词。
3. 许可明确为 source-available：满足公开审阅和学习，同时明确禁止商业使用与冒充提交；不把它错误标记成 OSI 开源许可。
4. 视频由项目作者本人录制：口头讲解是验证理解深度的重要环节，不应该由自动化替代。

## 面试讲解要点

- 为什么 Java 是状态事实来源，而 Python checkpoint 不是业务数据库。
- 为什么报告同时保存 provider、model、SHA-256 和 evidence，而不是只存 Markdown。
- 为什么固定题库 100% 仍要主动说明泛化限制。
- 为什么不同 checkpoint 目录会影响演示轨迹，以及生产多实例应如何改用共享存储。
- 为什么公开 source-available 项目不等于允许他人作为自己的项目提交。

## 剩余人工任务

1. 确认 LICENSE 中的公开作者名。
2. 本人按脚本录制并上传演示视频。
3. Docker Hub 网络恢复后补齐全容器验收。
4. 在 GitHub 页面完成最终链接、Mermaid 和 Social Preview 检查。
