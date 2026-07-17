# Windows 开发环境

## 推荐软件分工

- IntelliJ IDEA：打开 `D:\finagent\java-service`，编写和调试Spring Boot。
- VS Code：打开 `D:\finagent`，编写Python、Vue、Compose和文档。
- Docker Desktop：运行MySQL、Redis、RabbitMQ和完整应用。

## 当前机器状态

已经具备JDK 21、Python 3.11、Node.js 24、Git、IntelliJ IDEA、VS Code和Docker CLI。

当前 `JAVA_HOME` 指向 `D:\Java\legal\jdk`，这不是实际JDK目录。实际JDK是：

```text
C:\Program Files\Eclipse Adoptium\jdk-21.0.11.10-hotspot
```

请在Windows“编辑系统环境变量”中将 `JAVA_HOME` 改为实际JDK目录，然后重新打开PowerShell、IntelliJ和VS Code。不要在 `JAVA_HOME` 末尾添加 `bin`。

验证命令：

```powershell
echo $env:JAVA_HOME
java -version
javac -version
```

## IntelliJ IDEA

1. 选择“Open”，打开 `D:\finagent\java-service`。
2. 在Project SDK中选择JDK 21。
3. 等待Maven依赖导入完成。
4. 运行 `FinAgentApplication` 或 `HealthControllerTest`。

项目包含Maven Wrapper，因此命令行无需安装全局Maven：

```powershell
cd D:\finagent\java-service
.\mvnw.cmd verify
```

## VS Code

打开 `D:\finagent`，建议安装Python、Pylance、Ruff、Vue - Official、Docker和YAML插件。

Python解释器选择：

```text
D:\finagent\agent-service\.venv\Scripts\python.exe
```

## Docker Desktop

启动Docker Desktop并等待状态变成Engine running，然后验证：

```powershell
docker info
docker compose version
```

本项目不要求在Windows单独安装MySQL、Redis或RabbitMQ。

