# GitHub 公开发布清单

## 必须完成

- [x] `LICENSE` 公开作者名已确认为“陈逸林”。
- [ ] 在 Docker Hub 网络正常时运行完整 `docker compose up -d --build` 和部署 smoke test。
- [ ] 本人按视频脚本录制 6–7 分钟演示，上传后把 URL 加到 README。
- [ ] 使用 GitHub 页面再次确认 Mermaid、截图和相对链接正常渲染。
- [x] 2026-07-22 执行最终 secret scan，确认没有提交 `.env`、私钥、云访问密钥或模型 API key。
- [ ] 确认 `git status` 干净，提交记录按阶段可读。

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
