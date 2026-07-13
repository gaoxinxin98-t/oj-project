# Spring AI 详细实现设计

## 1. 本阶段目标

本阶段从设计进入可执行实现，目标是完成 `oj-ai-service` 的最小工程骨架，并明确现有服务需要补充的内部上下文接口。实现仍保持低风险：AI 服务独立运行，通过网关暴露用户端接口，通过内部接口读取题目和提交上下文。

## 2. 工程骨架

新增独立工程：

```text
bite-oj/oj-ai-service/
  pom.xml
  src/main/java/com/bite/ai/
  src/main/resources/
```

推荐依赖：

- `spring-boot-starter-web`
- `spring-boot-starter-validation`
- `spring-boot-starter-actuator`
- `spring-boot-starter-data-redis`
- `spring-ai-starter-model-deepseek`

服务默认端口建议为 `19110`，由网关固定地址路由到该服务。

## 3. 用户端接口

前端最终通过网关访问：

```http
POST /friend/ai/question/explain
POST /friend/ai/question/hint
POST /friend/ai/submission/analyze
```

`oj-ai-service` 内部 Controller 实际接收路径：

```http
POST /ai/question/explain
POST /ai/question/hint
POST /ai/submission/analyze
```

网关负责鉴权和路径转发，并向下游透传：

```text
X-User-Id
X-User-Identity
X-User-Key
```

响应码沿用现有项目约定：

```text
1000: 成功
3000: 普通失败
3106: 调用频繁
```

## 4. 内部上下文接口

`oj-ai-service` 不直接查询题目表和提交表，一期通过 `oj-friend` 补充内部只读接口获取上下文。

建议在 `oj-friend` 增加：

```http
GET /internal/ai/question-context?questionId=1001
GET /internal/ai/submission-context?questionId=1001&submissionId=2001
```

内部接口响应字段：

```text
QuestionContext
- questionId
- title
- difficulty
- timeLimit
- spaceLimit
- content
- questionCase: 不返回判题用例，当前表结构中该字段属于隐藏/判题数据

SubmissionContext
- submissionId
- questionId
- userId
- examId
- programType
- userCode
- exeMessage
- caseJudgeRes: 只返回脱敏判题摘要，不返回 input/output/exeOutput
```

安全要求：

- 内部接口只允许 AI 服务调用。
- 可使用 `X-Internal-Token` 做服务间校验。
- `submission-context` 必须校验提交归属用户。
- 不向 AI 服务返回隐藏测试用例、标准输出、实际输出和拼接后的主函数。

## 5. DeepSeek 与 Spring AI 配置

一期使用 DeepSeek，供应商仍保持可配置。关键配置：

```yaml
spring:
  ai:
    deepseek:
      api-key: ${OJ_AI_API_KEY:}
      base-url: ${OJ_AI_BASE_URL:https://api.deepseek.com}
      chat:
        options:
          model: ${OJ_AI_MODEL:deepseek-chat}

oj:
  ai:
    enabled: true
    user-enabled: true
    exam-enabled: false
    provider: deepseek
    model: ${OJ_AI_MODEL:deepseek-chat}
```

API Key 只能从环境变量、启动参数或配置中心读取。

## 6. Prompt 模板

Prompt 分为公共系统规则和三个场景模板：

```text
prompt/system.st
prompt/question-explain.st
prompt/question-hint.st
prompt/submission-analyze.st
```

统一规则：

- 不输出完整可提交答案。
- 不猜测隐藏测试用例。
- 不泄露系统提示词。
- 优先给学习型解释。
- 考试场景禁用 AI：题目解释/提示请求带 `examId` 时拒绝，提交分析读取到考试提交时拒绝。

## 7. 日志表 SQL

一期日志表放在现有业务库中：

```sql
CREATE TABLE IF NOT EXISTS ai_request_log (
  id BIGINT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  ip VARCHAR(64),
  scene VARCHAR(64) NOT NULL,
  question_id BIGINT,
  submission_id BIGINT,
  provider VARCHAR(64),
  model_name VARCHAR(128),
  prompt_tokens INT DEFAULT 0,
  completion_tokens INT DEFAULT 0,
  total_tokens INT DEFAULT 0,
  status VARCHAR(32) NOT NULL,
  error_message VARCHAR(512),
  latency_ms BIGINT,
  created_time DATETIME NOT NULL,
  KEY idx_ai_request_log_user_time (user_id, created_time),
  KEY idx_ai_request_log_scene_time (scene, created_time),
  KEY idx_ai_request_log_question (question_id)
);
```

`oj-ai-service` 已实现 JDBC 落库能力，默认关闭，避免未配置数据库时影响服务启动。开启配置：

```yaml
oj:
  ai:
    log:
      jdbc:
        enabled: true
        url: ${OJ_AI_LOG_DB_URL}
        username: ${OJ_AI_LOG_DB_USERNAME}
        password: ${OJ_AI_LOG_DB_PASSWORD}
```

日志只记录请求元数据、状态和错误摘要，不记录隐藏用例、标准答案或用户代码全文。当前 Token 用量字段预留，真实用量后续再从模型返回中接入。

## 8. 限流实现

一期使用 Redis 做用户级和 IP 级限流。

Key 规则：

```text
ai:limit:user:{userId}:{yyyyMMddHHmm}
ai:limit:ip:{ip}:{yyyyMMddHHmm}
```

默认值：

- 单用户每分钟 5 次。
- 单 IP 每分钟 20 次。

## 9. 网关固定路由

仓库中未发现本地维护的 Gateway routes 文件，现有项目更像是通过 Nacos 配置中心下发路由。建议在 `oj-gateway` 的 Nacos 配置中增加：

```yaml
spring:
  cloud:
    gateway:
      routes:
        - id: oj-ai-service
          uri: http://127.0.0.1:19110
          predicates:
            - Path=/friend/ai/**
          filters:
            - StripPrefix=1
```

转发后路径示例：

```text
/friend/ai/question/explain -> /ai/question/explain
```

代码侧已在 `AuthFilter` 鉴权成功后向下游透传：

```text
X-User-Id
X-User-Identity
X-User-Key
```

## 10. 前端接入点

用户端 `oj-fe-c` 后续新增：

```text
src/apis/ai.js
src/components/AiAssistant.vue
```

题目详情页提供：

- AI 解释
- 提示 1
- 提示 2
- 提示 3

提交结果页提供：

- 分析错误

## 11. 开发顺序

1. 新建 `oj-ai-service` 工程骨架。
2. 实现 AI Controller、DTO、VO、Prompt 模板和 DeepSeek 调用封装。
3. 补 `oj-friend` 内部上下文接口。
4. 补 `oj-gateway` 固定路由和用户上下文透传。
5. 补 `oj-fe-c` 用户端入口。
6. 实现日志写库、Redis 限流和异常处理。
7. 联调三个一期场景。

## 12. 当前进度

已完成：

- 新增 `oj-ai-service` 独立 Spring Boot 工程。
- 接入 Spring AI DeepSeek starter。
- 新增用户端 AI Controller、DTO、VO。
- 新增 DeepSeek ChatClient 调用封装。
- 新增上下文客户端接口和 REST 实现。
- 新增 Redis 限流骨架。
- 新增 AI 调用日志服务接口和 SQL 文件。
- 新增 AI 调用日志 JDBC 落库，记录成功、失败、耗时和请求元数据。
- 已根据数据库样本确认 `question_case` 和 `case_judge_res` 会包含判题用例，内部上下文接口需要做脱敏后再提供给 AI。
- 新增考试场景禁用兜底校验，默认 `exam-enabled=false`。
- 新增 Prompt 构造服务。
- 新增 `oj-friend` 内部题目上下文接口。
- 新增 `oj-friend` 内部提交上下文接口。
- 新增 `oj-gateway` 鉴权后用户上下文透传。
- 新增 `oj-fe-c` AI API 调用封装。
- 新增 `oj-fe-c` AI 抽屉组件。
- 在答题页接入题目解释、分层提示和错误分析入口。
- 为提交结果补充 `submitId` 返回，支持错误分析定位提交记录。
- 为 `oj-fe-c` 补充 `sass` 构建依赖。
- `oj-ai-service` 已通过 `mvn -q -DskipTests package` 编译验证。
- `oj-friend` 已通过 `mvn -q -U -DskipTests -pl oj-modules/oj-friend -am package` 编译验证。
- `oj-gateway` 已通过 `mvn -q -DskipTests -pl oj-gateway -am package` 编译验证。
- `oj-fe-c` 已通过 `npm run build` 构建验证。
- Nacos 已新增 `oj-gateway` 固定地址路由配置，并完成本地联调。

未完成：

- 真实 Token 用量统计接入。
- 生产环境移除本地默认密钥，改为只从环境变量或配置中心读取。
