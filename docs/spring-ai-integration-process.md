# Spring AI 接入开发流程与需求确认

## 1. 项目目标

在现有 OJ 平台中接入 Spring AI，为用户端和管理端提供 AI 辅助能力。AI 只负责解释、提示、分析和辅助生成，不参与最终判题，不修改判题结果，不暴露隐藏测试用例或标准答案。

## 2. 当前系统背景

- 后端：`bite-oj`，Spring Boot 多模块 Maven 项目。
- 用户端：`oj-fe-c`，Vue 3 + Vite。
- 管理端：`oj-fe-b`，Vue 3 + Vite。
- 后端核心模块包括网关、公共模块、API 契约、业务服务和判题相关服务。
- 仓库已有 Elasticsearch 部署资源，后续可评估用于 RAG 知识库。

## 3. 推荐技术路线

优先新增独立 AI 服务模块，避免 AI 能力直接耦合进判题、题目、用户等核心模块。

```text
oj-fe-c / oj-fe-b
        |
    oj-gateway
        |
    oj-ai-service
        |
 Spring AI / 大模型服务
```

建议新增模块：

```text
bite-oj/
  oj-ai-service/
    controller/
    service/
    domain/
    prompt/
    config/
```

## 4. 完整开发流程

### 4.1 需求确认

明确一期功能范围、AI 使用边界、权限规则、是否支持流式输出、考试场景是否禁用 AI、管理端功能是否纳入一期。

产出物：

- AI 功能需求清单
- AI 使用限制说明
- 一期功能范围

### 4.2 技术可行性评估

评估 Spring AI 与当前 Spring Boot、Spring Cloud、Spring Cloud Alibaba 版本的兼容性。当前项目 Spring Boot 版本较旧，建议重点比较三种方案：

- 升级现有后端依赖后接入 Spring AI。
- 新增独立 `oj-ai-service` 服务，使用兼容 Spring AI 的版本。
- 先封装大模型 HTTP API，后续再迁移到 Spring AI。

### 4.3 总体设计

设计 AI 服务与现有系统的关系，确认模块职责、接口边界、鉴权方式、限流策略和日志策略。`oj-ai-service` 不直接参与判题，也不直接修改核心业务数据。

### 4.4 接口设计

一期建议接口：

```http
POST /ai/question/explain
POST /ai/question/hint
POST /ai/submission/analyze
POST /ai/code/review
```

后续管理端接口：

```http
POST /ai/admin/question/optimize
POST /ai/admin/solution/generate
POST /ai/admin/tag/recommend
```

### 4.5 数据库设计

建议新增 AI 调用日志表，用于统计调用量、排查失败、做限流依据和估算成本。

```text
ai_request_log
- id
- user_id
- scene
- question_id
- submission_id
- provider
- model_name
- prompt_tokens
- completion_tokens
- total_tokens
- status
- error_message
- latency_ms
- created_time
```

原则：不保存隐藏测试用例、标准答案、敏感代码全文。必要时只保存摘要。

### 4.6 后端开发

建议开发顺序：

1. 新建 `oj-ai-service`。
2. 接入 Spring AI 或模型 API。
3. 封装 `AiService`。
4. 编写 Prompt 模板。
5. 增加 Controller 接口。
6. 接入用户权限。
7. 增加限流和日志。
8. 配置网关 `/ai/**` 路由。

建议类结构：

```text
controller/AiQuestionController.java
controller/AiSubmissionController.java
service/AiChatService.java
service/PromptBuildService.java
domain/dto/AiQuestionExplainDTO.java
domain/vo/AiResponseVO.java
config/AiProperties.java
```

### 4.7 前端开发

用户端 `oj-fe-c` 优先接入：

- 题目详情页增加 AI 解释入口。
- 提交结果页增加错误分析入口。
- 使用抽屉、弹窗或侧边栏展示 AI 回复。
- 支持加载中、失败重试、禁用状态。

管理端 `oj-fe-b` 后续接入：

- 题目编辑页增加描述优化。
- 题解编辑页增加题解草稿生成。
- 标签区域增加 AI 推荐标签。

### 4.8 测试验证

测试范围：

- 单元测试：Prompt 构造、参数校验、权限判断。
- 接口测试：AI 接口返回、异常兜底、限流。
- 安全测试：普通用户不能调用管理端 AI。
- 场景测试：考试中是否禁用 AI。
- 构建测试：

```bash
cd bite-oj && mvn test
cd oj-fe-c && npm run build
cd oj-fe-b && npm run build
```

### 4.9 联调与灰度

建议增加功能开关：

```yaml
oj:
  ai:
    enabled: true
    user-enabled: true
    admin-enabled: false
```

先在测试环境开放给管理员或少量测试账号，观察响应速度、失败率、Token 消耗、调用成本和异常输出。

### 4.10 上线与运维

上线前确认：

- API Key 不写入代码。
- 日志不记录敏感信息。
- AI 服务不可用时不影响做题和判题。
- 用户、题目、IP 维度有调用限制。
- AI 功能可以通过配置随时关闭。
- 考试场景默认禁用 AI，后端必须有兜底校验，不能只依赖前端隐藏按钮。

上线后关注：

- AI 调用量
- 接口耗时
- 失败率
- Token 消耗
- 用户反馈
- 异常输出

## 5. 一期建议范围

优先完成三个用户端能力：

1. 题目解释
2. 分层提示
3. 提交错误分析

推荐流程：

```text
需求确认
 -> 技术选型
 -> 新建 oj-ai-service
 -> 接入模型
 -> 实现一期接口
 -> 网关鉴权
 -> 用户端接入
 -> 测试环境联调
 -> 灰度上线
 -> 收集反馈
```

## 6. 需求确认记录

| 序号 | 问题 | 当前状态 | 结论 |
| --- | --- | --- | --- |
| 1 | 一期是否只做用户端 AI，管理端放到二期？ | 已确认 | 一期只做用户端 AI，管理端 AI 放到二期。 |
| 2 | 一期功能是否确定为题目解释、分层提示、提交错误分析？ | 已确认 | 一期实现题目解释、分层提示、提交错误分析。 |
| 3 | AI 回复是否需要流式输出？ | 已确认 | 一期使用普通接口一次性返回，二期再评估流式输出。 |
| 4 | 考试场景是否默认禁用 AI？ | 已确认 | 考试场景默认禁用 AI 助手。 |
| 5 | 是否允许 AI 查看用户提交代码？ | 已确认 | 允许用于错误分析和代码建议，但不落库保存代码全文。 |
| 6 | 是否允许 AI 输出完整参考代码？ | 已确认 | 用户端不允许输出完整参考代码；管理端二期可允许。 |
| 7 | 模型供应商使用 OpenAI、通义千问、智谱、DeepSeek，还是私有模型？ | 已确认 | 模型供应商做成可配置，一期先接一个模型。 |
| 8 | 是否优先升级后端版本，还是独立新增 AI 服务？ | 已确认 | 优先新增独立 `oj-ai-service`，隔离版本和业务风险。 |
| 9 | 是否需要记录 AI 调用日志和 Token 用量？ | 已确认 | 需要记录调用日志和 Token 用量。 |
| 10 | 是否需要用户级、IP 级、题目级限流？ | 已确认 | 一期做用户级 + IP 级限流，题目级限流后续评估。 |

## 7. 下一步

需求确认已完成，技术选型与模块设计已沉淀到 [spring-ai-technical-design.md](./spring-ai-technical-design.md)。实现前选型也已确认：一期接入 DeepSeek，AI 日志表放现有业务库，网关先使用固定地址路由，题目与提交上下文通过现有业务服务接口获取。下一步进入详细实现设计与工程骨架搭建。
