# Office Agent Pro — 智能办公 AI Agent 平台

基于 **Spring Boot 3.3.5 + Java 17 + Spring AI Alibaba（通义千问）+ MySQL 8 + Milvus** 构建的企业级智能办公 AI Agent 工程，支持多轮对话编排、RAG 知识库检索、多模态产物生成、写操作二次确认护栏与全链路可观测审计。

## 界面预览

### 1. 控制台首页
![控制台首页](docs/images/dashboard.png)

### 2. 智能对话（多轮记忆 · 流式推送 · Markdown 渲染）
![智能对话](docs/images/chat.png)

### 3. 移动简版（领导简报）
![移动简版](docs/images/mobile.png)

### 4. 大屏指挥舱（实时态势 & 跨系统 ERP/CRM/考勤）
![大屏指挥舱](docs/images/command-center.png)

![跨系统运营态势](docs/images/command-center-erp.png)

### 5. 运营概览与数据分析
![运营概览](docs/images/admin-overview.png)

### 6. 组织主数据（人员管理 & 部门管理）
![人员管理](docs/images/admin-org.png)

![部门管理](docs/images/admin-depts.png)

## 核心能力

- **Agent 编排与流式交互**：基于 `ChatClient` + `MessageChatMemoryAdvisor` 实现 MySQL 多轮记忆持久化（`chat_memory`）与 ReAct 工具调用；支持显式任务计划卡（`TaskPlanService`）、思考链轨迹及 SSE 流式进度推送（`/api/agent/chat/stream`），异步任务由有界自定义线程池（`sseExecutor`）隔离执行。
- **RAG 知识库检索**：采用策略模式支持内存关键词（默认，含 Markdown 主标题上下文注入与标题加权排序）与 **Milvus 向量检索**（`HNSW + COSINE` + 最低相似度阈值过滤）双模式切换；支持 `.md` 文档上传、热重载与 `[n]` 引用溯源。
- **办公与多模态工具箱**：销售数据汇总/趋势/Top 排行、异常雷达与 What-If 模拟；Apache POI 自动生成销售汇报 PPT / 通用大纲 PPT、图表 PNG、通义万相文生图与视觉看图；SMTP 邮件发送（支持挂载 PPT / Markdown 汇报附件）、飞书日程与消息（默认 Mock）、待办与审批草稿。
- **企业安全护栏与权限隔离**：
  - 接口级 RBAC 登录鉴权（`/admin/**` 仅限 `ADMIN` 角色）；
  - 行级数据权限沙箱（`DataScopeService` 按登录工号强收窄可见区域）；
  - 外发与审计前 PII 自动脱敏（`PiiMasker` 支持手机号、邮箱、身份证、API Key、银行卡号）；
  - 高危写操作人工二次确认拦截（`confirm` / `dualConfirm`）。
- **可观测与自动化评测**：全链路 `X-Trace-Id` + MDC 日志追踪、审计日志脱敏导出与回放、Actuator/Prometheus 指标、控制台看板与移动简版，以及 50 题规划评测集（`EvalPlanSmokeTest`）。

## 快速启动

### 1. 环境准备
- JDK 17+
- Maven 3.9+
- MySQL 8.0+（先创建空库：`CREATE DATABASE office_agent DEFAULT CHARACTER SET utf8mb4;`）
- 阿里云百炼 DashScope API Key（用于对话与向量化）

### 2. 配置密钥（二选一，切勿提交到仓库）

**方式 A：复制本地覆盖文件（推荐）**
```powershell
copy src\main\resources\application-local.properties.example src\main\resources\application-local.properties
```
编辑 `application-local.properties`，填入你的 `spring.ai.dashscope.api-key`、MySQL 密码以及自定义的登录账号密码。

**方式 B：环境变量注入**
```powershell
$env:AI_DASHSCOPE_API_KEY="你的百炼API_KEY"
$env:DB_PASSWORD="你的MySQL密码"
$env:OFFICE_ADMIN_PASSWORD="你的管理员强密码"
$env:OFFICE_USER_PASSWORD="你的普通用户强密码"
```

### 3. 启动项目
```powershell
mvn spring-boot:run
```
启动后访问 **http://localhost:8084**，使用你配置的管理员账号登录。

## 切换 Milvus 向量检索（可选）
启动本地 Milvus 服务（默认端口 `19530`）后，通过 Profile 启用：
```powershell
$env:SPRING_PROFILES_ACTIVE="milvus"
mvn spring-boot:run
```

## 开源与安全提示
- `application-local.properties`、`.env*`、`data/`、`*.log` 已加入 `.gitignore`，**请勿将任何 API Key、数据库密码或 SMTP 授权码提交至公开仓库**。
- 生产上线前建议：修改所有默认强密码、按需接入企业 SSO / 数据库用户表、为 `SecurityConfig` 启用 CSRF 或无状态鉴权，并妥善保护 Actuator 监控端点。
