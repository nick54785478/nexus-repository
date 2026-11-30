# 雙 EDA 架構設計規格：Kafka 與 RabbitMQ 語義化 Port-Adapter 實踐手冊

本規格書針對微服務系統中**同時引入 Kafka 與 RabbitMQ 雙事件驅動（EDA）技術**的場景，以 **DDD 語義化 Port 契約** 與 **六角架構（Port-Adapter）** 為核心，提供標準的模組劃分、程式碼實作與配置外置化規格。

---

## 一、架構背景與設計意圖

在現代分散式微服務架構中，Kafka 與 RabbitMQ 各有專長且互不替代：

| 技術棧 | 核心專長 | 典型業務場景 | 系統定位 |
| :--- | :--- | :--- | :--- |
| **Apache Kafka** | • **極致高吞吐量**（百萬級 TPS）<br>• **持久化日誌儲存與順序保證**<br>• **事件溯源（Event Sourcing）與數據回放** | 訂單生命週期狀態廣播、行為日誌串流、異質資料庫 CDC 變更同步、大數據即時分析。 | **「領域事件串流（Domain Event Stream）」** |
| **RabbitMQ** | • **彈性智慧交換機路由**（Direct, Fanout, Topic, Headers）<br>• **開箱即用的延遲隊列（TTL + 死信隊列 DLX）**<br>• **點對點任務精準派遣與重試控制** | 訂單 30 分鐘超時未付自動取消、會員過期提醒、高優先級異步通知、點對點批次調度。 | **「任務調度與延遲隊列（Task & Delay Queue）」** |

### 傳統痛點 vs 方案 A（語義化 Port 模式）
- **傳統混雜模式**：業務服務直接注入 `KafkaTemplate` 和 `RabbitTemplate`，導致業務代碼與兩套底層 SDK 強耦合，無法單元測試與抽換。
- **方案 A 語義化 Port 模式**：
  - **業務端只關心「意圖」**：這是一筆「領域事件廣播」還是一筆「延遲任務」？
  - **底層技術全隔離**：上層注入純介面，由對應的 Starter Adapter 負責與真實 Broker 通訊。

---

## 二、總體架構與模組拓撲

```mermaid
flowchart TD
    subgraph BusinessDomain ["業務微服務 (如 OrderService)"]
        OrderBiz["業務領域邏輯\n(完全不依賴 Kafka / RabbitMQ SDK)"]
    end

    subgraph CoreCommon ["core-common (純契約模組)"]
        PortEvent["DomainEventPublisherPort\n(領域事件發布契約)"]
        PortDelay["DelayQueuePublisherPort\n(延遲任務發布契約)"]
        ModelEvent["EventEnvelope<T>\n(跨服務事件傳輸封裝)"]
        ModelDelay["DelayTaskEnvelope<T>\n(延遲任務封裝)"]
    end

    subgraph Starters ["技術適配器 Starter (按需引入)"]
        subgraph KafkaStarter ["core-starter-kafka"]
            AdapterKafka["KafkaDomainEventPublisherAdapter"]
            TemplateKafka["InfraKafkaTemplate"]
        end

        subgraph RabbitStarter ["core-starter-rabbitmq"]
            AdapterRabbit["RabbitDelayQueuePublisherAdapter"]
            TemplateRabbit["InfraRabbitTemplate"]
        end
    end

    subgraph Brokers ["實體消息中間件"]
        KafkaBroker[("Kafka Cluster\n(Topic: order-events)")]
        RabbitBroker[("RabbitMQ Cluster\n(TTL / Dead-Letter Exchange)")]
    end

    OrderBiz -->|1. 廣播訂單已建立| PortEvent
    OrderBiz -->|2. 排程30分鐘後超時取消| PortDelay

    PortEvent -.-> AdapterKafka
    AdapterKafka --> TemplateKafka
    TemplateKafka --> KafkaBroker

    PortDelay -.-> AdapterRabbit
    AdapterRabbit --> TemplateRabbit
    TemplateRabbit --> RabbitBroker
```

---

## 三、模組職責劃分

### 1. `core-common` (定義語義化契約，零框架依賴)
- 提供 `DomainEventPublisherPort`（領域事件發布介面）。
- 提供 `DelayQueuePublisherPort`（延遲任務發布介面）。
- 提供標準外殼 `EventEnvelope<T>` 與 `DelayTaskEnvelope<T>`。

### 2. `core-starter-kafka` (Kafka 技術切片)
- 實作 `KafkaDomainEventPublisherAdapter`，對接 `DomainEventPublisherPort`。
- 提供 `InfraKafkaTemplate`，負責自動注入 TraceId、發送回呼日誌與重試。
- 透過 `@ConditionalOnClass(KafkaTemplate.class)` 達成按需條件裝配。

### 3. `core-starter-rabbitmq` (RabbitMQ 技術切片)
- 實作 `RabbitDelayQueuePublisherAdapter`，對接 `DelayQueuePublisherPort`。
- 提供 `InfraRabbitTemplate`，自動宣告死信交換機（DLX）與 TTL 延遲機制。
- 透過 `@ConditionalOnClass(RabbitTemplate.class)` 達成按需條件裝配。

---

## 四、核心程式碼契約與適配器實作

### 1. 契約定義（位於 `core-common`）

#### (1) 領域事件發布契約 (DDD 領域專用)：
```java
package com.infra.common.port.messaging;

import com.infra.common.model.DomainEvent;

/**
 * 領域事件廣播 Port
 * 語義：面向 DDD 聚合根狀態變更，自動提取 event.getTargetId() 做為 Kafka Partition Key
 */
public interface DomainEventPublisherPort {
    <E extends DomainEvent> void publish(String topic, E event);
}
```

#### (2) 通用訊息發布契約 (常規廣播/通知/日誌)：
```java
package com.infra.common.port.messaging;

/**
 * 通用常規訊息發布 Port
 * 語義：面向非領域事件之常規資料、廣播、日誌串流與通知
 */
public interface MessagePublisherPort {
    void publish(String topic, Object payload);
    void publish(String topic, String key, Object payload);
}
```

#### (3) 延遲任務隊列契約：
```java
package com.infra.common.port.messaging;

import com.infra.common.model.DelayTaskEnvelope;

/**
 * 延遲任務隊列 Port
 * 語義：面向定時觸發、訂單超時關閉、重試隊列之任務 (預設由 RabbitMQ 實現)
 */
public interface DelayQueuePublisherPort {
    /**
     * 發送延遲任務
     * @param routingKey 目標路由鍵 / 隊列名稱
     * @param task 任務內容
     * @param delayMillis 延遲毫秒數
     */
    void publishDelayed(String routingKey, Object task, long delayMillis);
    <T> void publishDelayed(String routingKey, DelayTaskEnvelope<T> envelope);
}
```

---

### 2. Kafka 適配器（位於 `core-starter-kafka`）

```java
package com.infra.kafka.adapter;

import com.infra.common.model.EventEnvelope;
import com.infra.common.port.messaging.DomainEventPublisherPort;
import com.infra.kafka.template.InfraKafkaTemplate;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnMissingBean(DomainEventPublisherPort.class)
public class KafkaDomainEventPublisherAdapter implements DomainEventPublisherPort {

    private final InfraKafkaTemplate kafkaTemplate;

    @Override
    public void publish(String topic, String key, Object message) {
        kafkaTemplate.sendWithCallback(topic, key, message);
    }

    @Override
    public <T> void publish(String topic, EventEnvelope<T> envelope) {
        kafkaTemplate.sendWithCallback(topic, envelope.getEventId(), envelope);
    }
}
```

---

### 3. RabbitMQ 適配器（位於 `core-starter-rabbitmq`）

```java
package com.infra.rabbitmq.adapter;

import com.infra.common.model.DelayTaskEnvelope;
import com.infra.common.port.messaging.DelayQueuePublisherPort;
import com.infra.rabbitmq.template.InfraRabbitTemplate;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnMissingBean(DelayQueuePublisherPort.class)
public class RabbitDelayQueuePublisherAdapter implements DelayQueuePublisherPort {

    private final InfraRabbitTemplate rabbitTemplate;

    @Override
    public void publishDelayed(String routingKey, Object task, long delayMillis) {
        // 利用 x-delayed-message 或 TTL + 死信交換機 (DLX) 機制發送
        rabbitTemplate.sendDelayed(routingKey, task, delayMillis);
    }

    @Override
    public <T> void publishDelayed(String routingKey, DelayTaskEnvelope<T> envelope) {
        rabbitTemplate.sendDelayed(routingKey, envelope, envelope.getDelayMillis());
    }
}
```

---

## 五、業務微服務使用端實踐（以訂單服務為例）

### 1. 業務專案 `pom.xml` 宣告
```xml
<dependencies>
    <!-- 同時引入兩種 EDA Starter -->
    <dependency>
        <groupId>com.infra</groupId>
        <artifactId>core-starter-kafka</artifactId>
    </dependency>
    <dependency>
        <groupId>com.infra</groupId>
        <artifactId>core-starter-rabbitmq</artifactId>
    </dependency>
</dependencies>
```

### 2. 業務程式碼調用（徹底解耦）
```java
package com.ecommerce.order.service;

import com.infra.common.port.messaging.DelayQueuePublisherPort;
import com.infra.common.port.messaging.DomainEventPublisherPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    // 注入領域事件 Port (由 Kafka 實現)
    private final DomainEventPublisherPort domainEventPublisher;

    // 注入延遲隊列 Port (由 RabbitMQ 實現)
    private final DelayQueuePublisherPort delayQueuePublisher;

    public void processOrderCreated(OrderDTO order) {
        log.info("訂單建立成功，訂單號: {}", order.getOrderId());

        // 1. 走 Kafka：廣播訂單成立事件給庫存中心、推薦系統與大數據分析
        domainEventPublisher.publish("order-created-events", order.getOrderId(), order);

        // 2. 走 RabbitMQ：設定 30 分鐘超時檢查任務 (未付款自動取消)
        long thirtyMinutes = 30 * 60 * 1000L;
        delayQueuePublisher.publishDelayed("order-timeout-queue", order.getOrderId(), thirtyMinutes);
    }
}
```

---

## 六、配置外置化設計（業務端 application.yml 規範）

底層庫不寫死任何連線資訊，由業務專案在 `application.yml` 各自提供對應連線：

```yaml
spring:
  # 1. Kafka 集群連線 (供 core-starter-kafka 使用)
  kafka:
    bootstrap-servers: 192.168.1.200:9092
    producer:
      acks: all
      retries: 3

  # 2. RabbitMQ 伺服器連線 (供 core-starter-rabbitmq 使用)
  rabbitmq:
    host: 192.168.1.201
    port: 5672
    username: rabbit_user
    password: rabbit_password
    virtual-host: /ecommerce

# 3. 底層自定義可選參數
infra:
  messaging:
    kafka:
      enabled: true
      default-topic: default-order-topic
    rabbitmq:
      enabled: true
      delayed-exchange: delayed-task-exchange
```

---

## 七、總結評估

採用 **方案 A（DDD 語義化 Port 拆分）** 的核心優勢：
1. **業務端代碼語意極其清晰**：開發者清楚知道發出的訊息是「大數據即時事件串流」還是「排程延遲死信隊列」。
2. **零技術鎖定**：未來若延遲佇列改用 Redis Redisson 或 RocketMQ，業務程式碼連方法名稱都不需調整，只需替換 Adapter。
3. **按需彈性**：不需要 RabbitMQ 的微服務，只要不安裝 `core-starter-rabbitmq` 即可，不會帶來額外依賴負擔。
