 

# Ubuntu 服务器 MySQL + 低资源中间件 + 本地运行 OJ 项目

本文档适合你现在的目标：

- MySQL 放服务器，业务库 `bitoj` 也在服务器。
- 本地电脑运行后端 Spring Boot 服务和前端 Vue 项目。
- 2核2G Ubuntu 服务器只常驻必要中间件，避免 SSH 卡死。
- 为了完成项目，不追求完整生产部署，优先追求能稳定演示、能开发、能交付。

一句话结论：**MySQL 可以放服务器；真正应该省的是 Elasticsearch、XXL-JOB、RabbitMQ 的常驻资源。**

## 0. 推荐取舍

2核2G 服务器推荐这样分配：

```text
本地电脑常驻：
  Java 后端: oj-gateway / oj-system / oj-friend
  前端: oj-fe-b / oj-fe-c

服务器常驻：
  MySQL: bitoj 业务库 + Nacos 元数据
  Nacos: 配置中心和注册中心
  Redis: 缓存和登录态

服务器按需启动：
  RabbitMQ: 需要在线判题时再开
  Elasticsearch: 需要题目搜索/同步索引时再开
  XXL-JOB: 需要定时任务时再开
```

可以放到本地来减轻服务器的组件：

| 组件          | 建议                   | 原因                                 |
| ------------- | ---------------------- | ------------------------------------ |
| Elasticsearch | 最适合放本地或按需启动 | 最吃内存，2核2G 常驻很容易拖慢服务器 |
| XXL-JOB       | 可以不启动或放本地     | 第一期一般不是核心功能               |
| RabbitMQ      | 可以按需启动           | 只有判题链路需要它                   |
| Nacos         | 可以放服务器           | 体量还能接受，注意限制 JVM 内存      |
| MySQL         | 可以放服务器           | 比 ES 更适合常驻，但要限制内存       |
| Redis         | 可以放服务器           | 资源占用小                           |

如果你说的“全部放服务器”包括后端 5 个 Spring Boot 服务和前端，也不推荐。2核2G 同时跑 MySQL、Nacos、Redis、RabbitMQ、ES、XXL-JOB、5 个 Java 服务，基本会再次 SSH 卡死。为了完成项目，建议只把中间件放服务器，业务服务继续本地跑。

## 1. 服务器卡死时先救机器

如果 SSH 能连通但一直没有登录界面，或者 shell 打字很慢，优先从云服务器控制台用 VNC/Workbench 进入服务器。

先停最重的服务：

```bash
cd /opt/oj-middleware
sudo docker compose stop elasticsearch xxl-job
sudo docker update --restart=no oj-elasticsearch oj-xxl-job
```

如果暂时不需要判题，再停 RabbitMQ：

```bash
cd /opt/oj-middleware
sudo docker compose stop rabbitmq
sudo docker update --restart=no oj-rabbitmq
```

如果仍然卡，先停整个 Docker，让服务器恢复：

```bash
sudo systemctl stop docker
free -h
top
```

恢复后只启动最小组合：

```bash
sudo systemctl start docker
cd /opt/oj-middleware
sudo docker compose up -d mysql nacos redis
sudo docker ps
```

## 2. 增加 Swap，防止内存打满

2核2G 建议加 2G swap。swap 不能让服务变快，但能降低 OOM 和 SSH 卡死概率。

```bash
sudo fallocate -l 2G /swapfile
sudo chmod 600 /swapfile
sudo mkswap /swapfile
sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
free -h
```

如果 `fallocate` 失败，用这个替代：

```bash
sudo dd if=/dev/zero of=/swapfile bs=1M count=2048
sudo chmod 600 /swapfile
sudo mkswap /swapfile
sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
free -h
```

## 3. 服务器端口

云服务器安全组建议按需放行这些端口。不要把 MySQL、Redis、RabbitMQ 暴露给所有公网 IP。

默认需要：

| 端口 | 用途                                |
| ---- | ----------------------------------- |
| 3306 | MySQL，业务服务本地连接服务器数据库 |
| 8848 | Nacos 控制台/API                    |
| 9848 | Nacos 2.x 客户端通信端口            |
| 6379 | Redis                               |

按需开放：

| 端口  | 用途                                                     |
| ----- | -------------------------------------------------------- |
| 5672  | RabbitMQ AMQP，判题时需要                                |
| 15672 | RabbitMQ 管理后台                                        |
| 9200  | Elasticsearch，题目搜索时需要                            |
| 8080  | XXL-JOB 管理后台，映射到容器内 8080，避免占用已有的 8080 |

如果启用了 UFW，按端口放行核心服务：

```bash
sudo ufw allow 3306/tcp
sudo ufw allow 8848/tcp
sudo ufw allow 9848/tcp
sudo ufw allow 6379/tcp
sudo ufw reload
sudo ufw status
```

需要判题时再开 RabbitMQ：

```bash
sudo ufw allow 5672/tcp
sudo ufw allow 15672/tcp
sudo ufw reload
sudo ufw status
```

## 4. 安装 Docker 和 Docker Compose

```bash
sudo apt-get update
sudo apt-get install -y ca-certificates curl

sudo install -m 0755 -d /etc/apt/keyrings
sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
sudo chmod a+r /etc/apt/keyrings/docker.asc

echo \
  "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu \
  $(. /etc/os-release && echo "${UBUNTU_CODENAME:-$VERSION_CODENAME}") stable" | \
  sudo tee /etc/apt/sources.list.d/docker.list > /dev/null

sudo apt-get update
sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo systemctl enable --now docker
docker version
docker compose version
```

## 5. 低资源 docker-compose.yml

```bash
sudo mkdir -p /opt/oj-middleware
cd /opt/oj-middleware
sudo mkdir -p mysql/data redis/data es/data
sudo chmod -R 777 es/data
echo "vm.max_map_count=262144" | sudo tee -a /etc/sysctl.conf
sudo sysctl -p
```

`/opt/oj-middleware/docker-compose.yml`：

```yaml
services:
  mysql:
    image: mysql:5.7
    container_name: oj-mysql
    restart: unless-stopped
    mem_limit: 384m
    environment:
      TZ: Asia/Shanghai
      MYSQL_ROOT_PASSWORD: 1396778Tyj@
    ports:
      - "3306:3306"
    volumes:
      - ./mysql/data:/var/lib/mysql
    command:
      --character-set-server=utf8mb4
      --collation-server=utf8mb4_general_ci
      --performance_schema=OFF
      --innodb-buffer-pool-size=128M
      --max-connections=60
      --table-open-cache=200

  redis:
    image: redis:7
    container_name: oj-redis
    restart: unless-stopped
    mem_limit: 128m
    ports:
      - "6379:6379"
    volumes:
      - ./redis/data:/data
    command: redis-server --requirepass 123456 --maxmemory 96mb --maxmemory-policy allkeys-lru --appendonly no

  nacos:
    image: nacos/nacos-server:v2.2.2
    container_name: oj-nacos
    restart: unless-stopped
    mem_limit: 768m
    depends_on:
      - mysql
    environment:
      MODE: standalone
      JVM_XMS: 192m
      JVM_XMX: 256m
      JVM_XMN: 64m
      SPRING_DATASOURCE_PLATFORM: mysql
      MYSQL_SERVICE_HOST: mysql
      MYSQL_SERVICE_PORT: 3306
      MYSQL_SERVICE_DB_NAME: bitoj_nacos_local
      MYSQL_SERVICE_USER: ojtest
      MYSQL_SERVICE_PASSWORD: 1396778Tyj@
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
    restart: "no"
    mem_limit: 256m
    environment:
      RABBITMQ_DEFAULT_USER: admin
      RABBITMQ_DEFAULT_PASS: admin
      RABBITMQ_VM_MEMORY_HIGH_WATERMARK: 0.20
    ports:
      - "5672:5672"
      - "15672:15672"

  elasticsearch:
    image: elasticsearch:8.5.3
    container_name: oj-elasticsearch
    restart: "no"
    mem_limit: 512m
    environment:
      discovery.type: single-node
      ES_JAVA_OPTS: "-Xms256m -Xmx256m"
      xpack.security.enabled: "false"
    ports:
      - "9200:9200"
    volumes:
      - ./es/data:/usr/share/elasticsearch/data

  xxl-job:
    image: xuxueli/xxl-job-admin:2.4.0
    container_name: oj-xxl-job
    restart: "no"
    mem_limit: 320m
    depends_on:
      - mysql
    environment:
      SPRING_DATASOURCE_URL: jdbc:mysql://mysql:3306/xxl_job?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai
      SPRING_DATASOURCE_USERNAME: ojtest
      SPRING_DATASOURCE_PASSWORD: 1396778Tyj@
    ports:
      - "8080:8080"
```

关键点：

- `mysql`、`redis`、`nacos` 才是常驻。
- `rabbitmq`、`elasticsearch`、`xxl-job` 的 `restart` 是 `"no"`，服务器重启后不会自动把它们拉起来。
- 不要直接执行 `sudo docker compose up -d`，否则会全量启动。

## 6. 初始化 MySQL

先启动 MySQL：

```bash
cd /opt/oj-middleware
sudo docker compose up -d mysql
sudo docker exec -it oj-mysql mysql -uroot -p1396778Tyj@
```

执行：

```sql
CREATE DATABASE bitoj DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE DATABASE bitoj_nacos_local DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE DATABASE xxl_job DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

CREATE USER 'ojtest'@'%' IDENTIFIED BY '1396778Tyj@';
GRANT ALL PRIVILEGES ON bitoj.* TO 'ojtest'@'%';
GRANT ALL PRIVILEGES ON bitoj_nacos_local.* TO 'ojtest'@'%';
GRANT ALL PRIVILEGES ON xxl_job.* TO 'ojtest'@'%';
FLUSH PRIVILEGES;
```

退出：

```sql
exit;
```

导入 Nacos 表结构：

```bash
cd /opt/oj-middleware
sudo docker pull nacos/nacos-server:v2.2.2
sudo docker create --name nacos-tmp nacos/nacos-server:v2.2.2
sudo docker cp nacos-tmp:/home/nacos/conf/mysql-schema.sql ./nacos-mysql.sql
sudo docker rm nacos-tmp
sudo docker exec -i oj-mysql mysql -uroot -p1396778Tyj@ bitoj_nacos_local < nacos-mysql.sql
```

如果要启动 XXL-JOB，再导入 XXL-JOB 表结构：

```bash
cd /opt/oj-middleware
curl -L -o xxl-job.sql https://raw.githubusercontent.com/xuxueli/xxl-job/2.4.0/doc/db/tables_xxl_job.sql
sudo docker exec -i oj-mysql mysql -uroot -p1396778Tyj@ xxl_job < xxl-job.sql
```

业务库 `bitoj` 需要导入你的业务表和初始数据。建议用你开发阶段已经能跑通的数据库导出文件：

```bash
sudo docker exec -i oj-mysql mysql -uroot -p1396778Tyj@ bitoj < bitoj.sql
```

也可以从本地 Windows 导入：

```powershell
mysql -h 服务器IP -P 3306 -uojtest -p bitoj < D:\path\to\bitoj.sql
```

## 7. 启动顺序

最小启动：

```bash
cd /opt/oj-middleware
sudo docker compose up -d mysql nacos redis
sudo docker ps
```

需要判题时启动 RabbitMQ：

```bash
cd /opt/oj-middleware
sudo docker compose up -d rabbitmq
```

需要题目搜索时启动 Elasticsearch：

```bash
cd /opt/oj-middleware
sudo docker compose up -d elasticsearch
sudo docker exec -it oj-elasticsearch elasticsearch-plugin install --batch https://github.com/medcl/elasticsearch-analysis-ik/releases/download/v8.5.3/elasticsearch-analysis-ik-8.5.3.zip
sudo docker restart oj-elasticsearch
```

需要定时任务时启动 XXL-JOB：

```bash
cd /opt/oj-middleware
sudo docker compose up -d xxl-job
```

验证核心服务：

```bash
curl http://127.0.0.1:8848/nacos
sudo docker exec -it oj-redis redis-cli -a 123456 ping
sudo docker exec -it oj-mysql mysql -uojtest -p1396778Tyj@ -e "show databases;"
```

查看资源：

```bash
free -h
sudo docker stats --no-stream
```

如果 Nacos 控制台一直转圈，先看 `oj-nacos` 是否接近内存上限：

```bash
curl -m 8 -I http://127.0.0.1:8848/nacos/
curl -m 8 http://127.0.0.1:8848/nacos/v1/console/health/readiness
sudo docker logs --tail=120 oj-nacos
sudo docker stats --no-stream
```

在 1.6GiB 内存服务器上，`512m` 容易让 Nacos 卡在高 CPU 和高内存状态；当前建议给 Nacos `768m`，JVM 仍保持 `JVM_XMX: 256m`。

## 8. Nacos 配置

浏览器访问：

```text
http://服务器IP:8848/nacos
```

当前项目本地代码使用的 Nacos 信息：

```text
服务器 IP: 182.92.63.110
Nacos 控制台: http://182.92.63.110:8848/nacos
命名空间: public/default（当前 bootstrap.yml 未配置 namespace）
Group: DEFAULT_GROUP
配置格式: YAML
Nacos 账号/密码: nacos / nacosbitoj_8
```

如果控制台仍然是默认密码，可能是 `nacos / nacos`。但本地 `bootstrap.yml` 现在写的是 `nacosbitoj_8`，Nacos 用户密码和代码里必须一致。

进入 Nacos 后，在对应命名空间下新增或修改下面这些 Data ID。第一期先启动 `oj-system`、`oj-friend`、`oj-gateway`，所以前三个必须放；`oj-job` 和 `oj-judge` 可以先放好，后面按需启动。

### oj-gateway-local.yaml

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
        - id: oj-judge
          uri: lb://oj-judge
          predicates:
            - Path=/judge/**
          filters:
            - StripPrefix=1

jwt:
  secret: bitoj-local-jwt-secret-2026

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

### oj-system-local.yaml

```yaml
server:
  port: 9201

spring:
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://182.92.63.110:3306/bitoj?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai
    username: ojtest
    password: 1396778Tyj@
  data:
    redis:
      host: 182.92.63.110
      port: 6379
      password: 123456
      database: 0
  elasticsearch:
    uris: http://182.92.63.110:9200

jwt:
  secret: bitoj-local-jwt-secret-2026
```

### oj-friend-local.yaml

```yaml
server:
  port: 9202

spring:
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://182.92.63.110:3306/bitoj?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai
    username: ojtest
    password: 1396778Tyj@
  data:
    redis:
      host: 182.92.63.110
      port: 6379
      password: 123456
      database: 0
  rabbitmq:
    host: 182.92.63.110
    port: 5672
    username: admin
    password: admin
  elasticsearch:
    uris: http://182.92.63.110:9200

jwt:
  secret: bitoj-local-jwt-secret-2026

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
  max-time: 10
  test: true
  oss:
    endpoint: https://oss-cn-beijing.aliyuncs.com
    region: cn-beijing
    accessKeyId: dummy
    accessKeySecret: dummy
    bucketName: dummy
    pathPrefix: ojtest/
    downloadUrl: http://127.0.0.1/
```

### oj-job-local.yaml

`oj-job` 第一期可以先不启动。要启动时，先启动服务器上的 XXL-JOB；本文档把 XXL-JOB 映射到了 `8080`。

```yaml
server:
  port: 9203

spring:
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://182.92.63.110:3306/bitoj?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai
    username: ojtest
    password: 1396778Tyj@
  data:
    redis:
      host: 182.92.63.110
      port: 6379
      password: 123456
      database: 0

jwt:
  secret: bitoj-local-jwt-secret-2026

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

### oj-judge-local.yaml

`oj-judge` 需要 RabbitMQ 和本地/远程 Docker 判题环境，第一期可以先不启动。

```yaml
server:
  port: 9204

spring:
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://182.92.63.110:3306/bitoj?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai
    username: ojtest
    password: 1396778Tyj@
  rabbitmq:
    host: 182.92.63.110
    port: 5672
    username: admin
    password: admin

jwt:
  secret: bitoj-local-jwt-secret-2026

sandbox:
  docker:
    host: tcp://localhost:2375
    image: openjdk:8-jdk-alpine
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

## 9. 本地 bootstrap.yml

本地这 5 个文件仍然指向服务器 Nacos：

```text
bite-oj/oj-gateway/src/main/resources/bootstrap.yml
bite-oj/oj-modules/oj-system/src/main/resources/bootstrap.yml
bite-oj/oj-modules/oj-friend/src/main/resources/bootstrap.yml
bite-oj/oj-modules/oj-job/src/main/resources/bootstrap.yml
bite-oj/oj-modules/oj-judge/src/main/resources/bootstrap.yml
```

格式：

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

IDEA 启动每个后端服务时加环境变量：

```text
HOST_IP=127.0.0.1
```

## 10. 本地启动顺序

第一期最小后端：

```text
1. OjSystemApplication
2. OjFriendApplication
3. OjGatewayApplication
```

需要判题时再启动：

```text
OjJudgeApplication
```

需要定时任务时再启动：

```text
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

前端代理：

```text
oj-fe-b: /dev-api -> http://127.0.0.1:19090/system
oj-fe-c: /dev-api -> http://127.0.0.1:19090/friend
```

## 11. 常用停止命令

停止可选重服务：

```bash
cd /opt/oj-middleware
sudo docker compose stop elasticsearch xxl-job rabbitmq
```

禁止它们重启后自启动：

```bash
sudo docker update --restart=no oj-elasticsearch oj-xxl-job oj-rabbitmq
```

只保留核心服务：

```bash
cd /opt/oj-middleware
sudo docker compose up -d mysql nacos redis
sudo docker ps
```

## 12. 本地连通性检查

Windows PowerShell：

```powershell
Test-NetConnection 服务器IP -Port 3306
Test-NetConnection 服务器IP -Port 8848
Test-NetConnection 服务器IP -Port 9848
Test-NetConnection 服务器IP -Port 6379
```

本地连接服务器 MySQL：

```powershell
mysql -h 服务器IP -P 3306 -uojtest -p -e "show databases;"
```

如果启动了 RabbitMQ：

```powershell
Test-NetConnection 服务器IP -Port 5672
Test-NetConnection 服务器IP -Port 15672
```

如果启动了 Elasticsearch：

```powershell
Test-NetConnection 服务器IP -Port 9200
```

## 13. 常见问题

服务器又卡了：

- 先停 `oj-elasticsearch` 和 `oj-xxl-job`。
- 暂时不用判题就停 `oj-rabbitmq`。
- 不要直接执行 `sudo docker compose up -d` 全量启动。
- 用 `sudo docker stats --no-stream` 看哪个容器吃内存。

本地服务连不上 MySQL：

- 云安全组没有按你的多台开发机需要放行 `3306`。
- Ubuntu UFW 没有放行 `3306`。
- Nacos datasource 仍然写着旧地址。
- `ojtest` 用户没有授权 `%`。

网关返回 503：

- `oj-system` 或 `oj-friend` 没启动。
- IDEA 没配置 `HOST_IP=127.0.0.1`。
- 服务没有注册到 Nacos。

Elasticsearch 启动后服务器很慢：

- 这是正常风险，2核2G 不适合常驻 ES。
- 用完就执行 `sudo docker compose stop elasticsearch`。
