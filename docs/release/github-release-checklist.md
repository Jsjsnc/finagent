# GitHub 公开发布清单

## 必须完成

- [x] `LICENSE` 公开作者名已确认为“陈逸林”。
- [x] 2026-07-26 运行完整 `docker compose up -d --build`，三个应用镜像构建成功，六个服务全部 healthy。
- [x] 2026-07-26 验证前端、代理、Java Actuator/OpenAPI、Python 健康接口/OpenAPI 六个入口均为 HTTP 200。
- [ ] 使用本地管理员密码再运行一次容器内完整高风险业务 smoke test 并保存结果。
- [x] 本人完成系统演示视频录制。
- [x] 上传公开视频并把规范 URL 加到 README。
- [x] 重新截取 2026-07-26 新版审核工作台、Agent 轨迹、全屏人工复核台和审核报告。
- [ ] 使用 GitHub 页面再次确认 Mermaid、截图和相对链接正常渲染。
- [x] 2026-07-26 检查 34 份仓库 Markdown，本地相对链接均可解析。
- [x] 2026-07-26 执行发布前 secret scan，确认没有跟踪 `.env`、私钥、云访问密钥、模型 API key 或视频文件。
- [x] 2026-07-26 确认 `git status` 干净，发布收尾提交按功能与文档阶段可读。

## 仓库展示建议

- Repository name：`finagent`
- Description：`Auditable expense reimbursement compliance Agent built with Spring Boot, FastAPI, LangGraph, RabbitMQ and Vue 3.`
- Topics：`langgraph`、`spring-boot`、`fastapi`、`rabbitmq`、`vue3`、`ai-agent`、`human-in-the-loop`、`evaluation`
- Social preview：优先使用审核工作台截图，避免放含密码框或终端路径的图片。

## 最终命令

```powershell
git status --short
git diff --check
git grep -n -I -E "(sk-|Bearer |password=.+|api[_-]?key=.+)" -- . ':!.env.example'

cd java-service
.\mvnw.cmd clean test

cd ..\agent-service
.\.venv\Scripts\python.exe -m ruff check app tests ..\scripts\deployment_smoke.py
.\.venv\Scripts\python.exe -m pytest

cd ..\frontend
npm test
npm run build
```

secret scan 的正则只是第一道检查，还要人工检查 `.env.example`、截图、录屏、日志和 Git 历史。若历史提交曾包含真实秘密，删除当前文件不够，必须轮换秘密并清理 Git 历史。
