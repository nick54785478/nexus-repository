# `core-starter-kafka` (Kafka 訊息與領域事件基礎設施 Starter)

`core-starter-kafka` 是基於 **Spring Boot 4.1.0** 與 **Spring for Apache Kafka** 打造的企業級訊息發布切片模組。它遵循 **六角架構（Ports and Adapters）** 與 **DDD（領域驅動設計）** 規範，為微服務提供高吞吐、分區保序、全鏈路追蹤以及雙重語意發布的底層開箱即用能力。

---

## 一、模組定位與架構職責

- **切片架構隔離（Slice Architecture）**：
  本模組**完全不含任何關聯式資料庫（JPA/Hibernate）依賴**，亦不含 RabbitMQ 依賴。純訊息流或大數據分析微服務引入時，不會被迫拉入多餘的中間件 Jar 包。
- **雙重發布語意（Dual Publisher Semantics）**：
  同時提供面向 DDD 業務聚合的 **`DomainEventPublisherPort`** 與面向常規廣播/通知的 **`MessagePublisherPort`**，兩者具有嚴格的型別安全與架構邊界。
- **全鏈路追蹤透明透傳（Distributed Tracing）**：
  由底層模板自動從 SLF4J `MDC` 中擷取 `traceId`，並以位元組寫入 Kafka Record Header（`X-Trace-Id`），實現跨進程非同步事件的可觀測性。
- **配置外部化（Externalized Configuration）**：
  本 Starter 不寫死 Kafka Broker 連線資訊與憑證，連線位址、序列化器與安全配置均交由下游業務微服務的 `application.yml` 統一管理。

---

## 二、下游微服務如何引入 (Maven GAV)

在業務微服務的 `pom.xml` 中宣告依賴：

```xml
<dependencies>
    <!-- 引入 Kafka 基礎設施切片 -->
    <dependency>
        <groupId>com.infra</groupId>
        <artifactId>core-starter-kafka</artifactId>
    </dependency>
</dependencies>
```

> **提示**：若下游專案已在 `<dependencyManagement>` 引入 `core-bom`，此處無須填寫 `<version>`。

---

## 三、外部化配置規範 (`application.yml`)

下游微服務在自身設定檔中提供 Kafka 連線端點，並可自由配置本模組的切換開關：

```yaml
spring:
  kafka:
    bootstrap-servers: 192.168.1.100:9092 # Kafka Broker 叢集位址
    producer:
      key-serializer: org.apache.kafka.common.serialization.StringSerializer
      value-serializer: org.springframework.kafka.support.serializer.JsonSerializer
      acks: all # 強調資料持久性
      retries: 3
      properties:
        enable.idempotence: true # 開啟生產者冪等保證

# infra 自訂控制開關
infra:
  kafka:
    enabled: true        # 是否啟用 Infra Kafka 模組 (預設: true)
    trace-enabled: true  # 是否開啟 MDC TraceId 自動寫入 Header (預設: true)
    max-retries: 3       # 預設重試次數
```

---

## 四、核心導出介面與 Bean 功能詳解

當微服務引入本模組且 `infra.kafka.enabled=true` 時，Spring 容器會自動注入以下三個核心 Bean：

### 1. `DomainEventPublisherPort`（DDD 領域事件發布器）
- **介面定義**：`com.infra.common.port.messaging.DomainEventPublisherPort`
- **預設適配器**：`com.infra.kafka.adapter.KafkaDomainEventPublisherAdapter`
- **核心職責**：專門發布 DDD 領域事件（實作 `DomainEvent` 或繼承 `BaseEvent`）。
- **架構邊界與自動映射**：
  - **強型別約束**：方法簽章強制限定 `<E extends DomainEvent>`，編譯期阻擋常規非領域資料混入。
  - **自動分區保序**：適配器自動提取 `event.getTargetId()`（聚合根 ID，如 `orderId`）作為 Kafka 的 **Partition Key**。依據 Kafka 雜湊規則，同一個聚合根的所有狀態變更將穩定落在同一分區，**徹底杜絕亂序消費 Bug**。
  - **技術與業務邊界**：`BaseEvent` 僅保留領域事實（`eventId`、`targetId`、`occurredAt`），不污染技術性 `traceId`。

#### 方法簽章：
```java
// 單筆領域事件發布
<E extends DomainEvent> void publish(String topic, E event);

// 多任務領域事件批次發布
<E extends DomainEvent> void publishAll(String topic, Collection<E> events);
```

---

### 2. `MessagePublisherPort`（通用常規訊息發布器）
- **介面定義**：`com.infra.common.port.messaging.MessagePublisherPort`
- **預設適配器**：`com.infra.kafka.adapter.KafkaMessagePublisherAdapter`
- **核心職責**：發布非 DDD 領域事件的常規數據（如日誌串流、系統公告、監控告警、跨系統資料同步）。
- **架構邊界**：
  - 接受任意 `Object payload`，保持最大的通用性與開放性。
  - 支援單筆或批次、無 Key 輪詢發布或顯式自訂 Key 發布。

#### 方法簽章：
```java
// 單筆發布 (無 Key，輪詢負載均衡)
void publish(String topic, Object payload);

// 單筆發布 (自訂分區 Key)
void publish(String topic, String key, Object payload);

// 多任務批次發布 (無 Key)
void publishAll(String topic, Collection<?> payloads);

// 多任務批次發布 (統一分區 Key)
void publishAll(String topic, String key, Collection<?> payloads);
```

---

### 3. `InfraKafkaTemplate`（增強型發送模板）
- **類別定義**：`com.infra.kafka.template.InfraKafkaTemplate`
- **核心職責**：作為底層執行引擎，封裝 Spring 原生 `KafkaTemplate`，提供橫切關注點增強：
  - **MDC TraceId 注入**：檢查當前執行緒 `MDC.get("traceId")`，自動填入 `ProducerRecord` 標頭 `X-Trace-Id`。
  - **非同步回呼監控**：調用原生 `CompletableFuture`，成功時記錄 `Topic / Partition / Offset`，失敗時輸出錯誤堆疊。

---

## 五、業務微服務實戰範例

### 場景 1：發布 DDD 領域事件（自動保證同訂單循序）

```java
package com.mybiz.order.service;

import com.infra.common.model.BaseEvent;
import com.infra.common.port.messaging.DomainEventPublisherPort;
import lombok.Getter;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.util.List;

@Service
public class OrderApplicationService {

    private final DomainEventPublisherPort eventPublisher;

    public OrderApplicationService(DomainEventPublisherPort eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    // 業務自訂領域事件 (繼承 BaseEvent)
    @Getter
    public static class OrderCreatedEvent extends BaseEvent {
        private final BigDecimal amount;

        public OrderCreatedEvent(String orderId, BigDecimal amount) {
            super(orderId); // targetId 為 orderId，自動作為 Kafka Partition Key
            this.amount = amount;
        }
    }

    public void createOrder(String orderId, BigDecimal amount) {
        // 1. 執行業務聚合邏輯...
        
        // 2. 單筆發布領域事件 (無須手動指定 key，底層自動提取 orderId 為 Key)
        OrderCreatedEvent event = new OrderCreatedEvent(orderId, amount);
        eventPublisher.publish("order.events", event);
    }

    public void batchCreateOrders(List<OrderCreatedEvent> events) {
        // 3. 多任務批次發布領域事件列表
        eventPublisher.publishAll("order.events", events);
    }
}
```

---

### 場景 2：發布一般系統通知或監控日誌

```java
package com.mybiz.system.service;

import com.infra.common.port.messaging.MessagePublisherPort;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class SystemNoticeService {

    private final MessagePublisherPort messagePublisher;

    public SystemNoticeService(MessagePublisherPort messagePublisher) {
        this.messagePublisher = messagePublisher;
    }

    public void broadcastMaintenanceNotice(String message) {
        // 發布無 Key 的全域廣播訊息
        messagePublisher.publish("system.broadcast", message);
    }

    public void sendAuditLogs(String tenantId, List<String> logEntries) {
        // 批次多任務發布同一租戶的審計日誌 (指定統一 Key 為 tenantId)
        messagePublisher.publishAll("audit.logs", tenantId, logEntries);
    }
}
```

---

## 六、自動裝配生命週期

本模組透過現代 Spring Boot 標準之 `AutoConfiguration.imports` 實現無侵入式載入：

```text
META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
└── com.infra.kafka.config.KafkaStarterAutoConfiguration
```

所有導出的 Bean 均加上 `@ConditionalOnMissingBean`。下游微服務若有極特殊需求（例如特定主題需對接外部安全網關），可直接在自身配置類宣告同型別 Bean 進行覆蓋，維持最高彈性。
