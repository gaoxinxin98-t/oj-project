# Spring AI 二期开发计划

## 1. 二期目标

二期在一期用户端 AI 能力稳定的基础上，扩展管理端提效能力，并补齐流式输出、调用统计和知识库增强能力。AI 仍不参与最终判题，不修改判题结果，不向普通用户暴露隐藏用例或标准答案。

## 2. 范围优先级

### P0：一期收尾与上线准备

- 接入真实 Token 用量统计，写入 `ai_request_log.prompt_tokens`、`completion_tokens`、`total_tokens`。
- 本地开发通过被 Git 忽略的 `application-local.yml` 保留 API Key、数据库密码、Redis 密码和 internal-token，降低联调成本；提交到远端的配置只保留占位符。
- 增加 AI 调用日志查询 SQL 或管理接口，便于排查问题。

### P1：管理端 AI 能力

- 题目描述优化：根据标题、题干、输入输出说明生成更清晰的题面草稿。
- 题解草稿生成：管理员可生成思路、复杂度、参考代码，但不对普通用户开放完整答案。
- 标签推荐：根据题目内容推荐算法标签、难度和知识点。
- 测试用例辅助生成：只在管理端使用，用于出题辅助，需明确标记“待人工审核”。

### P2：流式输出体验

- `oj-ai-service` 增加 SSE 流式接口。
- `oj-fe-c` 和 `oj-fe-b` 的 AI 面板支持逐步输出、停止生成、失败重试。
- 保留一期普通接口作为兼容路径。

### P3：RAG / 知识库增强

- 优先接入题库题解、算法知识点、平台说明文档。
- 使用 Redis Stack 向量库做检索增强，不使用普通 Redis KV 充当向量库。
- 管理端提供知识导入、检索验证和分片删除能力。
- AI 回复需引用检索到的知识点，不直接编造平台规则。

## 3. 接口草案

管理端通过网关访问：

```http
POST /system/ai/admin/question/optimize
POST /system/ai/admin/solution/generate
POST /system/ai/admin/tag/recommend
POST /system/ai/admin/case/generate
```

流式接口可后续增加：

```http
POST /friend/ai/question/explain/stream
POST /friend/ai/submission/analyze/stream
POST /system/ai/admin/solution/generate/stream
```

Redis Stack 知识库管理接口：

```http
POST /system/ai/admin/knowledge/import
POST /system/ai/admin/knowledge/search
POST /system/ai/admin/knowledge/delete
```

## 4. 后端设计要点

- 在 `oj-ai-service` 增加 Admin Controller，并校验 `X-User-Identity` 只允许管理员调用。
- 管理端 Prompt 可以允许生成参考代码，但必须标记为管理员草稿。
- 普通用户端仍禁止完整 AC 代码、隐藏用例猜测和考试场景调用。
- AI 日志继续只保存元数据、状态、错误摘要和 Token 用量，不保存完整用户代码或隐藏用例。
- 管理端测试用例生成结果不直接入库，必须经过管理员确认。

## 5. 前端设计要点

- `oj-fe-b` 在题目新增/编辑页增加 AI 操作区。
- AI 结果以抽屉或弹窗展示，支持复制、应用到表单、重新生成。
- “应用到表单”必须由管理员手动点击，不自动覆盖原内容。
- 流式输出后，AI 面板增加停止生成和重新生成按钮。

## 6. 开发里程碑

1. 完成 P0：Token 统计、配置清理、日志查询。
2. 完成管理端题目描述优化和标签推荐。
3. 完成管理端题解草稿生成。
4. 完成管理端测试用例辅助生成。
5. 增加 SSE 流式输出，先接用户端解释/分析，再接管理端。
6. 评估并接入 RAG 知识库。

## 7. 待确认问题

- 管理端 AI 是否先只接 `oj-fe-b` 题目编辑页？
- 管理端是否允许生成完整 Java 参考代码？
- 测试用例生成是否需要自动写入题目表，还是只提供草稿？
- 二期是否优先做流式输出，还是先做管理端提效？
- RAG 知识库第一批资料来源是题解、课程资料，还是题库内容？当前已提供手动导入入口，可先导入算法知识和平台说明验证链路。
- 标签推荐是否要进入题目数据模型？当前题目表没有标签/知识点字段，第一版只能展示草稿和应用推荐难度；若要真正落库，需要新增轻量字段或设计规范标签表。

## 8. 推荐下一步

当前 P0/P1/P2/P3 的核心链路已完成第一版实现。下一步建议优先补齐标签落库闭环、EmbeddingModel 配置方案、知识文档元数据表和 Redis Stack 批量重建流程。
