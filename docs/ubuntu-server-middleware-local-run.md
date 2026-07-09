# Ubuntu 服务器中间件部署 + 本地运行 OJ 项目教程

本文档适用于这个项目的当前运行方式：

- Ubuntu 服务器只运行中间件：MySQL、Redis、Nacos、RabbitMQ、Elasticsearch、可选 XXL-JOB。
- 本地运行后端 Spring Boot 服务和前端 Vue 项目。
- 不把 `oj-gateway`、`oj-system`、`oj-friend`、`oj-job`、`oj-judge` 打包部署到服务器。

项目关键点：

- 后端服务读取本地 `bootstrap.yml`，再从 Nacos 拉取配置。
- 当前 profile 是 `local`，所以 Nacos 里的 Data ID 必须是 `oj-xxx-local.yaml`。
- 前端 Vite 代理已经指向本地网关 `127.0.0.1:19090`，一般不用改前端。

## 1. 服务器端口

云服务器安全组和 Ubuntu 防火墙都要放行。建议安全组只允许你的本机公网 IP 访问这些端口。

| 端口  | 用途                               |
| ----- | ---------------------------------- |
| 8848  | Nacos 控制台/API                   |
| 9848  | Nacos 2.x 客户端通信端口，必须开放 |
| 3306  | MySQL                              |
| 6379  | Redis                              |
| 9200  | Elasticsearch                      |
| 5672  | RabbitMQ AMQP                      |
| 15672 | RabbitMQ 管理后台                  |
| 8080  | XXL-JOB，可选                      |

如果启用了 UFW：

```bash
sudo ufw allow 8848/tcp
sudo ufw allow 9848/tcp
sudo ufw allow 3306/tcp
sudo ufw allow 6379/tcp
sudo ufw allow 9200/tcp
sudo ufw allow 5672/tcp
sudo ufw allow 15672/tcp
sudo ufw allow 8080/tcp
sudo ufw reload
sudo ufw status
```

如果没有启用 UFW，也至少要在云服务器安全组里放行这些端口。

## 2. 安装 Docker 和 Docker Compose

更新软件源并安装依赖：

```bash
sudo apt-get update
sudo apt-get install -y ca-certificates curl
```

添加 Docker 官方 GPG key：

```bash
sudo install -m 0755 -d /etc/apt/keyrings
sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
sudo chmod a+r /etc/apt/keyrings/docker.asc
```

添加 Docker 官方源：

```bash
echo \
  "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu \
  $(. /etc/os-release && echo "${UBUNTU_CODENAME:-$VERSION_CODENAME}") stable" | \
  sudo tee /etc/apt/sources.list.d/docker.list > /dev/null
```

安装 Docker：

```bash
sudo apt-get update
sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo systemctl enable --now docker
docker version
docker compose version
```

## 3. 创建中间件目录

```bash
sudo mkdir -p /opt/oj-middleware
cd /opt/oj-middleware

sudo mkdir -p mysql/data redis/data es/data
sudo chmod -R 777 es/data
```

Elasticsearch 还需要调整内核参数：

```bash
echo "vm.max_map_count=262144" | sudo tee -a /etc/sysctl.conf
sudo sysctl -p
```

## 4. 编写 docker-compose.yml

在服务器 `/opt/oj-middleware/docker-compose.yml` 写入：

```yaml
services:
  mysql:
    image: mysql:5.7
    container_name: oj-mysql
    restart: unless-stopped
    environment:
      TZ: Asia/Shanghai
      MYSQL_ROOT_PASSWORD: 123456
    ports:
      - "3306:3306"
    volumes:
      - ./mysql/data:/var/lib/mysql
    command:
      --character-set-server=utf8mb4
      --collation-server=utf8mb4_general_ci

  redis:
    image: redis:7
    container_name: oj-redis
    restart: unless-stopped
    ports:
      - "6379:6379"
    volumes:
      - ./redis/data:/data
    command: redis-server --requirepass 123456 --appendonly yes

  nacos:
    image: nacos/nacos-server:v2.2.2
    container_name: oj-nacos
    restart: unless-stopped
    depends_on:
      - mysql
    environment:
      MODE: standalone
      JVM_XMS: 256m
      JVM_XMX: 256m
      SPRING_DATASOURCE_PLATFORM: mysql
      MYSQL_SERVICE_HOST: mysql
      MYSQL_SERVICE_PORT: 3306
      MYSQL_SERVICE_DB_NAME: bitoj_nacos_local
      MYSQL_SERVICE_USER: ojtest
      MYSQL_SERVICE_PASSWORD: 123456
      NACOS_AUTH_ENABLE: "true"
      NACOS_AUTH_TOKEN: "Tml0T2otTmFjb3MtU2VjcmV0LUtleS1Gb3ItRGV2LUVudmlyb25tZW50LTIwMjY="
      NACOS_AUTH_IDENTITY_KEY: "bitoj"
      NACOS_AUTH_IDENTITY_VALUE: "bitoj"
    ports:
      - "8848:8848"
      - "9848:9848"

  rabbitmq:
    image: rabbitmq:3.8.30-management
    container_name: oj-rabbitmq
    restart: unless-stopped
    environment:
      RABBITMQ_DEFAULT_USER: admin
      RABBITMQ_DEFAULT_PASS: admin
    ports:
      - "5672:5672"
      - "15672:15672"

  elasticsearch:
    image: elasticsearch:8.5.3
    container_name: oj-elasticsearch
    restart: unless-stopped
    environment:
      discovery.type: single-node
      ES_JAVA_OPTS: "-Xms512m -Xmx512m"
      xpack.security.enabled: "false"
    ports:
      - "9200:9200"
    volumes:
      - ./es/data:/usr/share/elasticsearch/data

  xxl-job:
    image: xuxueli/xxl-job-admin:2.4.0
    container_name: oj-xxl-job
    restart: unless-stopped
    depends_on:
      - mysql
    environment:
      SPRING_DATASOURCE_URL: jdbc:mysql://mysql:3306/xxl_job?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai
      SPRING_DATASOURCE_USERNAME: ojtest
      SPRING_DATASOURCE_PASSWORD: 123456
    ports:
      - "8080:8080"
```

## 5. 初始化 MySQL

先只启动 MySQL：

```bash
cd /opt/oj-middleware
sudo docker compose up -d mysql
```

进入 MySQL：

```bash
sudo docker exec -it oj-mysql mysql -uroot -p123456
```

执行：

```sql
CREATE DATABASE bitoj DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE DATABASE bitoj_nacos_local DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE DATABASE xxl_job DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

CREATE USER 'ojtest'@'%' IDENTIFIED BY '123456';
GRANT ALL PRIVILEGES ON bitoj.* TO 'ojtest'@'%';
GRANT ALL PRIVILEGES ON bitoj_nacos_local.* TO 'ojtest'@'%';
GRANT ALL PRIVILEGES ON xxl_job.* TO 'ojtest'@'%';
FLUSH PRIVILEGES;
```

退出 MySQL：

```sql
exit;
```

## 6. 导入 Nacos 和 XXL-JOB 表结构

导入 Nacos 表结构：

```bash
cd /opt/oj-middleware
sudo docker pull nacos/nacos-server:v2.2.2
sudo docker create --name nacos-tmp nacos/nacos-server:v2.2.2
sudo docker cp nacos-tmp:/home/nacos/conf/mysql-schema.sql ./nacos-mysql.sql
sudo docker rm nacos-tmp
sudo docker exec -i oj-mysql mysql -uroot -p123456 bitoj_nacos_local < nacos-mysql.sql
```

如果你要启动 `oj-job`，再导入 XXL-JOB 表结构：

```bash
cd /opt/oj-middleware
curl -L -o xxl-job.sql https://raw.githubusercontent.com/xuxueli/xxl-job/2.4.0/doc/db/tables_xxl_job.sql
sudo docker exec -i oj-mysql mysql -uroot -p123456 xxl_job < xxl-job.sql
```

业务库 `bitoj` 也需要导入你的业务表和初始数据。仓库里的 `bite-oj/deploy/dev/sql/init.sql` 更像建表草稿，不一定能直接完整初始化。推荐使用你开发阶段已经能跑通的数据库导出：

```bash
sudo docker exec -i oj-mysql mysql -uroot -p123456 bitoj < bitoj.sql
```

## 7. 启动全部中间件

```bash
cd /opt/oj-middleware
sudo docker compose up -d
sudo docker ps
```

Elasticsearch 需要 IK 分词插件，因为项目里的题目索引用了 `ik_max_word`：

```bash
sudo docker exec -it oj-elasticsearch elasticsearch-plugin install --batch https://github.com/medcl/elasticsearch-analysis-ik/releases/download/v8.5.3/elasticsearch-analysis-ik-8.5.3.zip
sudo docker restart oj-elasticsearch
```

验证中间件：

```bash
curl http://127.0.0.1:8848/nacos
curl http://127.0.0.1:9200
sudo docker exec -it oj-redis redis-cli -a 123456 ping
sudo docker exec -it oj-mysql mysql -uojtest -p123456 -e "show databases;"
```

RabbitMQ 后台：

```text
http://服务器IP:15672
账号：admin
密码：admin
```

XXL-JOB 后台：

```text
http://服务器IP:8080/xxl-job-admin
默认账号：admin
默认密码：123456
```

## 8. 配置 Nacos

浏览器访问：

```text
http://服务器IP:8848/nacos
```

初始账号密码通常是：

```text
nacos / nacos
```

推荐登录后把 `nacos` 用户密码改成项目里现有配置使用的：

```text
nacosbitoj_8
```

然后创建命名空间：

```text
命名空间名称：bitoj-local
```

记下命名空间 ID，下面用 `NACOS_NAMESPACE_ID` 表示。

在这个命名空间中新增以下配置，Group 使用默认的 `DEFAULT_GROUP`，配置格式选 `YAML`。

### oj-gateway-local.yaml

```yaml
server:
  port: 19090

spring:
  cloud:
    gateway:
      routes:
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

  data:
    redis:
      host: 服务器IP
      port: 6379
      password: 123456
      database: 0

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
```

### oj-system-local.yaml

```yaml
server:
  port: 9201

spring:
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://服务器IP:3306/bitoj?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai
    username: ojtest
    password: 123456

  data:
    redis:
      host: 服务器IP
      port: 6379
      password: 123456
      database: 0

  elasticsearch:
    uris: http://服务器IP:9200

jwt:
  secret: bite-oj-secret-key
```

### oj-friend-local.yaml

```yaml
server:
  port: 9202

spring:
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://服务器IP:3306/bitoj?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai
    username: ojtest
    password: 123456

  data:
    redis:
      host: 服务器IP
      port: 6379
      password: 123456
      database: 0

  elasticsearch:
    uris: http://服务器IP:9200

  rabbitmq:
    host: 服务器IP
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
```

### oj-job-local.yaml

```yaml
server:
  port: 9203

spring:
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://服务器IP:3306/bitoj?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai
    username: ojtest
    password: 123456

  data:
    redis:
      host: 服务器IP
      port: 6379
      password: 123456
      database: 0

jwt:
  secret: bite-oj-secret-key

xxl:
  job:
    admin:
      addresses: http://服务器IP:8080/xxl-job-admin
    accessToken: ""
    executor:
      appname: oj-job
```

### oj-judge-local.yaml

```yaml
server:
  port: 9204

spring:
  rabbitmq:
    host: 服务器IP
    port: 5672
    username: admin
    password: admin

jwt:
  secret: bite-oj-secret-key

sandbox:
  docker:
    host: tcp://localhost:2375
    image: openjdk:8-jdk-alpine
    volume: /usr/share/java
    pool:
      size: 4
    name-prefix: oj-sandbox-jdk
  limit:
    memory: 100000000
    memory-swap: 100000000
    cpu: 1
    time: 5
```

如果你第一期暂时不做代码判题，可以先不启动 `oj-judge` 和 `oj-job`。

## 9. 本地修改 bootstrap.yml

本地这 5 个文件都要指向服务器 Nacos：

```text
bite-oj/oj-gateway/src/main/resources/bootstrap.yml
bite-oj/oj-modules/oj-system/src/main/resources/bootstrap.yml
bite-oj/oj-modules/oj-friend/src/main/resources/bootstrap.yml
bite-oj/oj-modules/oj-job/src/main/resources/bootstrap.yml
bite-oj/oj-modules/oj-judge/src/main/resources/bootstrap.yml
```

每个文件里的 Nacos 配置都改成你的服务器地址和命名空间 ID：

```yaml
spring:
  cloud:
    nacos:
      discovery:
        namespace: NACOS_NAMESPACE_ID
        server-addr: http://服务器IP:8848
        username: nacos
        password: nacosbitoj_8
        ip: ${HOST_IP}
      config:
        namespace: NACOS_NAMESPACE_ID
        server-addr: http://服务器IP:8848
        file-extension: yaml
        username: nacos
        password: nacosbitoj_8
```

本地 IDEA 启动每个后端服务时，环境变量加：

```text
HOST_IP=127.0.0.1
```

原因：服务在本地运行，网关也在本地运行，所以注册到 Nacos 的服务 IP 应该是本机地址。

## 10. 本地启动项目

本地环境建议：

```text
JDK 17
Maven
Node.js LTS
IntelliJ IDEA
```

后端启动顺序：

```text
1. OjSystemApplication
2. OjFriendApplication
3. OjGatewayApplication
```

可选：

```text
OjJudgeApplication
OjJobApplication
```

前端 C 端：

```bash
cd oj-fe-c
npm install
npm run dev
```

前端 B 端：

```bash
cd oj-fe-b
npm install
npm run dev -- --port 5174
```

前端代理已经配置为：

```text
oj-fe-b: /dev-api -> http://127.0.0.1:19090/system
oj-fe-c: /dev-api -> http://127.0.0.1:19090/friend
```

## 11. 本地连通性检查

Windows PowerShell：

```powershell
Test-NetConnection 服务器IP -Port 8848
Test-NetConnection 服务器IP -Port 9848
Test-NetConnection 服务器IP -Port 3306
Test-NetConnection 服务器IP -Port 6379
Test-NetConnection 服务器IP -Port 9200
Test-NetConnection 服务器IP -Port 5672
```

浏览器检查：

```text
http://服务器IP:8848/nacos
http://服务器IP:15672
http://服务器IP:9200
```

## 12. 常见问题

Nacos 连不上：

- 云服务器安全组没有开放 `8848` 和 `9848`。
- 本地 `bootstrap.yml` 的 `server-addr` 还是占位符或 `localhost`。
- 命名空间 ID 写错。
- Nacos 密码和 `bootstrap.yml` 不一致。

MySQL 连不上：

- 安全组或防火墙没开 `3306`。
- Nacos 配置里的 MySQL 地址写成了 `localhost`。
- `ojtest` 用户没有授权 `%` 远程访问。

Redis 认证失败：

- Nacos 配置里的 Redis 密码不是 `123456`。
- Redis 容器启动命令没有 `--requirepass 123456`。

网关返回 503：

- `oj-system` 或 `oj-friend` 没启动。
- 服务没有注册到 Nacos。
- IDEA 没设置 `HOST_IP=127.0.0.1`。

Elasticsearch 报 analyzer 找不到：

- 没安装 IK 插件。
- 安装插件后没有重启 `oj-elasticsearch`。

## 13. 参考链接

- Docker Ubuntu 安装文档：https://docs.docker.com/engine/install/ubuntu/
- Nacos Docker 快速开始：https://nacos.io/en/docs/latest/quickstart/quick-start-docker/
- Elasticsearch Docker 文档：https://www.elastic.co/docs/deploy-manage/deploy/self-managed/install-elasticsearch-docker
- XXL-JOB 项目文档：https://www.xuxueli.com/xxl-job/
