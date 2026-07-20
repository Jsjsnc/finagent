# Phase 2：Excel 解析、字段校验、清洗与确定性规则检测

日期：2026-07-20

## 本阶段目标

在引入 LangGraph 和大模型前，先完成可独立测试的确定性工具层。Agent 后续只负责编排和决策，字段解析、金额处理和规则判断必须由普通 Python 代码稳定执行。

## 已完成功能

- `parse_excel`：读取 `.xlsx`、选择工作表、限制文件大小和行数、计算 SHA-256、保留来源行号。
- 中文/英文表头映射为统一内部字段，未知列保留并警告。
- `validate_schema`：检测缺列、缺值、日期格式和金额格式。
- `clean_data`：在深拷贝上规范文本、日期、金额和默认币种，保留逐项变更记录。
- `detect_rule_anomalies`：检测重复报销单号、重复发票、非正金额、高金额、时间冲突和未知费用类型。
- 统一 `ToolResult`：包含 `success、data、issues、metrics、error`。
- `audit-preview`：按解析、校验、清洗和规则检测组合执行，结构校验失败时停止。
- FastAPI 提供四个独立工具接口和一个组合预览接口。
- 阈值、文件大小、行数和默认币种均可通过环境变量配置。
- 修复原开发依赖 `httpx2` 拼写错误，加入 pandas、openpyxl 和 python-multipart。

## 请求链路

```text
multipart .xlsx
  -> parse_excel
  -> ParsedDataset（统一表头、SHA-256、来源行号）
  -> validate_schema
  -> 不通过：停止并返回结构化 issues
  -> 通过：clean_data（生成副本和 changes）
  -> detect_rule_anomalies
  -> 返回 auditPassed、riskLevel 和规则明细
```

## 为什么先做工具再做 LangGraph

LangGraph 解决的是“根据状态选择哪个工具、失败如何重试、何时等待人工”，不负责让金额解析本身变正确。如果确定性工具没有独立测试，工作流成功运行也无法证明审核结论可靠。

## 关键设计

### 稳定内部字段

Excel 展示层允许中文和英文表头，但节点之间只传递 `expense_id、amount、expense_date` 等稳定字段。这样修改中文展示名不会破坏工作流。

### 工具执行成功不等于审核通过

`ToolResult.success=true` 只表示工具正常执行。规则检测发现重复报销时，工具仍然成功，但 `audit_passed=false`。将两者混为一谈会导致 Agent 把业务异常误判为系统故障并无意义重试。

### 非破坏性清洗

清洗函数对数据模型深拷贝，原始 `ParsedDataset` 保持不变。金额使用 `Decimal` 解析并输出两位小数字符串，每项变化都有 before/after 和来源行号。

### 校验失败时停止

缺少必填列或出现无效金额、日期时，组合预览停在 `validate_schema`，不运行清洗和规则检测。这为后续 LangGraph 的“等待补充数据”分支提供了确定信号。

## API

| 方法 | 路径 | 输入 | 说明 |
| --- | --- | --- | --- |
| POST | `/api/v1/tools/parse-excel` | multipart Excel | 解析并标准化表头 |
| POST | `/api/v1/tools/validate-schema` | `ParsedDataset` JSON | 独立字段校验 |
| POST | `/api/v1/tools/clean-data` | `ParsedDataset` JSON | 独立非破坏性清洗 |
| POST | `/api/v1/tools/detect-rule-anomalies` | `CleanedDataset` JSON | 独立规则检测 |
| POST | `/api/v1/tools/audit-preview` | multipart Excel | 组合执行全部阶段 |

## 自动测试结果

执行：

```powershell
cd D:\finagent\agent-service
.\.venv\Scripts\ruff.exe check app tests
.\.venv\Scripts\pytest.exe --cov=app --cov-report=term-missing
```

实际结果：

```text
Ruff: All checks passed
Tests: 11 passed
Application coverage: 92%
```

测试覆盖中文表头映射、SHA-256、格式限制、行数限制、缺列、缺值、无效日期、无效金额、非破坏性清洗、变更记录、重复数据、高金额、非正金额、日期冲突、未知费用类型、组合流程停止和 FastAPI multipart 接口。

## 合成工作簿与真实接口冒烟

工作簿：`data/synthetic/synthetic_expense_audit_cases.xlsx`

SHA-256：`e52a607279f3c52810ebf9629db3ec107d256665ab716bd260346efccd4ef0b5`

该工作簿由程序生成，包含 5 个工作表，不含真实企业或个人数据。使用电子表格工具完成所有工作表渲染检查，公式错误扫描为 0。

实际 FastAPI 请求结果：

| 工作表 | executionSuccess | auditPassed | stoppedAfter | riskLevel | 关键结果 |
| --- | --- | --- | --- | --- | --- |
| 正常数据 | true | true | null | LOW | 无规则异常 |
| 缺失字段 | true | false | validate_schema | null | 缺发票列、缺员工编号值 |
| 格式错误 | true | false | validate_schema | null | 无效日期、无效金额 |
| 重复与异常 | true | false | null | HIGH | 重复单号/发票、高金额、非正金额、日期冲突、未知类型 |

这些结果是功能验收证据，不是 Agent 工具选择准确率或异常识别率评测；正式评测需要独立标注集。

## 遗留问题

- 当前只支持 `.xlsx`，尚未加入 `.xls` 和 CSV。
- 当前接口是开发期工具接口，尚未增加 Java 服务身份认证。
- 数据仍在单次请求内存中传递，尚未实现任务工作目录、制品存储和版本关联。
- 规则配置目前来自代码常量和环境变量，后续可以增加版本化规则集，但不立即建设复杂规则平台。
- 尚未实现历史查询、制度检索、统计异常检测和报告生成。
- 尚未实现 LangGraph 状态、checkpoint、重试和人工节点。

## 下一阶段

基于这些已验证工具实现最小 LangGraph：显式 AgentState、条件分支、工具执行记录、有限重试和 `WAITING_FOR_HUMAN` 路由。首版继续使用确定性决策或 Mock LLM，避免模型不稳定阻碍工作流验收。
