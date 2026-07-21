# Phase 5B：前端真实 API 接入与端到端联调

日期：2026-07-21

## 目标定义

把 Phase 5A 的高保真静态页面接入真实 Java 业务接口，使核心演示流程不再依赖手工调用 API。验收范围包括 JWT 登录、路由保护、工作台、文件与版本、任务创建、Agent 启动与轮询、工具轨迹、证据、报告、人工复核和审计日志。

## 已完成内容

- 建立统一 `fetch` HTTP 客户端、结构化错误类型和 Correlation ID 生成。
- JWT 仅保存到 `sessionStorage`，刷新页面通过 `/auth/me` 恢复用户；HTTP 401 自动清理会话。
- 增加 Vue Router 登录守卫、真实权限判断、加载/空数据/错误/无权限状态。
- 接入工作台、任务列表和详情、文件列表与上传历史、审计日志真实数据。
- 接入上传新文件、追加不可变版本、创建任务、启动 Agent、轮询执行状态和人工复核提交。
- 人工复核提交后即使执行仍短暂停留在 `WAITING_FOR_HUMAN`，页面也会继续轮询，直到恢复执行或进入终态。
- 接入持久化报告、5 条证据和 8 条 Python 工具调用轨迹。
- 增加 Java 工具轨迹查询门面，由 Java 先校验组织归属和 `audit:read`，再访问 Python。
- 使用 `@JsonAlias` 兼容 Python `snake_case` 入站契约，Java 对前端输出保持 `camelCase`。
- 状态机改为以 Java 持久化历史为事实来源，正确展示高风险分支 `ANALYZED → WAITING_FOR_HUMAN → POLICY_CHECKED`。
- 清除任务页与侧栏遗留的静态待复核数量，全部由真实任务状态计算。
- 增加 API 鉴权、401 会话失效和状态分支相关 Vitest 测试。

## 核心请求链路

### 登录和会话恢复

```text
POST /api/v1/auth/login
→ Java 校验 BCrypt 密码并签发 JWT
→ 前端把 access token 保存到 sessionStorage
→ 后续请求携带 Authorization: Bearer <token>
→ 页面刷新后 GET /api/v1/auth/me 恢复用户、角色和权限
→ 任一受保护请求返回 401 时清除 token 并回到登录页
```

不使用 `localStorage` 的原因是作品集当前不需要跨浏览器会话长期登录，关闭标签页后失效更符合本地演示环境的安全边界。

### 任务详情聚合

```text
GET /audit-tasks/{taskId}
→ 获得任务和持久化状态历史
GET /audit-tasks/{taskId}/agent-execution
→ 获得 Run、风险、等待原因和执行阶段
GET /audit-tasks/{taskId}/agent-execution/tool-calls
→ Java 校验 JWT、权限和组织归属
→ Java 按 agentRunId 查询 Python 工具轨迹
GET /audit-tasks/{taskId}/reports/latest
→ 获得报告版本、哈希、结论和证据引用
```

执行尚未创建、报告尚未生成等正常业务状态会返回 404 或 409。前端把它们视为“可选资源尚不存在”，显示空状态，而不是让整页失败。

### 人工复核

```text
GET 任务详情取得当前 version
→ POST /audit-tasks/{taskId}/human-reviews
   { action, comment, expectedVersion }
→ Java 校验 audit:review 和乐观锁版本
→ Java 同事务写 human_reviews 与 outbox
→ RabbitMQ 通知 Python 从 checkpoint 恢复
→ 前端轮询任务与执行状态直到完成或失败
```

`expectedVersion` 是防止两名复核人并发覆盖决定的业务条件，不是可以省略的前端细节。

## 关键设计原因

1. 浏览器只访问 Java。Java 是用户身份、组织权限和业务任务的事实来源，Python 内部 Run 接口不承担用户鉴权。
2. 工具轨迹由 Java 门面转发。这样既复用了 Python 的真实执行记录，又没有把内部 Agent 服务暴露给浏览器。
3. DTO 在服务边界做命名兼容。Python 保持惯用的 `snake_case`，Java 保持对 Vue 友好的 `camelCase`，避免把兼容逻辑扩散到每个页面。
4. 页面按资源独立降级。任务存在但报告未生成时仍可查看状态和执行信息，符合异步系统的真实生命周期。
5. 状态机读取历史事实。高风险路径不是固定八步顺序，前端必须展示真实发生的人工暂停位置。

## 实际测试结果

执行：

```powershell
cd java-service
.\mvnw.cmd test

cd ..\frontend
npm test
npm run build

cd ..
docker compose --env-file .env.example config --quiet
```

结果：

- Java：`64 tests`，失败 0，错误 0。
- Frontend：3 个测试文件、`9 tests` 全部通过。
- Vue TypeScript 类型检查通过，Vite 生产构建成功。
- JavaScript：`177.02 kB`，gzip `64.49 kB`。
- CSS：`51.79 kB`，gzip `10.73 kB`。
- Docker Compose 配置校验通过。
- Java、Python、Vue 健康检查均返回 HTTP 200。
- 浏览器真实数据：3 条任务、3 个文件、4 个不可变版本、5 条上传记录和 13 条操作日志。
- 高风险任务详情：金额 `¥15,001.00`、1 行记录、1 项异常、8 条工具轨迹、工具总耗时约 404 ms、5 条证据、报告版本 1。
- 高风险状态历史实际顺序为 `ANALYZED → WAITING_FOR_HUMAN → POLICY_CHECKED → REPORT_GENERATED → COMPLETED`。
- 工作台、任务、创建任务弹窗、文件、上传历史、日志、工具轨迹、证据和报告完成浏览器验收；未为弹窗测试创建无意义任务。
- 浏览器控制台 warning/error：0。

上述金额、数量和耗时只描述本次联调样本，不等同于 Phase 6 的专项评测结果。

## 遗留问题

- 还没有浏览器级自动化 E2E 测试；当前端到端页面验收为可复现的人工/浏览器联调记录。
- 当前 Java 工具轨迹客户端没有独立的超时、熔断与缓存策略；MVP 使用 Spring `RestClient` 的清晰同步边界。
- 权限管理、系统设置、全局搜索和导出按钮仍是后续扩展入口，不在当前核心演示闭环内。
- 应用镜像完整构建仍需在 Docker Hub 网络正常时重新验证，不能把 Compose 配置校验等同于镜像构建成功。

## 面试讲解要点

- 为什么不能让 Vue 直接请求 Python Agent：会绕过 JWT、RBAC、组织隔离和 Java 的业务事实边界。
- 为什么 404 不一定是错误：异步任务在报告生成前查询最新报告，资源不存在是正常生命周期状态。
- 为什么人工复核要带 `expectedVersion`：防止并发复核产生丢失更新。
- 为什么状态图不能写死：Agent 会根据风险和数据质量动态分支，页面应以状态历史重建实际路径。
- 为什么保留 Correlation ID：用于把浏览器请求、Java 日志、Outbox 消息、Python Run 和报告串成可追踪链路。

## 下一阶段

Phase 6：建立固定版本的合成评测集和可重复评测脚本，统计工具选择准确率、参数正确率、异常识别率、恢复率、人工介入准确率、审核时间及模型成本；随后完成 Docker 全栈复验、截图、演示视频脚本和公开发布整理。
