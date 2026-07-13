# Spring AI 二期可选数据库变更 SQL

日期：2026-07-13

本文档只沉淀后续可执行 SQL，不会由当前代码自动执行。当前已实现的 AI 二期能力仍以“草稿展示、管理员手动应用”为主。

## 1. 题目标签闭环字段

当前 `tb_question` 没有标签和知识点字段，所以 AI 标签推荐只能展示草稿和应用推荐难度。若后续希望保存标签/知识点，可先采用轻量字段方案：

```sql
ALTER TABLE tb_question
  ADD COLUMN tags VARCHAR(512) NULL COMMENT '题目标签，JSON数组或逗号分隔文本' AFTER difficulty,
  ADD COLUMN knowledge_points VARCHAR(512) NULL COMMENT '知识点，JSON数组或逗号分隔文本' AFTER tags;
```

如果字段已经存在，MySQL 8.0.29+ 可使用：

```sql
ALTER TABLE tb_question
  ADD COLUMN IF NOT EXISTS tags VARCHAR(512) NULL COMMENT '题目标签，JSON数组或逗号分隔文本' AFTER difficulty,
  ADD COLUMN IF NOT EXISTS knowledge_points VARCHAR(512) NULL COMMENT '知识点，JSON数组或逗号分隔文本' AFTER tags;
```

## 2. 题解草稿保存字段

当前 AI 题解草稿只展示和复制，不保存。若后续希望保存管理员审核后的题解草稿，可增加：

```sql
ALTER TABLE tb_question
  ADD COLUMN solution_draft MEDIUMTEXT NULL COMMENT '管理员题解草稿' AFTER main_fuc;
```

MySQL 8.0.29+ 可使用：

```sql
ALTER TABLE tb_question
  ADD COLUMN IF NOT EXISTS solution_draft MEDIUMTEXT NULL COMMENT '管理员题解草稿' AFTER main_fuc;
```

## 3. Redis Stack 向量库说明

二期 RAG 指定使用 Redis Stack 向量库，不使用普通 Redis KV 充当向量库，也不引入 Milvus、PGVector 等独立向量数据库。Redis Stack 需要启用 RediSearch/Vector index 能力。

Redis Stack 向量索引本身不需要 MySQL 表结构变更；知识文档向量、metadata 和索引放在 Redis Stack 中。

建议后续部署或确认 Redis 服务时使用 Redis Stack 镜像，例如：

```text
redis/redis-stack-server
```

需要确认 Redis 中可用 RediSearch 命令：

```text
FT._LIST
```

如果命令不可用，说明当前 Redis 不是 Redis Stack 或未启用 RediSearch 模块，不能作为向量库使用。

本地 Docker 示例：

```bash
docker run -d --name oj-redis-stack \
  -p 6379:6379 \
  -e REDIS_ARGS="--requirepass <REDIS_PASSWORD>" \
  redis/redis-stack-server
```

`oj-ai-service` 使用 Spring AI Redis VectorStore，关键配置如下：

```yaml
spring:
  data:
    redis:
      host: <SERVER_IP>
      port: 6379
      password: <REDIS_PASSWORD>
      database: 0
      client-type: jedis
  ai:
    vectorstore:
      type: none
      redis:
        initialize-schema: false
        index-name: bitoj_ai_knowledge
        prefix: bitoj_ai_knowledge:

oj:
  ai:
    rag:
      enabled: false
      redis-stack:
        enabled: false
        index-name: bitoj_ai_knowledge
        top-k: 3
        similarity-threshold: 0.65
        chunk-size: 1200
        chunk-overlap: 120
```

正式启用 RAG 时，需要同时满足：

- Redis 服务是 Redis Stack，并且 `FT._LIST` 可用。
- `OJ_AI_RAG_ENABLED=true`。
- `OJ_AI_RAG_REDIS_STACK_ENABLED=true`。
- `OJ_AI_VECTORSTORE_TYPE=redis`。
- 配置可用的 Spring AI `EmbeddingModel` Bean；DeepSeek Chat starter 只提供对话模型，不提供 embedding 模型。
- 首次建索引时可临时设置 `OJ_AI_RAG_REDIS_INITIALIZE_SCHEMA=true`，索引创建后建议改回 `false`。

当前新增的知识库管理接口：

```http
POST /system/ai/admin/knowledge/import
POST /system/ai/admin/knowledge/search
POST /system/ai/admin/knowledge/delete
```

以上接口只写入或查询 Redis Stack 向量库，不修改 MySQL 业务表。

如果后续需要在 MySQL 中管理知识文档来源、发布状态和重建任务，可再新增知识文档元数据表：

```sql
CREATE TABLE IF NOT EXISTS ai_knowledge_doc (
  doc_id BIGINT PRIMARY KEY,
  title VARCHAR(128) NOT NULL COMMENT '文档标题',
  doc_type VARCHAR(64) NOT NULL COMMENT '文档类型，如 platform, algorithm, solution',
  source_ref VARCHAR(255) NULL COMMENT '来源引用，如题目ID、文件路径或URL',
  content MEDIUMTEXT NOT NULL COMMENT '原始文本',
  status VARCHAR(32) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/PUBLISHED/DISABLED',
  create_by BIGINT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_by BIGINT NULL,
  update_time DATETIME NULL,
  KEY idx_ai_knowledge_doc_type_status (doc_type, status),
  KEY idx_ai_knowledge_doc_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
```

当前开发阶段暂不需要执行本表。
