# FinAgent 总体架构

## 1. 架构目标

FinAgent 面向“现有报销系统导出 Excel 的合规预审”场景，将企业业务管理和 Agent 工具编排分开：Spring Boot 负责可信业务状态、权限、制度版本和持久化；FastAPI 与 LangGraph 负责受约束的决策、工具执行与人工中断。系统边界止于合规预审报告，不处理申请、审批、付款和入账。

```mermaid
flowchart TB
    UI["Vue 3 前端"] --> JAVA["Spring Boot 业务平台"]
    JAVA --> MYSQL["MySQL"]
    JAVA --> REDIS["Redis"]
    JAVA --> MQ["RabbitMQ"]
    MQ --> AGENT["FastAPI + LangGraph"]
    AGENT --> MQ
    AGENT --> TOOLS["审核工具集"]
    TOOLS --> EXCEL["Excel 解析与校验"]
    TOOLS --> RULES["票据/时效/限额/重复/拆分规则"]
    TOOLS --> HISTORY["Java 历史数据 API"]
    TOOLS --> POLICY["制度检索接口"]
    TOOLS --> REPORT["解释与报告生成"]
    JAVA --> HUMAN["逐项人工复核"]
```

## 2. 服务职责

### Java 业务服务

- 用户、组织、角色和权限矩阵
- 费用制度及不可变制度版本、组织级合规参数
- 文件及不可变版本
- 审核任务和状态历史
- 人工复核请求、逐项异常结论与总体意见
- Agent 运行记录和工具调用记录
- RabbitMQ 可靠消息和消费幂等
- 操作日志、结果和报告版本

### Python Agent 服务

- LangGraph 显式状态图
- 工具选择、参数校验和节点路由
- Excel 解析、字段校验和数据清洗
- 无有效发票、超期、限额、异常日期、非正金额、重复和疑似拆分识别
- 历史查询、组织制度条款检索与来源引用
- 原因解释和报告生成
- 有限重试、结构化错误和执行快照

### Vue 前端

- 文件上传和版本查看
- 审核任务列表、详情和执行轨迹
- 原始 Excel 只读预览、原始行号和异常单元格高亮
- Agent 风险、历史影响和制度条款说明
- 逐项人工复核和 checkpoint 恢复
- 报告预览、打印及另存 PDF
- 制度版本、合规参数和角色权限管理

## 3. 状态所有权

Java 服务中的 `audit_task` 是业务状态的唯一事实来源。Python 在每个 Agent 节点结束后发布事件和状态快照，Java 校验合法状态迁移后再持久化。

当前业务状态主路径：

```text
UPLOADED → PARSED → VALIDATED → ANALYZED
                                ├─ 无异常 → REPORT_GENERATED → COMPLETED
                                └─ 有异常 → POLICY_CHECKED
                                             → WAITING_FOR_HUMAN
                                             → REPORT_GENERATED → COMPLETED
```

必要终态包括 `FAILED` 和 `CANCELLED`。工具级重试不直接改变业务状态。

## 4. 安全边界

- Agent 不直接连接业务 MySQL，通过 Java 内部 API 查询历史数据。
- Agent 通过 Java 内部 API 读取当前组织已发布制度和合规参数，不信任前端传入阈值。
- Agent 不执行模型生成的任意 SQL。
- 文件路径、工具名称和工具参数均由服务端校验。
- 高风险规则由确定性逻辑兜底，模型不能绕过人工审核。
- RabbitMQ 消息使用 `message_id`、`task_id`、`run_id` 和 `correlation_id` 实现追踪与幂等。
