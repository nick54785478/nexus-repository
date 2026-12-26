# `blcpgt-infra-starter-kafka` 子模組介紹與設計手冊

> **模組座標**：`com.blcpgt.sdk:blcpgt-infra-starter-kafka:1.0.0-SNAPSHOT`  
> **技術基準**：Java 21 ｜ Spring Boot 4.2.0 ｜ Spring for Apache Kafka ｜ Jackson 3 (`tools.jackson`)  
> **架構範本**：精簡六角形 SDK 範本（`iface` / `application` / `infra` / `config`，零多餘轉發層）

---

## 一、模組定位與核心價值

`blcpgt-infra-starter-kafka` 是 `blcpgt-infra-sdk` 個人微服務基礎設施套件中的 **Kafka 事件串流發布與消費基底切片**，亦是全系列 Starter 採「**精簡六角形分層**」的標竿實作範本。

### 核心解決的開發痛點
1. **消除業務事件的技術樣板欄位**：下游微服務的領域事件僅需實作純 Java 標記介面 `BaseEvent`，無須重複宣告 `eventId`、`targetId`、`occurredAt`、`traceId`。
2. **消除跨微服務類別序列化耦合**：發布端統一將中繼資料與業務載荷聚合為不可變 `EventMessage<E>` Record，並於 SDK 內部透過 Jackson 3 顯式轉換為標準 JSON 字串；Kafka 層直接採用 `StringSerializer` / `StringDeserializer`，徹底擺脫 Spring `JsonDeserializer` 的 `trusted.packages` 與跨服務類別路徑耦合問題。
3. **跨進程全鏈路追蹤無縫銜接**：自動自 SLF4J **MDC** 擷取 `traceId` 寫入 JSON 封裝與 Kafka Header（`X-Trace-Id`），消費端基底類於處理前自動還原至 MDC，並於 `finally` 強制清理以防執行緒池汙染。
4. **消費端零樣板收斂與冪等預留**：提供單一抽象基底類 `BaseEventHandler<E>`，內建 `@KafkaListener` + SpEL 動態綁定（`#{__listener.topic}` / `#{__listener.groupId}` / `#{__listener.listenerId}`）與 **Template Method Pattern**；下游子系統僅需覆寫 `getTopic()` 與 `handle(EventMessage<E>)` 即可自動掛載監聽、JSON 反序列化、MDC 還原與冪等前後置擴充點（`isDuplicate` / `markProcessed`）。

---

## 二、依賴邊界與責任劃分

### 1. Maven 依賴結構（`pom.xml`）
- **傳遞依賴極簡**：僅依賴純 Java 共用契約 `blcpgt-infra-core`（取得共用 `BaseEvent`）、`spring-boot-autoconfigure`、`spring-boot-starter-kafka`、`spring-boot-starter-jackson`。
- **嚴格隔離**：**零 JPA / Hibernate 依賴、零 RabbitMQ 依賴**；`lombok` 宣告為 `<optional>true</optional>`，絕不傳遞污染下游微服務。
- **版本治理**：所有 Spring Boot / Kafka / Jackson / Lombok 版本皆由父工程 `spring-boot-starter-parent:4.2.0` 統一鎖定；SDK 模組本身版號由 `blcpgt-infra-bom` 統一管理。

### 2. SDK 與下游微服務的邊界

| 維度 | `blcpgt-infra-starter-kafka` 職責 | 下游微服務職責 |
| :--- | :--- | :--- |
| **環境與連線配置** | 僅提供 `blcpgt.kafka.*` SDK 行為開關（預設啟用、追蹤開關）。 | 全權配置 `spring.kafka.bootstrap-servers`、ACK、重試與序列／反序列化器。 |
| **事件契約與封裝** | 定義不可變 `EventMessage<E>` Record（共用 `core.BaseEvent`）與標準 Headers。 | 專注定義純業務事件（如 `TaskCreatedEvent`），零技術欄位與零 Jackson 註解。 |
| **生產端投遞** | 提供 `KafkaMessagePublisher` 介面與 `KafkaMessagePublisherImpl` 自動裝配實作。 | 呼叫 `publish(topic, targetId, event)`；必要時可註冊自訂 Bean 覆蓋預設實作。 |
| **消費端監聽與容錯** | 提供 `BaseEventHandler<E>` 內建 `@KafkaListener`（SpEL 綁定 `topic` / `groupId` / `listenerId`）、反序列化、MDC 還原與冪等骨架。 | 僅需宣告 `getTopic()` 與實作 `handle()`（選配覆寫 `getGroupId()` / `isDuplicate()`），並於 `config/` 配置重試與 `.DLT` 死信處理。 |

---

## 三、精簡六角形內部結構

本模組遵循個人 SDK 的**精簡六角形分層規範**——借鑑六角形清晰的職責邊界，但不硬湊無業務意義的空殼 `domain/`，也不再疊加冗餘的 `Template` 轉發層：

```text
blcpgt-infra-starter-kafka/
├── pom.xml
└── src/
    ├── main/
    │   ├── java/com/blcpgt/sdk/kafka/
    │   │   ├── iface/                                  # 【入口／消費層】
    │   │   │   └── BaseEventHandler.java               # 消費端 Template Method 抽象基底 (反序列化 + MDC + 冪等預留)
    │   │   ├── application/                            # 【應用契約層】
    │   │   │   ├── port/
    │   │   │   │   └── KafkaMessagePublisher.java      # 對外發布 Port 介面 (約束 <E extends BaseEvent> + default 重載)
    │   │   │   └── contract/
    │   │   │       └── EventMessage.java               # 不可變事件聚合封裝 Record (技術無關命名)
    │   │   ├── infra/                                  # 【基礎設施實作層】
    │   │   │   └── adapter/
    │   │   │       └── KafkaMessagePublisherImpl.java  # 1 對 1 實作 KafkaMessagePublisher (Jackson 3 + KafkaTemplate)
    │   │   └── config/                                 # 【自動裝配層 - The Dirtiest Layer】
    │   │       ├── KafkaSdkProperties.java             # @ConfigurationProperties(prefix = "blcpgt.kafka")
    │   │       └── KafkaSdkAutoConfiguration.java      # @AutoConfiguration + @ConditionalOnMissingBean
    │   └── resources/META-INF/spring/
    │       └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
    └── test/java/com/blcpgt/sdk/kafka/                 # 【單元測試 - 對應同層結構，共 15 項測試】
        ├── iface/BaseEventHandlerTest.java
        ├── application/contract/BaseEventTest.java
        ├── infra/adapter/KafkaMessagePublisherImplTest.java
        └── config/
            ├── KafkaSdkAutoConfigurationTest.java
            └── KafkaSdkPropertiesTest.java
```

### 內部元件依賴關係圖

```mermaid
flowchart LR
    subgraph Core ["blcpgt-infra-core 純 Java 基座"]
        BaseEvent["BaseEvent<br/>純業務事件標記介面"]
    end

    subgraph KafkaStarter ["blcpgt-infra-starter-kafka 精簡六角形結構"]
        subgraph IfaceLayer ["iface 消費基底層"]
            Handler["BaseEventHandler<br/>Template Method + MDC + 冪等預留"]
        end

        subgraph AppLayer ["application 應用契約層"]
            Port["port.KafkaMessagePublisher<br/>對外發布介面"]
            Contract["contract.EventMessage<br/>不可變 Record 封裝"]
        end

        subgraph InfraLayer ["infra 適配實作層"]
            Adapter["adapter.KafkaMessagePublisherImpl<br/>中繼資料聚合 + Jackson 3 + KafkaTemplate"]
        end

        subgraph ConfigLayer ["config 自動裝配層"]
            AutoConfig["KafkaSdkAutoConfiguration<br/>條件式自動裝配"]
            Props["KafkaSdkProperties<br/>blcpgt.kafka 配置屬性"]
        end
    end

    Contract --> BaseEvent
    Port --> BaseEvent
    Handler --> BaseEvent
    Handler --> Contract
    Adapter -.->|"implements"| Port
    Adapter --> Contract
    Adapter --> Props
    AutoConfig --> Adapter
    AutoConfig --> Props
```

---

## 四、核心元件逐一詳解

### 1. 共用標記契約：`BaseEvent`（位於 `blcpgt-infra-core`）
- 路徑：`com.blcpgt.sdk.core.model.BaseEvent`
- 定位：100% 純 Java 21 標記介面（`extends Serializable`），與 RabbitMQ 切片共用，不強制業務事件實作任何技術欄位。

### 2. 不可變事件封裝：`EventMessage<E extends BaseEvent>`
- 路徑：[EventMessage.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-kafka/src/main/java/com/blcpgt/sdk/kafka/application/contract/EventMessage.java)
- 定位：Java 21 `record`，天然不可變且自帶值語意 `equals` / `hashCode` / `toString`。命名刻意不含 `Kafka` 字眼，以便未來多 MQ 擴充時無痛抽離至 `blcpgt-infra-core`。
- 欄位定義與自動生成策略（`EventMessage.of(targetId, traceId, payload)`）：

| 欄位 | 型別 | 生成／來源方式 | 用途說明 |
| :--- | :--- | :--- | :--- |
| `eventId` | `String` | `UUID.randomUUID().toString()` | 全域唯一事件識別碼，供消費端實作冪等去重與日誌定位 |
| `eventType` | `String` | `payload.getClass().getSimpleName()` | 業務事件類別簡名，供路由判斷與監控觀測 |
| `targetId` | `String` | 呼叫端傳入（可為 `null`） | 目標實體識別碼，同步作為 Kafka Partition Key 保序 |
| `occurredAt` | `Instant` | `Instant.now()` | 事件實際生成時間戳（Jackson 3 原生序列化為 ISO-8601） |
| `traceId` | `String` | SLF4J `MDC.get("traceId")`（可為 `null`） | 全鏈路追蹤碼，受 `blcpgt.kafka.trace-enabled` 控制 |
| `payload` | `E` | 呼叫端傳入之 `BaseEvent` 實作（不可為 `null`） | 純粹的業務領域事件載荷 |

### 3. 生產端 Port 與 Adapter：`KafkaMessagePublisher` & `KafkaMessagePublisherImpl`
- 路徑：
  - [KafkaMessagePublisher.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-kafka/src/main/java/com/blcpgt/sdk/kafka/application/port/KafkaMessagePublisher.java)
  - [KafkaMessagePublisherImpl.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-kafka/src/main/java/com/blcpgt/sdk/kafka/infra/adapter/KafkaMessagePublisherImpl.java)
- **介面方法設計**：僅 1 個核心抽象方法 `publish(String topic, String targetId, E event)`，其餘 3 個便利重載（無 Key 單筆、統一 Key 批次、無 Key 批次）皆透過 `default` 方法實作，大幅降低自訂覆蓋或測試 Mock 的成本。
- **標準 Record Headers**：
  - `X-Event-Id`：事件唯一識別碼
  - `X-Event-Type`：事件類別簡名
  - `X-Trace-Id`：全鏈路追蹤碼（僅於 `traceEnabled=true` 且 MDC 存在有效值時寫入）
- **內部發布 4 步驟**：
  1. 檢核 `topic` 與 `event` 非空。
  2. 透過 `resolveTraceId()` 讀取 MDC，呼叫 `EventMessage.of(...)` 聚合中繼資料，並透過 `serializeToJson(...)`（Jackson 3 `ObjectMapper`）轉為 JSON 字串；若序列化失敗立即輸出錯誤日誌並拋出 `IllegalStateException` 快速失敗。
  3. 封裝 `ProducerRecord<String, Object>(topic, targetId, jsonPayload)` 並寫入上述標準 Headers。
  4. 呼叫 `kafkaTemplate.send(producerRecord)` 非同步發送，透過 `CompletableFuture.whenComplete` 於背景回呼記錄 Partition／Offset（成功）或完整錯誤堆疊（失敗），不阻塞業務主執行緒。

### 4. 消費端範本基底：`BaseEventHandler<E extends BaseEvent>`
- 路徑：[BaseEventHandler.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-kafka/src/main/java/com/blcpgt/sdk/kafka/iface/BaseEventHandler.java)
- **內建 `@KafkaListener` + SpEL 動態綁定**：
  - `id = "#{__listener.listenerId}"`（預設 `ClassUtils.getUserClass(getClass()).getSimpleName()`，確保同應用多子類 ID 唯一且相容 CGLIB 代理）。
  - `topics = "#{__listener.topic}"`（子類必實作 `getTopic()`）。
  - `groupId = "#{__listener.groupId != null ? __listener.groupId : '${spring.kafka.consumer.group-id:default-group}'}"`（子類可選覆寫 `getGroupId()`，未覆寫時自動回退全域 `spring.kafka.consumer.group-id`）。
  - 監聽方法 `onMessage(...)` 直接委派至 `process(rawJson, traceIdHeader)`，子類完全免寫 `@KafkaListener` 與手動呼叫 `process(...)`。
- **建構期最佳化**：支援單參數 `super(objectMapper)`（透過 Spring `ResolvableType` 自動推斷泛型 `E`）與雙參數 `super(objectMapper, EventClass.class)`，於建構期預先快取 Jackson `JavaType`。
- **Template Method 固定流程（`final void process(rawJson, traceIdHeader)`）**：
  1. `deserialize(rawJson)`：檢核非空並透過 Jackson 3 還原為 `EventMessage<E>`，驗證 `payload != null`；異常則拋出 `IllegalArgumentException`。
  2. 還原 `traceId`（Kafka Header `X-Trace-Id` 優先，次之回退 `message.traceId()`）並寫入 `MDC.put("traceId", traceId)`。
  3. 呼叫 `isDuplicate(message)`（預設 `false`）：若回傳 `true` 則記錄略過日誌並直接返回，不執行 `handle`。
  4. 呼叫子類實作的 `handle(message)` 執行核心業務。
  5. 僅於 `handle(message)` **無例外成功完成**後呼叫 `markProcessed(message)`（預設空實作）；若拋出異常則**不會**觸發標記，原樣向上拋出以維持 Kafka 重試與 DLQ 機制。
  6. 於 `finally` 區塊安全執行 `MDC.remove("traceId")`，徹底杜絕執行緒池汙染。

### 5. 自動裝配與配置屬性：`KafkaSdkAutoConfiguration` & `KafkaSdkProperties`
- 路徑：
  - [KafkaSdkAutoConfiguration.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-kafka/src/main/java/com/blcpgt/sdk/kafka/config/KafkaSdkAutoConfiguration.java)
  - [KafkaSdkProperties.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-kafka/src/main/java/com/blcpgt/sdk/kafka/config/KafkaSdkProperties.java)
- **強型別裝配順序**：`@AutoConfiguration(after = {KafkaAutoConfiguration.class, JacksonAutoConfiguration.class})`，不使用寫死字串，完全受編譯期型別檢查保護。
- **條件裝配規則**：
  - `@ConditionalOnClass({KafkaTemplate.class, ObjectMapper.class})`
  - `@ConditionalOnProperty(prefix = "blcpgt.kafka", name = "enabled", havingValue = "true", matchIfMissing = true)`
  - `@ConditionalOnMissingBean(KafkaMessagePublisher.class)`：下游若自訂實作，SDK 自動讓位。
  - `ObjectProvider<ObjectMapper>`：優先複用 Spring 容器內套用了 `spring.jackson.*` 規則的 `ObjectMapper`，若容器未提供（例如極簡單元測試）則自動降級建立 `JsonMapper.builder().build()`。

---

## 五、端到端事件流轉時序圖

```mermaid
sequenceDiagram
    autonumber
    participant Biz as 上游業務服務 (CommandService)
    participant Pub as KafkaMessagePublisherImpl
    participant Kafka as Apache Kafka Broker
    participant Listener as 下游 Consumer (@KafkaListener)
    participant Base as BaseEventHandler (Template Method)
    participant UseCase as 下游業務 UseCase

    Biz->>Pub: publish("task-events", taskNo, TaskCreatedEvent)
    Note over Pub: 1. 自 MDC 讀取 traceId<br/>2. EventMessage.of(...) 生成 eventId / eventType / occurredAt<br/>3. Jackson 3 ObjectMapper 序列化為 JSON 字串<br/>4. 附加 X-Event-Id / X-Event-Type / X-Trace-Id Headers
    Pub->>Kafka: kafkaTemplate.send(ProducerRecord) [非同步]
    Kafka-->>Pub: CompletableFuture 回呼 (記錄 Partition / Offset)

    Kafka->>Listener: 推送 rawJson + X-Trace-Id Header
    Listener->>Base: process(rawJson, traceIdHeader)
    Note over Base: 5. Jackson 3 反序列化為 EventMessage (TaskCreatedEvent)<br/>6. MDC.put("traceId", traceId)<br/>7. isDuplicate(message) 冪等檢查
    Base->>Listener: handle(EventMessage)
    Listener->>UseCase: complete(new CompleteTaskCommand(event.getTaskId()))
    UseCase-->>Listener: 業務完成
    Note over Base: 8. markProcessed(message) 冪等標記<br/>9. finally: MDC.remove("traceId") 清理執行緒池
```

---

## 六、關鍵架構設計決策 (ADR)

### 1. 為什麼採用 Jackson 3 (`tools.jackson.*`) 而非 Jackson 2 (`com.fasterxml.jackson.*`)？
- 本 SDK 基準為 **Spring Boot 4.2.0**，官方 `spring-boot-starter-jackson` 與 `JacksonAutoConfiguration` 註冊至容器的 Bean 已全面升級為 `tools.jackson.databind.json.JsonMapper`（父類 `tools.jackson.databind.ObjectMapper`）。
- 直接使用 Jackson 3 可無縫複用下游 `application.yml` 中的 `spring.jackson.*` 設定、原生支援 `java.time.Instant`（無須額外 `JavaTimeModule`）、並避開 Spring Boot 4 已標記移除的 Jackson 2 過時 API。

### 2. 為什麼在 SDK 內部轉 JSON 字串，而非交給 Spring Kafka `JsonSerializer`？
- Spring Kafka 的 `JsonSerializer` / `JsonDeserializer` 預設依賴 `__TypeId__` Header 與 `spring.json.trusted.packages` 白名單，導致上游與下游微服務必須共享完全相同的事件類別全限定名，形成強耦合。
- 改由 `KafkaMessagePublisherImpl` 明確輸出標準 JSON 字串，搭配 Kafka 原生 `StringSerializer` / `StringDeserializer`：
  - 徹底消除跨服務類別路徑耦合，甚至支援非 Java 語言（Go / Python / Node.js）直接消費。
  - 避免二次 JSON 跳脫編碼問題。
  - 進入死信佇列（`.DLT`）的訊息直接就是可讀的標準 JSON，大幅降低維運排查成本。

### 3. 為什麼將 `@KafkaListener` 透過 SpEL 下沉至 `BaseEventHandler`？
- 為大幅降低下游開發者的接入心智負擔，將 `@KafkaListener` 與 `process(...)` 委派直接內建於 `BaseEventHandler` 父類，透過 Spring Kafka 原生 `__listener` SpEL 綁定子類的 `getTopic()`、`getGroupId()` 與 `getListenerId()`。
- 下游微服務 Consumer 只需繼承並實作兩個極簡方法（`getTopic()` + `handle()`），既零樣板又無須額外自訂註解或註冊器；且 `getListenerId()` 透過 `ClassUtils.getUserClass(getClass()).getSimpleName()` 自動避開多實例 ID 衝突與 CGLIB 代理名稱干擾。

---

## 七、下游微服務接入實戰指南

### 1. 引入依賴（搭配 `blcpgt-infra-bom` 免填版號）
```xml
<dependencies>
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-kafka</artifactId>
    </dependency>
</dependencies>
```

### 2. `application.yml` 配置
```yaml
spring:
  kafka:
    bootstrap-servers: ${KAFKA_SERVERS:localhost:9092}
    producer:
      key-serializer: org.apache.kafka.common.serialization.StringSerializer
      value-serializer: org.apache.kafka.common.serialization.StringSerializer
      acks: all
      retries: 3
    consumer:
      group-id: ${spring.application.name}-group
      auto-offset-reset: earliest
      key-deserializer: org.apache.kafka.common.serialization.StringDeserializer
      value-deserializer: org.apache.kafka.common.serialization.StringDeserializer

blcpgt:
  kafka:
    enabled: true        # 啟用 Kafka SDK 自動裝配 (預設: true)
    trace-enabled: true  # 自動透傳 MDC X-Trace-Id (預設: true)
    max-retries: 3       # 重試參考次數 (預設: 3)
```

### 3. 定義純業務事件與生產端發布
```java
// 1. 純業務事件（實作 core.BaseEvent，零技術樣板欄位）
public record OrderCreatedEvent(Long orderId, String orderNo, BigDecimal amount) implements BaseEvent {
}

// 2. 發布端注入 KafkaMessagePublisher
@Service
public class OrderCommandService {
    private final KafkaMessagePublisher kafkaMessagePublisher;

    public OrderCommandService(KafkaMessagePublisher kafkaMessagePublisher) {
        this.kafkaMessagePublisher = kafkaMessagePublisher;
    }

    public void createOrder(Long orderId, String orderNo, BigDecimal amount) {
        // 以 orderNo 作為 targetId / Partition Key 確保同訂單順序消費
        kafkaMessagePublisher.publish("order-events", orderNo, new OrderCreatedEvent(orderId, orderNo, amount));
    }
}
```

### 4. 消費端繼承 `BaseEventHandler`（零 `@KafkaListener` 樣板 + 冪等擴充示範）
```java
@Component
public class OrderEventConsumer extends BaseEventHandler<OrderCreatedEvent> {

    public OrderEventConsumer(ObjectMapper objectMapper) {
        super(objectMapper); // 自動解析泛型 OrderCreatedEvent.class
    }

    @Override
    public String getTopic() {
        return "order-events"; // 父類 @KafkaListener 透過 SpEL 自動綁定訂閱
    }

    @Override
    protected void handle(EventMessage<OrderCreatedEvent> message) {
        OrderCreatedEvent event = message.payload();
        // 執行核心業務邏輯（此時已完成 JSON 反序列化且 MDC 已自動還原 traceId）
    }

    // 【選配覆寫】自訂 Consumer Group（預設自動採用 spring.kafka.consumer.group-id）：
    // @Override
    // public String getGroupId() { return "custom-order-group"; }

    // 【選配擴充】未來接入 Redis / DB 冪等表時僅需覆寫以下兩個方法：
    // @Override
    // protected boolean isDuplicate(EventMessage<OrderCreatedEvent> message) {
    //     return idempotencyStore.exists(message.eventId());
    // }
    //
    // @Override
    // protected void markProcessed(EventMessage<OrderCreatedEvent> message) {
    //     idempotencyStore.mark(message.eventId());
    // }
}
```

---

## 八、單元測試涵蓋矩陣（共 16 項測試）

| 測試類別 | 測試數 | 核心驗證情境 |
| :--- | :---: | :--- |
| [BaseEventTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-kafka/src/test/java/com/blcpgt/sdk/kafka/application/contract/BaseEventTest.java) | 2 | 純淨 `BaseEvent` Record 聚合為 `EventMessage`、Jackson 3 往返與 Record 值相等性、空 `payload` 防護。 |
| [KafkaMessagePublisherImplTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-kafka/src/test/java/com/blcpgt/sdk/kafka/infra/adapter/KafkaMessagePublisherImplTest.java) | 4 | 中繼資料聚合與 JSON 輸出驗證、`X-Trace-Id`/`X-Event-Id`/`X-Event-Type` Header 驗證、端到端串接 `BaseEventHandler.onMessage`、`traceEnabled=false` 與無 Key 發布、批次獨立 `eventId` 與空集合防護、非同步失敗回呼容錯。 |
| [BaseEventHandlerTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-kafka/src/test/java/com/blcpgt/sdk/kafka/iface/BaseEventHandlerTest.java) | 5 | **Spring Kafka `@EnableKafka` 實測父類 `@KafkaListener` SpEL 自動註冊多組子類（預設與自訂 groupId 不衝突）**、泛型自動推斷、Header 優先／JSON 回退 MDC 還原與清理、重複事件冪等略過、業務拋錯時不誤標記已處理且原樣重拋、顯式型別建構子與空白／毀損 JSON 防護。 |
| [KafkaSdkAutoConfigurationTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-kafka/src/test/java/com/blcpgt/sdk/kafka/config/KafkaSdkAutoConfigurationTest.java) | 4 | 無 `ObjectMapper` Bean 時自動降級建立 `JsonMapper`、容器存在 `ObjectMapper` 時正常複用、`blcpgt.kafka.enabled=false` 停用驗證、下游自訂 `KafkaMessagePublisher` Bean 自動讓位。 |
| [KafkaSdkPropertiesTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-kafka/src/test/java/com/blcpgt/sdk/kafka/config/KafkaSdkPropertiesTest.java) | 1 | `KafkaSdkProperties` 預設值（`enabled=true`, `traceEnabled=true`, `maxRetries=3`）與 Getter/Setter 驗證。 |
