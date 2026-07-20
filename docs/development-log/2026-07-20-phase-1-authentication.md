# 开发记录：Phase 1 认证与权限链路

- 日期：2026-07-20
- 阶段：Phase 1 子阶段
- 状态：认证链路完成并通过自动化与真实 MySQL 冒烟测试

## 本阶段目标

实现可用于后续业务接口的无状态认证基础：安全创建初始管理员、校验账号密码、签发和验证 JWT、恢复角色权限、查询当前用户，并统一认证错误响应。

## 已完成

- 使用 BCrypt 编码和校验密码，数据库不保存明文密码。
- 通过关闭默认的初始化器按环境变量创建演示管理员。
- 初始化器检查同名用户，重复启动保持幂等。
- 实现 `POST /api/v1/auth/login` 和 `GET /api/v1/auth/me`。
- JWT 使用 HS256 签名，包含用户、组织、角色、权限、签发者和过期时间。
- Resource Server 验证签名、过期时间和 issuer。
- 将 `authorities` Claim 映射为 Spring Security GrantedAuthority。
- 开启方法级权限支持，为后续 `@PreAuthorize` 业务鉴权做准备。
- 为 Swagger 声明 Bearer JWT 安全方案。
- 统一参数错误、未认证和无权限响应结构。
- 禁用未使用的 Redis Repository 扫描，保留后续 RedisTemplate 使用能力。

## 请求链路

```text
POST /api/v1/auth/login
  -> AuthController
  -> AuthService
  -> UserRepository（加载组织、角色和权限）
  -> PasswordEncoder.matches（BCrypt）
  -> UserAuthorityExtractor
  -> JwtTokenService
  -> LoginResponse

GET /api/v1/auth/me + Authorization: Bearer <token>
  -> SecurityFilterChain
  -> NimbusJwtDecoder（签名、issuer、过期时间）
  -> JwtAuthenticationConverter（恢复 authorities）
  -> AuthController
  -> AuthenticatedUserResponse
```

## 实际测试结果

| 检查 | 实际结果 |
| --- | --- |
| Maven 单元及 Web 层测试 | 22 个测试全部通过，0 失败、0 错误、0 跳过 |
| Spring Boot 可执行 JAR | 构建成功 |
| MySQL/Flyway | 连接 MySQL 8.4 成功，schema 版本为 2 |
| 初始管理员 | 创建成功，状态 `ACTIVE`，角色 `ADMIN` |
| 密码持久化 | 数据库前缀为 `$2a$10$`，确认是 BCrypt 哈希 |
| 正确密码登录 | HTTP 200，返回 Bearer Token，有效期 3600 秒 |
| 携带 Token 访问 `/auth/me` | HTTP 200，返回组织 1、ADMIN 和 6 项权限 |
| 错误密码 | HTTP 401，错误码 `INVALID_CREDENTIALS` |
| 无 Token 访问 `/auth/me` | HTTP 401，错误码 `UNAUTHORIZED` |
| 重复启动 | 检测到管理员已存在并跳过，用户未重复插入 |
| Compose 配置 | `docker compose --env-file .env.example config --quiet` 通过 |

## 关键设计取舍

- Access Token 采用短期无状态 JWT，使 Java 服务不依赖 HTTP Session，便于前端和 Python 服务统一携带身份。
- 角色和权限同时写入 Token：角色适合表达身份，细粒度权限用于业务接口授权。
- 登录失败统一返回“用户名或密码错误”，避免直接暴露账号是否存在或是否被禁用。
- 初始管理员默认关闭且密码必须来自环境变量，避免仓库内置可用密码。
- `/auth/me` 当前读取已经验签的 JWT Claims，不额外访问数据库；权限变更将在旧 Token 到期后生效。

## 遗留问题

- 尚未实现 Refresh Token、主动注销、Token 黑名单和登录限流；展示版先使用短期 Access Token。
- 用户禁用或权限变更不会立即让已签发 Token 失效，后续可结合 Redis 令牌版本解决。
- 真实业务接口尚未加入 `@PreAuthorize`，将在文件与审核任务模块按权限码接入。
- Flyway 对 MySQL 8.4 输出“最新已测试版本为 8.1”的兼容性提醒，当前迁移和校验均实际通过。
- 本阶段真实冒烟使用宿主机 Java 进程连接容器 MySQL；完整应用镜像将在发布阶段再次验证。

## 下一步

进入 Phase 1 的文件与不可变版本板块：实现上传尝试记录、文件逻辑身份、不可变版本、原文件只读保存、组织隔离和 `file:upload` / `file:read` 权限控制。
