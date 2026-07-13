# Nacos/MySQL 恢复与本地配置备忘

本文记录 2026-07-13 这次服务器 MySQL 被清空后的恢复步骤，以及本地开发需要补回 Nacos 的配置。这里的密码和 token 只适合当前本地测试环境，上线或提交前必须替换、删除或改成环境变量。

## 1. 当前目标

- 服务器目录：`/opt/oj-middleware`
- MySQL 容器：`oj-mysql`
- Nacos 容器：`oj-nacos`
- 需要恢复的库：`bitoj`、`bitoj_nacos_local`、`xxl_job`
- 本地开发模式：服务器只跑 MySQL、Redis、Nacos 等中间件，后端服务在本地开发机启动。

## 2. 先检查容器和数据库

命令要一行一行执行，避免复制时粘连成 `oj-nacosoj-nacos` 这种错误。

```bash
cd /opt/oj-middleware
sudo docker ps

sudo docker exec -it oj-mysql mysql -uroot -p1396778Tyj@ -e "show databases;"
sudo docker exec -it oj-mysql mysql -uojtest -p1396778Tyj@ -e "show databases;"
sudo docker exec -it oj-mysql mysql -uojtest -p1396778Tyj@ -e "use bitoj_nacos_local; show tables;"

sudo docker logs --tail=120 oj-nacos
```

如果 `ojtest` 能看到 `bitoj`、`bitoj_nacos_local`、`xxl_job`，说明用户和授权已经恢复。

## 3. 数据库恢复命令

先备份当前被破坏的数据目录，避免误操作后完全无法追溯：

```bash
cd /opt/oj-middleware
sudo tar -czf mysql-compromised-$(date +%F-%H%M).tgz mysql/data
```

停止 Nacos，避免它在库表未恢复时反复重连：

```bash
sudo docker stop oj-nacos
```

重建数据库和开发用户：

```bash
sudo docker exec -i oj-mysql mysql -uroot -p1396778Tyj@ <<'SQL'
CREATE DATABASE IF NOT EXISTS bitoj DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE DATABASE IF NOT EXISTS bitoj_nacos_local DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE DATABASE IF NOT EXISTS xxl_job DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

CREATE USER IF NOT EXISTS 'ojtest'@'%' IDENTIFIED BY '1396778Tyj@';
GRANT ALL PRIVILEGES ON bitoj.* TO 'ojtest'@'%';
GRANT ALL PRIVILEGES ON bitoj_nacos_local.* TO 'ojtest'@'%';
GRANT ALL PRIVILEGES ON xxl_job.* TO 'ojtest'@'%';
FLUSH PRIVILEGES;
SQL
```

导入 Nacos 元数据表：

```bash
sudo docker exec -i oj-mysql mysql -uroot -p1396778Tyj@ bitoj_nacos_local < /opt/oj-middleware/nacos-mysql.sql
```

如果需要恢复 XXL-JOB 表：

```bash
sudo docker exec -i oj-mysql mysql -uroot -p1396778Tyj@ xxl_job < /opt/oj-middleware/xxl-job.sql
```

启动并查看 Nacos：

```bash
sudo docker start oj-nacos
sudo docker logs --tail=120 oj-nacos
```

## 4. Nacos 控制台

- 地址：`http://182.92.63.110:8848/nacos`
- 账号：`nacos`
- 密码：新库初始化后通常恢复为 `nacos`；当前本地 `bootstrap.yml` 写的是 `nacosbitoj_8`，两边必须保持一致。
- 命名空间：当前本地 `bootstrap.yml` 没写 namespace，默认走 public/default 命名空间。
- Group：`DEFAULT_GROUP`
- 配置格式：`YAML`

如果 Nacos 控制台一直转圈，优先检查资源。当前服务器内存只有约 1.6GiB，`oj-nacos` 使用 `512m` 上限时曾出现高 CPU、高内存并导致 8848 超时；已将 `/opt/oj-middleware/docker-compose.yml` 中 Nacos `mem_limit` 调整为 `768m`，JVM 仍保持 `JVM_XMX: 256m`。

当前服务器还额外启用了 1G swap 作为低内存缓冲：

```bash
sudo fallocate -l 1G /swapfile
sudo chmod 600 /swapfile
sudo mkswap /swapfile
sudo swapon /swapfile
grep -q '^/swapfile ' /etc/fstab || echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```

```bash
curl -m 8 -I http://127.0.0.1:8848/nacos/
curl -m 8 http://127.0.0.1:8848/nacos/v1/console/health/readiness
sudo docker logs --tail=120 oj-nacos
sudo docker stats --no-stream
```

完整中间件和 Nacos 配置可以参考：

- `docs/ubuntu-server-middleware-local-run.md`
- `docs/centos-server-middleware-local-run.md`

旧文档里记录过命名空间 ID `3ec50842-a66e-41b4-a39e-6321b7f9bd5d`，但当前代码的 `bootstrap.yml` 没有配置这个 namespace。以当前代码为准时，把配置放到默认命名空间即可。

## 5. `oj-gateway-local.yaml`

```yaml
server:
  port: 19090

spring:
  data:
    redis:
      host: 182.92.63.110
      port: 6379
      password: 123456
      database: 0

  cloud:
    nacos:
      discovery:
        ip: 127.0.0.1

    gateway:
      routes:
        - id: oj-ai-service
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
  secret: bite-oj-secret-key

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

## 6. `oj-system-local.yaml`

```yaml
server:
  port: 9201

spring:
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://182.92.63.110:3306/bitoj?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai
    username: ojtest
    password: 1396778Tyj@

  cloud:
    nacos:
      discovery:
        ip: 127.0.0.1

  data:
    redis:
      host: 182.92.63.110
      port: 6379
      password: 123456
      database: 0

  elasticsearch:
    uris: http://182.92.63.110:9200

jwt:
  secret: bite-oj-secret-key
```

## 7. `oj-friend-local.yaml`

```yaml
server:
  port: 9202

spring:
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://182.92.63.110:3306/bitoj?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai
    username: ojtest
    password: 1396778Tyj@

  cloud:
    nacos:
      discovery:
        ip: 127.0.0.1

  data:
    redis:
      host: 182.92.63.110
      port: 6379
      password: 123456
      database: 0

  elasticsearch:
    uris: http://182.92.63.110:9200

  rabbitmq:
    host: 182.92.63.110
    port: 5672
    username: admin
    password: admin

jwt:
  secret: bite-oj-secret-key

sms:
  is-send: false
  code-expiration: 5
  send-limit: 3
  aliyun:
    accessKeyId: ""
    accessKeySecret: ""
    endpoint: dysmsapi.aliyuncs.com
    templateCode: ""
    sing-name: ""

file:
  max-time: 20
  test: true
  oss:
    endpoint: ""
    region: ""
    accessKeyId: ""
    accessKeySecret: ""
    bucketName: ""
    pathPrefix: ojtest/
    downloadUrl: ""

oj:
  ai:
    internal-token: springai-local-token-2026
```

## 8. `oj-job-local.yaml`

`oj-job` 启动前需要服务器上的 `oj-xxl-job` 正常运行。当前服务器实际映射为 `0.0.0.0:8080->8080/tcp`，所以本地配置使用 `8080`；如果以后把 Docker Compose 改回 `8081:8080`，这里也要同步改成 `8081`。

```yaml
server:
  port: 9203

spring:
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://182.92.63.110:3306/bitoj?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai
    username: ojtest
    password: 1396778Tyj@

  cloud:
    nacos:
      discovery:
        ip: 127.0.0.1

  data:
    redis:
      host: 182.92.63.110
      port: 6379
      password: 123456
      database: 0

jwt:
  secret: bite-oj-secret-key

xxl:
  job:
    admin:
      addresses: http://182.92.63.110:8080/xxl-job-admin
    accessToken: default_token
    executor:
      appname: oj-job
      address:
      ip:
      port: 9999
      logpath: ./logs/xxl-job/jobhandler
      logretentiondays: 7
```

## 9. `oj-judge-local.yaml`

`oj-judge` 启动前需要 RabbitMQ 正常运行，并且本地 Docker Desktop 已启动。Mac/本地 IDEA 开发优先使用 Docker socket；只有你明确开放 Docker TCP 端口时，才使用 `tcp://localhost:2375`。

```yaml
server:
  port: 9204

spring:
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://182.92.63.110:3306/bitoj?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai
    username: ojtest
    password: 1396778Tyj@

  cloud:
    nacos:
      discovery:
        ip: 127.0.0.1

  rabbitmq:
    host: 182.92.63.110
    port: 5672
    username: admin
    password: admin

jwt:
  secret: bite-oj-secret-key

sandbox:
  docker:
    host: unix:///var/run/docker.sock
    image: eclipse-temurin:8-jdk
    volume: /usr/share/java
    pool:
      size: 1
    name-prefix: oj-sandbox-jdk

  limit:
    memory: 100000000
    memory-swap: 100000000
    cpu: 1
    time: 5
```

如果启动日志出现 `Connection refused: localhost/127.0.0.1:2375`，说明配置仍在连 Docker TCP 端口。把 Nacos 中 `sandbox.docker.host` 改成 `unix:///var/run/docker.sock` 后重启 `oj-judge`。

如果启动日志出现 `openjdk:8-jdk-alpine: not found`，说明旧的 OpenJDK Alpine 镜像拉不到。把 Nacos 中 `sandbox.docker.image` 改成 `eclipse-temurin:8-jdk` 后重启 `oj-judge`。

## 10. Spring AI 本地补充配置

`oj-ai-service` 本地端口是 `19110`，网关通过 `/friend/ai/**` 转发到它。AI 服务请求 `oj-friend` 内部接口时使用的 `internal-token` 必须和 `oj-friend-local.yaml` 中的 `oj.ai.internal-token` 一致。

当前 `oj-ai-service` 没接入 Nacos，配置来自：

```text
bite-oj/oj-ai-service/src/main/resources/application.yml
```

本地 AI 日志落库临时配置：

```bash
OJ_AI_LOG_JDBC_ENABLED=true
OJ_AI_LOG_DB_URL='jdbc:mysql://182.92.63.110:3306/bitoj?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai'
OJ_AI_LOG_DB_USERNAME=ojtest
OJ_AI_LOG_DB_PASSWORD=1396778Tyj@
```

DeepSeek API Key 不要写入文档或 Nacos，建议只放本地环境变量或本机临时配置。

## 11. 业务库 `bitoj` 的恢复

目前上面的命令只会创建空的 `bitoj` 库，不会恢复题目、用户、提交记录等业务数据。业务数据需要从另一台开发机或备份导出。

在有备份的机器上导出：

```bash
mysqldump -h 182.92.63.110 -uojtest -p1396778Tyj@ --databases bitoj > bitoj.sql
```

在服务器导入：

```bash
sudo docker exec -i oj-mysql mysql -uroot -p1396778Tyj@ < /opt/oj-middleware/bitoj.sql
```

导入后检查核心表：

```bash
sudo docker exec -it oj-mysql mysql -uojtest -p1396778Tyj@ -e "use bitoj; show tables;"
```

如果业务库没有备份，只能重建表结构和最小演示数据。使用新增脚本：

```text
bite-oj/deploy/dev/sql/bitoj-rebuild-minimal.sql
```

说明文档：

```text
docs/bitoj-business-db-rebuild.md
```

从本地复制到服务器并导入：

```bash
scp bite-oj/deploy/dev/sql/bitoj-rebuild-minimal.sql root@182.92.63.110:/opt/oj-middleware/

cd /opt/oj-middleware
sudo docker exec -i oj-mysql mysql -uroot -p1396778Tyj@ < /opt/oj-middleware/bitoj-rebuild-minimal.sql
```

无备份重建后，B 端管理员账号为 `admin / 123456`，C 端短信验证码在 `sms.is-send=false` 时为 `123456`。

## 12. 安全收口

这次事故很可能是 MySQL 暴露公网后被扫描。恢复后必须尽快做这些事：

- 云安全组不要把 `3306`、`6379`、`5672`、`9200` 开给 `0.0.0.0/0`。
- `8848`、`9848` 也尽量只允许自己的开发机 IP 访问。
- MySQL、Redis、RabbitMQ、Nacos 密码上线前全部更换。
- 删除或替换本文档和本地配置中的临时密码、token。
- 给 `/opt/oj-middleware/mysql/data` 做定期备份。
