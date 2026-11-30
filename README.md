# Infra Project (企業級基礎設施中台與底層共用中心)

本專案為企業級微服務架構打造端到端的 **DevOps 自動化交付與製品治理中心**。核心聚焦於：
1. **Nexus 3 企業級私有製品庫治理**：建立標準三層製品庫（`maven-releases` 正式庫、`maven-snapshots` 快照庫、`maven-public` 統一聚合群組），提供版本鎖定（BOM）、快照更新策略、憑證動態注入與下游微服務防腐引入機制。
2. **GitLab CI/CD 全自動化門禁流水線**：透過容器化 GitLab Runner（Maven 3.9 + JDK 21）構建階梯式流水線，實現代碼推送即觸發「單元測試（56 項 100% 通過）$\rightarrow$ JaCoCo 涵蓋率統計 $\rightarrow$ SonarQube 靜態代碼與安全門禁掃描 $\rightarrow$ Nexus 製品自動分發與發布」。
3. **Spring Boot 4.1.0 + Java 21 六角架構底層切片庫 (`core-module`)**：以純領域防腐、雙重 EDA（Kafka / RabbitMQ）、雙發號體系（Snowflake / DB 悲觀鎖）為核心能力，經由 GitLab CI 自動建置並分發至 Nexus 私庫供全企業微服務按需引入。

---

## 一、專案全景與核心特性

- **多模組垂直切片架構 (`core-module`)**：徹底解耦傳統單體共用庫的依賴膨脹，拆分為 BOM、Common、JPA、Kafka、RabbitMQ、ID 發號器等 6 大獨立子模組，微服務可按需引用，杜絕多餘 Jar 包污染。
- **純 Java 領域防腐（100% Pure Java 21）**：核心模型與契約層（`core-common`）達成零 Spring、零 JPA、零 Lombok 依賴，具備極致的可攜性與架構純潔性。
- **雙重事件驅動架構（Dual EDA）**：
  - **Kafka**：專注於微服務跨進程領域事件串流（Domain Event Streaming），分區保序、高吞吐廣播。
  - **RabbitMQ**：專注於精準延遲調度（TTL + DLX 死信路由或延遲外掛）與異步工作隊列。
- **雙重發號體系（Distributed & Continuous ID Generators）**：
  - **Snowflake 演算法**：高效能分散式 64-bit 雪花 ID（每秒百萬級併發、純記憶體運算、具備 NTP 回撥防禦）。
  - **DB 悲觀鎖連續流水號**：日重置商務業務單號（例如 `TSK-20261130-000001`，支援日期自定義格式與每日重置流水）。
- **嚴格的命名與架構規範**：Outbound Port 統一依循 `N + Ver + Port` 命名規範（如 `DomainEventPublisherPort`、`MessagePublisherPort`、`DelayQueuePublisherPort`、`UserContextHolderPort`、`SnowflakeIdGeneratorPort`、`ContinuousSequenceGeneratorPort`）。
- **全鏈路可觀測性（Distributed Tracing）**：底層發送模板自動從 SLF4J MDC 提取 `traceId`，透明透傳至 Kafka Record Header 及 AMQP Message Header。
- **DevOps CI/CD 全自動化門禁**：代碼推送至 GitLab `dev` 分支，自動觸發 56 項底層單元測試、JaCoCo 涵蓋率統計、SonarQube 品質門禁掃描，並自動遞歸發布製品至 Nexus 3 快照庫。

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

    subgraph CoreLibraries ["core-module 底層基礎庫 已發布至 Nexus"]
        CoreBOM["core-bom<br/>(版本治理中心)"]
        CoreCommon["core-common<br/>(純 Java 契約/雪花演算法/發號 Port)"]
        StarterJPA["core-starter-jpa<br/>(BaseEntity / 自動審計 / UserContext)"]
        StarterKafka["core-starter-kafka<br/>(Kafka 雙 Publisher / TraceId 透傳)"]
        StarterRabbit["core-starter-rabbitmq<br/>(Rabbit 延遲調度 / TTL+DLX)"]
        StarterID["core-starter-id<br/>(雪花發號 + DB 悲觀鎖流水號)"]
    end

    GitLab --> Runner --> Sonar & Nexus
    CoreBOM -.-> CoreCommon & StarterJPA & StarterKafka & StarterRabbit & StarterID
    StarterJPA --> CoreCommon
    StarterKafka --> CoreCommon
    StarterRabbit --> CoreCommon
    StarterID --> CoreCommon
```

---

## 三、專案模組架構盤點 (Module Inventory)

本專案採用 **Mono-Repository** 統一架構，包含 **6 大底層基礎設施中台模組 (`core-module`)** 以及 **1 個端到端業務驗證微服務 (`demo-service`)**：

### 1. 底層共用切片庫 (`core-module`)
坐落於 [core-module/](file:///d:/桌面/MonoRepository/infra-project/core-module/)，為發布至內部 Nexus 3 私庫的共用基礎設施庫（共劃分為 1 個聚合根工程 + 1 個版本治理 BOM + 5 個職責切片模組）：

| 模組名稱 | Maven 座標 (GAV) | 打包格式 | 技術依賴特徵 | 核心職責與導出元件 |
| :--- | :--- | :---: | :--- | :--- |
| **`core-module`** | `com.infra:core-module:1.0.0-SNAPSHOT` | `pom` | Maven Reactor 聚合 | 全模組編譯、外掛管控（JaCoCo、Javadoc、Surefire）、SonarQube 品質門禁與 Nexus Deploy 配置。 |
| **`core-bom`** | `com.infra:core-bom:1.0.0-SNAPSHOT` | `pom` | 無任何外部 Jar 依賴 | **版本治理中心**。集中宣告所有子模組版本，供下游專案在 `<dependencyManagement>` 引入，鎖定依賴版本。 |
| **`core-common`** | `com.infra:core-common:1.0.0-SNAPSHOT` | `jar` | 僅依賴 `slf4j-api`<br>*(100% Pure Java 21，零 Spring/JPA/Lombok)* | **領域契約核心**。<br>• 核心模型：`ApiResponse<T>`, `BaseEvent`, `DomainEvent`, `EventEnvelope<T>`, `DelayTaskEnvelope<T>`, `PageDataGottenResult<T>`<br>• 通用例外：`BaseException`, `CommonErrorCode`<br>• 發號演算法：`SnowflakeIdGenerator`（高效能雪花演算法核心）<br>• 契約 Ports：`DomainEventPublisherPort`, `MessagePublisherPort`, `DelayQueuePublisherPort`, `UserContextHolderPort`, `SnowflakeIdGeneratorPort`, `ContinuousSequenceGeneratorPort`。 |
| **`core-starter-jpa`** | `com.infra:core-starter-jpa:1.0.0-SNAPSHOT` | `jar` | Spring Data JPA<br>*(無 Kafka/RabbitMQ)* | **持久化審計切片**。<br>• 實體基底：`BaseEntity`（自動填入建立/更新時間與帳號、`@Version` 樂觀鎖）<br>• 倉庫基底：`BaseRepository<T, ID>`<br>• 自動配置：`JpaAuditAutoConfiguration`、`DefaultUserContextAdapter`。 |
| **`core-starter-kafka`** | `com.infra:core-starter-kafka:1.0.0-SNAPSHOT` | `jar` | Spring for Apache Kafka<br>*(無 JPA/RabbitMQ)* | **Kafka 訊息與事件發布切片**。<br>• 發送引擎：`InfraKafkaTemplate`（自動寫入 MDC `X-Trace-Id` 標頭）<br>• 領域事件適配器：`KafkaDomainEventPublisherAdapter`（自動映射 Aggregate ID 為分區鍵保序，支援 `publishAll`）<br>• 松散訊息適配器：`KafkaMessagePublisherAdapter`（支援單筆與批次 `publishAll`）<br>• 自動配置：`KafkaStarterAutoConfiguration`。 |
| **`core-starter-rabbitmq`**| `com.infra:core-starter-rabbitmq:1.0.0-SNAPSHOT` | `jar` | Spring AMQP / RabbitMQ<br>*(無 JPA/Kafka)* | **RabbitMQ 延遲調度切片**。<br>• 發送引擎：`InfraRabbitTemplate`（支援 TTL+死信交換機模式與 `x-delayed-message` 外掛模式，MDC 標頭透傳）<br>• 延遲佇列適配器：`RabbitDelayQueuePublisherAdapter`（實作 `DelayQueuePublisherPort`）<br>• 自動配置：`RabbitStarterAutoConfiguration`。 |
| **`core-starter-id`** | `com.infra:core-starter-id:1.0.0-SNAPSHOT` | `jar` | Spring JDBC / HikariCP<br>*(無 Kafka/RabbitMQ)* | **分散式主鍵與業務流水號發號切片**。<br>• 雪花主鍵適配器：`SnowflakeIdGeneratorAdapter`<br>• 連續流水號適配器：`DatabaseSequenceGeneratorAdapter`（基於行級悲觀排他鎖 `SELECT ... FOR UPDATE`，支援日重置與防斷號）<br>• 註冊宣告器：`@EnableInfraSequence`<br>• 自動配置：`IdGeneratorAutoConfiguration`。 |

### 2. 業務驗證微服務 (`demo-service`)
坐落於 [demo-service/](file:///d:/桌面/MonoRepository/infra-project/demo-service/)，為實踐六角架構與驗證私庫製品的範例微服務：

| 模組名稱 | Maven 座標 (GAV) | 打包格式 | 技術依賴特徵 | 核心職責與導出元件 |
| :--- | :--- | :---: | :--- | :--- |
| **`demo-service`** | `com.infra:demo-service:0.0.1-SNAPSHOT` | `jar` (可執行) | Spring Boot 4.1.0<br>引入 `core-bom` 及上述 5 大 starters，整合 H2/MySQL、Kafka、RabbitMQ | **DDD + CQRS 端到端實戰與私庫驗證微服務**。<br>• 領域層：純 Java 聚合根 `Task`、值物件 `TaskId`/`TaskNo`、領域事件 `TaskCreatedEvent`<br>• CQRS 寫端：`TaskCommandService`（雪花發號、DB 流水號、版本號維護、Kafka 事件發布）<br>• CQRS 讀端：`TaskQueryService`（Direct DB Projection 直接命中 `TaskGottenView` Record）<br>• EDA 與 DLQ：`TaskEventKafkaConsumer`（3 次退避重試後轉發 `task-events.DLT` 死信隊列）<br>• RabbitMQ 延遲拓撲：`demo.delay.ttl.queue` $\rightarrow$ `demo.delay.dlx` $\rightarrow$ `demo.delay.queue`<br>• 互動介面：OpenAPI 3 / Swagger UI (`:8080/swagger-ui.html`)。 |

---

## 四、目錄架構總覽

```text
infra-project/
├── docker-compose/                                 # DevOps 基礎設施容器編排
│   ├── docker-compose.yml                          # GitLab, Runner, SonarQube, Nexus 3, PostgreSQL, Kafka, RabbitMQ, MySQL
│   └── config.toml                                 # GitLab Runner 執行器配置 (網路: infra_devops_net)
│
├── doc/                                            # 完整的技術架構與指引文庫 (15 份手冊)
│   ├── 01-基礎設施架構/                            # 維運、容器網路、憑證、CI/CD 踩坑與製品查驗
│   ├── 02-後續開發設計/                            # 六角架構、雙 EDA 規格、模組工程詳解與下游引進指引
│   └── README.md                                   # 文件庫索引目錄
│
├── core-module/                                    # Spring Boot 4.1.0 多模組獨立工程根目錄 (Git 倉庫)
│   ├── pom.xml                                     # 聚合根 POM (配置 dependencyManagement 與發布外掛)
│   ├── settings.xml                                # 本機與 CI 容器環境 Maven Settings 脫敏設定
│   ├── .gitlab-ci.yml                              # 3 階段階梯流水線 (test -> quality -> deploy)
│   ├── core-bom/                                   # BOM 版本管理子模組 (pom.xml)
│   ├── core-common/                                # 100% 純 Java 領域契約與核心模型 (含雪花演算法、雙發號 Port、56 項測試)
│   ├── core-starter-jpa/                           # JPA 審計與基礎持久化切片 (含自動裝配與單元測試)
│   ├── core-starter-kafka/                         # Kafka 雙 Publisher 基礎設施切片 (含完整 README.md)
│   ├── core-starter-rabbitmq/                      # RabbitMQ 延遲調度基礎設施切片 (含單元測試)
│   └── core-starter-id/                            # 分散式雪花主鍵與 DB 連續流水號發號器 (含單元測試與完整 README.md)
│
└── demo-service/                                   # 本地端到端 DDD + CQRS 驗證微服務 (詳見 demo-service/README.md)
```

> [!NOTE]
> 關於 `demo-service` 的 DDD + CQRS 設計細節、Direct DB Projection、Kafka DLQ 重試機制與端到端 API 測試清單，請參閱專屬文件：[demo-service/README.md](file:///d:/桌面/MonoRepository/infra-project/demo-service/README.md)。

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

## 六、中台私庫與下游微服務的責任邊界規範 (Architectural Boundary)

為了確保微服務架構具備極高的**自主性、可維護性與低耦合度**，中台共用庫（`core-module`）與下游業務微服務（如 `order-service`、`payment-service` 等）必須遵循嚴格的架構邊界劃分：

```mermaid
flowchart LR
    subgraph PlatformBoundary ["中台私庫邊界 core-module"]
        direction TB
        P1["1. 抽象契約與標準 Port 介面<br/>(DomainEventPublisherPort, BaseRepository 等)"]
        P2["2. 純 Java 核心模型與演算法<br/>(BaseEvent, ApiResponse, SnowflakeIdGenerator)"]
        P3["3. 發送引擎與適配器模板<br/>(InfraKafkaTemplate, InfraRabbitTemplate, BaseEntity)"]
        P4["4. 非侵入式自動裝配<br/>(@ConditionalOnMissingBean 預設實作)"]
    end

    subgraph ServiceBoundary ["下游微服務邊界 Downstream Microservices"]
        direction TB
        S1["1. application.yml / 外部配置全權自理<br/>(Datasource, Kafka/RabbitMQ 位址, ThreadPool, Port)"]
        S2["2. 業務領域模型與 UseCase 實作<br/>(純業務 Aggregate Root, CommandService, QueryService)"]
        S3["3. 佇列拓撲與消費端策略配置<br/>(Consumer Group, Topic/Queue 定義, 重試退避, DLQ 路由)"]
        S4["4. 客製化 Bean 覆蓋<br/>(依業務替換 UserContextAdapter, 異常攔截器)"]
    end

    PlatformBoundary -.->|"提供標準元件與能力 (以私庫 Jar 形式引入)"| ServiceBoundary
```

### 邊界職責對照表：

| 維度 | 中台私庫 (`core-module`) 的職責範圍 | 下游業務微服務全權負責的事項 |
| :--- | :--- | :--- |
| **配置檔案 (`application.yml`)** | **不提供任何預設的連線位址或業務參數**。<br>僅定義設定項常數與配置屬性類（`@ConfigurationProperties`，如 `infra.id.snowflake.*`），避免強行覆蓋下游配置。 | **全權負責所有執行階段設定**：<br>• 資料庫連線池（Datasource URL, Pool Size）<br>• 訊息中間件位址（Kafka Bootstrap Servers, RabbitMQ Host）<br>• 服務連接埠、日誌級別、上下文路徑。 |
| **訊息消費端 (Consumers) 與佇列拓撲** | **僅提供生產端發送適配器 (Publisher Adapters)**：<br>• `KafkaDomainEventPublisherAdapter`<br>• `RabbitDelayQueuePublisherAdapter`<br>• 自動附加 MDC `X-Trace-Id` 標頭。 | **全權自主掌控消費端與拓撲**：<br>• 決定訂閱的 Topic、Consumer Group ID<br>• 宣告交換機與佇列綁定（Exchange, Queue, Binding）<br>• 自行配置消費異常重試次數（`DefaultErrorHandler`）、退避策略與死信路由（DLQ / DLT）。 |
| **領域模型與業務邊界** | **僅提供純領域契約基底**：<br>• `BaseEvent`、`DomainEvent`、`ApiResponse<T>`<br>• 抽象 Outbound Ports（純 Java 介面）。 | **全權自主定義業務 Aggregate 與業務規則**：<br>• 領域聚合根、值物件、領域事件實體<br>• Command / Query 業務調度流程<br>• 嚴格遵守工作區 AGENTS.md 規範。 |
| **持久化與審計** | **提供通用持久化基礎類與審計攔截**：<br>• `BaseEntity`（`createdAt`, `createdBy`, `@Version`）<br>• 預設使用者上下文適配器（`DefaultUserContextAdapter`）。 | **全權自建資料庫綱要與業務 Entity**：<br>• 繼承 `BaseEntity` 建立業務實體（如 `OrderJpaEntity`）<br>• 依業務情境實作具備自定義使用者識別的 `UserContextHolderPort`。 |
| **組裝與依賴治理** | **提供 `core-bom` 統一管控所有子模組版本**。 | **按需引入切片模組**：<br>• 嚴禁整包盲目引入，杜絕依賴膨脹（如無延遲調度需求則不應引入 `core-starter-rabbitmq`）。 |

---

## 七、下游業務微服務如何快速引入？

業務微服務（如 `order-service`、`payment-service`）欲引入本中台製品，請依照以下標準步驟進行：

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
透過 `core-bom` 管理版本，直接按需引入切片，**嚴禁硬編碼版本號**：
```xml
<!-- 1. 引入 BOM 鎖定中台依賴版本 -->
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>com.infra</groupId>
            <artifactId>core-bom</artifactId>
            <version>1.0.0-SNAPSHOT</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<!-- 2. 按需引入切片 (無需填寫 version) -->
<dependencies>
    <dependency>
        <groupId>com.infra</groupId>
        <artifactId>core-common</artifactId>
    </dependency>
    <dependency>
        <groupId>com.infra</groupId>
        <artifactId>core-starter-jpa</artifactId>
    </dependency>
    <dependency>
        <groupId>com.infra</groupId>
        <artifactId>core-starter-kafka</artifactId>
    </dependency>
    <dependency>
        <groupId>com.infra</groupId>
        <artifactId>core-starter-rabbitmq</artifactId>
    </dependency>
    <dependency>
        <groupId>com.infra</groupId>
        <artifactId>core-starter-id</artifactId>
    </dependency>
</dependencies>
```

### 3. 在業務微服務中編寫其專屬的 `application.yml`
微服務應自行指定其環境的連線資訊，中台私庫將依據下列設定自動啟動底層能力：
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

# 中台模組專屬屬性配置 (按需覆蓋預設值)
infra:
  id:
    snowflake:
      worker-id: 1
      datacenter-id: 1
```

---

## 八、CI/CD 流水線與品質保證

本專案底層庫配置全自動化 CI/CD 流水線（位於 [core-module/.gitlab-ci.yml](file:///d:/桌面/MonoRepository/infra-project/core-module/.gitlab-ci.yml)）：

1. **Stage 1: `build-and-test`**：
   - 執行 `mvn clean test`，全模組 **56 項單元測試 100% 通過（0 Failures, 0 Errors）**。
   - 快取編譯產物及 JaCoCo XML 覆蓋率報告（`target/site/jacoco/jacoco.xml`）。
2. **Stage 2: `sonarqube-check`**：
   - 自動將位元組碼與覆蓋率報告投遞至 SonarQube，進行代碼異味、漏洞與門禁檢查（**Quality Gate Status: PASSED**）。
3. **Stage 3: `deploy-snapshot` / `deploy-release`**：
   - 推送至 `dev` 分支自動發布 `1.0.0-SNAPSHOT` 至 Nexus 的 `maven-snapshots` 倉庫。
   - 建立正式 Git Tag（如 `v1.0.0`）自動發布正式版至 Nexus 的 `maven-releases` 倉庫。

詳細維運指引與故障排除請參閱 [doc/README.md](file:///d:/桌面/MonoRepository/infra-project/doc/README.md) 技術文件庫。

---

## 九、待辦清單與技術儲備規劃 (Backlog)

為了持續完善企業級基礎設施中台能力，滿足下游業務微服務在非結構化資料儲存、商業報表處理與文件輸出等場景的需求，後續規劃逐步擴充並發布以下切片庫製品至 Nexus 私庫：

| 儲備模組名稱 (規劃中) | 預計 Maven 座標 | 技術選型 / 核心能力 | 解決的業務痛點與應用場景 |
| :--- | :--- | :--- | :--- |
| **`core-starter-blob`** | `com.infra:core-starter-blob` | S3 API / MinIO / 阿里雲 OSS / Azure Blob<br>• 定義通用 `BlobStoragePort`<br>• 自動切換底層儲存引擎<br>• 支援預簽名 URL (Presigned URL) 上傳下載與分塊傳輸 | 解決微服務在圖片、音視頻、大檔案附件上傳時對特定雲廠商 SDK 的強耦合，提供統一、防腐且可抽換的物件儲存能力。 |
| **`core-starter-excel`** | `com.infra:core-starter-excel` | EasyExcel / Apache POI 封裝<br>• 定義 `ExcelExportPort` 與 `ExcelImportPort`<br>• 基於 SAX 模型之低記憶體串流讀寫<br>• 動態表頭、註解式樣式與校驗機制 | 解決傳統 POI 讀寫百萬級龐大資料時容易觸發 OOM（記憶體溢出）的問題，提供極致效能的非同步匯入、匯出與分頁寫入模板。 |
| **`core-starter-pdf`** | `com.infra:core-starter-pdf` | OpenHTMLtoPDF / iText / PDFBox<br>• 定義 `PdfGeneratorPort`<br>• 支援 Thymeleaf / Freemarker HTML 模板渲染轉 PDF<br>• 內建中文字型快取、水印疊加與電子簽章整合 | 滿足電子發票、出貨合約、對帳單、業務證書等高度客製化排版的文件自動生成與簽署需求。 |

### 擴充設計準則：
1. **依循六角架構與 DDD 防腐規範**：抽象契約 Port 介面下沉至 `core-common`（純 Java），具體技術實作封裝於各 `core-starter-*`，下游微服務僅依賴 Port 介面進行依賴注入。
2. **統一納入 BOM 治理**：所有新增模組將同步於 `core-bom` 集中宣告版本，確保企業依賴版本一致性。
3. **CI/CD 自動化檢測與發布**：維持現行 GitLab CI/CD 標準，全模組單元測試、JaCoCo 覆蓋率、SonarQube 掃描通過後自動發布至 Nexus 3 私庫。
