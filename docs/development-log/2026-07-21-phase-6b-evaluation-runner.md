# Phase 6B：批量评测执行器与真实基线

日期：2026-07-21

## 目标定义

把 Phase 6A 的静态题库变成可执行评测：真实运行 LangGraph、注入故障、自动完成人工分支、逐次检查工具参数、保存原始结果，并从原始记录计算可复现指标。

## 已完成内容

- 新增内存 XLSX 输入生成器，使用真实 `parse_excel` 入口解析。
- 新增 `EvaluationToolExecutor`，复用全部真实工具并只在指定边界注入故障。
- 逐次记录文件哈希、工作表、上下文、异常编码和人工动作等参数检查。
- 每个案例使用独立 SQLite checkpoint 和内容寻址文件存储，不污染业务运行数据。
- 自动处理 `APPROVE`、`REJECT` 和 `REPLACE_FILE`。
- 保存完整工具输出，因此临时 checkpoint 清理后仍可审计原始结果。
- 新增端到端成功率、工具选择、工具参数、异常识别、故障恢复、人工介入、耗时和成本计算。
- 新增 CLI，支持完整题库和指定 case ID。
- 新增结果 manifest，为 4 个结果文件保存记录数、字节数和 SHA-256。
- 新增工作簿生成和代表性故障/人工路径自动化测试。

## 请求链路

```text
dataset-v1.json
→ Pydantic 校验
→ 生成当前案例的内存 XLSX
→ EvaluationToolExecutor 包装真实工具
→ AgentRunService.create_run
→ LangGraph 执行 / interrupt
→ 按标准答案 resume_run
→ 收集 tool call artifact
→ 比较终态、路径、参数和异常
→ cases/tool-calls/parameter-checks JSONL
→ metrics + manifest
```

## 关键设计原因

1. 运行真实 AgentRunService，而不是直接调用规则函数。这样重试、checkpoint、人工中断和报告路径都进入评测范围。
2. 故障包装工具边界，而不是修改业务工具。生产代码保持正常语义，评测器决定第几次抛出异常。
3. 每个工具调用都保存参数检查。仅比较最终答案无法发现“结果碰巧正确但上下文传错”的问题。
4. 原始结果和汇总指标分开。指标可以重新计算，避免只有一个不可审计的百分比。
5. mock 成本明确为零外部调用。28 次模板叙事生成不是 28 次付费模型调用。

## 实际基线结果

- Evaluation ID：`finagent-expense-audit-eval-v1-mock-20260721T101705Z`
- 案例终态匹配：24/24。
- 完整案例通过：24/24。
- 工具路径匹配：24/24。
- 工具参数检查：139/139。
- 业务异常：TP=25、FP=0、FN=0，Precision/Recall/F1 均为 100%。
- 故障结果：4/4；可恢复故障恢复：2/2。
- 高风险人工介入：TP=10、TN=14、FP=0、FN=0。
- 平均耗时 387.413 ms，中位数 351.722 ms，P95 911.984 ms。
- 外部计费模型调用 0，非计费模板叙事调用 28，成本 ¥0。
- 原始结果：24 条案例、139 条工具调用、139 条参数检查；runner error 0。

所有百分比只针对当前固定合成回归题库。详细口径和限制见 `docs/evaluation/mock-baseline-v1.md`。

## 实际测试结果

```powershell
cd agent-service
.\.venv\Scripts\python.exe -m ruff check app tests
.\.venv\Scripts\python.exe -m pytest
```

- Ruff：通过。
- Python 全量测试：`34 passed`。
- 评测 runner 专项测试：2 个，覆盖缺列工作簿、解析超时恢复/耗尽、数据库失败恢复、高风险拒绝和上传修正版。
- Manifest 测试会重新计算 4 个原始结果文件的 SHA-256 和字节数。
- `git diff --check` 未发现空白错误，仅有 Windows LF/CRLF 提示。

## 开发中遇到的问题

Windows 在案例结束后立即删除临时目录时，SQLite checkpoint 文件曾短暂保持文件锁。修复方式是显式关闭 Agent 服务、释放引用并执行垃圾回收，同时允许临时目录清理错误不影响已经完成的评测结果。Agent 状态和原始工具输出不会因此丢失。

## 面试讲解要点

- 为什么 100% 不等于模型泛化能力：题库是固定回归集，主要验证规则、状态机和工程链路。
- 为什么工具参数需要独立指标：正确结果可能来自错误上下文或偶然路径。
- 为什么故障恢复率分“可恢复案例”和“全部故障结果”：重试耗尽后正确失败也是符合设计的结果，但不能算恢复成功。
- 为什么保存 JSONL：适合逐条追加、脚本复算和大结果流处理，比把所有原始输出塞进一个 JSON 更易审计。
- 为什么 manifest 有 SHA-256：证明报告引用的是哪一版原始结果，避免人工修改后无法追踪。

## 下一阶段

Phase 6C 将在 Docker 网络正常时完成全栈镜像构建和一键部署复验，验证 Java、RabbitMQ、Python、MySQL、Redis 和 Vue 的真实异步链路，并将其耗时与本次 Python 离线基线分开报告。
