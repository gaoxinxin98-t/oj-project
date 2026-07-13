# Nacos 本地开发配置备份

本文保存当前本地开发使用的 Nacos 配置。Nacos 控制台地址为 `http://182.92.63.110:8848/nacos`，账号为 `nacos`，密码为 `nacosbitoj_8`。所有配置使用 `DEFAULT_GROUP`，文件类型为 `yaml`。

这些密码和 token 只用于当前本地测试环境，上线前必须替换或改为环境变量。

## oj-gateway-local.yaml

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

## oj-system-local.yaml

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

## oj-friend-local.yaml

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

## oj-job-local.yaml

`oj-job` 注册 XXL-JOB 时必须使用服务器当前映射端口 `8080`，不是旧配置里的 `8081`。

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

## oj-judge-local.yaml

判题服务需要 RabbitMQ 和本机 Docker。当前代码已在创建容器时保持公共 JDK 镜像运行，所以不需要每台机器手动构建本地沙箱镜像。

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

## 关联说明

- `oj-ai-service` 当前不接入 Nacos，端口为 `19110`，由 `oj-gateway-local.yaml` 中的 `/friend/ai/**` 路由转发。
- `oj-friend-local.yaml` 的 `oj.ai.internal-token` 必须和 `oj-ai-service` 本地配置中的 `oj.ai.context.internal-token` 保持一致。
- 修改 Nacos 配置后，建议重启对应本地服务，避免仍在使用旧配置快照。
