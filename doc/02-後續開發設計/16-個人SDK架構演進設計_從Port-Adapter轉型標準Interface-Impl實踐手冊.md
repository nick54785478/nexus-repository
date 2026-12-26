# 16 - 個人 SDK 架構演進設計：精簡六角形 SDK 範本 (Lean Hexagonal SDK) 實踐手冊

> **文件狀態**：架構決策規格書 — **全系列 4 個 Starter 統一對齊版**  
> **適用範圍**：`blcpgt-infra-sdk` 全系列模組及未來 Backlog 擴充模組（Blob / Excel / PDF）  
> **前置演進**：承接手冊 `13`（各子模組工程詳解），正式定案個人 SDK 子模組內部的**「精簡六角形架構範本（Lean Hexagonal SDK Template）」**，兼顧 DDD / 六角形心智模型一致性與零多餘轉發層的極簡設計。

---

## 一、演進背景與架構決策 (ADR)

### 1. 個人 SDK 定位與三大目標
1. **個別按需引入（Standalone Slicing）**：全部 4 個能力 Starter（`id` / `jpa` / `kafka` / `rabbitmq`）皆達成 **100% 獨立切片、零 `blcpgt-infra-core` 依賴**，微服務需要什麼能力就只引入對應 Starter。
2. **共用核心極簡化（Lean Core）**：`blcpgt-infra-core` 僅承載跨所有微服務的純 Java 共用物件（`ApiResponse`、`PageDataGottenResult`、`BaseEvent`、`BaseException`、`CommonErrorCode`），不隨技術模組擴充而膨脹。
3. **心智模型統一且零冗餘包裝**：團隊／個人核心熟悉 DDD 與六角形架構（Hexagonal Architecture），因此子模組內部**統一採用精簡六角形分層目錄（`iface` / `application` / `infra` / `config`）**，同時嚴格消除過去的多餘轉發層（`Adapter -> Template -> Client`），確保 1 對 1 精簡落地。

### 2. 三條「精簡六角形 SDK」設計紅線
1. **只留必要分層，絕不硬湊空殼**：
   - SDK 子模組沒有業務聚合根，**不建立空殼 `domain/` 或 `service/` 層**。
   - `infra/adapter/` 直接 1 對 1 實作 `application/port/`，禁止出現只做單行轉發的中間 `Template` 包裝層。
2. **公開契約零底層框架洩漏**：
   - `application/port/` 與 `application/contract/` 對外方法簽名僅使用純 Java 型別或模組契約物件，不得洩漏 Kafka `SendResult`、RabbitMQ `Message` 或 Spring Web `MultipartFile` 等底層物件。
3. **全數支援 `@ConditionalOnMissingBean` 與下游自主權**：
   - 所有自動裝配的 `application/port/` 預設實作皆須標註 `@ConditionalOnMissingBean`，允許下游無痛覆蓋。
   - 消費端拓撲（如 `@KafkaListener` 的 Topic、GroupId、併發度、DLT）全權交由下游微服務掌控；SDK 僅透過 `iface/` 提供技術無關基底（如 `BaseEventHandler` 封裝反序列化、MDC 還原與冪等擴充點）。

---

## 二、精簡六角形 SDK 標準目錄範本

所有現有與未來新增的 `blcpgt-infra-starter-*` 子模組，皆統一採用以下分層目錄規範（僅建立該模組實際需要的子目錄）：

```text
com.blcpgt.sdk.<module>
├── iface/                          # 外部入口／消費基底（可選，例如 BaseEventHandler）
├── application/
│   ├── port/                       # 對外暴露能力介面 / SPI 擴充點（例如 KafkaMessagePublisher, IdGenerator, UserContextProvider）
│   └── contract/                   # 模組專屬契約物件 Event / Command / Dto（可選，例如 BaseEvent, EventMessage, DelayTaskEnvelope）
├── infra/
│   ├── adapter/                    # 底層技術實作類（直接 1 對 1 實作 application.port，零多餘轉發層）
│   └── persistence/                # 資料庫持久化元件（僅需 DB 的模組建立）
│       ├── entity/                 # ORM 實體 / MappedSuperclass（如 BaseEntity, Sequence）
│       └── repository/             # Spring Data Repository 基底（如 BaseRepository）
└── config/                         # The Dirtiest Layer：@AutoConfiguration、@ConfigurationProperties、Registrar
```

---

## 三、微服務與個人 SDK 的協作邊界圖

```mermaid
flowchart LR
    subgraph Microservice ["下游業務微服務 嚴格 DDD 六角形架構"]
        direction TB
        Domain["Domain Layer<br/>(Pure Java Aggregate / BaseEvent / BaseException)"]
        AppPort["Application Layer<br/>(UseCase / 業務 Outbound Port)"]
        InfraAdapter["Infrastructure Layer<br/>(業務 Adapter / JPA Entity)"]

        AppPort --> Domain
        InfraAdapter -.->|實作業務 Port| AppPort
    end

    subgraph PersonalSDK ["blcpgt-infra-sdk 精簡六角形 SDK 範本"]
        direction TB
        Core["blcpgt-infra-core<br/>(純 Java 共用模型: ApiResponse / BaseEvent / PageDataGottenResult / BaseException)"]

        subgraph Starters ["各獨立能力 Starter 按需個別引入"]
            SdkPort["application/port + contract + iface<br/>(IdGenerator, KafkaMessagePublisher, RabbitDelayPublisher, UserContextProvider, BaseEventHandler)"]
            SdkAdapter["infra/adapter + infra/persistence<br/>(SnowflakeIdGenerator, KafkaMessagePublisherImpl, RabbitDelayPublisherImpl, BaseEntity)<br/>@ConditionalOnMissingBean 自動裝配"]
            SdkAdapter -.->|implements| SdkPort
        end
    end

    Domain -.->|僅依賴純 Java 模型| Core
    InfraAdapter -->|嚴格防腐模式: 呼叫 SDK Port| SdkPort
    AppPort -.->|輕量專案模式: 可直接注入 SDK Port| SdkPort
```

---

## 四、全系列 4 個 Starter 統一對齊清單

### 1. `blcpgt-infra-starter-kafka`（標竿範本）

```text
com.blcpgt.sdk.kafka
├── iface/
│   └── BaseEventHandler.java               # 消費端單一抽象基底（Template Method：JSON 反序列化 + MDC + 冪等擴充預留）
├── application/
│   ├── port/
│   │   └── KafkaMessagePublisher.java      # 對外發布介面（約束 <E extends BaseEvent> + default 重載）
│   └── contract/
│       └── EventMessage.java               # 標準事件聚合封裝 Record（共用 core.BaseEvent）
├── infra/
│   └── adapter/
│       └── KafkaMessagePublisherImpl.java  # 實作 KafkaMessagePublisher（聚合中繼資料 + Jackson 3 轉 JSON + MDC Header）
└── config/
    ├── KafkaSdkAutoConfiguration.java
    └── KafkaSdkProperties.java
```

### 2. `blcpgt-infra-starter-rabbitmq`

```text
com.blcpgt.sdk.rabbitmq
├── application/
│   ├── port/
│   │   └── RabbitDelayPublisher.java       # 對外延遲調度介面（約束 <E extends BaseEvent>）
│   └── contract/
│       └── DelayTaskEnvelope.java          # 延遲任務標準外殼（實作 core.BaseEvent）
├── infra/
│   └── adapter/
│       ├── RabbitDelayPublisherImpl.java         # AMQP 0.9.1 Adapter（RabbitTemplate + TTL+DLX / 外掛 + MDC X-Trace-Id）
│       └── RabbitAmqp10DelayPublisherImpl.java   # AMQP 1.0 Adapter（spring-rabbitmq-client RabbitAmqpTemplate，可配置切換）
└── config/
    ├── RabbitSdkAutoConfiguration.java
    └── RabbitSdkProperties.java
```

### 3. `blcpgt-infra-starter-jpa`

```text
com.blcpgt.sdk.jpa
├── application/
│   └── port/
│       └── UserContextProvider.java        # 對外 SPI 擴充介面（取得當前操作者 ID / Username / TenantId）
├── infra/
│   ├── adapter/
│   │   └── UserContextProviderImpl.java    # 預設降級實作（回傳配置 default-user，下游可覆蓋）
│   └── persistence/
│       ├── entity/
│       │   └── BaseEntity.java             # 審計實體父類（id, createdAt, updatedAt, createdBy, updatedBy）
│       └── repository/
│           └── BaseRepository.java         # 泛型基礎倉儲（JpaRepository + JpaSpecificationExecutor）
└── config/
    ├── JpaSdkAutoConfiguration.java
    └── JpaSdkProperties.java
```

### 4. `blcpgt-infra-starter-id`

```text
com.blcpgt.sdk.id
├── application/
│   └── port/
│       ├── IdGenerator.java                # 分散式 64-bit 雪花主鍵介面
│       └── SequenceGenerator.java          # 資料庫單調連續業務流水號介面
├── infra/
│   ├── adapter/
│   │   ├── SnowflakeIdGenerator.java       # 實作 IdGenerator（純 Java 雪花演算法 + NTP 回撥防禦）
│   │   └── DatabaseSequenceGenerator.java  # 實作 SequenceGenerator（EntityManager 行級悲觀鎖 + 日重置）
│   └── persistence/
│       └── entity/
│           ├── Sequence.java               # 取號實體（@Table(name = "infra_sequence")）
│           └── SequencePrimaryKey.java     # 複合主鍵（@Embeddable: bizCode, tenantId）
└── config/
    ├── IdSdkAutoConfiguration.java
    ├── IdSdkProperties.java
    ├── EnableInfraSequence.java
    └── SequenceEntityRegistrar.java        # 註冊 com.blcpgt.sdk.id.infra.persistence.entity 至 EntityScan
```

---

## 五、未來 Backlog 模組標準設計樣板

後續新增的三大儲備模組，從第一天起即直接套用本手冊的「**獨立切片 + 精簡六角形 SDK 範本**」規範：

| 模組名稱 | `application/port/` | `application/contract/` | `infra/adapter/` |
| :--- | :--- | :--- | :--- |
| **`blcpgt-infra-starter-amqp`** | `AmqpMessagePublisher`<br>`BaseAmqpEventHandler` (`iface/`) | 共用 `core.BaseEvent` / `EventMessage` | `AmqpMessagePublisherImpl`（Spring Boot 4.2 `AmqpClient` / 通用 AMQP 1.0） |
| **`blcpgt-infra-starter-blob`** | `BlobStorageClient`<br>`BlobKeyNamingStrategy` (SPI) | `BlobObjectMetadata`<br>`UploadBlobCommand` | `S3BlobStorageClient`<br>`LocalBlobStorageClient` |
| **`blcpgt-infra-starter-excel`** | `ExcelExporter`<br>`ExcelImporter`<br>`ExcelRowValidator<T>` (SPI) | `ExcelExportResult`<br>`ExcelImportResult` | `EasyExcelExporter`<br>`EasyExcelImporter` |
| **`blcpgt-infra-starter-pdf`** | `PdfGenerator`<br>`PdfWatermarkProcessor` (SPI) | `PdfRenderCommand` | `OpenHtmlPdfGenerator` |

---

## 六、落地檢核清單 (Execution Checklist)

- [x] `blcpgt-infra-starter-kafka` 轉型精簡六角形結構（`iface` + `application/port` + `application/contract` + `infra/adapter` + `config`）
- [x] `blcpgt-infra-starter-rabbitmq` 對齊精簡六角形結構
- [x] `blcpgt-infra-starter-jpa` 對齊精簡六角形結構
- [x] `blcpgt-infra-starter-id` 對齊精簡六角形結構（含 `SequenceEntityRegistrar` 掃描路徑更新）
- [x] `demo-service` 全量對齊新套件路徑並通過 `mvn clean install` 與 `mvn clean test`
