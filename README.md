# 爱刷题 OJ（在线判题平台）

一个从 0 到 1 独立设计、开发并部署上线的在线编程判题平台，支持题目管理、在线编码、代码沙箱判题与 AI 智能辅助。

## 在线演示

- 用户端：http://82.157.81.129 （手机号任意填写，先点“获取验证码”，验证码统一为 123456）
- 管理端：http://82.157.81.129:10030 （账号 admin / 密码 123456）

## 功能特性

- **题目系统**：题目的增删改查、标签分类、难度分级
- **在线判题**：代码提交后经消息队列异步判题，代码沙箱隔离执行，保障安全性
- **AI 辅助**：基于 Spring AI + RAG 的智能问答与题目解析，结合向量检索给出针对性提示
- **用户系统**：注册登录、做题记录、提交统计
- **双前端**：用户端（oj-fe-c）与管理端（oj-fe-b）分离

## 技术栈

| 层 | 技术 |
| --- | --- |
| 后端 | Java、Spring Boot、Spring Cloud、Spring AI |
| 数据 | MySQL、Redis、ElasticSearch、向量数据库 |
| 消息 | RabbitMQ（异步判题） |
| 前端 | Vue 3 |
| 部署 | Docker、Nginx、Linux |

## 项目结构

```
oj-project
├── bite-oj      # 后端服务（判题、题目、用户、AI 模块）
├── oj-fe-c      # 用户端前端
├── oj-fe-b      # 管理端前端
├── config       # 配置文件
└── docs         # 项目文档
```

## 本地运行

1. 准备 MySQL、Redis、RabbitMQ 环境，导入数据库脚本
2. 修改 `config` 与各服务 `application.yml` 中的连接配置
3. 启动后端：`mvn spring-boot:run`
4. 启动前端：`npm install && npm run dev`

## 作者

田永君 — Java 开发工程师（AI 应用方向）
