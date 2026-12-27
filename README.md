# 我的微服務基礎設施 SDK 與 DevOps 製品中心（blcpgt-infra-sdk）

![Java](https://img.shields.io/badge/Java-21-ED8B00)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.2.0-4c1)
![SDK Modules](https://img.shields.io/badge/SDK%20Modules-BOM%20%2B%20Core%20%2B%207%20Starters-007EC6)
![Cache & Storage](https://img.shields.io/badge/Cache%20%26%20Storage-Redisson%20%2F%20S3%20%2F%20RustFS-D9534F)
![Architecture](https://img.shields.io/badge/Architecture-DDD%20%2F%20Hexagonal%20%2F%20CQRS-8A2BE2)

![Messaging](https://img.shields.io/badge/Messaging-Kafka%20%2F%20RabbitMQ%20AMQP%200.9.1%20%26%201.0-007EC6)
![DevOps](https://img.shields.io/badge/DevOps-GitLab%20CI%20%2F%20SonarQube%20%2F%20Nexus%203-007EC6)
![API Docs](https://img.shields.io/badge/API%20Docs-SpringDoc%20OpenAPI%203-007EC6)
![Quality Gate](https://img.shields.io/badge/SonarQube-Quality%20Gate%20Passed-4c1)
![Tests](https://img.shields.io/badge/Tests-176%20%2F%20176%20Passing-4c1)

本專案為微服務架構打造端到端的 **DevOps 自動化交付、私有製品治理中心與個人基礎設施 SDK (`blcpgt-infra-sdk`)**，採用 **Spring Boot 4.2.0 + Java 21** 建構，核心聚焦於：
1. **Nexus 3 私有製品庫治理**：建立標準三層製品庫（`maven-releases` 正式庫、`maven-snapshots` 快照庫、`maven-public` 統一聚合群組），提供 `blcpgt-infra-bom` 版本鎖定與下游微服務防腐引入機制。
2. **GitLab CI/CD 全自動化門禁流水線**：容器化 GitLab Runner（Maven 3.9 + JDK 21）實現推送即觸發「單元測試 → JaCoCo 覆蓋率 → SonarQube 品質門禁 → Nexus 製品自動分發」。
3. **垂直切片個人 SDK (`blcpgt-infra-sdk`)**：採「**精簡六角形範本 (`iface / application / infra / config`) + 獨立切片按需引入**」，各 Starter 除純 Java `blcpgt-infra-core` 外**零跨 Starter 耦合**，需要什麼能力就只引哪個切片。

---

## 快速文件索引 (Quick Documentation Hub)

| 分類 | 入口文件 | 內容重點 |
| :--- | :--- | :--- |
| **全站文件總目錄** | [doc/README.md](./doc/README.md) | 全站架構、DevOps 維運、子模組設計與使用手冊完整清單 |
| **SDK 架構演進與規範** | [16-個人SDK架構演進設計手冊.md](./doc/02-後續開發設計/16-個人SDK架構演進設計_從Port-Adapter轉型標準Interface-Impl實踐手冊.md) ｜ [13-各子模組工程規範與依賴清單詳解.md](./doc/02-後續開發設計/13-各子模組工程規範與依賴清單詳解.md) | 精簡六角形範本分層紅線、9 大子模組 POM 依賴與導出契約 |
| **下游微服務接入指南** | [15-下游微服務引入Nexus私庫依賴與配置實踐手冊.md](./doc/02-後續開發設計/15-下游微服務引入Nexus私庫依賴與配置實踐手冊.md) | `~/.m2/settings.xml`、`blcpgt-infra-bom` 宣告與防 401 認證指引 |
| **CI/CD 發布與查驗** | [07-POM與GitLab-CI整合配置規範手冊.md](./doc/02-後續開發設計/07-POM與GitLab-CI整合配置規範手冊.md) ｜ [14-推送GitLab至Nexus查驗與排查指引.md](./doc/01-基礎設施架構/14-代碼推送GitLab至Nexus製品庫查驗與排查指引手冊.md) | 3 階段流水線、SonarQube 門禁、Tag 正式版發布與私庫查驗 |
| **驗證微服務 (`demo-service`)** | [demo-service/README.md](./demo-service/README.md) | DDD + CQRS 實戰服務、Swagger UI 與 H2 Console 整合 |
| **API 測試情境手冊 (分模組)** | [01-Demo綜合](./demo-service/doc/01-Demo綜合業務API測試情境手冊.md) ｜ [02-RabbitMQ](./demo-service/doc/02-RabbitMQ子模組API測試情境手冊.md) ｜ [03-Redis (含10k搶10)](./demo-service/doc/03-Redis子模組API測試情境手冊.md) ｜ [04-S3Blob](./demo-service/doc/04-S3Blob子模組API測試情境手冊.md) | 各 Profile 全部 REST API 的 Request Data、預期結果與 H2 / Redis / S3 檢核方式 |
| **技術儲備清單 (Backlog)** | [doc/BACKLOG.md](./doc/BACKLOG.md) | 後續規劃之 `amqp`、`excel`、`pdf` 等獨立切片藍圖（`redis` / `s3blob` 已落地） |

---

## 一、專案全景與核心特性

- **9 大獨立子模組 (`blcpgt-infra-sdk`)**：`bom`、`core`、`starter-id`、`starter-jpa`、`starter-kafka`、`starter-rabbitmq`、`starter-redis`、`starter-s3blob`、`starter-web` 按需引入，嚴格零跨 Starter 耦合。
- **100% 純 Java 核心基座 (`blcpgt-infra-core`)**：僅依賴 `slf4j-api`（零 Spring / JPA / Servlet / Lombok），統一承載 `ApiResponse`、`PageDataGottenResult`、`BaseEvent`、`TraceConstants`、`BaseException`、`CommonErrorCode`。
- **雙重事件驅動架構 (Dual EDA)**：
  - **Kafka**：`KafkaMessagePublisher` + `BaseEventHandler<E>`（Jackson 3 純 JSON、`@KafkaListener` SpEL 自動掛載、MDC 透傳與冪等預留）。
  - **RabbitMQ**：支援 **AMQP 0.9.1 / AMQP 1.0 雙協議切換**、`RabbitDelayPublisher` / `RabbitMessagePublisher`、`BaseEventListener<E>` 零樣板消費、`DelayQueueTopology` 與毒丸防護。
- **Redis 分散式鎖與高併發防護 (`blcpgt-infra-starter-redis`)**：Redisson 4.3.1 原生引擎（`DistributedLockOperator` Watchdog 自動續期 + 公平鎖、`RateLimiter` 令牌桶、`CacheOperator` `StringCodec` + Jackson 3 純 JSON 防雪崩／防穿透／單飛防擊穿、`IdempotencyStore` 原子防重）。
- **S3 協議中立物件儲存 (`blcpgt-infra-starter-s3blob`)**：AWS SDK v2（`2.61.4` + `apache5-client`）無痛對接 AWS S3 / MinIO / RustFS / Ceph RGW / Cloudflare R2 / 阿里雲 OSS，內建大檔自動 Multipart Upload、防 `../` 路徑穿越與內外網分離預簽名 URL。
- **雙重發號與 Web 橫切能力**：64-bit 雪花主鍵 + DB 悲觀鎖日重置連號（`starter-id`）；Servlet `TraceIdFilter` 全鏈路追蹤 + `GlobalExceptionHandler` 統一封裝（`starter-web`）。

---

## 二、系統架構全景 (Architecture Blueprint)

```mermaid
flowchart TD
    subgraph DevOps ["DevOps & 中間件體系 Docker Compose"]
        GitLab["GitLab :8888<br/>(源碼倉庫與 CI/CD)"]
        Runner["GitLab Runner<br/>(Maven 3.9 + JDK 21 執行器)"]
        Sonar["SonarQube :9000<br/>(品質門禁與靜態分析)"]
        Nexus["Nexus 3 :8081<br/>(Maven 私服製品庫)"]
        Kafka["Kafka KRaft :9092"]
        Rabbit["RabbitMQ :5672"]
        Redis["Redis :6379"]
    end

    subgraph InfraSDK ["blcpgt-infra-sdk 個人微服務基礎設施 SDK 已發布至 Nexus"]
        InfraBOM["blcpgt-infra-bom<br/>(版本治理中心)"]
        InfraCore["blcpgt-infra-core<br/>(100% 純 Java 共用核心)"]
        StarterJPA["blcpgt-infra-starter-jpa<br/>(BaseEntity / 原生 AuditorAware)"]
        StarterKafka["blcpgt-infra-starter-kafka<br/>(KafkaMessagePublisher / BaseEventHandler)"]
        StarterRabbit["blcpgt-infra-starter-rabbitmq<br/>(雙協議 AMQP 0.9.1 & 1.0 / BaseEventListener)"]
        StarterID["blcpgt-infra-starter-id<br/>(Snowflake + DB 悲觀鎖流水號)"]
        StarterWeb["blcpgt-infra-starter-web<br/>(TraceIdFilter / GlobalExceptionHandler)"]
        StarterRedis["blcpgt-infra-starter-redis<br/>(DistributedLockOperator / Cache / Idempotency / RateLimiter)"]
    end

    GitLab --> Runner --> Sonar & Nexus
    InfraBOM -.-> InfraCore & StarterJPA & StarterKafka & StarterRabbit & StarterID & StarterWeb & StarterRedis
```

---

## 三、模組與子模組手冊全景索引 (Module & Docs Inventory)

### 1. 個人基礎設施 SDK ([blcpgt-infra-sdk/](./blcpgt-infra-sdk/))

| 模組名稱 (GAV: `com.blcpgt.sdk:*:1.0.0-SNAPSHOT`) | 內部依賴邊界 | 核心導出介面 (Port) / 元件 | 設計與使用手冊 |
| :--- | :--- | :--- | :--- |
| **[blcpgt-infra-bom](./blcpgt-infra-sdk/blcpgt-infra-bom/pom.xml)** | 零依賴 (`pom`) | 全系列子模組版本鎖定清單 | [13-模組規範詳解](./doc/02-後續開發設計/13-各子模組工程規範與依賴清單詳解.md) |
| **[blcpgt-infra-core](./blcpgt-infra-sdk/blcpgt-infra-core/)** | 僅 `slf4j-api` (100% Pure Java) | `ApiResponse`、`PageDataGottenResult`、`BaseEvent`、`TraceConstants`、`BaseException`、`CommonErrorCode` | [13-模組規範詳解](./doc/02-後續開發設計/13-各子模組工程規範與依賴清單詳解.md) |
| **[blcpgt-infra-starter-id](./blcpgt-infra-sdk/blcpgt-infra-starter-id/)** | 零 `core` 依賴 (JPA 可選) | `IdGenerator`、`SequenceGenerator`、`@EnableInfraSequence` | [設計手冊](./doc/03-子模組設計/id/blcpgt-infra-starter-id-子模組介紹與設計手冊.md) ｜ [使用手冊](./doc/03-子模組設計/id/blcpgt-infra-starter-id-配置與使用手冊.md) ｜ [雙發號深度解析](./doc/03-子模組設計/id/blcpgt-infra-starter-id-雙發號體系深度設計手冊.md) |
| **[blcpgt-infra-starter-jpa](./blcpgt-infra-sdk/blcpgt-infra-starter-jpa/)** | 零 `core` 依賴 | `BaseEntity`、`BaseRepository`、Spring Data 原生 `AuditorAware<String>` | [設計手冊](./doc/03-子模組設計/jpa/blcpgt-infra-starter-jpa-子模組介紹與設計手冊.md) ｜ [使用手冊](./doc/03-子模組設計/jpa/blcpgt-infra-starter-jpa-配置與使用手冊.md) |
| **[blcpgt-infra-starter-kafka](./blcpgt-infra-sdk/blcpgt-infra-starter-kafka/)** | 僅依賴純 Java `core` | `KafkaMessagePublisher`、`EventMessage<E>`、`BaseEventHandler<E>` | [設計手冊](./doc/03-子模組設計/kafka/blcpgt-infra-starter-kafka-子模組介紹與設計手冊.md) ｜ [使用手冊](./doc/03-子模組設計/kafka/blcpgt-infra-starter-kafka-配置與使用手冊.md) |
| **[blcpgt-infra-starter-rabbitmq](./blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/)** | 僅依賴純 Java `core` | `RabbitDelayPublisher`、`RabbitMessagePublisher`、`BaseEventListener<E>`、`DelayQueueTopology`（AMQP 0.9.1 / 1.0） | [設計手冊](./doc/03-子模組設計/rabbitmq/blcpgt-infra-starter-rabbitmq-子模組介紹與設計手冊.md) ｜ [使用手冊](./doc/03-子模組設計/rabbitmq/blcpgt-infra-starter-rabbitmq-配置與使用手冊.md) ｜ [雙協議解析](./doc/03-子模組設計/rabbitmq/blcpgt-infra-starter-rabbitmq-雙協議架構與設計手冊.md) |
| **[blcpgt-infra-starter-redis](./blcpgt-infra-sdk/blcpgt-infra-starter-redis/)** | 僅依賴純 Java `core` | `DistributedLockOperator`（Watchdog + 公平鎖）、`CacheOperator`（純 JSON 防擊穿）、`IdempotencyStore`、`RateLimiter` | [架構規格書](./doc/03-子模組設計/redis/blcpgt-infra-starter-redis-架構與規格設計手冊.md) ｜ [使用手冊](./doc/03-子模組設計/redis/blcpgt-infra-starter-redis-配置與使用手冊.md) |
| **[blcpgt-infra-starter-s3blob](./blcpgt-infra-sdk/blcpgt-infra-starter-s3blob/)** | 僅依賴純 Java `core` | `BlobStorageOperator`（自動分片／串流／批次刪除）、`BlobPresignOperator`（內外網預簽名）、`BlobKeyNamingStrategy` | [架構規格書](./doc/03-子模組設計/s3blob/blcpgt-infra-starter-s3blob-架構與規格設計手冊.md) ｜ [使用手冊](./doc/03-子模組設計/s3blob/blcpgt-infra-starter-s3blob-配置與使用手冊.md) |
| **[blcpgt-infra-starter-web](./blcpgt-infra-sdk/blcpgt-infra-starter-web/)** | 僅依賴純 Java `core` | `TraceIdFilter`（`X-Trace-Id` + MDC）、`GlobalExceptionHandler`（動態 HTTP 狀態碼 + 統一 `ApiResponse`） | [介紹與使用手冊](./doc/03-子模組設計/web/blcpgt-infra-starter-web-子模組介紹與使用手冊.md) |

### 2. 端到端驗證微服務 ([demo-service/](./demo-service/))

依單一 Profile 切換（[application.yml](./demo-service/src/main/resources/application.yml)）獨立展示各 SDK 切片整合，並提供對應的測試情境手冊與 PowerShell 壓測腳本：

| Profile | 對應套件 | 展示重點 | 測試情境手冊與輔助腳本 |
| :---: | :--- | :--- | :--- |
| **`demo`** | `com.infra.demo` | DDD + CQRS（Direct DB Projection）、雪花 ID + DB 連號、JPA 審計、Kafka DLQ 與消費端 Redis 鎖 | [01-Demo綜合業務API測試情境手冊.md](./demo-service/doc/01-Demo綜合業務API測試情境手冊.md) |
| **`rabbitmq`** | `com.infra.rabbitmq` | AMQP 0.9.1 / 1.0 雙協議切換、`BaseEvent` / `DelayTaskEnvelope` 延遲投遞、`BaseEventListener` 消費 | [02-RabbitMQ子模組API測試情境手冊.md](./demo-service/doc/02-RabbitMQ子模組API測試情境手冊.md) |
| **`redis`** | `com.infra.redis` | 單一職責 CQRS UseCase、分散式鎖（Watchdog/公平鎖）、**10,000 搶 10 寫入 DB 訂單表**、限流落庫表、冪等、單飛防擊穿 | [03-Redis子模組API測試情境手冊.md](./demo-service/doc/03-Redis子模組API測試情境手冊.md) ｜ [壓測腳本目錄](./demo-service/scripts/) |
| **`s3blob`** | `com.infra.s3blob` | S3 協議中立上傳／大檔自動分片、串流下載、HEAD 查驗、伺服器端複製、批次刪除、內外網預簽名直傳與防路徑穿越 | [04-S3Blob子模組API測試情境手冊.md](./demo-service/doc/04-S3Blob子模組API測試情境手冊.md) ｜ [自動化驗收腳本](./demo-service/scripts/test-s3blob-sample-api.ps1) |

---

## 四、目錄架構總覽

```text
infra-project/
├── docker-compose/                        # DevOps 基礎設施容器編排 (GitLab / Runner / SonarQube / Nexus 3)
├── doc/                                   # 技術架構與維運文庫 (詳見 doc/README.md)
│   ├── 01-基礎設施架構/                   # Docker 網路、Nexus/GitLab/Sonar 建置、Tag 策略與排障指引
│   ├── 02-後續開發設計/                   # CI/CD 規範、子模組工程清單、下游私庫引入與 SDK 架構演進手冊
│   ├── 03-子模組設計/                     # id / jpa / kafka / rabbitmq / redis / web 獨立設計與使用手冊
│   ├── BACKLOG.md                         # 後續切片技術儲備與進度追蹤
│   └── README.md                          # 全站文件總索引
├── blcpgt-infra-sdk/                      # Spring Boot 4.2.0 個人 SDK 多模組工程 (GitLab CI/CD 發布源)
│   ├── pom.xml / settings.xml / .gitlab-ci.yml
│   ├── blcpgt-infra-bom/                  # BOM 版本治理中心
│   ├── blcpgt-infra-core/                 # 100% 純 Java 共用核心基座
│   ├── blcpgt-infra-starter-id/           # 雪花 ID + DB 行級悲觀鎖連續流水號
│   ├── blcpgt-infra-starter-jpa/          # BaseEntity / BaseRepository / 原生 AuditorAware 自動審計
│   ├── blcpgt-infra-starter-kafka/        # Kafka 事件發布與 BaseEventHandler 消費基底
│   ├── blcpgt-infra-starter-rabbitmq/     # RabbitMQ 雙協議發布、延遲拓撲與 BaseEventListener 消費基底
│   ├── blcpgt-infra-starter-redis/        # Redisson 4.x 分散式鎖/限流 + 純 JSON 快取/冪等
│   └── blcpgt-infra-starter-web/          # TraceIdFilter + GlobalExceptionHandler
└── demo-service/                          # 本地端到端 DDD + CQRS 驗證微服務 (含 doc/ 與 scripts/)
```

---

## 五、中台服務端點對照表

| 服務名稱 | 容器名稱 | 宿主機位址 (Host) | 容器內部網路 (`infra_devops_net`) | 說明 / 維運手冊 |
| :--- | :--- | :--- | :--- | :--- |
| **Nexus 3 製品庫** | `infra-nexus` | [http://localhost:8081](http://localhost:8081) | `http://infra-nexus:8081` | [Nexus 私庫建置與權限配置](./doc/01-基礎設施架構/03-Nexus-私庫建置與權限配置.md) |
| **GitLab 代碼庫** | `infra-gitlab` | [http://localhost:8888](http://localhost:8888) | `http://infra-gitlab:8888` | [GitLab 管理與初始化](./doc/01-基礎設施架構/01-GitLab-管理與初始化.md) ｜ [CI Pipeline 踩坑彙總](./doc/01-基礎設施架構/06-GitLab-CI-Pipeline配置與踩坑彙總.md) |
| **SonarQube 門禁** | `infra-sonarqube` | [http://localhost:9000](http://localhost:9000) | `http://infra-sonarqube:9000` | [SonarQube 建置與重置](./doc/01-基礎設施架構/02-SonarQube-建置與重置.md) ｜ [Token 與 CI 變數配置](./doc/01-基礎設施架構/05-SonarQube-Token與GitLab變數配置.md) |
| **Kafka / RabbitMQ / Redis** | 本地容器 | `:9092` / `:5672` / `:6379` | 依下游服務環境變數覆蓋 | 詳見各子模組配置手冊 |

---

## 六、個人 SDK 與下游微服務的責任邊界規範

```mermaid
flowchart LR
    subgraph PlatformBoundary ["個人 SDK 邊界 blcpgt-infra-sdk"]
        direction TB
        P1["1. 精簡六角形分層 (iface / application / infra / config)"]
        P2["2. 純 Java 核心基座 blcpgt-infra-core"]
        P3["3. 嚴格零跨 Starter 耦合 (按需個別引入)"]
        P4["4. @ConditionalOnMissingBean 非侵入式自動裝配"]
    end

    subgraph ServiceBoundary ["下游微服務邊界 Downstream Microservices"]
        direction TB
        S1["1. application.yml 連線與執行期參數全權自理"]
        S2["2. 業務領域模型 (Aggregate Root) 與 CQRS UseCase"]
        S3["3. Topic / Queue 拓撲、重試與消費端組合 (如 MQ + Redis 鎖/冪等)"]
        S4["4. 依業務覆蓋 Spring 原生 AuditorAware 或自訂 Bean"]
    end

    PlatformBoundary -.->|"以 Nexus 私庫 BOM + 切片按需引入"| ServiceBoundary
```

| 維度 | 個人 SDK (`blcpgt-infra-sdk`) 職責 | 下游業務微服務職責 |
| :--- | :--- | :--- |
| **外部連線配置** | 僅定義 `blcpgt.*` 行為開關與預設策略，不硬編碼任何伺服器連線位址。 | 全權配置 `spring.datasource.*`、`spring.kafka.*`、`spring.rabbitmq.*`、`spring.data.redis.*`。 |
| **訊息佇列與消費** | 提供生產端 Port、零樣板消費基底（`BaseEventHandler` / `BaseEventListener`）與 `X-Trace-Id` 自動透傳。 | 決定 Topic / Queue 名稱、拓撲、DLQ 與消費端業務（可自由組合注入 `DistributedLockOperator` 或 `IdempotencyStore`）。 |
| **持久化與審計** | 提供 `BaseEntity`、`BaseRepository` 與 Spring Data 原生 `AuditorAware<String>` 預設兜底。 | 建立業務 Entity，並註冊自訂 `AuditorAware<String>` Bean 接入認證使用者上下文。 |
| **依賴治理** | 透過 `blcpgt-infra-bom` 統一鎖定全系列模組版本。 | 匯入 BOM 後按需個別引入切片，絕不載入未使用的框架依賴。 |

---

## 七、下游微服務快速引入 (Quick Start)

完整設定（含 Nexus 私庫認證與 401 排查）請直接參閱 [15-下游微服務引入Nexus私庫依賴與配置實踐手冊.md](./doc/02-後續開發設計/15-下游微服務引入Nexus私庫依賴與配置實踐手冊.md)。

```xml
<!-- 1. 匯入 BOM 鎖定 SDK 版本 -->
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>com.blcpgt.sdk</groupId>
            <artifactId>blcpgt-infra-bom</artifactId>
            <version>1.0.0-SNAPSHOT</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<!-- 2. 按需個別引入所需切片（無需填寫 version） -->
<dependencies>
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-core</artifactId>
    </dependency>
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-web</artifactId>
    </dependency>
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-redis</artifactId>
    </dependency>
    <!-- 視業務需求另行引入：starter-id / starter-jpa / starter-kafka / starter-rabbitmq -->
</dependencies>
```

---

## 八、CI/CD 流水線與技術儲備

- **自動化流水線**（[blcpgt-infra-sdk/.gitlab-ci.yml](./blcpgt-infra-sdk/.gitlab-ci.yml)）：
  1. `build-and-test`：`mvn clean test` + JaCoCo 覆蓋率報告。
  2. `sonarqube-check`：推送至 `dev` / `main` / Tag 時自動執行 SonarQube 掃描與 Quality Gate 門禁。
  3. `deploy-snapshot` / `deploy-release`：`dev` 分支自動發布至 Nexus `maven-snapshots`；`v*.*.*` Tag 自動發布正式版至 `maven-releases`（詳見 [10-GitLab-CI的Tag機制與版本發布策略指引.md](./doc/01-基礎設施架構/10-GitLab-CI的Tag機制與版本發布策略指引.md)）。
- **技術儲備規劃**：通用 AMQP 1.0（`starter-amqp`）、S3 協議物件儲存（`starter-s3blob`）、Excel 串流（`starter-excel`）與 PDF 生成（`starter-pdf`），完整設計規劃與進度請見 [doc/BACKLOG.md](./doc/BACKLOG.md)。
