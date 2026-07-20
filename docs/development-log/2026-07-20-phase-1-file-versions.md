# 开发记录：Phase 1 文件上传与不可变版本

- 日期：2026-07-20
- 阶段：Phase 1 子阶段
- 状态：完成并通过自动化测试与真实 MySQL/文件系统冒烟测试

## 本阶段目标

实现财务文件的逻辑身份、不可变版本、原文件保存、上传尝试留痕、组织隔离和权限控制，为后续审核任务始终绑定确定的 `file_version_id` 提供基础。

## 已完成

- 新增 Flyway V3，为每个版本保存自己的原始文件名。
- 新增 `file_upload_attempts`，独立记录成功和失败上传。
- `POST /api/v1/files` 创建逻辑文件及 v1。
- `POST /api/v1/files/{fileId}/versions` 创建不可变新版本。
- 文件版本通过 SHA-256 识别完全相同的重复内容。
- 同一逻辑文件使用数据库悲观行锁串行分配版本号。
- 原文件使用组织目录和随机 UUID 存储键，不使用用户文件名作为路径。
- 文件写入采用临时文件加原子移动，元数据失败时补偿删除已保存文件。
- 支持文件列表、详情、版本下载和最近 100 条上传记录。
- 所有查询都携带 JWT 中的 `organization_id`，跨组织资源表现为不存在。
- 上传与读取分别要求 `file:upload` 和 `file:read` 权限。
- Docker Compose 使用独立 `java-file-storage` Volume，镜像保持非 root 用户运行。
- 生成两份合成报销 Excel，完成数值检查、公式错误扫描和视觉检查。

## 请求链路

```text
POST multipart /api/v1/files
  -> Spring Security 验证 JWT 和 file:upload
  -> FileUploadAttemptService.start（REQUIRES_NEW）
  -> FileUploadValidator（文件名、扩展名、大小）
  -> LocalFileStorage（临时文件、SHA-256、原子移动）
  -> FileMetadataService（事务写 financial_files + file_versions）
  -> FileUploadAttemptService.succeed（REQUIRES_NEW）
  -> FileUploadResponse

任一步失败
  -> 删除尚未形成有效元数据的存储文件
  -> FileUploadAttemptService.fail（REQUIRES_NEW）
  -> 结构化错误响应
```

## 不可变版本模型

```text
financial_files                  file_versions
逻辑文件 id=1                    id=1, file_id=1, version=1, sha=A
latest_version=2                 id=2, file_id=1, version=2, sha=B
```

旧的 `file_versions` 行和物理文件没有更新接口。审核任务以后绑定具体版本，而不是只绑定逻辑文件，保证审核输入可以复现。

## 实际测试结果

| 检查 | 实际结果 |
| --- | --- |
| Maven 自动化测试 | 37 个测试全部通过，0 失败、0 错误、0 跳过 |
| Flyway | V3 成功应用，schema 当前版本为 3 |
| 上传 v1 | HTTP 201；file=1，version=1，5466 字节 |
| 上传 v2 | HTTP 201；同一 file=1，version=2，5554 字节 |
| 重复上传 v2 | HTTP 409，`DUPLICATE_FILE_VERSION` |
| 文件详情 | `latestVersion=2`，版本数量为 2 |
| 上传记录 | 3 条：2 条 `SUCCEEDED`、1 条 `FAILED` |
| 重复失败补偿 | 文件系统只有 2 个正式文件，0 个 `.uploading` 临时文件 |
| 下载 v1 | 下载文件 SHA-256 与上传源文件完全一致 |
| 权限测试 | 无 `file:upload` 权限返回结构化 HTTP 403 |
| Compose 配置 | 新增文件 Volume 后配置解析通过 |

## 合成测试数据

- `synthetic_expenses_v1.xlsx`：5 条合成报销记录，其中包含一条高金额记录。
- `synthetic_expenses_v2.xlsx`：修正高金额记录并新增一条培训费，用于版本差异演示。
- 数据不来自任何真实企业、个人或实习单位。

## 关键设计取舍

- 上传尝试使用独立事务：业务事务回滚时，失败记录仍然保留。
- 物理文件先保存、元数据后提交：数据库失败可以删除物理文件，避免数据库指向不存在的文件。
- 存储键与原始文件名分离：阻止 `../` 路径穿越，也避免同名文件覆盖。
- SHA-256 用于内容一致性，不用于推断文件是否可信；真正的 Excel 结构校验在 Python Agent 阶段完成。
- 同组织内文件查询使用服务端 JWT Claim，客户端不能自行指定组织。
- 本地文件系统足够展示不可变存储语义，未来可通过 `FileStorage` 接口替换为 MinIO/S3，不在 MVP 中引入额外基础设施。

## 遗留问题

- 列表暂未分页，展示版先限制上传历史最近 100 条。
- 超过 Spring multipart 上限的请求在进入 Controller 前被拒绝，当前无法写入用户级上传记录；服务层校验失败会正常留痕。
- 尚未实现文件归档、删除和存储孤儿定期清理任务。
- `xls` 和 `csv` 当前可以保存，但具体解析能力将在 Python Agent 阶段分别验证。
- 尚未进行多个并发客户端的真实压力测试；版本号分配已使用数据库行锁和唯一约束保护。

## 下一步

进入审核任务、显式状态历史和操作日志板块：审核任务只能引用确定的 `file_version_id`，创建时写入 `UPLOADED` 状态及可审计操作记录。
