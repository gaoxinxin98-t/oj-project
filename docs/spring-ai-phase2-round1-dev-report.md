# Spring AI 二期第一轮开发报告

日期：2026-07-13

## 1. 本轮目标

本轮按照 `docs/spring-ai-phase2-plan.md` 中二期 P0/P1 的优先级，完成第一批可验收能力：

1. 接入真实 Token 用量统计。
2. 增加管理端 AI 题面优化能力。
3. 增加管理端 AI 标签/难度推荐能力。
4. 在 B 端题目新增/编辑页接入 AI 操作入口。
5. 明确 Nacos 网关配置，使 `/system/ai/**` 能正确转发到 `oj-ai-service`。

说明：用户明确要求保留 `oj-ai-service/application.yml` 中本地开发用的默认 API Key、DB 密码、Redis 密码和 internal-token，因此本轮没有清理这些本地配置。

## 2. 已完成改动

### 2.1 后端：`oj-ai-service`

新增管理端 AI 接口：

```http
POST /ai/admin/question/optimize
POST /ai/admin/tag/recommend
```

通过网关访问时对应：

```http
POST /system/ai/admin/question/optimize
POST /system/ai/admin/tag/recommend
```

新增/修改文件：

```text
bite-oj/oj-ai-service/src/main/java/com/bite/ai/controller/AiAdminController.java
bite-oj/oj-ai-service/src/main/java/com/bite/ai/domain/dto/AdminQuestionOptimizeRequest.java
bite-oj/oj-ai-service/src/main/java/com/bite/ai/domain/dto/AdminTagRecommendRequest.java
bite-oj/oj-ai-service/src/main/java/com/bite/ai/service/AiAdminAssistantService.java
bite-oj/oj-ai-service/src/main/java/com/bite/ai/service/ChatAiAssistantService.java
bite-oj/oj-ai-service/src/main/java/com/bite/ai/service/PromptService.java
bite-oj/oj-ai-service/src/main/java/com/bite/ai/domain/enums/AiScene.java
bite-oj/oj-ai-service/src/main/java/com/bite/ai/config/AiProperties.java
bite-oj/oj-ai-service/src/main/resources/application.yml
```

主要实现：

- `ChatAiAssistantService` 现在从 Spring AI `ChatResponse.getMetadata().getUsage()` 读取真实 Token 用量。
- `AiResponse.promptTokens` 和 `AiResponse.completionTokens` 不再固定为 0。
- `DefaultAiRequestLogService` 原有日志逻辑会继续写入：
  - `prompt_tokens`
  - `completion_tokens`
  - `total_tokens`
- 新增 AI 场景：
  - `ADMIN_QUESTION_OPTIMIZE`
  - `ADMIN_TAG_RECOMMEND`
- 新增配置：

```yaml
oj:
  ai:
    admin-enabled: true
```

权限规则：

- 管理端接口要求请求头 `X-User-Identity` 为 `2`。
- 该请求头由 `oj-gateway` 鉴权后透传。
- 普通用户不能调用管理端 AI 接口。

### 2.2 管理端前端：`oj-fe-b`

新增/修改文件：

```text
oj-fe-b/src/apis/ai.js
oj-fe-b/src/components/QuestionDrawer.vue
```

已在题目新增/编辑抽屉中增加 AI 辅助操作：

- `优化题面`
- `推荐标签`

交互行为：

- AI 结果通过弹窗展示。
- 支持复制 AI 结果。
- 支持重新生成。
- 题面优化结果可手动应用到 `formQuestion.content`。
- 推荐难度可手动应用到 `formQuestion.difficulty`。
- 不会自动覆盖表单，必须管理员手动点击应用。

接口调用：

```js
POST /dev-api/ai/admin/question/optimize
POST /dev-api/ai/admin/tag/recommend
```

由于 `oj-fe-b/vite.config.js` 中 `/dev-api` 代理到：

```text
http://127.0.0.1:19090/system
```

所以实际会经过网关访问：

```text
/system/ai/admin/question/optimize
/system/ai/admin/tag/recommend
```

### 2.3 网关配置

本地 standalone 配置已补充：

```text
bite-oj/oj-gateway/src/main/resources/application-standalone.yml
```

新增路由：

```yaml
- id: oj-ai-admin-service
  uri: http://127.0.0.1:19110
  predicates:
    - Path=/system/ai/**
  filters:
    - StripPrefix=1

- id: oj-ai-friend-service
  uri: http://127.0.0.1:19110
  predicates:
    - Path=/friend/ai/**
  filters:
    - StripPrefix=1
```

注意：用户当前要用 Nacos 跑服务，因此真正联调时必须在 Nacos 的 `oj-gateway-local.yaml` 中同步配置这两条路由，并且必须放在 `/system/**` 和 `/friend/**` 通用路由之前。

## 3. Nacos 网关配置

如果使用 Nacos 跑网关，请用以下完整内容覆盖 `oj-gateway-local.yaml`：

```yaml
server:
  port: 19090

spring:
  data:
    redis:
      host: <SERVER_IP>
      port: 6379
      password: <REDIS_PASSWORD>
      database: 0

  cloud:
    nacos:
      discovery:
        ip: 127.0.0.1

    gateway:
      routes:
        - id: oj-ai-admin-service
          uri: http://127.0.0.1:19110
          predicates:
            - Path=/system/ai/**
          filters:
            - StripPrefix=1

        - id: oj-ai-friend-service
          uri: http://127.0.0.1:19110
          predicates:
            - Path=/friend/ai/**
          filters:
            - StripPrefix=1

        - id: oj-system
          uri: lb://oj-system
          predicates:
            - Path=/system/**
          filters:
            - StripPrefix=1

        - id: oj-friend
          uri: lb://oj-friend
          predicates:
            - Path=/friend/**
          filters:
            - StripPrefix=1

        - id: oj-judge
          uri: lb://oj-judge
          predicates:
            - Path=/judge/**
          filters:
            - StripPrefix=1

jwt:
  secret: <JWT_SECRET>

security:
  ignore:
    whites:
      - /system/sysUser/login
      - /system/test/**
      - /friend/user/sendCode
      - /friend/user/code/login
      - /friend/question/semiLogin/**
      - /friend/exam/semiLogin/**
      - /friend/test/**
      - /doc.html
      - /webjars/**
      - /v3/api-docs/**
      - /swagger-ui/**
```

## 4. 接口请求与响应示例

### 4.1 题面优化

请求：

```http
POST /system/ai/admin/question/optimize
Authorization: Bearer <admin-token>
Content-Type: application/json
```

```json
{
  "questionId": 1001,
  "title": "两数之和",
  "difficulty": 1,
  "timeLimit": 1000,
  "spaceLimit": 262144,
  "content": "<p>给定数组和目标值...</p>"
}
```

响应：

```json
{
  "code": 1000,
  "msg": "success",
  "data": {
    "scene": "ADMIN_QUESTION_OPTIMIZE",
    "answer": "<h3>题目描述</h3><p>...</p>",
    "model": "deepseek-chat",
    "promptTokens": 123,
    "completionTokens": 456,
    "requestId": 123456789
  }
}
```

### 4.2 标签/难度推荐

请求：

```http
POST /system/ai/admin/tag/recommend
Authorization: Bearer <admin-token>
Content-Type: application/json
```

```json
{
  "questionId": 1001,
  "title": "两数之和",
  "difficulty": 1,
  "timeLimit": 1000,
  "spaceLimit": 262144,
  "content": "<p>给定数组和目标值...</p>"
}
```

响应中的 `answer` 预期为 JSON 字符串：

```json
{
  "code": 1000,
  "msg": "success",
  "data": {
    "scene": "ADMIN_TAG_RECOMMEND",
    "answer": "{\"difficulty\":1,\"difficultyName\":\"简单\",\"tags\":[\"数组\",\"哈希表\"],\"knowledgePoints\":[\"查找优化\"],\"reason\":\"可用哈希表降低查找复杂度\"}",
    "model": "deepseek-chat",
    "promptTokens": 123,
    "completionTokens": 456,
    "requestId": 123456790
  }
}
```

## 5. 已执行验证

### 5.1 `oj-ai-service`

命令：

```powershell
cd D:\oj-project\bite-oj\oj-ai-service
& 'C:\Program Files\JetBrains\IntelliJ IDEA 2024.2.1\plugins\maven\lib\maven3\bin\mvn.cmd' -q -DskipTests package
```

结果：通过。

说明：首次执行因沙箱网络限制无法下载依赖，已使用提升权限重新执行并通过。

### 5.2 `oj-fe-b`

命令：

```powershell
cd D:\oj-project\oj-fe-b
cmd /c npm run build
```

结果：通过。

构建输出中存在 Vite 包体积提示和 Sass legacy API deprecation warning，未影响构建，属于现有前端依赖层面的 warning。

### 5.3 `oj-gateway`

命令：

```powershell
cd D:\oj-project\bite-oj
& 'C:\Program Files\JetBrains\IntelliJ IDEA 2024.2.1\plugins\maven\lib\maven3\bin\mvn.cmd' -q -DskipTests -pl oj-gateway -am package
```

结果：通过。

说明：首次执行因沙箱网络限制无法下载依赖，已使用提升权限重新执行并通过。

## 6. 建议验收步骤

### 6.1 启动依赖

确认以下服务可用：

- Nacos
- Redis
- MySQL
- `oj-system`
- `oj-friend`
- `oj-gateway`
- `oj-ai-service`
- `oj-fe-b`

`oj-ai-service` 默认端口：

```text
19110
```

健康检查：

```http
GET http://127.0.0.1:19110/ai/health
```

### 6.2 网关路由验收

使用管理员登录 B 端后，在题目新增/编辑页点击：

- `优化题面`
- `推荐标签`

如果前端请求失败，优先检查：

1. Nacos `oj-gateway-local.yaml` 是否已经覆盖。
2. `/system/ai/**` 是否放在 `/system/**` 前面。
3. `oj-ai-service` 是否启动在 `127.0.0.1:19110`。
4. 网关是否已重启并重新读取 Nacos 配置。

### 6.3 权限验收

管理员账号调用：

```text
/system/ai/admin/question/optimize
/system/ai/admin/tag/recommend
```

应返回 `1000`。

普通用户 token 调用同样接口，应被网关或 AI 服务拒绝。

### 6.4 Token 日志验收

调用成功后检查 `ai_request_log`：

```sql
SELECT id, user_id, scene, prompt_tokens, completion_tokens, total_tokens, status, latency_ms, created_time
FROM ai_request_log
ORDER BY created_time DESC
LIMIT 10;
```

预期：

- 管理端题面优化场景为 `ADMIN_QUESTION_OPTIMIZE`。
- 标签推荐场景为 `ADMIN_TAG_RECOMMEND`。
- `prompt_tokens` / `completion_tokens` / `total_tokens` 有真实值。
- 如果模型供应商未返回 usage，则字段可能为 0，但代码已支持读取真实 usage。

## 7. 未完成范围

以下二期能力尚未开发：

- SSE 流式输出。
- RAG / 知识库增强。
- AI 日志管理端查询页面。
- 生产环境敏感配置清理。
- 题目标签体系闭环：当前 `tb_question`、题目 DTO/VO 和前端表单没有标签/知识点字段，因此“标签推荐”只能展示和复制草稿，只有难度可以手动应用。后续若要让标签真正参与题库筛选、展示或搜索，需要新增标签字段或设计独立标签表与题目-标签关系表。

## 8. 验收重点

请重点验收：

1. 管理端两个新增 AI 接口是否能经 Nacos 网关访问。
2. 普通用户是否不能访问管理端 AI 接口。
3. AI 题面优化是否只生成草稿，不自动保存。
4. AI 标签推荐是否只显示草稿，只有难度可以手动应用到表单。
5. Token 用量是否进入响应和日志表。
6. 原用户端 AI 功能是否没有被破坏。

## 9. 续做更新：题解草稿和测试用例草稿

在第一轮基础上继续完成二期 P1 的另外两项管理端能力：

```http
POST /system/ai/admin/solution/generate
POST /system/ai/admin/case/generate
```

`oj-ai-service` 实际接收路径：

```http
POST /ai/admin/solution/generate
POST /ai/admin/case/generate
```

新增/修改文件：

```text
bite-oj/oj-ai-service/src/main/java/com/bite/ai/domain/dto/AdminSolutionGenerateRequest.java
bite-oj/oj-ai-service/src/main/java/com/bite/ai/domain/dto/AdminCaseGenerateRequest.java
bite-oj/oj-ai-service/src/main/java/com/bite/ai/controller/AiAdminController.java
bite-oj/oj-ai-service/src/main/java/com/bite/ai/service/AiAdminAssistantService.java
bite-oj/oj-ai-service/src/main/java/com/bite/ai/service/ChatAiAssistantService.java
bite-oj/oj-ai-service/src/main/java/com/bite/ai/service/PromptService.java
bite-oj/oj-ai-service/src/main/java/com/bite/ai/domain/enums/AiScene.java
oj-fe-b/src/apis/ai.js
oj-fe-b/src/components/QuestionDrawer.vue
```

新增 AI 场景：

```text
ADMIN_SOLUTION_GENERATE
ADMIN_CASE_GENERATE
```

前端交互：

- 题目新增/编辑抽屉的 `AI辅助` 区新增：
  - `生成题解`
  - `生成用例`
- 题解草稿只展示、复制、重新生成，不自动保存到题目表，因为当前题目模型没有题解字段。
- 测试用例草稿要求 AI 返回 `QuestionCase` 可解析的 JSON 数组：

```json
[
  {
    "input": "1 2",
    "output": "3"
  }
]
```

- 前端在“应用到题目用例”前会校验 AI 返回内容是否为 JSON 数组。
- 应用后只写入表单的 `questionCase`，仍需管理员点击原题目表单的保存/发布按钮。

续做验证：

```powershell
cd D:\oj-project\bite-oj\oj-ai-service
& 'C:\Program Files\JetBrains\IntelliJ IDEA 2024.2.1\plugins\maven\lib\maven3\bin\mvn.cmd' -q -DskipTests package
```

结果：通过。

```powershell
cd D:\oj-project\oj-fe-b
cmd /c npm run build
```

结果：通过。仍有 Vite chunk size 和 Sass legacy API warning，不影响构建。

## 10. 续做更新：AI 日志查询、SSE 流式输出、Redis Stack RAG 骨架

### 10.1 AI 日志查询

新增管理端日志查询接口：

```http
POST /system/ai/admin/log/list
```

`oj-ai-service` 实际接收路径：

```http
POST /ai/admin/log/list
```

请求示例：

```json
{
  "pageNum": 1,
  "pageSize": 10,
  "scene": "ADMIN_SOLUTION_GENERATE",
  "status": "SUCCESS",
  "userId": 1,
  "questionId": 1001
}
```

响应数据：

```json
{
  "total": 1,
  "rows": [
    {
      "id": 123456,
      "userId": 1,
      "scene": "ADMIN_SOLUTION_GENERATE",
      "questionId": 1001,
      "promptTokens": 100,
      "completionTokens": 200,
      "totalTokens": 300,
      "status": "SUCCESS",
      "latencyMs": 1200,
      "createdTime": "2026-07-13T12:00:00"
    }
  ]
}
```

B 端新增页面：

```text
oj-fe-b/src/views/AiLog.vue
```

入口：

```text
/oj/layout/aiLog
```

侧边栏新增菜单：

```text
AI日志
```

### 10.2 SSE 流式输出

新增流式接口：

```http
POST /friend/ai/question/explain/stream
POST /friend/ai/submission/analyze/stream
POST /system/ai/admin/solution/generate/stream
```

`oj-ai-service` 实际接收路径：

```http
POST /ai/question/explain/stream
POST /ai/submission/analyze/stream
POST /ai/admin/solution/generate/stream
```

前端接入：

- C 端 `AI解释` 使用流式输出。
- C 端 `分析错误` 使用流式输出。
- B 端 `生成题解` 使用流式输出。
- 抽屉/弹窗支持“停止生成”。
- 普通非流式接口仍保留，作为兼容路径。

说明：

- 流式接口通过 `fetch` 发送 POST 请求并读取 `ReadableStream`。
- 仍通过网关鉴权，仍携带 `Authorization`。
- 仍复用考试场景禁用、提交归属校验、管理员身份校验和限流逻辑。
- 流式日志当前记录成功/失败和耗时，Token 用量按 0 写入；非流式接口仍记录真实 Token 用量。

### 10.3 Redis Stack RAG 骨架

用户明确要求 RAG 使用 Redis Stack 向量库。

本轮已做：

- `oj-ai-service` 增加 Spring AI Redis VectorStore starter。
- 新增 RAG 配置：

```yaml
oj:
  ai:
    rag:
      enabled: ${OJ_AI_RAG_ENABLED:false}
      redis-stack:
        enabled: ${OJ_AI_RAG_REDIS_STACK_ENABLED:false}
        index-name: ${OJ_AI_RAG_REDIS_INDEX:bitoj_ai_knowledge}
        top-k: ${OJ_AI_RAG_TOP_K:3}
        similarity-threshold: ${OJ_AI_RAG_SIMILARITY_THRESHOLD:0.65}
```

- `KnowledgeService` 支持优先从 Spring AI `VectorStore` 检索知识片段。
- 如果 Redis Stack/VectorStore/EmbeddingModel 未配置或检索失败，自动降级到本地内置知识规则。
- 题目解释、提示、提交分析、管理端题面优化、标签推荐、题解生成、用例生成都会尝试附加知识检索结果。

重要说明：

- Redis Stack 向量库要求 Redis 服务支持 RediSearch/Vector index。
- 普通 Redis 不等于 Redis Stack，不能承载向量索引。
- 当前配置默认关闭 RAG，不影响本地 AI 功能。
- 真正启用 Redis Stack 向量检索前，还需要配置可用的 embedding 模型和 Redis Stack 索引/知识导入流程。

相关 SQL/部署说明已沉淀到：

```text
docs/spring-ai-phase2-db-migration.sql.md
```

## 11. 续做更新：Redis Stack 知识库闭环

用户明确确认向量库使用 Redis Stack。本次在已有检索骨架上继续补齐“知识写入 -> 检索验证 -> 删除分片 -> Prompt 增强”的闭环。

### 11.1 后端新增接口

网关访问路径：

```http
POST /system/ai/admin/knowledge/import
POST /system/ai/admin/knowledge/search
POST /system/ai/admin/knowledge/delete
```

`oj-ai-service` 实际接收路径：

```http
POST /ai/admin/knowledge/import
POST /ai/admin/knowledge/search
POST /ai/admin/knowledge/delete
```

新增文件：

```text
bite-oj/oj-ai-service/src/main/java/com/bite/ai/domain/dto/AdminKnowledgeImportRequest.java
bite-oj/oj-ai-service/src/main/java/com/bite/ai/domain/dto/AdminKnowledgeSearchRequest.java
bite-oj/oj-ai-service/src/main/java/com/bite/ai/domain/dto/AdminKnowledgeDeleteRequest.java
bite-oj/oj-ai-service/src/main/java/com/bite/ai/domain/vo/AdminKnowledgeImportResponse.java
bite-oj/oj-ai-service/src/main/java/com/bite/ai/domain/vo/AdminKnowledgeSearchResponse.java
bite-oj/oj-ai-service/src/main/java/com/bite/ai/domain/vo/AdminKnowledgeDeleteResponse.java
bite-oj/oj-ai-service/src/main/java/com/bite/ai/service/KnowledgeAdminService.java
```

设计说明：

- 导入接口将长文本按 `chunk-size` 和 `chunk-overlap` 切分后写入 Spring AI `VectorStore`。
- 每个分片带 `doc_id`、`title`、`doc_type`、`source_ref`、`chunk_index` 等 metadata。
- 删除接口按分片 documentId 删除，避免依赖 Redis metadata filter 索引。
- 检索接口用于管理员验证 Redis Stack 中的实际召回效果。
- 当 `oj.ai.rag.enabled=false`、`oj.ai.rag.redis-stack.enabled=false` 或没有 `VectorStore` Bean 时，接口会给出明确错误。

### 11.2 配置更新

`oj-ai-service/application.yml` 增加：

```yaml
spring:
  data:
    redis:
      client-type: jedis
  ai:
    vectorstore:
      type: ${OJ_AI_VECTORSTORE_TYPE:none}
      redis:
        initialize-schema: ${OJ_AI_RAG_REDIS_INITIALIZE_SCHEMA:false}
        index-name: ${OJ_AI_RAG_REDIS_INDEX:bitoj_ai_knowledge}
        prefix: ${OJ_AI_RAG_REDIS_PREFIX:bitoj_ai_knowledge:}

oj:
  ai:
    rag:
      redis-stack:
        chunk-size: ${OJ_AI_RAG_CHUNK_SIZE:1200}
        chunk-overlap: ${OJ_AI_RAG_CHUNK_OVERLAP:120}
```

说明：

- Redis VectorStore 使用 Jedis 连接工厂，因此 AI 服务 Redis 客户端显式设为 `jedis`。
- `spring.ai.vectorstore.type` 默认是 `none`，避免未配置 EmbeddingModel 时 Redis VectorStore 自动配置导致服务启动失败；启用 RAG 时设置 `OJ_AI_VECTORSTORE_TYPE=redis`。
- DeepSeek starter 只提供 ChatModel，不提供 EmbeddingModel；真正启用 Redis Stack 向量检索前仍需配置可用的 Spring AI `EmbeddingModel` Bean。
- 首次创建 Redis Stack 索引可临时设置 `OJ_AI_RAG_REDIS_INITIALIZE_SCHEMA=true`，索引创建完成后建议改回 `false`。

### 11.3 前端新增页面

新增 B 端页面：

```text
oj-fe-b/src/views/AiKnowledge.vue
```

菜单入口：

```text
AI知识库
```

交互能力：

- 粘贴知识文本并导入 Redis Stack 向量库。
- 展示本次导入返回的分片 ID。
- 输入问题做检索验证，查看召回分片、相似度和来源。
- 按分片 ID 删除向量数据。

这个页面只操作 Redis Stack 向量库，不修改题目表，也不自动把 AI 推荐标签落库。

### 10.4 续做验证

后端：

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

结果：通过。

C 端：

```powershell
cd D:\oj-project\oj-fe-c
cmd /c npm run build
```

结果：通过。

仍有 Vite chunk size 和 Sass legacy API warning，不影响构建。

## 12. 验收与接入评审

已补充独立验收和设计评审文档：

```text
docs/spring-ai-phase2-acceptance-and-optimization.md
```

结论：

- Spring AI 二期核心能力已通过本地构建和短启动验收。
- 当前 AI 以独立 `oj-ai-service` 接入是合理的，可隔离 Spring AI / Spring Boot 3.5 依赖风险。
- Nacos 现阶段主要管理网关路由，短期不建议强行把 `oj-ai-service` 并入主工程或立即改为 Nacos 服务发现注册。
- 继续优化重点是 EmbeddingModel 配置、Redis Stack 知识文档元数据表、标签落库闭环、流式 Token 统计和 AI 场景参数 Nacos 化。
