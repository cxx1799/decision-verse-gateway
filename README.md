<div align="center">

# Decision Verse Manage

**面向社媒数据集成的 Java API 代理网关**

一个服务入口，连接 TikHub 与 JustOneAPI，集中处理上游路由、平台 API Key 换票与调用记录。

A self-hosted Java API gateway for TikHub and JustOneAPI, with provider routing, API key exchange, and request tracking.

![Java](https://img.shields.io/badge/Java-8-007396?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-2.7.18-6DB33F?logo=springboot&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-8-4479A1?logo=mysql&logoColor=white)
![MyBatis Plus](https://img.shields.io/badge/MyBatis_Plus-3.5.5-blue)

[核心能力](#核心能力) · [快速开始](#快速开始) · [请求示例](#请求示例) · [开发与测试](#开发与测试) · [参与项目](#参与项目)

</div>

## 为什么做这个项目

同时接入多个数据 API 时，业务代码经常需要分别处理服务地址、鉴权格式、路由规则和调用追踪。Decision Verse Manage 把这些逻辑集中到一个可自行部署的 Spring Boot 服务中，让调用方通过统一入口访问不同上游。

适用于社媒数据集成、营销研究工具、内容分析服务，以及需要为已有数据 API 增加平台 Key 和调用记录的 Java 项目。数据能力来自上游服务；本项目负责代理与集成，不内置采集引擎，也不提供免费数据额度。

## 核心能力

| 能力 | 当前实现 |
| --- | --- |
| 双上游代理 | 接入 TikHub、JustOneAPI；统一代理入口为 `/api/**` |
| 可配置路由 | 按 `X-Source` 请求头、路径 channel 映射、默认提供方依次选择上游 |
| 鉴权适配 | TikHub 使用 Bearer Token；JustOneAPI 使用 query `token` |
| 平台 Key 换票 | 对传入 Key 计算 SHA-256，查询 `api_keys`，校验撤销与过期状态，再替换为服务端上游 Token |
| 调用追踪 | 对识别到的平台 Key 异步记录调用状态、耗时、HTTP 状态码、路径和请求标识；`tikhub` channel 按代码规则跳过记录 |
| 响应处理 | 转发上游状态码和响应体，处理压缩响应与 JSON 字符编码 |
| 开发基础 | OpenAPI / Swagger UI、Actuator、MyBatis-Plus、日志切面与单元测试 |

```mermaid
flowchart LR
    A[业务应用 / 数据工具] --> B[统一入口 /api/**]
    B --> C[上游路由]
    C --> D[平台 Key 校验与换票]
    D --> E[TikHub]
    D --> F[JustOneAPI]
    D -. 已识别的平台 Key .-> G[(MySQL 调用记录)]
```

> 当前仓库提供后端代理与服务基础设施，没有前端管理界面，也没有完整的 Key 签发、计费或限流系统。

## 快速开始

### 1. 准备环境

- JDK 8 与 Maven 3.x。
- 可连接的 MySQL 实例。
- 根据所选上游准备有效的 API Token，或使用调用方自己的上游凭据。

```bash
git clone https://github.com/cxx1799/decision-verse-gateway.git
cd decision-verse-gateway
```

本仓库提供可自行部署的服务代码，欢迎提交 Issue、Pull Request 或 Star。

### 2. 在环境中配置数据库

仓库中的 `application.yml` 不包含数据源配置，运行时使用 Spring Boot 标准环境变量：

```bash
export SPRING_DATASOURCE_URL='jdbc:mysql://127.0.0.1:3306/decision_verse?useUnicode=true&characterEncoding=utf-8&serverTimezone=Asia/Shanghai'
export SPRING_DATASOURCE_USERNAME='your_database_user'
export SPRING_DATASOURCE_PASSWORD='your_database_password'
export SPRING_DATASOURCE_DRIVER_CLASS_NAME='com.mysql.cj.jdbc.Driver'
```

请先创建对应数据库。平台 Key 校验和调用记录依赖 `api_keys`、`api_key_calls` 表；当前仓库尚未提供建表 SQL 或数据库迁移脚本，需按 `entity/` 与 `mapper/` 中的定义准备表结构。仅创建空数据库不足以验证这些功能。

### 3. 配置上游并启动

```bash
# 仅配置实际使用的上游；值从你的上游服务账号获取。
export TIKHUB_API_TOKEN='your_tikhub_token'
export JUSTONEAPI_API_TOKEN='your_justoneapi_token'

mvn spring-boot:run
```

默认端口为 `8011`：

| 入口 | 地址 |
| --- | --- |
| 服务健康检查 | `http://localhost:8011/api/health` |
| Swagger UI | `http://localhost:8011/swagger-ui.html` |
| OpenAPI JSON | `http://localhost:8011/v3/api-docs` |
| Actuator 健康检查 | `http://localhost:8011/actuator/health` |

```bash
curl http://localhost:8011/api/health
```

健康检查可用于确认服务启动，不代表上游凭据、数据库表结构或全部代理接口已验证。

## 请求示例

### 指定 TikHub 上游

保留目标上游的请求路径、参数和请求体，将服务地址改为本服务地址：

```bash
curl 'http://localhost:8011/api/v1/tikhub/user/get_user_info' \
  -H 'X-Source: tikhub' \
  -H "Authorization: Bearer ${TIKHUB_API_TOKEN}"
```

### 指定 JustOneAPI 上游

JustOneAPI 使用 query `token`，并保留对应上游的实际接口路径：

```bash
# 将占位路径替换为你要调用的 JustOneAPI 接口。
curl --get 'http://localhost:8011/api/REPLACE_WITH_UPSTREAM_PATH' \
  -H 'X-Source: justoneapi' \
  --data-urlencode "token=${JUSTONEAPI_API_TOKEN}"
```

设置服务端 `JUSTONEAPI_API_TOKEN` 后，代理可在 query 缺少 `token` 时补充该值。具体路径、业务参数、权限与费用由对应上游决定。

### 使用平台 API Key

调用方可将已登记在 `api_keys` 中的平台 Key 放入 `Authorization: Bearer <platform-key>`；JustOneAPI 也支持通过 query `token` 提交平台 Key。服务会按路由选中的上游注入对应的服务端 Token。

| Key 状态 | 处理方式 |
| --- | --- |
| 数据库中未找到 | 继续走代理流程，由上游及代理的默认 Token 逻辑处理 |
| 已撤销或已过期 | 本地返回 `401` |
| 有效且配置了对应上游 Token | 完成换票，更新使用时间，并按规则记录调用 |
| 有效但缺少对应上游 Token | 本地返回 `500` |

**部署边界：**未登记的 Key 不会被本地统一拒绝。配置服务端默认 Token 时，应在外层增加访问控制与限流，再向外提供服务。

## 路由与环境变量

路由优先级：**有效的来源请求头 → channel 映射 → 默认提供方**。映射定义在 `application.yml` 的 `api-route.channel-routes`，不对不同供应商的业务响应做统一数据模型转换。

| 变量 | 默认值 | 用途 |
| --- | --- | --- |
| `SERVER_PORT` | `8011` | HTTP 端口 |
| `SPRING_PROFILES_ACTIVE` | `dev` | Spring profile |
| `SPRING_DATASOURCE_URL` | 无 | 运行时数据库连接地址 |
| `SPRING_DATASOURCE_USERNAME` | 无 | 运行时数据库账号 |
| `SPRING_DATASOURCE_PASSWORD` | 无 | 运行时数据库密码 |
| `TIKHUB_BASE_URL` | `https://api.tikhub.io` | TikHub 上游地址 |
| `TIKHUB_API_TOKEN` | 空 | TikHub 服务端 Token |
| `JUSTONEAPI_BASE_URL` | `https://api.justoneapi.com` | JustOneAPI 上游地址 |
| `JUSTONEAPI_API_TOKEN` | 空 | JustOneAPI 服务端 Token |
| `TIKHUB_CONNECT_TIMEOUT_MS` / `JUSTONEAPI_CONNECT_TIMEOUT_MS` | `15000` | 连接超时 |
| `TIKHUB_READ_TIMEOUT_MS` / `JUSTONEAPI_READ_TIMEOUT_MS` | `120000` | 读取超时 |
| `API_SOURCE_HEADER` | `X-Source` | 上游选择请求头 |
| `API_DEFAULT_PROVIDER` | `tikhub` | 默认上游 |
| `LOG_PATH` | `./logs` | 日志目录 |

配置真实密码与 Token 时请使用环境变量或密钥管理服务。请求参数可能进入日志或调用记录，部署前应按业务要求增加脱敏与数据保留策略。

## 开发与测试

```bash
# 运行单元测试；无需真实调用上游 API
mvn test

# 构建可执行 JAR
mvn clean package

# 在上述环境变量已配置的环境中运行
java -jar target/decision-verse-manage.jar
```

现有测试涉及 Key 哈希、鉴权切面、路由、代理响应处理、请求路径和调用记录中的响应标识提取。完整数据库与上游联调需单独准备环境。

```text
src/main/java/com/fugetech/decisionverse/
├── aspect/       # Key 换票与访问日志
├── config/       # 路由、HTTP 客户端、MyBatis、线程池
├── controller/   # 统一代理入口与健康检查
├── entity/       # API Key、调用记录实体
├── mapper/       # 数据库操作
├── route/        # 上游选择逻辑
├── service/      # 双上游代理、Key 查询、异步调用记录
├── util/         # 路径、哈希与响应工具
└── web/          # Authorization / query token 请求包装
```

`CodeGenerator` 为单独的开发工具，读取 `DB_URL`、`DB_USER`、`DB_PASSWORD`；这些变量与应用运行时的 `SPRING_DATASOURCE_*` 配置不同。

## 参与项目

欢迎通过 Issue 提交使用场景、可复现问题和集成建议，通过 Pull Request 改进代码与文档。涉及凭据的问题请勿在公开 Issue 中粘贴真实 Token、密码或完整请求日志。

适合参与的方向：数据库迁移脚本、最小部署示例、访问控制与限流、请求参数脱敏，以及更多代理集成测试。以上是待完善方向，不代表当前已经实现。

如果这个项目帮助你减少了多上游数据 API 的接入工作，欢迎点一个 **Star**，也欢迎分享你的接入场景。

## 项目状态与许可

项目仍在迭代，接入生产环境前请验证访问控制、数据表结构、日志处理和上游协议。仓库目前没有 `LICENSE` 文件；如需分发、修改后发布或商业使用，请先与维护者确认授权。
