# `demo-service` (Nexus 私庫整合測試、DDD + CQRS 實戰與 OpenAPI 驗證微服務)

`demo-service` 是一個依據 **DDD（領域驅動設計）**、**CQRS（命令查詢職責分離）** 與 **六角形架構（Ports & Adapters / Clean Architecture）** 打造的標準下游業務微服務範例工程。

本專案的核心目標在於**完整示範並即時驗證**如何自內部 **Nexus 3 私有製品庫 (`http://localhost:8081`)** 引入個人基礎設施 SDK（`blcpgt-infra-bom`、`blcpgt-infra-core`、`blcpgt-infra-starter-web`、`blcpgt-infra-starter-id`、`blcpgt-infra-starter-jpa`、`blcpgt-infra-starter-kafka`、`blcpgt-infra-starter-rabbitmq`），並提供具備 **OpenAPI 3 / Swagger UI** 的視覺化互動控制台，讓開發者與架構師能一鍵呼叫 API 驗證私庫的全鏈路追蹤、統一異常攔截、發號、審計、雙 EDA 訊息發布、CQRS 讀端直接投影 (Direct DB Projection) 與 Kafka DLQ 重試隔離能力。

> [!IMPORTANT]
> `demo-service` 為本地端到端實戰與驗證工程，僅供本地開發除錯與架構參考，**嚴禁推送到遠端 Git 倉庫**。
>
> **分模組 API 測試情境手冊與腳本**：
> - Demo 綜合業務（Task / Kafka / ID / RabbitMQ 基礎）：[01-Demo綜合業務API測試情境手冊.md](./doc/01-Demo綜合業務API測試情境手冊.md)
> - RabbitMQ 雙協議獨立測試：[02-RabbitMQ子模組API測試情境手冊.md](./doc/02-RabbitMQ子模組API測試情境手冊.md)
> - Redis 鎖／高併發／限流／JPA 紀錄表測試：[03-Redis子模組API測試情境手冊.md](./doc/03-Redis子模組API測試情境手冊.md)
> - Redis API 自動化驗證腳本：[test-redis-sample-api.ps1](./scripts/test-redis-sample-api.ps1) ｜ IntelliJ HTTP Client：[redis-sample-api.http](./scripts/redis-sample-api.http)

---

## 一、架構全景與技術特性

```mermaid
flowchart TB
    subgraph DownstreamService ["demo-service 業務微服務 :8080"]
        subgraph PresentationLayer ["表現層 Inbound Adapters"]
            TaskCtrl["TaskController<br/>(/api/v1/tasks)"]
            IdCtrl["IdGeneratorTestController<br/>(/api/v1/id-test)"]
            RabbitCtrl["RabbitMqTestController<br/>(/api/v1/rabbitmq-test)"]
            KafkaCons["TaskEventKafkaConsumer<br/>(一般消費 + DLT 死信消費)"]
            RabbitCons["RabbitDelayTestConsumer<br/>(延遲到期消費)"]
        end

        subgraph ApplicationLayer ["應用層 CQRS & Ports"]
            TaskCmdSvc["TaskCommandService<br/>(寫入命令協調)"]
            TaskQrySvc["TaskQueryService<br/>(Direct DB Projection 讀取)"]
            TaskGottenView["TaskGottenView Record<br/>(CQRS 讀端 Projection)"]
        end

        subgraph DomainLayer ["領域層 Pure Java 21"]
            TaskRoot["Task Aggregate Root<br/>(自帶 Version 管理 / 領域事件)"]
            TaskEvents["TaskCreatedEvent / TaskCompletedEvent"]
        end

        subgraph InfraLayer ["基礎設施層 Outbound Adapters"]
            TaskRepoAdapt["TaskRepositoryAdapter"]
            TaskQryAdapt["TaskQueryRepositoryAdapter"]
            TaskJpaRepo["TaskJpaRepository<br/>(JPQL SELECT new TaskGottenView)"]
        end
    end

    subgraph NexusRegistry ["Nexus 3 私有製品庫 Port 8081"]
        PublicGroup["maven-public 統一端點"]
        SnapRepo["maven-snapshots<br/>(blcpgt-infra-starter-id, blcpgt-infra-starter-jpa 等)"]
        PublicGroup --> SnapRepo
    end

    subgraph Middleware ["本地中間件 Docker Compose"]
        KafkaBroker["Kafka :9092<br/>(Topic: task-events, task-events.DLT)"]
        RabbitBroker["RabbitMQ :5672<br/>(demo.delay.ttl.queue -> demo.delay.queue)"]
        DB["H2 In-Memory (MySQL 方言相容)"]
    end

    DownstreamService -.->|Maven 依賴注入| PublicGroup

    TaskCtrl --> TaskCmdSvc & TaskQrySvc
    IdCtrl -.-> DownstreamService
    RabbitCtrl -.-> RabbitBroker

    TaskCmdSvc --> TaskRoot
    TaskCmdSvc --> TaskRepoAdapt --> DB
    TaskCmdSvc -.->|發布領域事件| KafkaBroker

    KafkaBroker --> KafkaCons
    KafkaCons -.->|觸發完成命令| TaskCmdSvc

    RabbitBroker -.->|TTL 到期死信路由| RabbitCons

    TaskQrySvc --> TaskQryAdapt --> TaskJpaRepo --> TaskGottenView
```

### 核心特性清單：
1. **CQRS 雙軌設計**：
   - **Command Side**：`TaskCommandService` 協調純 Java 聚合根 `Task`，嚴格維護領域版本號（`version`），並透過 JPA 樂觀鎖與審計監聽進行實體持久化，隨後發布 Kafka `TaskCreatedEvent`。
   - **Query Side (Direct DB Projection)**：`TaskQueryService` 徹底繞過 Aggregate 聚合根組裝，透過 `TaskJpaRepository` 的 JPQL Constructor Expression 直接命中資料庫欄位並投影至不可變的 `TaskGottenView` Record，具備極致的高效讀取效能。
2. **Kafka EDA 閉環、重試與 DLQ 隔離**：
   - 消費端配置 `DefaultErrorHandler` 與 `DeadLetterPublishingRecoverer`。
   - 遭遇非暫態異常（如 `TaskNotFoundException`）在退避重試 3 次（間隔 1000ms）後，自動投遞至 `task-events.DLT`，由 `onTaskCreatedDlt` 消費死信並告警，不阻塞正常分區。
3. **RabbitMQ 延遲調度拓撲 (TTL + DLX)**：
   - 專門的延遲消息發送與消費拓撲：訊息投遞至無消費者的 `demo.delay.ttl.queue` 暫存倒數，過期後經 `demo.delay.dlx` 路由至 `demo.delay.queue`，由 `RabbitDelayTestConsumer` 消費。
4. **雙發號體系**：
   - `blcpgt-infra-starter-id` 提供之 64-bit 雪花算法（分散式主鍵）與資料庫行級悲觀排他鎖（跨日重置連續流水號，如 `TSK-20261130-000001`）。

---

## 二、如何配置 Maven settings.xml 解決 401 Unauthorized 認證問題

### 1. 為什麼會出現 401 Unauthorized？
Maven 的標準安全規範**嚴格禁止在 `pom.xml` 中寫入帳號密碼**。當 Nexus 私庫關閉了匿名存取（Anonymous Access）時，若開發者本地 Maven 未提供認證憑證，向 Nexus 拉取 `blcpgt-infra-bom` 等製品時便會被 Nexus 阻斷並回傳 `status code: 401, reason phrase: Unauthorized (401)`。

本專案已在根目錄下內建了一份現成的 [settings.xml](./settings.xml)，預設綁定內部專用讀取帳號 `ci-deployer:password123`。

### 2. 推薦解決方案：
- **在 IntelliJ IDEA 中直接指定專案的 `settings.xml`**：
  1. 開啟 **Settings** (`Ctrl + Alt + S`) $\rightarrow$ **Build, Execution, Deployment** $\rightarrow$ **Build Tools** $\rightarrow$ **Maven**。
  2. 勾選 **User settings file** 的 **Override**。
  3. 選擇 `demo-service/settings.xml`。
  4. 重新載入 Maven（點選 Maven 面板左上角 🔄 **Reload All Maven Projects**）即可順利拉取私庫製品。

### 3. 如何驗證配置成功？
若想確認 IDEA 是否正確透過專案的 `settings.xml` 讀取 Nexus 私庫：
1. **檢查本地全域環境**：確保本機全域 `~/.m2/settings.xml` 中未配置 Nexus 資訊（或為乾淨空白設定）。
2. **觀察 IDEA 依賴解析**：在 IDEA Maven 面板點選 🔄 **Reload All Maven Projects**，觀察底部 **Build / Sync** 控制台日誌，顯示綠色勾勾 `BUILD SUCCESS`，且程式碼中引用 `com.blcpgt.sdk.*` 無任何紅字即表示成功。
3. **執行 Lifecycle 編譯驗證**：在 Maven 面板展開 `demo-service` $\rightarrow$ **Lifecycle**，雙擊 **`clean`** 後雙擊 **`compile`**，控制台輸出 `[INFO] BUILD SUCCESS` 即驗證完成。

---

## 三、DDD 與六角分層工程結構

本專案嚴格遵循工作區規範（`AGENTS.md`），落實垂直切片與嚴格命名約定：

```text
demo-service/
├── pom.xml                                     # 引入 blcpgt-infra-bom 與各 Starter 切片，配置 maven-public 倉庫
├── settings.xml                                # 專用 Nexus 認證設定
├── src/main/resources/
│   ├── application.yml                         # 主入口共用設定（Server / H2 / JPA / Swagger，透過 spring.profiles.active 單一切換子模組）
│   ├── application-demo.yml                    # Profile: demo（完整 Demo：ID / JPA / Kafka / RabbitMQ）
│   └── application-rabbitmq.yml                # Profile: rabbitmq（獨立驗證 RabbitMQ 雙協議 AMQP 0.9.1 / 1.0，停用 Kafka Listener）
└── src/main/java/com/infra/
    ├── DemoApplication.java                    # 啟動類 (@SpringBootApplication，置於共同根套件自動掃描 com.infra.*)
    ├── rabbitmq/                               # 【獨立 RabbitMQ 雙協議六角範例 (AMQP 0.9.1 / AMQP 1.0)】
    │   ├── application/
    │   │   ├── contract/                       # 整合 Command / Result DTO / BaseEvent 契約物件
    │   │   ├── port/in/                        # DispatchDelaySampleUseCase
    │   │   ├── port/out/                       # DelaySamplePublisherPort (隔離底層 MQ SDK)
    │   │   └── service/                        # RabbitDelaySampleCommandService
    │   ├── infrastructure/adapter/             # RabbitDelaySamplePublisherAdapter (橋接 SDK RabbitDelayPublisher)
    │   ├── presentation/                       # RabbitSampleController / Assembler / Resources / RabbitDelaySampleConsumer
    │   └── config/                             # RabbitSampleTopologyConfig (sample.delay.ttl.queue -> sample.delay.queue)
    └── demo/
        ├── domain/task/                        # 【DDD 領域層 (Pure Java, 零框架, 零 Lombok)】
    │   ├── aggregate/
    │   │   ├── root/
    │   │   │   └── Task.java                   # 任務聚合根 (封裝狀態不變性 Invariants，嚴守版本號)
    │   │   └── vo/
    │   │       ├── TaskId.java                 # 主鍵值物件 (雪花 64-bit Long)
    │   │       ├── TaskNo.java                 # 單號值物件 (格式如 TSK-20261130-000001)
    │   │       └── TaskStatus.java             # 狀態枚舉 (PENDING, PROCESSING, COMPLETED, CANCELLED)
    │   ├── event/
    │   │   ├── TaskCreatedEvent.java           # 領域事件 (N + Ved + Event，繼承 BaseEvent)
    │   │   └── TaskCompletedEvent.java
    │   └── exception/
    │       ├── TaskNotFoundException.java      # 領域例外 (繼承 BaseException)
    │       └── TaskInvalidOperationException.java
    │
    ├── application/                            # 【應用層 (CQRS, UseCases, Ports, Services, Views)】
    │   ├── command/
    │   │   ├── CreateTaskCommand.java          # 命令物件 (V + N + Command)
    │   │   └── CompleteTaskCommand.java
    │   ├── query/
    │   │   └── GetTaskQuery.java               # 查詢物件 (V + N + Query)
    │   ├── port/
    │   │   ├── in/                             # Inbound Ports (... + UseCase)
    │   │   │   ├── CreateTaskUseCase.java
    │   │   │   ├── CompleteTaskUseCase.java
    │   │   │   └── GetTaskUseCase.java
    │   │   └── out/                            # Outbound Ports (... + Port)
    │   │       ├── TaskRepositoryPort.java     # 寫端聚合根持久化合約
    │   │       └── TaskQueryRepositoryPort.java# 讀端 Projection 查詢合約
    │   ├── service/
    │   │   ├── TaskCommandService.java         # 寫端服務 (協調 Aggregate、發號器與 Kafka)
    │   │   └── TaskQueryService.java           # 讀端服務 (Direct DB Projection 直連資料庫)
    │   ├── view/
    │   │   └── TaskGottenView.java             # CQRS 讀端不可變 Record 投影 (N + Gotten + View)
    │   └── assembler/
    │       └── TaskDtoAssembler.java           # 領域實體與 DTO 轉換器
    │
    ├── infrastructure/                         # 【基礎設施層 (Outbound Adapters)】
    │   ├── persistence/task/
    │   │   ├── entity/
    │   │   │   └── TaskJpaEntity.java          # 繼承中台 BaseEntity (自帶 createdAt, createdBy 審計與版本)
    │   │   └── repository/
    │   │       └── TaskJpaRepository.java      # 繼承 BaseRepository，提供 JPQL SELECT new TaskGottenView
    │   └── adapter/
    │       ├── TaskRepositoryAdapter.java      # 實作 TaskRepositoryPort (Outbound Adapter)
    │       └── TaskQueryRepositoryAdapter.java # 實作 TaskQueryRepositoryPort (Outbound Adapter)
    │
    ├── presentation/                           # 【表現層 (Inbound Adapters / Controllers)】
    │   ├── rest/
    │   │   ├── TaskController.java             # 任務核心業務 API
    │   │   ├── IdGeneratorTestController.java  # blcpgt-infra-starter-id 雙發號能力獨立測試 API
    │   │   └── RabbitMqTestController.java     # blcpgt-infra-starter-rabbitmq 延遲訊息獨立測試 API
    │   ├── consumer/
    │   │   ├── TaskEventKafkaConsumer.java     # Kafka 領域事件消費 (含 onTaskCreated 與 onTaskCreatedDlt)
    │   │   └── RabbitDelayTestConsumer.java    # RabbitMQ 延遲到期消費
    │   ├── resource/
    │   │   ├── in/
    │   │   │   ├── CreateTaskResource.java     # 請求載體 (V + N + Resource，純資料載體)
    │   │   │   └── SendDelayMessageResource.java
    │   │   └── out/
    │   │       ├── TaskCreatedResource.java    # 響應載體 (N + Ved + Resource)
    │   │       ├── TaskRetrievedResource.java
    │   │       ├── DelayMessageSentResource.java
    │   │       └── IdGeneratedResource.java
    │   └── assembler/
    │       └── TaskResourceAssembler.java      # 表現層 Resource 與應用層 Command/DTO 轉換器
    │
    └── config/                                 # 【配置層 (The Dirtiest Layer)】
        ├── OpenApiConfig.java                  # OpenAPI 3 / Swagger 規格設定
        ├── KafkaConsumerConfig.java            # Kafka DefaultErrorHandler + DLQ 死信路由配置
        └── RabbitMqConfig.java                 # RabbitMQ TTL 暫存隊列與 DLX 死信交換機配置
        # (TraceIdFilter 與 GlobalExceptionHandler 已收斂至 blcpgt-infra-starter-web 自動裝配)
```

---

## 四、如何啟動服務與檢驗 OpenAPI / Swagger UI

### 1. 啟動微服務
```bash
cd demo-service
mvn spring-boot:run
```
*(本服務預設整合內嵌式 H2 資料庫與 MySQL 方言相容模式，無須配置外部資料庫即可直接秒級啟動。)*

### 2. 開啟 Swagger UI 控制台
微服務啟動成功後，以瀏覽器開啟：
- 👉 **Swagger UI 介面：[http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)**  
- 👉 **OpenAPI JSON 規格端點：[http://localhost:8080/v3/api-docs](http://localhost:8080/v3/api-docs)**
- 👉 **H2 資料庫控制台：[http://localhost:8080/h2-console](http://localhost:8080/h2-console)** (JDBC URL: `jdbc:h2:mem:demo_db`, User: `sa`)

---

## 五、核心 API 端點與 cURL 測試清單

### 1. 任務管理 API (`TaskController` - `/api/v1/tasks`)
驗證：Snowflake ID + DB 流水號 + JPA 自動審計 + Pure Java 聚合根版本維護 + Kafka 事件閉環。

```bash
# 1. 建立任務 (自動發號並發布 Kafka TaskCreatedEvent)
curl -X POST http://localhost:8080/api/v1/tasks \
  -H "Content-Type: application/json" \
  -d '{"title":"驗證基礎設施測試","description":"驗證 Nexus 私庫發號器、JPA 審計與雙 EDA 整合"}'

# 2. 依 TaskId 查詢任務 (CQRS Direct DB Projection - TaskGottenView)
curl -X GET http://localhost:8080/api/v1/tasks/385403844634460160

# 3. 手動完成任務 (驗證狀態變更與樂觀鎖版本號 increment)
curl -X PUT http://localhost:8080/api/v1/tasks/385403844634460160/complete
```

### 2. 雙發號體系測試 API (`IdGeneratorTestController` - `/api/v1/id-test`)
驗證：雪花演算法高併發 ID vs 資料庫行級悲觀鎖連續流水號。

```bash
# 1. 測試分散式雪花 ID
curl -X GET http://localhost:8080/api/v1/id-test/snowflake

# 2. 測試連續業務流水號 (格式: PREFIX-YYYYMMDD-000001)
curl -X GET "http://localhost:8080/api/v1/id-test/sequence?businessType=TSK"
```

### 3. RabbitMQ 延遲訊息測試 API (`RabbitMqTestController` - `/api/v1/rabbitmq-test`)
驗證：RabbitMQ TTL + 死信交換機 (DLX) 到期後自動由 `RabbitDelayTestConsumer` 消費。

```bash
# 發送 15 秒延遲訊息
curl -X POST http://localhost:8080/api/v1/rabbitmq-test/delay-message \
  -H "Content-Type: application/json" \
  -d '{"payload":"ORDER_10001_TIMEOUT_CHECK","delaySeconds":15}'
```

---

## 六、單元測試與自動化驗證

本專案全面遵循 AGENTS.md 規範，採用 **Gherkin BDD 語法（Feature, Scenario, Given-When-Then）** 進行情境驗證：

執行單元測試：
```bash
mvn test
```
包含多模組 YAML Profile 載入、CQRS 寫端流程、CQRS 讀端 Direct DB Projection、Kafka 消費重試與 DLQ 路由、RabbitMQ 雙協議六角範例（UseCase / Outbound Adapter / Consumer / Controller）等 25 項單元測試，全數通過（`BUILD SUCCESS`）。
