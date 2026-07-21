# Phase 6A：可复现评测数据集与标准答案

日期：2026-07-21

## 目标定义

建立固定版本、完全合成且可由程序校验的财务审核 Agent 评测题库。验收范围包括 9 类必选场景、机器可读标准答案、故障与人工动作定义、真实工具路径、专业 Excel 审阅目录和自动化契约测试。本阶段不运行专项评测，也不生成任何效果指标。

## 已完成内容

- 新增 `finagent-expense-audit-eval-v1`，固定种子为 `20260721`。
- 建立 24 个合成案例，覆盖正常、缺字段、格式错误、重复、异常金额、制度冲突、工具超时、数据库查询失败和高风险人工审核。
- 为每个案例定义预期终态、阶段、风险、审核结论、工具路径、业务异常、最终错误和报告预期。
- 覆盖 `APPROVE`、`REJECT`、`REPLACE_FILE` 三种人工动作。
- 覆盖 `parse_excel` 和 `query_history` 的失败恢复与重试耗尽。
- 新增 Pydantic 数据契约和 UTF-8 JSON 加载器。
- 增加唯一性、场景覆盖、合成标识、工具白名单、重试语义和人工节点一致性校验。
- 新增 6 个契约测试，并验证错误标准答案会被拒绝。
- 使用 `@oai/artifact-tool` 生成 6 工作表的评测目录工作簿。
- 工作簿使用公式统计场景分布和质量门禁，并用条件格式区分风险、终态、异常金额、缺列、调用成功与失败。

## 关键设计

### JSON 是唯一标准答案

```text
dataset-v1.json
├─ Pydantic 契约校验
├─ Phase 6B evaluator 读取
└─ 生成 Excel 人类审阅目录
```

Excel 方便面试展示和人工审阅，但不能与 JSON 分别维护，否则两份标准答案会发生漂移。

### 业务异常不等于系统错误

`expected.issues` 只记录财务业务异常，`expected.error_code` 只记录重试耗尽后的最终执行错误。恢复成功的工具失败仍保存在预期工具路径中，用于计算恢复率，但不会被错误地算作财务异常。

### 故障在工具边界注入

超时和数据库断连不写进 Excel 单元格。Phase 6B 将通过可注入的 `AgentToolExecutor` 包装器抛出指定异常，这与现有单元测试中的 Flaky Tool 思路一致，也更接近真实工程故障。

### 工具路径保存重复调用

例如解析两次超时后恢复，标准路径包含三次 `parse_excel`。这样既能评测工具选择，也能评测重试次数；如果只保存去重工具集合，就无法判断 Agent 是否进行了无限重试或提前放弃。

## 实际测试结果

本阶段执行：

```powershell
cd agent-service
.\.venv\Scripts\python.exe -m ruff check app\evaluation tests\test_evaluation_dataset.py
.\.venv\Scripts\python.exe -m pytest tests\test_evaluation_dataset.py
```

当前结果：

- Ruff：通过。
- 评测数据契约：`6 passed`。
- Python 全量测试：`32 passed`。
- JSON：24 个唯一案例，9 类场景全部覆盖，10 条工具路径别名均可解析。
- Excel 概览：案例总数 24，4 项质量门禁均为 `PASS`。
- 最终 Excel 导出后重新导入成功，6 个工作表完整，公式错误扫描 0 条匹配。
- 6 个工作表全部完成渲染和视觉检查，未发现标题、列宽、换行或关键内容裁切。
- `git diff --check` 未发现空白错误；仅提示 Windows 工作区后续可能进行 LF/CRLF 转换。

这些结果只证明评测题库和工作簿契约有效，不是 Agent 的专项评测指标。

## 产物

- `data/evaluation/dataset-v1.json`
- `data/evaluation/finagent-evaluation-dataset-v1.xlsx`
- `agent-service/app/evaluation/dataset.py`
- `agent-service/tests/test_evaluation_dataset.py`
- `docs/design/evaluation-dataset-v1.md`

## 遗留问题

- 当前还没有 evaluator 执行器，24 个案例尚未批量运行。
- 还没有生成每次运行的原始 JSONL/CSV 结果和汇总报告。
- 工具参数正确率的比较规则需在 Phase 6B 明确定义字段归一化方式。
- 模型成本只能在真实模型返回 token 用量时计算；mock provider 的结果必须明确标记为零外部调用，而不能冒充真实模型成本。
- Docker 全栈镜像仍需在网络正常环境完成完整构建复验。

## 面试讲解要点

- 为什么要给评测数据集版本和固定种子：保证不同代码版本的结果可比较和可复现。
- 为什么标准答案要通过 Pydantic 校验：避免题库本身的状态、工具路径或人工动作互相矛盾。
- 为什么把业务异常与执行错误分开：分别对应异常识别能力和工程恢复能力。
- 为什么故障注入不靠修改 Excel：超时与数据库失败属于基础设施行为，不是财务字段异常。
- 为什么工具路径包含重复工具名：重复调用正是有限重试和 checkpoint 恢复需要评测的事实。
- 为什么 Excel 不是唯一来源：表格适合展示，但 JSON 更适合版本控制、代码加载和严格校验。

## 下一阶段

Phase 6B 将实现批量 evaluator：从 JSON 生成每个案例的 Excel 输入，注入故障和人工动作，真实运行 LangGraph，保存原始结果并计算专项指标。只有 Phase 6B 实际运行后，README 才会写入成功率、准确率、耗时或成本数字。
