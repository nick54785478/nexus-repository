# Infra Project (個人微服務基礎設施 SDK 與 DevOps 製品中心)

本專案為微服務架構打造端到端的 **DevOps 自動化交付、私有製品治理中心與個人基礎設施 SDK (`blcpgt-infra-sdk`)**。核心聚焦於：
1. **Nexus 3 私有製品庫治理**：建立標準三層製品庫（`maven-releases` 正式庫、`maven-snapshots` 快照庫、`maven-public` 統一聚合群組），提供版本鎖定（`blcpgt-infra-bom`）、快照更新策略與下游微服務防腐引入機制。
2. **GitLab CI/CD 全自動化門禁流水線**：透過容器化 GitLab Runner（Maven 3.9 + JDK 21）構建階梯式流水線，實現代碼推送即觸發「單元測試 $\rightarrow$ JaCoCo 涵蓋率統計 $\rightarrow$ SonarQube 靜態代碼與安全門禁掃描 $\rightarrow$ Nexus 製品自動分發與發布」。
3. **Spring Boot 4.2.0 + Java 21 模組化個人 SDK (`blcpgt-infra-sdk`)**：採「**面向介面 + 獨立切片按需引入**」設計，每個 Starter 模組內聚自身的對外介面（Port）與自動裝配實作（Adapter），`blcpgt-infra-core` 回歸純粹的跨專案共用基座，真正做到**需要哪個能力就只引入哪個模組，零污染、零膨脹**。

---

## 一、專案全景與核心特性

- **獨立垂直切片架構 (`blcpgt-infra-sdk`)**：拆分為 `blcpgt-infra-bom`、`blcpgt-infra-core`、`blcpgt-infra-starter-jpa`、`blcpgt-infra-starter-kafka`、`blcpgt-infra-starter-rabbitmq`、`blcpgt-infra-starter-id`、`blcpgt-infra-starter-web`、`blcpgt-infra-starter-redis` 等 8 大子模組，各切片按需引入，零依賴膨脹。
- **純 Java 共用核心基座（`blcpgt-infra-core`）**：達成零 Spring、零 JPA、零 Servlet、零 Lombok 依賴，僅承載跨所有微服務的通用模型（`ApiResponse`、`PageDataGottenResult`、`BaseEvent`）、追蹤常數（`TraceConstants`）與基礎異常（`BaseException`、`CommonErrorCode`）。
- **雙重事件驅動架構（Dual EDA）**：
  - **Kafka (`blcpgt-infra-starter-kafka`)**：專注於微服務跨進程事件與通用訊息發布（`KafkaMessagePublisher`），支援可選 Partition Key 分區保序、批次發布與 MDC `X-Trace-Id` 透傳。
  - **RabbitMQ (`blcpgt-infra-starter-rabbitmq`)**：專注於精準延遲調度（`RabbitDelayPublisher` + `contract/DelayTaskEnvelope`，支援 TTL + DLX 死信路由或延遲外掛）。
- **雙重發號體系 (`blcpgt-infra-starter-id`)**：
  - **Snowflake 演算法 (`IdGenerator`)**：高效能分散式 64-bit 雪花 ID（每秒百萬級併發、純記憶體運算、具備 NTP 回撥防禦）。
  - **DB 悲觀鎖連續流水號 (`SequenceGenerator`)**：日重置商務業務單號（例如 `TSK-20261130-000001`，支援日期自定義格式與每日重置流水）。
- **全鏈路可觀測性（Distributed Tracing）**：底層發送模板自動從 SLF4J MDC 提取 `traceId`，透明透傳至 Kafka Record Header 及 AMQP Message Header。
- **DevOps CI/CD 全自動化門禁**：代碼推送至 GitLab `dev` 分支，自動觸發全模組單元測試、JaCoCo 涵蓋率統計、SonarQube 品質門禁掃描，並自動遞歸發布製品至 Nexus 3 快照庫。

---

## 二、系統架構全景 (Architecture Blueprint)

```mermaid
flowchart TD
    subgraph DevOps ["DevOps & 中間件體系 Docker Compose"]
        GitLab["GitLab :8888<br/>(源碼倉庫與 CI/CD)"]
        Runner["GitLab Runner<br/>(Maven 3.9 + JDK 21 執行器)"]
        Sonar["SonarQube :9000<br/>(品質門禁與靜態分析)"]
        Nexus["Nexus 3 :8081<br/>(Maven 私服製品庫)"]
        Kafka["Kafka KRaft :9092<br/>(UI :8028)"]
        Rabbit["RabbitMQ :5672<br/>(UI :15672)"]
        MySQL["MySQL 8 :3306<br/>(持久化資料庫)"]
    end

    subgraph InfraSDK ["blcpgt-infra-sdk 個人微服務基礎設施 SDK 已發布至 Nexus"]
        InfraBOM["blcpgt-infra-bom<br/>(版本治理中心)"]
        InfraCore["blcpgt-infra-core<br/>(純 Java 共用核心: ApiResponse / BaseEvent / PageDataGottenResult / BaseException)"]
        StarterJPA["blcpgt-infra-starter-jpa<br/>(獨立切片: BaseEntity / BaseRepository / 原生 AuditorAware 審計)"]
        StarterKafka["blcpgt-infra-starter-kafka<br/>(獨立切片: KafkaMessagePublisher / contract.BaseEvent / TraceId)"]
        StarterRabbit["blcpgt-infra-starter-rabbitmq<br/>(獨立切片: RabbitDelayPublisher / contract.DelayTaskEnvelope)"]
        StarterID["blcpgt-infra-starter-id<br/>(獨立切片: IdGenerator / SequenceGenerator)"]
        StarterWeb["blcpgt-infra-starter-web<br/>(獨立切片: TraceIdFilter / GlobalExceptionHandler)"]
        StarterRedis["blcpgt-infra-starter-redis<br/>(獨立切片: DistributedLockOperator / Cache / Idempotency / RateLimiter)"]
    end

    GitLab --> Runner --> Sonar & Nexus
    InfraBOM -.-> InfraCore & StarterJPA & StarterKafka & StarterRabbit & StarterID & StarterWeb & StarterRedis
```

---

## 三、專案模組架構盤點 (Module Inventory)

本專案採用 **Mono-Repository** 統一架構，包含 **8 大個人 SDK 模組 (`blcpgt-infra-sdk`)** 以及 **1 個端到端業務驗證微服務 (`demo-service`)**：

### 1. 個人基礎設施 SDK (`blcpgt-infra-sdk`)
坐落於 [blcpgt-infra-sdk/](./blcpgt-infra-sdk/)，為發布至內部 Nexus 3 私庫的模組化個人 SDK（1 個聚合父工程 + 1 個版本治理 BOM + 1 個共用核心 + 6 個獨立能力 Starter）：

| 模組名稱 | Maven 座標 (GAV) | 打包格式 | 內部依賴與獨立性 | 核心職責與導出介面 (Port) / 元件 |
| :--- | :--- | :---: | :--- | :--- |
| **`blcpgt-infra-sdk`** | `com.blcpgt.sdk:blcpgt-infra-sdk:1.0.0-SNAPSHOT` | `pom` | Maven Reactor 聚合 | 全模組編譯、外掛管控（JaCoCo、Javadoc、Surefire）、SonarQube 品質門禁與 Nexus Deploy 配置。 |
| **`blcpgt-infra-bom`** | `com.blcpgt.sdk:blcpgt-infra-bom:1.0.0-SNAPSHOT` | `pom` | 無任何外部 Jar 依賴 | **版本治理中心**。集中宣告所有子模組版本，供下游專案在 `<dependencyManagement>` 引入鎖定版本。 |
| **`blcpgt-infra-core`** | `com.blcpgt.sdk:blcpgt-infra-core:1.0.0-SNAPSHOT` | `jar` | 僅依賴 `slf4j-api`<br>*(100% Pure Java 21，零 Spring/JPA/Servlet/Lombok)* | **跨服務共用核心基座**。<br>• 核心模型：`ApiResponse<T>`, `PageDataGottenResult<T>`, `BaseEvent`（跨 MQ 通用事件契約）<br>• 共用常數：`TraceConstants`（`X-Trace-Id` / `traceId` / UUID 生成）<br>• 通用例外：`BaseException`, `CommonErrorCode`。 |
| **`blcpgt-infra-starter-jpa`** | `com.blcpgt.sdk:blcpgt-infra-starter-jpa:1.0.0-SNAPSHOT` | `jar` | Spring Data JPA<br>*(完全獨立，零 `blcpgt-infra-core` 依賴)* | **持久化審計獨立切片**。<br>• 自動審計：直接採用 Spring Data 原生 `AuditorAware<String>`（預設兜底 `SYSTEM`，下游自訂 Bean 即覆蓋）<br>• 持久化基底：`infra.persistence.entity.BaseEntity`、`infra.persistence.repository.BaseRepository<T, ID>`<br>• 自動配置：`config.JpaSdkAutoConfiguration`、`JpaSdkProperties`。 |
| **`blcpgt-infra-starter-kafka`** | `com.blcpgt.sdk:blcpgt-infra-starter-kafka:1.0.0-SNAPSHOT` | `jar` | Spring for Apache Kafka + Jackson 3 + `blcpgt-infra-core`<br>*(零 JPA / RabbitMQ 依賴)* | **Kafka 事件發布與消費基底獨立切片**。<br>• 消費基底：`iface.BaseEventHandler<E>`（Template Method 封裝 JSON 反序列化、MDC 追蹤與冪等擴充預留）<br>• 對外 Port 與契約：`application.port.KafkaMessagePublisher`、`application.contract.EventMessage`（共用 `core.BaseEvent`）<br>• 適配實作：`infra.adapter.KafkaMessagePublisherImpl`（生成中繼資料、Jackson 3 轉 JSON 投遞並透傳 `X-Trace-Id` / `X-Event-Id` / `X-Event-Type`）<br>• 自動配置：`config.KafkaSdkAutoConfiguration`、`KafkaSdkProperties`。 |
| **`blcpgt-infra-starter-rabbitmq`**| `com.blcpgt.sdk:blcpgt-infra-starter-rabbitmq:1.0.0-SNAPSHOT` | `jar` | Spring Boot 4.2 RabbitMQ + Jackson 3 + `spring-rabbitmq-client` (可選) + `blcpgt-infra-core`<br>*(零 JPA / Kafka 依賴)* | **RabbitMQ 延遲調度與消費基底獨立切片（雙協議）**。<br>• 消費基底：`iface.BaseEventListener<E>`（自動註冊、Jackson 3 泛型反序列化、MDC 追蹤與冪等擴充預留）<br>• 對外 Port 與契約：`application.port.RabbitDelayPublisher`（約束 `<E extends BaseEvent>`）、`application.contract.DelayTaskEnvelope<T>`<br>• 雙協議實作：`RabbitDelayPublisherImpl`（AMQP 0.9.1）與 `RabbitAmqp10DelayPublisherImpl`（AMQP 1.0 via `spring-rabbitmq-client`，透過 `blcpgt.rabbitmq.protocol` 切換）<br>• 自動配置：`config.RabbitSdkAutoConfiguration`、`RabbitSdkProperties`。 |
| **`blcpgt-infra-starter-id`** | `com.blcpgt.sdk:blcpgt-infra-starter-id:1.0.0-SNAPSHOT` | `jar` | Spring AutoConfigure (JPA 可選)<br>*(完全獨立，零 `blcpgt-infra-core` 依賴)* | **分散式主鍵與業務流水號發號獨立切片**。<br>• 對外 Port：`application.port.{IdGenerator,SequenceGenerator}`<br>• 適配實作：`infra.adapter.{SnowflakeIdGenerator,DatabaseSequenceGenerator}`（行級悲觀鎖日重置流水號）<br>• 取號實體：`infra.persistence.entity.{Sequence,SequencePrimaryKey}`<br>• 自動配置：`config.IdSdkAutoConfiguration`、`IdSdkProperties`、`@EnableInfraSequence`。 |
| **`blcpgt-infra-starter-web`** | `com.blcpgt.sdk:blcpgt-infra-starter-web:1.0.0-SNAPSHOT` | `jar` | Spring Boot Web MVC + `blcpgt-infra-core`<br>*(僅 Servlet Web 生效，零 MQ/JPA 依賴)* | **Web MVC 橫切能力獨立切片**。<br>• 追蹤過濾：`infra.filter.TraceIdFilter`（讀取/生成 `X-Trace-Id` 寫入 MDC 並回寫 Response Header）<br>• 異常攔截：`infra.advice.GlobalExceptionHandler`（統一包裝 `ApiResponse` 並自動補齊 `traceId`）<br>• 自動配置：`config.WebSdkAutoConfiguration`、`WebSdkProperties`。 |
| **`blcpgt-infra-starter-redis`** | `com.blcpgt.sdk:blcpgt-infra-starter-redis:1.0.0-SNAPSHOT` | `jar` | Redisson 4.3.1 + Spring Data Redis + Jackson 3 + `blcpgt-infra-core`<br>*(除 `core` 外零其餘子模組耦合)* | **Redis 鎖／快取／冪等／限流獨立切片**。<br>• 四大 Port：`DistributedLockOperator`（Watchdog 自動續期 + 公平鎖）、`CacheOperator`（純 JSON + 防雪崩／穿透／擊穿）、`IdempotencyStore`（`SET NX EX`）、`RateLimiter`（令牌桶限流）<br>• 命名空間隔離：`RedisKeyPrefixResolver` 自動依應用名分層前綴<br>• 自動配置：`config.RedisSdkAutoConfiguration`、`RedisSdkProperties`。 |

### 2. 業務驗證微服務 (`demo-service`)
坐落於 [demo-service/](./demo-service/)，為實踐六角架構與驗證私庫製品的範例微服務：

| 模組名稱 | Maven 座標 (GAV) | 打包格式 | 技術依賴特徵 | 核心職責與導出元件 |
| :--- | :--- | :---: | :--- | :--- |
| **`demo-service`** | `com.infra:demo-service:1.0.0-SNAPSHOT` | `jar` (可執行) | Spring Boot 4.2.0<br>引入 `blcpgt-infra-bom` 及上述 SDK 切片，整合 H2/MySQL、Kafka、RabbitMQ | **DDD + CQRS 端到端實戰與私庫驗證微服務**。<br>• 領域層：純 Java 聚合根 `Task`、值物件 `TaskId`/`TaskNo`、領域事件 `TaskCreatedEvent`<br>• CQRS 寫端：`TaskCommandService`（雪花發號、DB 流水號、版本號維護、Kafka 事件發布）<br>• CQRS 讀端：`TaskQueryService`（Direct DB Projection 直接命中 `TaskGottenView` Record）<br>• EDA 與 DLQ：`TaskEventKafkaConsumer`（3 次退避重試後轉發 `task-events.DLT` 死信隊列）<br>• RabbitMQ 延遲拓撲：`demo.delay.ttl.queue` $\rightarrow$ `demo.delay.dlx` $\rightarrow$ `demo.delay.queue`<br>• 互動介面：OpenAPI 3 / Swagger UI (`:8080/swagger-ui.html`)。 |

---

## 四、目錄架構總覽

```text
infra-project/
├── docker-compose/                                 # DevOps 基礎設施容器編排
│   ├── docker-compose.yml                          # GitLab, Runner, SonarQube, Nexus 3, PostgreSQL, Kafka, RabbitMQ, MySQL
│   └── config.toml                                 # GitLab Runner 執行器配置 (網路: infra_devops_net)
│
├── doc/                                            # 完整的技術架構與指引文庫 (14 份手冊)
│   ├── 01-基礎設施架構/                            # 維運、容器網路、憑證、CI/CD 踩坑與製品查驗
│   ├── 02-後續開發設計/                            # 六角架構、雙 EDA 規格、模組工程詳解與下游引進指引
│   └── README.md                                   # 文件庫索引目錄
│
├── blcpgt-infra-sdk/                                      # Spring Boot 4.2.0 個人 SDK 多模組工程根目錄 (Git 倉庫)
│   ├── pom.xml                                     # 聚合父 POM (com.blcpgt.sdk:blcpgt-infra-sdk)
│   ├── settings.xml                                # 本機與 CI 容器環境 Maven Settings 脫敏設定
│   ├── .gitlab-ci.yml                              # 3 階段階梯流水線 (test -> quality -> deploy)
│   ├── blcpgt-infra-bom/                                  # BOM 版本管理子模組
│   ├── blcpgt-infra-core/                                 # 100% 純 Java 共用核心基座 (ApiResponse / PageDataGottenResult / BaseException)
│   ├── blcpgt-infra-starter-jpa/                          # JPA 審計與持久化獨立切片 (含 spi.UserContextProvider)
│   ├── blcpgt-infra-starter-kafka/                        # Kafka 事件發布獨立切片 (含 KafkaMessagePublisher / contract.BaseEvent)
│   ├── blcpgt-infra-starter-rabbitmq/                     # RabbitMQ 延遲調度獨立切片 (含 RabbitDelayPublisher / contract.DelayTaskEnvelope)
│   └── blcpgt-infra-starter-id/                           # 雪花主鍵與 DB 連續流水號獨立切片 (含 IdGenerator / SequenceGenerator)
│
└── demo-service/                                   # 本地端到端 DDD + CQRS 驗證微服務 (詳見 demo-service/README.md)
```

> [!NOTE]
> 關於 `demo-service` 的 DDD + CQRS 設計細節、Direct DB Projection、Kafka DLQ 重試機制與端到端 API 測試清單，請參閱專屬文件：[demo-service/README.md](./demo-service/README.md)。

---

## 五、中台服務端點對照表

| 服務名稱 | 容器名稱 | 宿主機存取位址 (Host) | Docker 容器內部網路位址 (`infra_devops_net`) | 帳號 / 密碼 (預設) |
| :--- | :--- | :--- | :--- | :--- |
| **Nexus 3 製品庫** | `infra-nexus` | [http://localhost:8081](http://localhost:8081) | `http://infra-nexus:8081` | `admin` / *(依初次引導)* 或 `ci-deployer` |
| **GitLab 代碼庫** | `infra-gitlab` | [http://localhost:8888](http://localhost:8888) | `http://infra-gitlab:8888` | `root` / `ooxx2026` |
| **SonarQube 門禁** | `infra-sonarqube` | [http://localhost:9000](http://localhost:9000) | `http://infra-sonarqube:9000` | `admin` / `admin` |
| **Kafka Broker** | `kafka-kraft` | `localhost:9092` | `kafka-kraft:29092` | *(無)* |
| **Kafka Web UI** | `kafka-ui` | [http://localhost:8028](http://localhost:8028) | `http://kafka-ui:8080` | *(無)* |
| **RabbitMQ Broker** | `rabbitmq` | `localhost:5672` | `rabbitmq:5672` | `guest` / `guest` |
| **RabbitMQ 管理後台**| `rabbitmq` | [http://localhost:15672](http://localhost:15672) | `http://rabbitmq:15672` | `guest` / `guest` |
| **MySQL 8 資料庫** | `local-mysql` | `localhost:3306` | `local-mysql:3306` | `root` / `root123` |
| **GitLab Runner** | `infra-gitlab-runner` | *(無 Web 介面)* | 綁定 `infra_devops_net`，調度 Maven 容器 | *(使用 GitLab 註冊 Token)* |

---

## 六、個人 SDK 與下游微服務的責任邊界規範 (Architectural Boundary)

為了確保微服務架構具備極高的**自主性、可維護性與低耦合度**，個人 SDK（`blcpgt-infra-sdk`）與下游業務微服務（如 `order-service`、`payment-service` 等）必須遵循嚴格的架構邊界劃分：

```mermaid
flowchart LR
    subgraph PlatformBoundary ["個人 SDK 邊界 blcpgt-infra-sdk"]
        direction TB
        P1["1. 模組內聚對外介面 API / SPI 與 contract/<br/>(各 Starter 自帶專屬介面與契約，個別引入零污染)"]
        P2["2. 純 Java 共用核心基座 blcpgt-infra-core<br/>(ApiResponse, PageDataGottenResult, BaseException)"]
        P3["3. 扁平化預設實作 impl/<br/>(KafkaMessagePublisherImpl, RabbitDelayPublisherImpl, SnowflakeIdGenerator)"]
        P4["4. 非侵入式自動裝配 config/<br/>(@ConditionalOnMissingBean 預設實作，支援覆蓋)"]
    end

    subgraph ServiceBoundary ["下游微服務邊界 Downstream Microservices"]
        direction TB
        S1["1. application.yml / 外部配置全權自理<br/>(Datasource, Kafka/RabbitMQ 位址, ThreadPool, Port)"]
        S2["2. 業務領域模型與 UseCase 實作<br/>(純業務 Aggregate Root, CommandService, QueryService)"]
        S3["3. 佇列拓撲與消費端策略配置<br/>(Consumer Group, Topic/Queue 定義, 重試退避, DLQ 路由)"]
        S4["4. 客製化 Bean 覆蓋<br/>(依業務替換 UserContextProvider, 異常攔截器)"]
    end

    PlatformBoundary -.->|"提供標準介面與自動裝配實作 (以私庫 Jar 按需引入)"| ServiceBoundary
```

### 邊界職責對照表：

| 維度 | 個人 SDK (`blcpgt-infra-sdk`) 的職責範圍 | 下游業務微服務全權負責的事項 |
| :--- | :--- | :--- |
| **配置檔案 (`application.yml`)** | **不提供任何預設的連線位址或業務參數**。<br>僅定義設定項常數與配置屬性類（`@ConfigurationProperties`，如 `blcpgt.id.snowflake.*`），避免強行覆蓋下游配置。 | **全權負責所有執行階段設定**：<br>• 資料庫連線池（Datasource URL, Pool Size）<br>• 訊息中間件位址（Kafka Bootstrap Servers, RabbitMQ Host）<br>• 服務連接埠、日誌級別、上下文路徑。 |
| **訊息消費端 (Consumers) 與佇列拓撲** | **僅提供生產端對外介面與預設實作**：<br>• `KafkaMessagePublisher`（Kafka）<br>• `RabbitDelayPublisher`（RabbitMQ）<br>• 自動附加 MDC `X-Trace-Id` 標頭。 | **全權自主掌控消費端與拓撲**：<br>• 決定訂閱的 Topic、Consumer Group ID<br>• 宣告交換機與佇列綁定（Exchange, Queue, Binding）<br>• 自行配置消費異常重試次數（`DefaultErrorHandler`）、退避策略與死信路由（DLQ / DLT）。 |
| **領域模型與共用基座** | **`blcpgt-infra-core` 僅提供跨專案共用基底**：<br>• `ApiResponse<T>`、`PageDataGottenResult<T>`、`BaseException`。 | **全權自主定義業務 Aggregate 與業務規則**：<br>• 領域聚合根、值物件、領域事件實體<br>• Command / Query 業務調度流程<br>• 嚴格遵守工作區 AGENTS.md 規範。 |
| **持久化與審計** | **`blcpgt-infra-starter-jpa` 提供通用持久化基底與審計**：<br>• `BaseEntity`、`BaseRepository`、`UserContextProvider` (SPI)<br>• 預設實作 `UserContextProviderImpl`。 | **全權自建資料庫綱要與業務 Entity**：<br>• 繼承 `BaseEntity` 建立業務實體（如 `OrderJpaEntity`）<br>• 依業務情境實作具備自定義使用者識別的 `UserContextProvider`。 |
| **組裝與依賴治理** | **提供 `blcpgt-infra-bom` 統一管控所有子模組版本**。 | **按需個別引入切片模組**：<br>• 只需要 Kafka 就只引 `blcpgt-infra-starter-kafka`；只需要雪花發號就只引 `blcpgt-infra-starter-id`，徹底杜絕依賴膨脹。 |

---

## 七、下游業務微服務如何快速引入？

業務微服務（如 `order-service`、`payment-service`）欲引入本 SDK 製品，請依照以下標準步驟進行：

### 1. 本地開發環境設置 (`~/.m2/settings.xml`)
將倉庫導向 Nexus 的統一虛擬群組 **`maven-public`**，並開啟 Snapshots 下載支援：
```xml
<mirrors>
    <mirror>
        <id>infra-nexus-public</id>
        <mirrorOf>*</mirrorOf>
        <url>http://localhost:8081/repository/maven-public/</url>
    </mirror>
</mirrors>
```

### 2. 在微服務的 `pom.xml` 中宣告依賴
透過 `blcpgt-infra-bom` 管理版本，直接**按需個別引入**切片，**嚴禁硬編碼版本號**：
```xml
<!-- 1. 引入 BOM 鎖定 SDK 依賴版本 -->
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

<!-- 2. 按需個別引入所需切片 (無需填寫 version) -->
<dependencies>
    <!-- 需要共用 ApiResponse / BaseException / BaseEvent 時引入 -->
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-core</artifactId>
    </dependency>
    <!-- 按需引入各能力 Starter（皆自帶專屬介面 Port） -->
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-jpa</artifactId>
    </dependency>
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-kafka</artifactId>
    </dependency>
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-rabbitmq</artifactId>
    </dependency>
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-id</artifactId>
    </dependency>
</dependencies>
```

### 3. 在業務微服務中編寫其專屬的 `application.yml`
微服務應自行指定其環境的連線資訊，SDK 將依據下列設定自動啟動底層能力：
```yaml
server:
  port: 8080

spring:
  datasource:
    url: jdbc:mysql://localhost:3306/biz_order_db?useUnicode=true&characterEncoding=UTF-8
    username: root
    password: password
  jpa:
    hibernate:
      ddl-auto: update
  kafka:
    bootstrap-servers: localhost:9092
  rabbitmq:
    host: localhost
    port: 5672
    username: guest
    password: guest

# SDK 專屬屬性配置 (按需覆蓋預設值)
blcpgt:
  id:
    snowflake:
      worker-id: 1
      datacenter-id: 1
```

---

## 八、CI/CD 流水線與品質保證

本專案 SDK 配置全自動化 CI/CD 流水線（位於 [blcpgt-infra-sdk/.gitlab-ci.yml](./blcpgt-infra-sdk/.gitlab-ci.yml)）：

1. **Stage 1: `build-and-test`**：
   - 執行 `mvn clean test`，全模組單元測試 100% 通過（0 Failures, 0 Errors）。
   - 快取編譯產物及 JaCoCo XML 覆蓋率報告（`target/site/jacoco/jacoco.xml`）。
2. **Stage 2: `sonarqube-check`**：
   - 自動將位元組碼與覆蓋率報告投遞至 SonarQube，進行代碼異味、漏洞與門禁檢查（**Quality Gate Status: PASSED**）。
3. **Stage 3: `deploy-snapshot` / `deploy-release`**：
   - 推送至 `dev` 分支自動發布 `1.0.0-SNAPSHOT` 至 Nexus 的 `maven-snapshots` 倉庫。
   - 建立正式 Git Tag（如 `v1.0.0`）自動發布正式版至 Nexus 的 `maven-releases` 倉庫。

詳細維運指引與故障排除請參閱 [doc/README.md](./doc/README.md) 技術文件庫。

---

## 九、待辦清單與技術儲備規劃 (Backlog)

為了持續完善個人微服務 SDK 能力，滿足非結構化資料儲存、商業報表處理與文件輸出等場景的需求，後續規劃逐步擴充並發布以下獨立切片庫至 Nexus 私庫：

| 儲備模組名稱 (規劃中) | 預計 Maven 座標 | 技術選型 / 核心能力 | 解決的業務痛點與應用場景 |
| :--- | :--- | :--- | :--- |
| **`blcpgt-infra-starter-amqp`** | `com.blcpgt.sdk:blcpgt-infra-starter-amqp` | Spring Boot 4.2 `spring-boot-starter-amqp`（`spring-amqp-client` + `qpid-protonj2`）<br>• 不限於 RabbitMQ 之通用 AMQP 1.0 介接<br>• 封裝 `AmqpClient` 與 `@AmqpListener` | 支援 ActiveMQ Artemis、Azure Service Bus、Solace、RabbitMQ 4.x 等跨廠商 AMQP 1.0 Broker 的標準化事件發布與消費。 |
| **`blcpgt-infra-starter-blob`** | `com.blcpgt.sdk:blcpgt-infra-starter-blob` | S3 API / MinIO / 阿里雲 OSS / Azure Blob<br>• 內聚對外介面 `BlobStorageClient`<br>• 自動切換底層儲存引擎<br>• 支援預簽名 URL (Presigned URL) 上傳下載與分塊傳輸 | 解決微服務在圖片、音視頻、大檔案附件上傳時對特定雲廠商 SDK 的強耦合，提供統一、防腐且可抽換的物件儲存能力。 |
| **`blcpgt-infra-starter-excel`** | `com.blcpgt.sdk:blcpgt-infra-starter-excel` | EasyExcel / Apache POI 封裝<br>• 內聚對外介面 `ExcelExportPort` 與 `ExcelImportPort`<br>• 基於 SAX 模型之低記憶體串流讀寫<br>• 動態表頭、註解式樣式與校驗機制 | 解決傳統 POI 讀寫百萬級龐大資料時容易觸發 OOM（記憶體溢出）的問題，提供極致效能的非同步匯入、匯出與分頁寫入模板。 |
| **`blcpgt-infra-starter-pdf`** | `com.blcpgt.sdk:blcpgt-infra-starter-pdf` | OpenHTMLtoPDF / iText / PDFBox<br>• 內聚對外介面 `PdfGeneratorPort`<br>• 支援 Thymeleaf / Freemarker HTML 模板渲染轉 PDF<br>• 內建中文字型快取、水印疊加與電子簽章整合 | 滿足電子發票、出貨合約、對帳單、業務證書等高度客製化排版的文件自動生成與簽署需求。 |

### 擴充設計準則：
1. **獨立切片、面向介面**：每個新增的 `blcpgt-infra-starter-*` 模組各自內聚自己的對外 Port 介面與自動裝配實作（`@ConditionalOnMissingBean`），保持 `blcpgt-infra-core` 的精簡與純粹，確保下游按需個別引入零污染。
2. **統一納入 BOM 治理**：所有新增模組將同步於 `blcpgt-infra-bom` 集中宣告版本，確保依賴版本一致性。
3. **CI/CD 自動化檢測與發布**：維持現行 GitLab CI/CD 標準，全模組單元測試、JaCoCo 覆蓋率、SonarQube 掃描通過後自動發布至 Nexus 3 私庫。
