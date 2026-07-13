# Spring AI 二期验收与接入评审

日期：2026-07-14

## 1. 验收结论

本轮 Spring AI 二期核心能力已完成并通过本地构建验收。当前实现适合作为 `dev` 分支第一版提交：用户端 AI 解释/提示/提交分析、管理端 AI 题面优化/标签推荐/题解草稿/用例草稿、AI 调用日志、SSE 流式输出、Redis Stack RAG 管理入口均已具备。

仍需注意：Redis Stack RAG 的“向量检索真实生效”依赖 Redis Stack 和 EmbeddingModel 配置。当前代码已提供导入、检索和删除接口，但默认关闭向量库自动配置，避免本地缺少 EmbeddingModel 时影响启动。

## 2. 已验收命令

后端 `oj-ai-service`：

```powershell
cd D:\oj-project\bite-oj\oj-ai-service
& 'C:\Program Files\JetBrains\IntelliJ IDEA 2024.2.1\plugins\maven\lib\maven3\bin\mvn.cmd' -q -DskipTests package
```

结果：通过。

B 端：

```powershell
cd D:\oj-project\oj-fe-b
cmd /c npm run build
```

结果：通过。存在 Vite chunk size、Sass legacy API warning，不影响构建。

C 端：

```powershell
cd D:\oj-project\oj-fe-c
cmd /c npm run build
```

结果：通过。存在 Vite chunk size、Sass legacy API warning，不影响构建。

AI 服务短启动：

```powershell
java -jar D:\oj-project\bite-oj\oj-ai-service\target\oj-ai-service-1.0-SNAPSHOT.jar `
  --server.port=19119 `
  --management.health.redis.enabled=false
```

访问：

```text
GET http://127.0.0.1:19119/actuator/health
```

结果：

```json
{"status":"UP"}
```

## 3. 当前接入方式评审

### 3.1 是否合理

当前接入方式总体合理。

- `oj-ai-service` 独立运行，隔离 Spring AI / Spring Boot 3.5 依赖，不强行污染原有 Spring Cloud 业务模块。
- AI 只通过网关暴露 `/friend/ai/**` 和 `/system/ai/**`，用户端与管理端场景分离。
- 用户端 Prompt 禁止完整 AC 代码、隐藏用例猜测和考试场景绕过；管理端输出均为草稿，需要人工审核。
- 题目、提交上下文由 `oj-friend` 内部只读接口提供，前端不直接传完整业务上下文，安全边界更清楚。
- AI 日志只保存元数据、状态、耗时、Token 和错误摘要，不保存完整代码或隐藏用例。
- Redis Stack RAG 默认关闭，缺少 EmbeddingModel 时不会拖垮本地启动。

### 3.2 是否方便

当前接入方式对本地开发和功能体验都比较方便。

- 本地通过被 Git 忽略的 `application-local.yml` 保留 API Key、DB 密码、Redis 密码和 internal-token，联调成本低且不会推送到远端。
- Nacos 只需要维护网关路由，`/system/ai/**` 和 `/friend/ai/**` 放在通用路由前面即可。
- B 端题目编辑页直接提供 AI 按钮，结果以草稿方式展示，可复制或手动应用。
- C 端解释和错误分析支持 SSE 流式输出，体验比一次性等待更自然。
- B 端新增 `AI日志` 和 `AI知识库` 页面，便于排查调用和验证 Redis Stack 召回效果。

### 3.3 是否实用

当前功能是实用的，尤其适合 OJ 项目的两个场景：

- 学生侧：题目解释、分层提示、错误分析可以降低入门挫败感，但不会直接泄露完整答案。
- 管理侧：题面优化、标签推荐、题解草稿和用例草稿能提升出题效率，同时保留人工审核。

目前最弱的一环是标签推荐闭环：`tb_question` 尚无标签/知识点字段，所以推荐结果只能展示和应用推荐难度，不能真正沉淀为题目数据。

## 4. 不建议立刻重构的点

短期不建议把 `oj-ai-service` 强行并入主 Maven 父工程，也不建议马上改成 Nacos 服务发现注册。

原因：

- 主工程是 Spring Boot 3.1.6 / Spring Cloud 2022，`oj-ai-service` 为 Spring AI 使用 Spring Boot 3.5。直接混合依赖容易引入启动和自动配置冲突。
- 当前用 Nacos 管网关路由、AI 服务独立端口运行，足够支撑本地开发和第一版验收。
- 等 AI 能力稳定后，再统一评估主工程依赖升级或 AI 服务独立注册 Nacos，更稳。

## 5. 建议优化清单

优先级 P0：

- 补 EmbeddingModel 配置方案，使 Redis Stack RAG 可以真实启用。启用条件为 `OJ_AI_VECTORSTORE_TYPE=redis`、`OJ_AI_RAG_ENABLED=true`、`OJ_AI_RAG_REDIS_STACK_ENABLED=true`，同时 Redis 必须是 Redis Stack。
- 执行或确认 `ai_request_log` 表已存在，否则日志查询页面没有数据来源。
- 将 `docs/spring-ai-phase2-db-migration.sql.md` 中的标签字段 SQL 作为后续数据库变更候选，解决推荐标签不能落库的问题。

优先级 P1：

- 设计 `ai_knowledge_doc` 元数据表，B 端从“手动分片 ID 管理”升级为“文档列表、发布状态、重建索引、按文档删除”。
- 流式接口当前日志只记录成功/失败和耗时，不记录真实 Token 用量；后续可在流式结束后追加聚合文本和模型 usage，或记录估算 Token。
- 将 AI 场景开关、模型名、温度、TopK、相似度阈值迁移到 Nacos，做到不发版调参。
- 增加管理端 AI 结果的“采纳/丢弃”记录，后续可评估 AI 草稿质量。

优先级 P2：

- 引入统一前端 AI 面板组件，减少 B 端和 C 端流式 fetch/SSE 解析重复代码。
- 对 Prompt 进行中文化和场景模板化，便于后续按场景调参。
- 为 AI 内部接口增加更明确的 traceId/requestId 透传，方便网关、AI 服务、业务服务联查。
- 生产环境继续使用 Nacos/环境变量；本地开发使用被 Git 忽略的 `application-local.yml`。

## 6. 推送说明

本轮准备提交到当前开发分支：

```text
dev
```

不会提交 `.m2-build/`、`.npm-cache/`、本地 Maven settings、standalone 配置等临时文件。
