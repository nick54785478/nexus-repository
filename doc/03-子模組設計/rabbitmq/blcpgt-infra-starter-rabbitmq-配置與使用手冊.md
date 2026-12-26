# `blcpgt-infra-starter-rabbitmq` 配置與使用手冊 (Quick Start & User Guide)

> **適用對象**：引入 `blcpgt-infra-starter-rabbitmq` 的下游業務微服務開發者  
> **環境需求**：Java 21 ｜ Spring Boot 4.2.0 ｜ RabbitMQ 3.x / 4.x  
> **延伸閱讀**：
> - 若需了解精簡六角形內部結構、關鍵設計決策（ADR）與 31 項測試矩陣，請參閱 [blcpgt-infra-starter-rabbitmq-子模組介紹與設計手冊.md](./blcpgt-infra-starter-rabbitmq-子模組介紹與設計手冊.md)。
> - 若需深入了解 AMQP 0.9.1 vs AMQP 1.0 協議本質與雙協議發布差異，請參閱 [blcpgt-infra-starter-rabbitmq-雙協議架構與設計手冊.md](./blcpgt-infra-starter-rabbitmq-雙協議架構與設計手冊.md)。

---

## Step 1：引入 Maven 依賴 (`pom.xml`)

透過 `blcpgt-infra-bom` 統一鎖定版本後，只需引入 `blcpgt-infra-starter-rabbitmq`（預設採用 AMQP 0.9.1，並自動帶入純 Java `blcpgt-infra-core` 與 Jackson 3）：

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

<!-- 2. 引入 RabbitMQ 獨立切片 (無須填寫 version) -->
<dependencies>
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-rabbitmq</artifactId>
    </dependency>

    <!-- (選配) 若需整合 HTTP 入口自動注入 X-Trace-Id 至 MDC，建議一併引入 -->
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-web</artifactId>
    </dependency>

    <!-- (選配) 僅當切換至 RabbitMQ 4.x 原生 AMQP 1.0 協議時才需額外加入 -->
    <!--
    <dependency>
        <groupId>org.springframework.amqp</groupId>
        <artifactId>spring-rabbitmq-client</artifactId>
    </dependency>
    -->
</dependencies>
```

---

## Step 2：配置 `application.yml`

SDK **不強制綁定**任何伺服器連線資訊；下游微服務須於 `spring.rabbitmq.*` 自行維護環境連線位址與憑證，並依需求調整 `blcpgt.rabbitmq.*`：

```yaml
spring:
  rabbitmq:
    host: ${RABBITMQ_HOST:localhost}
    port: ${RABBITMQ_PORT:5672}
    username: ${RABBITMQ_USER:admin}
    password: ${RABBITMQ_PASS:admin}
    # (選配) 若需啟用 Publisher Confirms & Returns 即時觀測，開啟以下三項即可搭配 SDK 回呼生效
    publisher-confirm-type: correlated
    publisher-returns: true
    template:
      mandatory: true
    # (選配) 消費端重試設定（重試耗盡後自動交由 SDK 裝配之 MessageRecoverer 處理）
    listener:
      simple:
        retry:
          enabled: true
          max-retries: 3
          initial-interval: 1000ms

# RabbitMQ SDK 外部化配置（以下皆為預設值，無特別需求可完全省略）
blcpgt:
  rabbitmq:
    enabled: true
    protocol: amqp-0-9-1              # 可切換：amqp-0-9-1 (預設) | amqp-1-0
    plugin-mode: false                # false = 原生 TTL+DLX；true = x-delayed-message 插件模式
    dead-letter-exchange: dlx.direct  # 預設死信交換機名稱
    dead-letter-queue: dlx.queue      # 預設死信佇列名稱
    confirm-callback-enabled: true    # 自動掛載 AMQP 0.9.1 Confirm/Returns 觀測告警
    recovery:
      enabled: true                   # 啟用毒丸防護 (自動設 defaultRequeueRejected=false 並裝配 MessageRecoverer)
      republish-to-dlq: false         # false = RejectAndDontRequeueRecoverer；true = RepublishMessageRecoverer 主動轉發至 DLX
      dead-letter-routing-key: ""     # republish-to-dlq=true 時可指定固定路由鍵；留空採 error.<原routingKey>

# (選配) 讓 Console 日誌自動印出 MDC traceId
logging:
  pattern:
    console: "%d{yyyy-MM-dd HH:mm:ss.SSS} [%thread] %-5level [%X{traceId}] %logger{36} - %msg%n"
```

### `blcpgt.rabbitmq.*` 完整屬性對照表

| 配置鍵 | 型別 | 預設值 | 說明 |
| :--- | :---: | :---: | :--- |
| `blcpgt.rabbitmq.enabled` | `boolean` | `true` | SDK 總開關；設為 `false` 時不裝配 Converter、Publisher、Listener 與 Recoverer。 |
| `blcpgt.rabbitmq.protocol` | `Enum` | `amqp-0-9-1` | 協議切換：`amqp-0-9-1`（`RabbitTemplate`）或 `amqp-1-0`（`spring-rabbitmq-client`）。 |
| `blcpgt.rabbitmq.plugin-mode` | `boolean` | `false` | 延遲模式：`false` 寫入 `expiration`（TTL+DLX）；`true` 寫入 `x-delay` 標頭（延遲插件）。 |
| `blcpgt.rabbitmq.dead-letter-exchange` | `String` | `dlx.direct` | 預設死信交換機名稱（`republish-to-dlq=true` 時作為轉發目標 Exchange）。 |
| `blcpgt.rabbitmq.dead-letter-queue` | `String` | `dlx.queue` | 預設死信佇列名稱參考配置。 |
| `blcpgt.rabbitmq.confirm-callback-enabled` | `boolean` | `true` | 是否為 AMQP 0.9.1 `RabbitTemplate` 自動掛載 NACK / Unroutable 觀測回呼。 |
| `blcpgt.rabbitmq.recovery.enabled` | `boolean` | `true` | 毒丸防護開關：自動裝配 `MessageRecoverer` 並將容器 `defaultRequeueRejected` 設為 `false`。 |
| `blcpgt.rabbitmq.recovery.republish-to-dlq` | `boolean` | `false` | `false`：拒絕不重入隊（交由佇列 DLX）；`true`：主動附帶異常堆疊轉發至 `dead-letter-exchange`。 |
| `blcpgt.rabbitmq.recovery.dead-letter-routing-key` | `String` | `""` | `republish-to-dlq=true` 時的目標路由鍵；留空則由 Spring 自動加上 `error.` 前綴。 |

---

## Step 3：一行宣告延遲佇列拓撲 (`DelayQueueTopology`)

在微服務的 `config/` 套件中使用 `DelayQueueTopology.ttlPair(...)`，免除重複撰寫多組 `Queue` / `Exchange` / `Binding` Bean 的樣板：

```java
package com.mybiz.order.config;

import com.blcpgt.sdk.rabbitmq.iface.DelayQueueTopology;
import org.springframework.amqp.core.Declarables;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OrderRabbitTopologyConfig {

    public static final String ORDER_DELAY_TTL_QUEUE = "order.delay.ttl.queue";
    public static final String ORDER_DELAY_WORK_QUEUE = "order.delay.queue";

    /**
     * 模式 A：透過預設 Direct Exchange 建立 TTL 緩衝佇列 -> 工作佇列對
     */
    @Bean
    public Declarables orderDelayQueues() {
        return DelayQueueTopology.ttlPair(ORDER_DELAY_TTL_QUEUE, ORDER_DELAY_WORK_QUEUE);
    }

    /**
     * 模式 B：若需自訂具名死信交換機 (DLX) 與路由鍵，使用四參數重載即可一次建構 Exchange + Queue + Binding
     */
    @Bean
    public Declarables couponDelayQueues() {
        return DelayQueueTopology.ttlPair(
                "coupon.delay.ttl.queue",
                "coupon.delay.queue",
                "coupon.dlx.direct",
                "coupon.expired"
        );
    }
}
```

---

## Step 4：定義純粹的業務事件 (`BaseEvent`)

業務事件僅需實作 `com.blcpgt.sdk.core.model.BaseEvent`（零 Lombok、零 Spring、零 Jackson 註解），支援 Java 21 `record` 或純 Java 不可變類別：

```java
package com.mybiz.order.application.contract;

import com.blcpgt.sdk.core.model.BaseEvent;

/**
 * 訂單超時檢查事件 (Java 21 Record)
 */
public record OrderTimeoutCheckEvent(
        String orderNo,
        Long userId,
        long delaySeconds
) implements BaseEvent {
}
```

---

## Step 5：生產端發送訊息（延遲發布 vs 即時發布）

本模組同時提供兩個對外發布 Port：[RabbitMessagePublisher](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/main/java/com/blcpgt/sdk/rabbitmq/application/port/RabbitMessagePublisher.java) 與 [RabbitDelayPublisher](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/main/java/com/blcpgt/sdk/rabbitmq/application/port/RabbitDelayPublisher.java)。兩者皆約束 `BaseEvent`、支援 AMQP 0.9.1 / 1.0 雙協議與三層 `X-Trace-Id` 兜底，差異與選型如下：

### 1. 兩者發布差異對照表

| 比較維度 | `RabbitMessagePublisher`（即時發布） | `RabbitDelayPublisher`（延遲發布） |
| :--- | :--- | :--- |
| **業務定位** | **即時任務派發 / 路由通知**（送出即刻消費） | **定時延遲調度**（暫存倒數，到期才觸發消費） |
| **方法簽章** | • `publish(exchange, routingKey, event)`<br>• `publishToQueue(queue, event)` | • `publishDelayed(queueOrRoutingKey, event, delayMillis)`<br>• `publishDelayed(queueOrRoutingKey, DelayTaskEnvelope)` |
| **路由靈活度** | 支援指定任意 `Direct` / `Topic` / `Fanout` Exchange（如 `order.*` 模糊路由），亦可直投佇列 | 聚焦於單一 `queueOrRoutingKey`（預設 Direct Exchange 投遞至 TTL 緩衝佇列或插件交換機） |
| **AMQP 訊息屬性** | 僅寫入 `X-Trace-Id` 標頭，**不設定**過期或延遲屬性 | 除了 `X-Trace-Id`，還會依 `plugin-mode` 寫入 `expiration`（TTL+DLX）或 `x-delay` 標頭 |
| **標準外殼重載** | 無（直接傳 `BaseEvent`） | 支援 `DelayTaskEnvelope` 重載，自動讀取 `envelope.getDelayMillis()` |
| **Broker 內部路徑** | Producer $\rightarrow$ Exchange $\rightarrow$ **目標工作佇列** $\rightarrow$ Consumer **立即消費** | Producer $\rightarrow$ **TTL 緩衝佇列（倒數）** $\xrightarrow{\text{到期 DLX}}$ **目標工作佇列** $\rightarrow$ Consumer **到期消費** |

### 2. 典型業務情境選型指南

| 實際業務情境 | 建議選用 | 原因與運作方式 |
| :--- | :--- | :--- |
| **訂單建立後：即時發送確認信 / 簡訊、同步推送風控審核** | `RabbitMessagePublisher.publish(exchange, routingKey, event)` | 須立刻觸發下游處理，且常需透過 Topic Exchange（例如 `order.created.*`）依規則分發至多個業務佇列。 |
| **背景重耗時工作：匯出大型報表、產生 PDF 發票** | `RabbitMessagePublisher.publishToQueue(queue, event)` | 不需要延遲也不需要複雜路由，點對點直投工作佇列由 Worker 立即非同步消化，避免阻塞 API 回應。 |
| **訂單 30 分鐘未付款自動關單** | `RabbitDelayPublisher.publishDelayed(ttlQueue, event, 1_800_000L)` | 訊息先進入無人消費的 TTL 緩衝佇列靜置 30 分鐘，到期由 DLX 轉發至關單工作佇列，再由消費端檢查付款狀態決定是否取消訂單。 |
| **優惠券到期前提醒、會員試用期結束提醒、失敗任務延遲 N 秒重試** | `RabbitDelayPublisher.publishDelayed(ttlQueue, DelayTaskEnvelope)` | 需於未來指定時間點觸發，且搭配 `DelayTaskEnvelope` 可一併攜帶 `taskId`（供冪等去重）與 `taskType`（供任務分類監控）。 |

> [!TIP]
> **實戰常見組合**：同一個業務流程常會同時使用兩者——例如「建立訂單」當下，先用 `RabbitMessagePublisher` 立即派發下單通知，同時用 `RabbitDelayPublisher` 排程一筆 30 分鐘後的超時未付關單檢查任務。

### 3. 延遲發布範例 (`RabbitDelayPublisher`)
```java
@Component
public class OrderDelayPublisherAdapter implements OrderDelayPublisherPort {

    private final RabbitDelayPublisher rabbitDelayPublisher;

    public OrderDelayPublisherAdapter(RabbitDelayPublisher rabbitDelayPublisher) {
        this.rabbitDelayPublisher = rabbitDelayPublisher;
    }

    /**
     * 方式 A：直接投遞純業務 BaseEvent（最簡潔）
     */
    @Override
    public void scheduleTimeoutCheck(OrderTimeoutCheckEvent event, long delayMillis) {
        rabbitDelayPublisher.publishDelayed(
                OrderRabbitTopologyConfig.ORDER_DELAY_TTL_QUEUE,
                event,
                delayMillis
        );
    }

    /**
     * 方式 B：以標準外殼 DelayTaskEnvelope 包裝投遞（適合需攜帶 taskId / taskType / timestamp 的調度任務）
     */
    @Override
    public void scheduleWithEnvelope(OrderTimeoutCheckEvent event, long delayMillis) {
        DelayTaskEnvelope<OrderTimeoutCheckEvent> envelope = DelayTaskEnvelope.of(
                "ORDER_AUTO_CANCEL",
                event,
                delayMillis,
                null // 留空時 SDK 會自動依 MDC -> UUID 補齊並同步回填至外殼與 Header
        );
        rabbitDelayPublisher.publishDelayed(
                OrderRabbitTopologyConfig.ORDER_DELAY_TTL_QUEUE,
                envelope
        );
    }
}
```

### 4. 一般即時發布範例 (`RabbitMessagePublisher`)
```java
@Component
public class NotificationPublisherAdapter {

    private final RabbitMessagePublisher rabbitMessagePublisher;

    public NotificationPublisherAdapter(RabbitMessagePublisher rabbitMessagePublisher) {
        this.rabbitMessagePublisher = rabbitMessagePublisher;
    }

    /**
     * 方式 A：指定 Exchange 與 RoutingKey（適用 Direct / Topic / Fanout 路由）
     */
    public void publishToTopic(OrderTimeoutCheckEvent event) {
        rabbitMessagePublisher.publish("order.topic.exchange", "order.notify.timeout", event);
    }

    /**
     * 方式 B：直投目標佇列（透過預設 Direct Exchange）
     */
    public void sendDirectToQueue(OrderTimeoutCheckEvent event) {
        rabbitMessagePublisher.publishToQueue("order.notify.work.queue", event);
    }
}
```

---

## Step 6：消費端零樣板實作 (`BaseEventListener<E>`)

下游 Consumer **完全不需寫 `@RabbitListener`、`ObjectMapper` 反序列化或 `MDC` 清理**；只要加上 `@Component` 並繼承 `BaseEventListener<E>`，`RabbitSdkAutoConfiguration` 會自動掃描並註冊監聽端點：

### 1. 消費純業務 `BaseEvent`
```java
package com.mybiz.order.presentation.consumer;

import com.blcpgt.sdk.core.constant.TraceConstants;
import com.blcpgt.sdk.rabbitmq.iface.BaseEventListener;
import com.mybiz.order.application.contract.OrderTimeoutCheckEvent;
import com.mybiz.order.config.OrderRabbitTopologyConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class OrderTimeoutCheckConsumer extends BaseEventListener<OrderTimeoutCheckEvent> {

    private static final Logger log = LoggerFactory.getLogger(OrderTimeoutCheckConsumer.class);

    public OrderTimeoutCheckConsumer(ObjectMapper objectMapper) {
        super(objectMapper);
    }

    @Override
    public String getQueue() {
        return OrderRabbitTopologyConfig.ORDER_DELAY_WORK_QUEUE;
    }

    @Override
    protected void handle(OrderTimeoutCheckEvent event) {
        log.info("開始檢查超時訂單: OrderNo=[{}], TraceId=[{}]",
                event.orderNo(), MDC.get(TraceConstants.MDC_TRACE_ID_KEY));
        // 呼叫應用層 UseCase 執行超時關單邏輯
    }
}
```

### 2. 消費巢狀泛型 `DelayTaskEnvelope<E>` 與冪等去重
```java
@Component
public class OrderEnvelopeConsumer extends BaseEventListener<DelayTaskEnvelope<OrderTimeoutCheckEvent>> {

    private final IdempotencyRepository idempotencyRepository;

    public OrderEnvelopeConsumer(ObjectMapper objectMapper, IdempotencyRepository idempotencyRepository) {
        super(objectMapper);
        this.idempotencyRepository = idempotencyRepository;
    }

    @Override
    public String getQueue() {
        return "order.envelope.work.queue";
    }

    /**
     * 覆寫冪等前置檢查：若 taskId 已處理過則自動略過 handle()
     */
    @Override
    protected boolean isDuplicate(DelayTaskEnvelope<OrderTimeoutCheckEvent> envelope) {
        return idempotencyRepository.exists(envelope.getTaskId());
    }

    @Override
    protected void handle(DelayTaskEnvelope<OrderTimeoutCheckEvent> envelope) {
        OrderTimeoutCheckEvent payload = envelope.getPayload(); // 強型別自動反序列化，非 LinkedHashMap
        // 執行業務邏輯
    }

    /**
     * 僅在 handle() 成功無異常時才會執行標記；拋錯時不會誤標記，保留重試與 DLQ 語意
     */
    @Override
    protected void markProcessed(DelayTaskEnvelope<OrderTimeoutCheckEvent> envelope) {
        idempotencyRepository.save(envelope.getTaskId());
    }
}
```

---

## Step 7：無痛切換至 RabbitMQ 4.x AMQP 1.0

當 Broker 升級至 RabbitMQ 4.x 並欲切換為原生 AMQP 1.0 協議時，**業務程式碼（`RabbitDelayPublisher` / `RabbitMessagePublisher`）一行都不用改**，僅需三步：

1. 在下游 `pom.xml` 補上可選依賴 `org.springframework.amqp:spring-rabbitmq-client`。
2. 在 `application.yml` 設定 `blcpgt.rabbitmq.protocol: amqp-1-0`。
3. 宣告一個 `AmqpConnectionFactory` Bean（SDK 會自動組裝 `RabbitAmqpTemplate` 並套用 Jackson 3 `MessageConverter`）：
   ```java
   @Configuration
   public class RabbitAmqp10Config {

       @Bean
       public AmqpConnectionFactory amqpConnectionFactory() {
           Environment environment = new AmqpEnvironmentBuilder().build();
           return new SingleAmqpConnectionFactory(environment);
       }
   }
   ```

---

## Step 8：單元測試撰寫範本

### 1. 測試 `BaseEventListener` 子類（無須啟動 RabbitMQ）
```java
class OrderTimeoutCheckConsumerTest {

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @Test
    void shouldConsumeOrderTimeoutEventAndCleanMdc() {
        OrderTimeoutCheckConsumer consumer = new OrderTimeoutCheckConsumer(objectMapper);
        String rawJson = objectMapper.writeValueAsString(
                new OrderTimeoutCheckEvent("ORD-2026-001", 1001L, 30L)
        );

        assertDoesNotThrow(() -> consumer.process(rawJson, "trace-test-001"));
        assertThat(MDC.get(TraceConstants.MDC_TRACE_ID_KEY)).isNull();
    }
}
```

### 2. 測試六角形 Outbound Adapter（Mock `RabbitDelayPublisher`）
可參考專案內完整實作範例：[RabbitDelaySamplePublisherAdapterTest.java](../../../demo-service/src/test/java/com/infra/rabbitmq/infrastructure/adapter/RabbitDelaySamplePublisherAdapterTest.java)。

---

## Step 9：常見問題與避坑指南 (FAQ)

| 常見現象 | 原因說明 | 建議解法 |
| :--- | :--- | :--- |
| **編譯出現 `Jackson2JsonMessageConverter` 棄用警告** | Spring Boot 4.2 / Spring AMQP 4.2 已棄用 Jackson 2 轉換器。 | 直接刪除下游自建的 `Jackson2JsonMessageConverter` Bean，交由 SDK `RabbitMessageConverterAutoConfiguration` 自動裝配 Jackson 3 `JacksonJsonMessageConverter`。 |
| **消費端拋出異常後瘋狂重試刷爆日誌** | 未關閉 `defaultRequeueRejected` 導致訊息無限重回佇列。 | 保持預設 `blcpgt.rabbitmq.recovery.enabled=true`（SDK 已自動關閉無限 requeue）；如需將失敗訊息留存排查，可再開啟 `republish-to-dlq: true` 並設定 `spring.rabbitmq.listener.simple.retry.enabled=true`。 |
| **切到 `amqp-1-0` 後啟動報找不到 `RabbitDelayPublisher` Bean** | 未引入可選依賴 `spring-rabbitmq-client` 或未註冊 `AmqpConnectionFactory` / `RabbitAmqpTemplate`。 | 依 Step 7 補齊依賴與 `AmqpConnectionFactory` Bean。 |
| **為什麼我沒有傳入 `X-Trace-Id`，消費端卻還是有 32 碼追蹤碼？** | SDK 發布端內建三層兜底（`MDC` $\rightarrow$ `DelayTaskEnvelope.traceId` $\rightarrow$ 自動 UUID）；若與 `blcpgt-infra-starter-web` 併用，HTTP 請求與 MQ 消費端會自動串成同一組 `traceId`。 | 屬預期設計，無須額外處理；在日誌格式加上 `%X{traceId}` 即可全鏈路對照。 |
| **同一個應用建立多個 `BaseEventListener` 子類會衝突嗎？** | 不會。`getListenerId()` 預設採去代理後的子類簡名，並由 `RabbitListenerConfigurer` 獨立註冊為不同端點。 | 若同一個類別被宣告成多個 Bean 實例，只需覆寫 `getListenerId()` 回傳唯一名稱即可。 |
