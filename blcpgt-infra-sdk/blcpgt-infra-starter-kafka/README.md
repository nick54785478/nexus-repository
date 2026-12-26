# `blcpgt-infra-starter-kafka` (Kafka 事件發布獨立切片 Starter — 標準 SDK 範本)

`blcpgt-infra-starter-kafka` 是基於 **Spring Boot 4.2.0**、**Spring for Apache Kafka** 與 **Jackson 3 (`tools.jackson`)** 打造的獨立事件發布與消費範本切片模組，作為 `blcpgt-infra-sdk` 的**扁平化標準 SDK（`Interface + contract + Impl`）範本**：
- **僅依賴純 Java `blcpgt-infra-core`（共用 `BaseEvent`），零 JPA/Hibernate、零 RabbitMQ 依賴**，按需引入。
- **跨 MQ 共用業務事件契約（`com.blcpgt.sdk.core.model.BaseEvent`）**：業務事件僅需實作純標記介面 `BaseEvent`，無須重複宣告 `eventId`、`targetId`、`occurredAt` 等技術欄位，可同時共用於 Kafka 與 RabbitMQ。
- **發布端自動生成與聚合中繼資料（`contract.EventMessage<E>`）**：由 `KafkaMessagePublisher` 於發布階段自動生成 `eventId`、`eventType`、`occurredAt`、`traceId` 並結合 `targetId` 與純業務事件聚合封裝，透過 Jackson 3 轉為 JSON 字串投遞。
- **消費端零樣板抽象基底（`BaseEventHandler<E>`）**：內建 `@KafkaListener` + SpEL 動態綁定（`#{__listener.topic}` / `#{__listener.groupId}` / `#{__listener.listenerId}`），子類僅需覆寫 `getTopic()` 與 `handle(EventMessage<E>)`，無須手寫 `@KafkaListener` 與 `process(...)`，自動享有 Jackson 3 反序列化、MDC 追蹤還原／清理與冪等擴充預留。

---

## 一、套件結構（精簡六角形 SDK 範本）

```text
com.blcpgt.sdk.kafka
├── iface/
│   └── BaseEventHandler.java               # Consumer 單一抽象基底類 (JSON 反序列化 + MDC + 冪等擴充預留)
├── application/
│   ├── port/
│   │   └── KafkaMessagePublisher.java      # Public Producer Port (約束 <E extends BaseEvent> + default 重載)
│   └── contract/                           # 模組專屬契約物件 (Command / Dto / Event)
│       └── EventMessage.java               # 標準事件聚合封裝 Record (共用 core.BaseEvent)
├── infra/
│   └── adapter/
│       └── KafkaMessagePublisherImpl.java  # Adapter (生成/聚合中繼資料 + Jackson 3 轉 JSON + TraceId + 非同步回呼)
└── config/
    ├── KafkaSdkProperties.java             # @ConfigurationProperties(prefix = "blcpgt.kafka")
    └── KafkaSdkAutoConfiguration.java      # @AutoConfiguration + @ConditionalOnMissingBean (自動複用 Jackson ObjectMapper)
```

---

## 二、下游微服務如何引入 (Maven GAV)

```xml
<dependencies>
    <!-- 獨立引入 Kafka 事件發布切片 (搭配 blcpgt-infra-bom 無須寫版號) -->
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-kafka</artifactId>
    </dependency>
</dependencies>
```

---

## 三、外部化配置規範 (`application.yml`)

由於 `KafkaMessagePublisherImpl` 已於內部透過 Jackson 將聚合後的 `EventMessage` 轉為標準 JSON 字串，Kafka Producer / Consumer 直接採用 `StringSerializer` / `StringDeserializer`，徹底避免雙重序列化與 `trusted.packages` 類別耦合問題：

```yaml
spring:
  kafka:
    bootstrap-servers: localhost:9092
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
    enabled: true        # 是否啟用 Kafka SDK 自動裝配 (預設: true)
    trace-enabled: true  # 是否自動將 MDC traceId 寫入封裝與 X-Trace-Id Header (預設: true)
    max-retries: 3       # 預設重試次數參考設定 (預設: 3)
```

---

## 四、端到端使用範例（Producer $\rightarrow$ JSON $\rightarrow$ 繼承 `BaseEventHandler`）

```java
// 1. 定義純淨業務事件 (零樣板欄位)
public record OrderCreatedEvent(String orderNo, BigDecimal amount) implements BaseEvent {
}

// 2. 生產端發布 (自動生成 eventId / eventType / occurredAt / traceId 並轉 JSON)
kafkaMessagePublisher.publish("order-events", orderNo, new OrderCreatedEvent(orderNo, amount));

// 3. 消費端直接繼承 BaseEventHandler<OrderCreatedEvent>（零 @KafkaListener 樣板）
@Component
public class OrderEventConsumer extends BaseEventHandler<OrderCreatedEvent> {

    public OrderEventConsumer(ObjectMapper objectMapper) {
        super(objectMapper); // 自動解析 OrderCreatedEvent.class
    }

    @Override
    public String getTopic() {
        return "order-events"; // 父類內建 @KafkaListener 透過 SpEL 自動綁定
    }

    @Override
    protected void handle(EventMessage<OrderCreatedEvent> message) {
        OrderCreatedEvent event = message.payload();
        // 專注處理核心業務流程（反序列化、MDC 還原與清理皆已自動完成）
    }

    // 選配覆寫：getGroupId() / getListenerId() / isDuplicate(message) / markProcessed(message)
}
```
