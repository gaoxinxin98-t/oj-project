# bitoj 业务库无备份重建说明

本文用于处理 `bitoj` 业务库没有备份的情况。它只能重建表结构和最小演示数据，不能恢复历史用户、题目、竞赛、提交记录、站内信等业务数据。

## 1. 参考来源

重建脚本参考了以下文件：

- `bite-oj/deploy/dev/sql/init.sql`：早期表设计草稿，包含表名和基础字段。
- `bite-oj/oj-modules/*/src/main/java/**/domain/**/*.java`：当前 MyBatis-Plus 实体。
- `bite-oj/oj-modules/*/src/main/resources/mapper/**/*.xml`：当前查询依赖的字段和索引方向。
- `bite-oj/oj-ai-service/src/main/resources/db/ai_request_log.sql`：Spring AI 一期日志表。

旧 `init.sql` 混有课程笔记和说明文字，不能直接导入 MySQL。本次新增了可执行脚本：

```text
bite-oj/deploy/dev/sql/bitoj-rebuild-minimal.sql
```

## 2. 重建内容

脚本会创建这些表：

- `tb_sys_user`
- `tb_question`
- `tb_exam`
- `tb_exam_question`
- `tb_user`
- `tb_user_exam`
- `tb_user_submit`
- `tb_message_text`
- `tb_message`
- `tb_test`
- `ai_request_log`

脚本还会插入最小演示数据：

- 管理员账号：`admin`
- 管理员密码：`123456`
- 演示题目：`两数之和`

## 3. 导入到服务器

如果从本地开发机复制到服务器：

```bash
scp bite-oj/deploy/dev/sql/bitoj-rebuild-minimal.sql root@182.92.63.110:/opt/oj-middleware/
```

在服务器执行：

```bash
cd /opt/oj-middleware
sudo docker exec -i oj-mysql mysql -uroot -p1396778Tyj@ < /opt/oj-middleware/bitoj-rebuild-minimal.sql
```

如果你已经在服务器上手动创建了 `bitoj` 空库，也可以直接导入；脚本内部有 `CREATE DATABASE IF NOT EXISTS bitoj` 和 `USE bitoj`。

## 4. 导入后检查

```bash
sudo docker exec -it oj-mysql mysql -uojtest -p1396778Tyj@ -e "use bitoj; show tables;"

sudo docker exec -it oj-mysql mysql -uojtest -p1396778Tyj@ -e "use bitoj; select user_id,user_account,nick_name from tb_sys_user;"

sudo docker exec -it oj-mysql mysql -uojtest -p1396778Tyj@ -e "use bitoj; select question_id,title,difficulty from tb_question;"
```

应该能看到管理员和 `两数之和` 题目。

## 5. 启动后验证

后端最小启动顺序：

```text
1. OjSystemApplication
2. OjFriendApplication
3. OjGatewayApplication
4. oj-ai-service
```

B 端登录：

```text
账号：admin
密码：123456
```

C 端登录时，当前本地配置 `sms.is-send=false`，验证码默认是：

```text
123456
```

进入题目详情后，可以先测试 Spring AI 的题目讲解和提示。判题功能还需要 `oj-judge`、RabbitMQ、Docker 判题环境一起可用。

## 6. 重要限制

- 这不是数据恢复，只是结构重建。
- 原来的题目、考试、用户、提交记录如果没有备份，不能从代码中恢复。
- 如果另一台开发机还有完整数据，优先从那台机器 `mysqldump` 导出真实 `bitoj`，不要用最小重建脚本覆盖真实库。
- 导入前确认当前 `bitoj` 是空库；如果已有真实数据，不要执行重建脚本。
