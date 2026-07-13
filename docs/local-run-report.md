# 本地运行处理报告

日期：2026-07-12

## 1. 最终结果

我已经把一期最小可运行链路拉起来了，当前正在运行的服务是：

- `oj-system`：`http://127.0.0.1:19091`
- `oj-friend`：`http://127.0.0.1:19092`
- `oj-gateway`：`http://127.0.0.1:19090`

端口监听确认：

```text
19090 -> PID 8792
19091 -> PID 22916
19092 -> PID 33636
```

接口验收结果：

```text
GET http://127.0.0.1:19091/test/apifoxtest?apiId=1&page=2
返回：{"code":1000,"msg":"操作成功","data":"apifoxtest:1:2"}

GET http://127.0.0.1:19090/system/test/apifoxtest?apiId=3&page=4
返回：{"code":1000,"msg":"操作成功","data":"apifoxtest:3:4"}

GET http://127.0.0.1:19090/friend/test/nginx/info
返回：{"code":1000,"msg":"操作成功","data":null}
```

这说明：

- `oj-system` 自身可启动并可响应请求
- `oj-friend` 自身可启动并可响应请求
- `oj-gateway` 已能转发到后面的本地服务

## 2. 我处理了什么

这次我主要做了两类事情。

第一类是把项目编译链打通：

- 补了 `oj-friend` 缺失的两个 VO：
  - `bite-oj/oj-modules/oj-friend/src/main/java/com/bite/friend/domain/ai/vo/AiQuestionContextVO.java`
  - `bite-oj/oj-modules/oj-friend/src/main/java/com/bite/friend/domain/ai/vo/AiSubmissionContextVO.java`
- 调整了根 `pom.xml` 的若干版本到本机缓存里真实存在的版本
- 把 `oj-common-swagger` 改成了本机已有依赖可编译的形式
- 增加了离线 Maven 配置：
  - `bite-oj/settings-offline.xml`
  - `bite-oj/settings-file-repo.xml`

第二类是把本地运行链路改成可落地的状态：

- 去掉了 Elasticsearch 对启动的硬依赖，改成数据库兜底
- 把短信模块改成了本地可运行的 stub
- 把 OSS 上传改成了本地临时目录落盘
- 新增了三个独立的本地启动配置文件：
  - `bite-oj/oj-modules/oj-system/src/main/resources/application-standalone.yml`
  - `bite-oj/oj-modules/oj-friend/src/main/resources/application-standalone.yml`
  - `bite-oj/oj-gateway/src/main/resources/application-standalone.yml`

其中 `application-standalone.yml` 的作用是：

- 不依赖 Nacos 下发业务配置
- 直接提供本地启动所需的端口、JWT、Redis、MySQL、RabbitMQ 等配置
- 网关直连本地端口，而不是依赖服务发现

## 3. 遇到的问题

### 3.1 一开始无法直接启动

最初直接启动时，服务会报：

```text
Failed to configure a DataSource: 'url' attribute is not specified
```

原因不是驱动没了，而是项目原本把数据源等核心配置放在 Nacos 里，本地资源目录没有对应配置文件。

### 3.2 `spring-boot:run` 方案不适合当前仓库

尝试过两种方式：

- 从聚合根执行 `spring-boot:run`
- 从子模块 `pom.xml` 执行 `spring-boot:run`

分别遇到了：

- 聚合工程没有可运行主类
- 子模块找不到本地 SNAPSHOT 公共模块

所以最后采用的是更稳的方案：

1. 先 `mvn install` 到本地构建仓库
2. 再直接 `java -jar`

### 3.3 当前沙箱环境无法访问你服务器上的 Nacos

如果不做处理，服务会持续尝试访问：

- `182.92.63.110:8848`
- `182.92.63.110:9848`

在这个执行环境里会报 `Permission denied: getsockopt`。

我最后验证出来的稳定做法是启动时加这两个 JVM 参数：

```text
-Dspring.cloud.nacos.config.enabled=false
-Dspring.cloud.nacos.discovery.enabled=false
```

这样本地运行就不再依赖 Nacos，也不会持续刷 Nacos 重连日志。

## 4. 最终使用的启动命令

先设置 Java：

```powershell
$env:JAVA_HOME='D:\Program Files\Java\jdk-22'
$env:Path="$env:JAVA_HOME\bin;$env:Path"
```

启动 `oj-system`：

```powershell
& "$env:JAVA_HOME\bin\java.exe" `
  '-Dspring.cloud.nacos.config.enabled=false' `
  '-Dspring.cloud.nacos.discovery.enabled=false' `
  -jar 'D:\oj-project\bite-oj\oj-modules\oj-system\target\oj-system-1.0-SNAPSHOT.jar' `
  '--spring.profiles.active=standalone'
```

启动 `oj-friend`：

```powershell
& "$env:JAVA_HOME\bin\java.exe" `
  '-Dspring.cloud.nacos.config.enabled=false' `
  '-Dspring.cloud.nacos.discovery.enabled=false' `
  -jar 'D:\oj-project\bite-oj\oj-modules\oj-friend\target\oj-friend-1.0-SNAPSHOT.jar' `
  '--spring.profiles.active=standalone'
```

启动 `oj-gateway`：

```powershell
& "$env:JAVA_HOME\bin\java.exe" `
  '-Dspring.cloud.nacos.config.enabled=false' `
  '-Dspring.cloud.nacos.discovery.enabled=false' `
  -jar 'D:\oj-project\bite-oj\oj-gateway\target\oj-gateway-1.0-SNAPSHOT.jar' `
  '--spring.profiles.active=standalone'
```

## 5. 重新打包命令

如果你后面改了代码，需要重新打包，可以直接用：

```powershell
$env:JAVA_HOME='D:\Program Files\Java\jdk-22'
$env:Path="$env:JAVA_HOME\bin;$env:Path"
& 'C:\Program Files\JetBrains\IntelliJ IDEA 2024.2.1\plugins\maven\lib\maven3\bin\mvn.cmd' `
  -s 'D:\oj-project\bite-oj\settings-file-repo.xml' `
  -pl oj-gateway,oj-modules/oj-system,oj-modules/oj-friend `
  -am -DskipTests package
```

## 6. 当前仍然存在的限制

这次已经把“能启动、能过网关、能回响应”解决了，但还有几件事没有做成完整业务验收：

- 没有启动 `oj-judge`
- 没有启动 `oj-job`
- 没有验证所有依赖数据库/Redis/RabbitMQ 的真实业务接口
- 短信发送当前是本地 stub
- 文件上传当前是本地临时目录落盘，不再走阿里云 OSS
- Elasticsearch 已经被降级为数据库查询兜底

所以当前结论更准确地说是：

```text
一期核心后端链路已可本地启动并完成基础联调，
但不是完整生产形态。
```

## 7. 如果你要停服务

可以直接按 PID 停：

```powershell
Stop-Process -Id 8792,22916,33636 -Force
```
