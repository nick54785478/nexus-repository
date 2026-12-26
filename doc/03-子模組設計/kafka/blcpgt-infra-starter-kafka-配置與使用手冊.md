# `blcpgt-infra-starter-kafka` 配置與使用手冊 (Quick Start & User Guide)

> **適用對象**：引入 `blcpgt-infra-starter-kafka` 的下游業務微服務開發者  
> **環境需求**：Java 21 ｜ Spring Boot 4.2.0 ｜ Apache Kafka  
> **延伸閱讀**：若需了解內部精簡六角形架構與設計決策（ADR），請參閱 [blcpgt-infra-starter-kafka-子模組介紹與設計手冊.md](./blcpgt-infra-starter-kafka-子模組介紹與設計手冊.md)。

---

## Step 1：引入 Maven 依賴 (`pom.xml`)

透過 `blcpgt-infra-bom` 統一鎖定版本後，只需引入 `blcpgt-infra-starter-kafka` 單一依賴（會自動帶入純 Java 的 `blcpgt-infra-core` 共用 `BaseEvent` 與 Spring Boot 4 Jackson 3）：

```xml
<!-- 1. 導入 SDK BOM 統一管理版號 -->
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

<!-- 2. 引入 Kafka 獨立切片 (無須填寫 version) -->
<dependencies>
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-kafka</artifactId>
    </dependency>
</dependencies>
```

---

## Step 2：配置 `application.yml`

SDK **不強制綁定**任何環境連線資訊；下游微服務須於自身 `application.yml` 配置 `spring.kafka.*` 與業務 Topic，並按需微調 `blcpgt.kafka.*`：

```yaml
spring:
  application:
    name: order-service

  # 1. Kafka 連線與序列化設定 (必配)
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

# 2. Kafka SDK 行為開關 (選配，以下均為預設值)
blcpgt:
  kafka:
    enabled: true        # 是否啟用 Kafka SDK 自動裝配 (預設: true)
    trace-enabled: true  # 是否自動透傳 SLF4J MDC traceId 至封裝與 X-Trace-Id Header (預設: true)
    max-retries: 3       # 重試次數參考設定 (預設: 3)

# 3. 業務微服務自訂主題名稱 (推薦外部化配置，避免程式碼寫死)
app:
  kafka:
    topics:
      order-events: order-events
      order-events-dlt: order-events.DLT

# 4. (選配) 讓日誌自動印出 MDC traceId
logging:
  pattern:
    console: "%d{yyyy-MM-dd HH:mm:ss.SSS} [%thread] %-5level [%X{traceId}] %logger{36} - %msg%n"
```

> [!WARNING]
> **關鍵提醒：請務必使用 `StringSerializer` 與 `StringDeserializer`**  
> 因為 `KafkaMessagePublisherImpl` 已經在 SDK 內部透過 Jackson 3 將聚合後的 `EventMessage` 明確轉為標準 JSON 字串；若誤設為 Spring Kafka 的 `JsonSerializer`，JSON 字串會被**二次跳脫編碼**（變成 `"{\"eventId\":...}"`），導致消費端反序列化失敗。

### `blcpgt.kafka.*` 配置屬性對照表

| 配置鍵 | 型別 | 預設值 | 說明 |
| :--- | :---: | :---: | :--- |
| `blcpgt.kafka.enabled` | `boolean` | `true` | 設為 `false` 可完全停用 `KafkaSdkAutoConfiguration`，不註冊 `KafkaMessagePublisher` Bean。 |
| `blcpgt.kafka.trace-enabled` | `boolean` | `true` | 設為 `true` 時，發布端自動擷取 `MDC.get("traceId")` 寫入 `EventMessage.traceId` 與 Kafka Header `X-Trace-Id`。 |
| `blcpgt.kafka.max-retries` | `int` | `3` | 提供給下游微服務讀取的預設重試次數參考設定。 |

---

## Step 3：定義純粹的業務事件 (`BaseEvent`)

業務事件只需實作共用介面 `com.blcpgt.sdk.core.model.BaseEvent`，**完全不用宣告 `eventId`、`targetId`、`occurredAt`、`traceId`**，也無須加任何 Jackson 註解。

### 寫法 A：Java 21 `record`（最推薦）
```java
package com.mybiz.order.domain.event;

import com.blcpgt.sdk.core.model.BaseEvent;
import java.math.BigDecimal;

public record OrderCreatedEvent(
        Long orderId,
        String orderNo,
        BigDecimal amount
) implements BaseEvent {
}
```

### 寫法 B：純 Java 不可變 `class`（適用嚴格 DDD 領域層）
```java
package com.mybiz.order.domain.event;

import com.blcpgt.sdk.core.model.BaseEvent;
import java.io.Serial;
import java.math.BigDecimal;

public class OrderCreatedEvent implements BaseEvent {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Long orderId;
    private final String orderNo;
    private final BigDecimal amount;

    public OrderCreatedEvent(Long orderId, String orderNo, BigDecimal amount) {
        this.orderId = orderId;
        this.orderNo = orderNo;
        this.amount = amount;
    }

    public Long getOrderId() { return orderId; }
    public String getOrderNo() { return orderNo; }
    public BigDecimal getAmount() { return amount; }
}
```

### 實際發送至 Kafka 的標準 JSON 格式
呼叫 `publish("order-events", "ORD-20261226-000001", event)` 後，SDK 會自動聚合中繼資料並送出如下 JSON（同時附帶 `X-Event-Id`、`X-Event-Type`、`X-Trace-Id` Headers）：

```json
{
  "eventId": "59b0ddc0-ff6b-4ba6-bf08-6028177bb5dc",
  "eventType": "OrderCreatedEvent",
  "targetId": "ORD-20261226-000001",
  "occurredAt": "2026-12-26T05:23:03.125Z",
  "traceId": "trace-xyz-123",
  "payload": {
    "orderId": 1795874553370,
    "orderNo": "ORD-20261226-000001",
    "amount": 1500.00
  }
}
```

---

## Step 4：生產端發布事件 (`KafkaMessagePublisher`)

直接注入 `com.blcpgt.sdk.kafka.application.port.KafkaMessagePublisher`，並搭配 `@Value` 讀取主題名稱：

```java
package com.mybiz.order.application.service;

import com.blcpgt.sdk.kafka.application.port.KafkaMessagePublisher;
import com.mybiz.order.domain.event.OrderCreatedEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
public class OrderCommandService {

    private final KafkaMessagePublisher kafkaMessagePublisher;
    private final String orderEventsTopic;

    public OrderCommandService(
            KafkaMessagePublisher kafkaMessagePublisher,
            @Value("${app.kafka.topics.order-events:order-events}") String orderEventsTopic) {
        this.kafkaMessagePublisher = kafkaMessagePublisher;
        this.orderEventsTopic = orderEventsTopic;
    }

    public void createOrder(Long orderId, String orderNo, BigDecimal amount) {
        OrderCreatedEvent event = new OrderCreatedEvent(orderId, orderNo, amount);

        // 1. 單筆發布 + 指定 targetId (Partition Key)：保證同一筆 orderNo 嚴格循序消費 (最常用)
        kafkaMessagePublisher.publish(orderEventsTopic, orderNo, event);
    }

    public void publishExamples(List<OrderCreatedEvent> batchEvents, OrderCreatedEvent singleEvent) {
        // 2. 單筆發布 (無分區鍵，由 Kafka 預設分區器負載均衡)
        kafkaMessagePublisher.publish(orderEventsTopic, singleEvent);

        // 3. 批次發布 + 指定統一 Partition Key (空集合或 null 會自動安全忽略)
        kafkaMessagePublisher.publishAll(orderEventsTopic, "BATCH-KEY", batchEvents);

        // 4. 批次發布 (無分區鍵)
        kafkaMessagePublisher.publishAll(orderEventsTopic, batchEvents);
    }
}
```

---

## Step 5：消費端零樣板監聽 (`BaseEventHandler`)

下游微服務 Consumer 只需繼承 `com.blcpgt.sdk.kafka.iface.BaseEventHandler<E>`，**完全免寫 `@KafkaListener`、免寫 `ObjectMapper.readValue`、免寫 `MDC.put/remove`**：

### 1. 標準寫法（只需 `super(objectMapper)`、`getTopic()`、`handle()`）
```java
package com.mybiz.order.presentation.consumer;

import com.blcpgt.sdk.kafka.application.contract.EventMessage;
import com.blcpgt.sdk.kafka.iface.BaseEventHandler;
import com.mybiz.order.domain.event.OrderCreatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class OrderEventConsumer extends BaseEventHandler<OrderCreatedEvent> {

    private static final Logger log = LoggerFactory.getLogger(OrderEventConsumer.class);

    private final String orderEventsTopic;

    public OrderEventConsumer(
            ObjectMapper objectMapper,
            @Value("${app.kafka.topics.order-events:order-events}") String orderEventsTopic) {
        super(objectMapper); // 自動解析泛型 OrderCreatedEvent.class
        this.orderEventsTopic = orderEventsTopic;
    }

    @Override
    public String getTopic() {
        return orderEventsTopic; // 父類 @KafkaListener 透過 SpEL 自動綁定訂閱
    }

    @Override
    protected void handle(EventMessage<OrderCreatedEvent> message) {
        OrderCreatedEvent event = message.payload();
        log.info("收到訂單建立事件: eventId={}, orderId={}, orderNo={}",
                message.eventId(), event.orderId(), event.orderNo());
        // 執行核心業務邏輯（此時 MDC 已自動還原 traceId，結束後父類會自動清理）
    }
}
```

> [!IMPORTANT]
> **注意 `ObjectMapper` 的 Import 套件**  
> Spring Boot 4.2.0 使用 Jackson 3，請務必匯入 **`tools.jackson.databind.ObjectMapper`**（而非舊版 `com.fasterxml.jackson.databind.ObjectMapper`）。

---

### 2. 常見進階客製寫法

#### A. 自訂 Consumer Group 或 Listener ID
預設會自動使用 `application.yml` 中的 `spring.kafka.consumer.group-id`；若某個 Consumer 需要獨立群組（例如廣播模式讓多個模組各自消費同一 Topic），只需覆寫 `getGroupId()`：

```java
@Override
public String getGroupId() {
    return "order-analytics-group"; // 覆寫預設的 spring.kafka.consumer.group-id
}

// 若同一個類別以不同 Bean 名稱註冊多次，可覆寫 getListenerId() 確保容器 ID 唯一
@Override
public String getListenerId() {
    return "orderAnalyticsListener";
}
```

#### B. 接入消費端冪等防重（Redis / DB）
`BaseEventHandler` 預留了 `isDuplicate(message)` 與 `markProcessed(message)` 兩個擴充點；若 `handle()` 拋出例外，父類**不會**呼叫 `markProcessed()`，確保重試與 DLQ 正常運作：

```java
@Override
protected boolean isDuplicate(EventMessage<OrderCreatedEvent> message) {
    // 利用自動生成的全域唯一 eventId 檢查是否已消費過
    return Boolean.TRUE.equals(redisTemplate.hasKey("kafka:consumed:" + message.eventId()));
}

@Override
protected void markProcessed(EventMessage<OrderCreatedEvent> message) {
    // 僅於 handle() 成功完成後才寫入已處理標記 (設定 TTL 例如 7 天)
    redisTemplate.opsForValue().set("kafka:consumed:" + message.eventId(), "1", Duration.ofDays(7));
}
```

#### C. 搭配重試退避與死信佇列（DLQ / `.DLT`）
在微服務的 `config/` 套件註冊 Spring Kafka `CommonErrorHandler`，重試耗盡後自動導流至 `{topic}.DLT`：

```java
@Configuration
public class KafkaConsumerConfig {

    @Bean
    public CommonErrorHandler kafkaErrorHandler(KafkaOperations<Object, Object> kafkaOperations) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                kafkaOperations,
                (record, ex) -> new TopicPartition(record.topic() + ".DLT", -1)
        );
        // 間隔 1000ms，重試 3 次 (共嘗試 4 次) 後轉發至 .DLT
        return new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 3L));
    }
}
```

若要監控死信訊息，可在同一個 Consumer 類（或獨立 DLT 監控類）加上一般 `@KafkaListener`：

```java
@KafkaListener(
        topics = "${app.kafka.topics.order-events-dlt:order-events.DLT}",
        groupId = "${spring.kafka.consumer.group-id}-dlt"
)
public void onOrderEventDlt(@Payload String rawJson,
                            @Header(name = "kafka_original-topic", required = false) String originalTopic,
                            @Header(name = "kafka_exception-message", required = false) String exceptionMessage) {
    log.warn("[DLQ] 原始主題={}, 原因={}, JSON={}", originalTopic, exceptionMessage, rawJson);
}
```

---

## Step 6：進階客製 — 覆寫預設 `KafkaMessagePublisher`

SDK 透過 `@ConditionalOnMissingBean(KafkaMessagePublisher.class)` 註冊預設實作；若下游微服務需要自訂發布行為（例如結合 Transactional Outbox Pattern 先寫 DB 再送 Kafka），只需自行宣告 Bean 即可無痛覆蓋：

```java
@Configuration
public class CustomKafkaPublisherConfig {

    @Bean
    public KafkaMessagePublisher customKafkaMessagePublisher() {
        return new KafkaMessagePublisher() {
            @Override
            public <E extends BaseEvent> void publish(String topic, String targetId, E event) {
                // 自訂實作（例如寫入 Outbox 表或加自訂監控指標）
            }
        };
    }
}
```

---

## Step 7：如何撰寫單元測試（零 Kafka Broker 依賴）

### 1. 測試生產端（Mock `KafkaMessagePublisher`）
```java
@ExtendWith(MockitoExtension.class)
class OrderCommandServiceTest {

    @Mock
    private KafkaMessagePublisher kafkaMessagePublisher;

    @Test
    void shouldPublishOrderCreatedEvent() {
        OrderCommandService service = new OrderCommandService(kafkaMessagePublisher, "order-events");
        service.createOrder(1001L, "ORD-001", new BigDecimal("500"));

        ArgumentCaptor<OrderCreatedEvent> captor = ArgumentCaptor.forClass(OrderCreatedEvent.class);
        verify(kafkaMessagePublisher).publish(eq("order-events"), eq("ORD-001"), captor.capture());
        assertThat(captor.getValue().orderId()).isEqualTo(1001L);
    }
}
```

### 2. 測試消費端（直接呼叫父類 `onMessage(...)`）
無須啟動嵌入式 Kafka，直接透過 Jackson 3 產出標準 JSON 呼叫 `onMessage(rawJson, traceIdBytes)` 即可完整驗證反序列化、MDC 還原與業務呼叫：

```java
class OrderEventConsumerTest {

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @Test
    void shouldConsumeJsonEventViaOnMessage() {
        OrderEventConsumer consumer = new OrderEventConsumer(objectMapper, "order-events");

        EventMessage<OrderCreatedEvent> envelope = EventMessage.of(
                "ORD-001", "trace-001", new OrderCreatedEvent(1001L, "ORD-001", new BigDecimal("500")));
        String rawJson = objectMapper.writeValueAsString(envelope);

        consumer.onMessage(rawJson, "trace-001".getBytes(StandardCharsets.UTF_8));
        // 驗證對應 UseCase / Service 行為...
    }
}
```

---

## 八、常見問題與排錯指南 (FAQ)

| 常見問題 | 原因說明 | 解決方式 |
| :--- | :--- | :--- |
| **Q1：消費端反序列化報錯，看到 JSON 外層多了一組雙引號與反斜線 `\"`** | `application.yml` 中 `spring.kafka.producer.value-serializer` 設成了 `JsonSerializer`，導致 SDK 產出的 JSON 字串被二次序列化。 | 改為 `org.apache.kafka.common.serialization.StringSerializer` 與 `StringDeserializer`。 |
| **Q2：IDE 提示找不到 `ObjectMapper` Bean 或型別不符** | 誤 import 舊版 Jackson 2 的 `com.fasterxml.jackson.databind.ObjectMapper`。 | 改為匯入 Spring Boot 4.2.0 原生 Jackson 3 的 **`tools.jackson.databind.ObjectMapper`**。 |
| **Q3：啟動時拋出 `無法解析事件型別 E，請指定 eventClass`** | 使用匿名內部類或深層動態泛型導致 `ResolvableType` 無法直接解析 `<E>`。 | 子類建構子改呼叫雙參數建構子：`super(objectMapper, OrderCreatedEvent.class);`。 |
| **Q4：Consumer 日誌沒印出 `traceId`** | 未設定 Logback pattern 輸出 MDC，或設定了 `blcpgt.kafka.trace-enabled=false`。 | 確認 `blcpgt.kafka.trace-enabled: true`，並於 `logging.pattern.console` 加入 `%X{traceId}`。 |
| **Q5：純 Java `class` 事件（無 setter、無註解）反序列化欄位為 `null`** | 同時寫了無參建構子與全參建構子，Jackson 優先呼叫無參建構子卻找不到 setter 寫入 `final` 欄位。 | 改用 Java 21 `record`，或僅保留**單一公開全參建構子**（Spring Boot 父工程已自動啟用 `-parameters` 編譯參數，Jackson 3 可直接依參數名反序列化）。 |
| **Q6：同一應用註冊兩個 `BaseEventHandler` 子類會衝突嗎？** | 不會。父類預設使用 `getListenerId()`（去代理後的子類簡名）作為唯一 Listener ID。 | 僅在「同一個子類宣告多個不同 Spring Bean」時，覆寫 `getListenerId()` 即可。 |
