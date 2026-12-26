# `blcpgt-infra-starter-rabbitmq` 雙協議架構與設計手冊 (AMQP 0.9.1 vs AMQP 1.0)

> **模組座標**：`com.blcpgt.sdk:blcpgt-infra-starter-rabbitmq:1.0.0-SNAPSHOT`  
> **技術基準**：Java 21 ｜ Spring Boot 4.2.0 ｜ `spring-boot-starter-rabbitmq` (AMQP 0.9.1) ｜ `spring-rabbitmq-client` (AMQP 1.0)  
> **架構範本**：精簡六角形 SDK 範本（單一 Port `RabbitDelayPublisher` + 雙協議 Adapter 條件切換）

---

## 一、AMQP 0.9.1 與 AMQP 1.0 的核心差異

Spring Boot 4.2.0 正式將 AMQP 生態明確劃分：原本的 `spring-boot-starter-amqp` 轉型為跨廠商通用 AMQP 1.0 Starter，而 RabbitMQ 拆出專屬的 `spring-boot-starter-rabbitmq`（AMQP 0.9.1）與 `spring-rabbitmq-client`（RabbitMQ 4.x 原生 AMQP 1.0）。兩代協議在底層設計哲學上有本質區別：

| 比較維度 | AMQP 0.9.1（傳統 RabbitMQ 協議） | AMQP 1.0（ISO/IEC 19464 國際標準協議） |
| :--- | :--- | :--- |
| **協議設計定位** | **Broker 模型導向**：協議本身硬性規定了 `Exchange`、`Binding`、`Queue` 的拓撲模型。 | **網路傳輸層導向（Wire-level Protocol）**：只定義對等節點間的 `Connection`、`Session`、`Link` 與 `Message` 傳輸規範，不綁死 Broker 內部拓撲。 |
| **Spring 4.2 對應模組** | `spring-boot-starter-rabbitmq`（底層 `spring-rabbit` + `com.rabbitmq:amqp-client`） | RabbitMQ 專屬：`org.springframework.amqp:spring-rabbitmq-client`（底層 `com.rabbitmq.client:amqp-client`）<br>*(註：跨廠商通用 AMQP 1.0 `spring-boot-starter-amqp` 列於 `doc/BACKLOG.md` P1)* |
| **RabbitMQ 伺服器支援** | RabbitMQ 全版本（3.x / 4.x）預設核心協議 | RabbitMQ **4.0+** 原生內建為一級核心協議（無須外掛）；3.x 需額外啟用 `rabbitmq_amqp1_0` 外掛 |
| **核心操作模板** | `RabbitTemplate`（同步呼叫風格） | `RabbitAmqpTemplate`（實作 `AsyncAmqpTemplate`，原生非同步 `CompletableFuture<Boolean>`） |
| **連線與多工模型** | TCP 連線切分為多個邏輯 `Channel`，由 `CachingConnectionFactory` 維護快取池 | 基於 `Environment` 與 `AmqpConnectionFactory`，以單一長連線承載多條雙向 `Link`，並原生內建自動斷線恢復與叢集拓撲感知 |
| **確認機制（Confirm）** | 預設發射即忘（Fire-and-Forget）；若需 Broker 確認須額外開啟 `publisher-confirm-type` 並設定 `CorrelationData` | 原生內建訊息結算（Settlement / Disposition），每次 `convertAndSend(...)` 直接回傳 `CompletableFuture<Boolean>` 代表 Broker 是否確認接收 |

---

## 二、兩者在 `blcpgt-infra-starter-rabbitmq` 中扮演的角色

本子模組採用**精簡六角形架構（`application/port` + `infra/adapter` + `config`）**，將「延遲調度業務能力」與「底層 AMQP 協議細節」徹底解耦：

```text
blcpgt-infra-starter-rabbitmq/
└── src/main/java/com/blcpgt/sdk/rabbitmq/
    ├── iface/
    │   ├── BaseEventListener.java                    # 【消費端零樣板基底】自動註冊 + Jackson 3 泛型反序列化 + MDC + 冪等預留
    │   └── DelayQueueTopology.java                   # 【拓撲建構工具】一行宣告 TTL + DLX Declarables
    ├── application/
    │   ├── port/
    │   │   ├── RabbitDelayPublisher.java             # 【延遲發布 Port】約束 <E extends BaseEvent>
    │   │   └── RabbitMessagePublisher.java           # 【即時發布 Port】支援 Exchange+RoutingKey 與佇列直投
    │   └── contract/
    │       └── DelayTaskEnvelope.java                # 【延遲任務外殼】實作 core.BaseEvent
    ├── infra/
    │   └── adapter/
    │       ├── RabbitTraceIdResolver.java                # 【雙協議共用】三層 TraceId 解析與外殼回填
    │       ├── amqp091/                                  # 【AMQP 0.9.1 實作群 (spring-rabbit / RabbitTemplate)】
    │       │   ├── RabbitDelayPublisherImpl.java
    │       │   ├── RabbitMessagePublisherImpl.java
    │       │   └── RabbitTemplateCallbackInitializer.java
    │       └── amqp10/                                   # 【AMQP 1.0 實作群 (spring-rabbitmq-client / RabbitAmqpTemplate)】
    │           ├── RabbitAmqp10DelayPublisherImpl.java
    │           └── RabbitAmqp10MessagePublisherImpl.java
    └── config/
        ├── RabbitSdkProperties.java                  # blcpgt.rabbitmq.* (協議/回呼/毒丸恢復策略)
        ├── RabbitMessageConverterAutoConfiguration.java # Jackson 3 JacksonJsonMessageConverter 自動裝配 (before RabbitAutoConfiguration)
        └── RabbitSdkAutoConfiguration.java           # 雙協議發布 + BaseEventListener 自動註冊 + MessageRecoverer 毒丸防護
```

### 雙協議角色分工與裝配關係圖

```mermaid
flowchart LR
    subgraph Microservice ["下游業務微服務"]
        Biz["業務層注入<br/>RabbitDelayPublisher"]
    end

    subgraph RabbitStarter ["blcpgt-infra-starter-rabbitmq 精簡六角形結構"]
        Port["application.port<br/>RabbitDelayPublisher"]
        AutoCfg["config.RabbitSdkAutoConfiguration<br/>依 blcpgt.rabbitmq.protocol 條件裝配"]

        subgraph Branch091 ["AMQP 0.9.1 分支 預設開箱即用"]
            Adapter091["infra.adapter<br/>RabbitDelayPublisherImpl"]
            Tpl091["Spring RabbitTemplate"]
        end

        subgraph Branch10 ["AMQP 1.0 分支 選配 spring-rabbitmq-client"]
            Adapter10["infra.adapter<br/>RabbitAmqp10DelayPublisherImpl"]
            Tpl10["Spring RabbitAmqpTemplate"]
        end
    end

    Biz --> Port
    AutoCfg -.->|"protocol = amqp-0-9-1 預設"| Adapter091
    AutoCfg -.->|"protocol = amqp-1-0"| Adapter10
    Adapter091 -.->|"implements"| Port
    Adapter10 -.->|"implements"| Port
    Adapter091 --> Tpl091
    Adapter10 --> Tpl10
```

### 具體角色定位
1. **AMQP 0.9.1 (`RabbitDelayPublisherImpl`) — 預設開箱相容主力**：
   - 對應 `spring-boot-starter-rabbitmq`（必選依賴），確保所有現有 RabbitMQ 3.x / 4.x 微服務零配置即可直接啟動使用。
   - 零額外依賴成本：未開啟 AMQP 1.0 時，完全不會載入 `spring-rabbitmq-client` 與其底層 AMQP 1.0 依賴。
2. **AMQP 1.0 (`RabbitAmqp10DelayPublisherImpl`) — 面向 RabbitMQ 4.x 的選配演進路線**：
   - 對應 `org.springframework.amqp:spring-rabbitmq-client`（宣告為 `<optional>true</optional>`），並透過 `RabbitSdkAutoConfiguration.Amqp10Configuration` 靜態內部類與 `@ConditionalOnClass(RabbitAmqpTemplate.class)` 完全隔離。
   - 當下游微服務升級至 RabbitMQ 4.x 並希望享受原生 AMQP 1.0 非同步確認與長連線效能紅利時，**無須修改任何一行業務程式碼**，僅需加依賴並切換 `blcpgt.rabbitmq.protocol=amqp-1-0` 即可平滑升級。

---

## 三、兩者的發布流程與實作差異

雖然兩者都實作同一個 `RabbitDelayPublisher.publishDelayed(queueOrRoutingKey, event, delayMillis)` 介面，但在「執行模型」、「確認回呼」與「例外行為」上有明顯差異：

### 1. 發布機制逐項對照表

| 比較項目 | `RabbitDelayPublisherImpl` (AMQP 0.9.1) | `RabbitAmqp10DelayPublisherImpl` (AMQP 1.0) |
| :--- | :--- | :--- |
| **底層呼叫 API** | `rabbitTemplate.convertAndSend(key, event, postProcessor)` | `rabbitAmqpTemplate.convertAndSend(queue, event, postProcessor)` |
| **方法回傳值** | `void`（同步提交至 AMQP Channel） | `CompletableFuture<Boolean>`（原生非同步回傳 Broker 確認結果） |
| **延遲設定方式** | 共用 `MessagePostProcessor`：<br>• `pluginMode=false`：`setExpiration(String.valueOf(delayMillis))`（TTL + DLX）<br>• `pluginMode=true`：`setHeader("x-delay", delayMillis)`（延遲插件） | 完全對齊同一套 `MessagePostProcessor`：<br>• `pluginMode=false`：`setExpiration(String.valueOf(delayMillis))`<br>• `pluginMode=true`：`setHeader("x-delay", delayMillis)` |
| **全鏈路追蹤透傳** | 三層解析並寫入 AMQP Header `X-Trace-Id`：<br>`MDC.get("traceId")` $\rightarrow$ `DelayTaskEnvelope.getTraceId()` $\rightarrow$ `TraceConstants.generateTraceId()` 自動兜底（並同步回填外殼） | 完全一致的三層解析與自動兜底策略，確保排程或非 HTTP 執行緒投遞時 `X-Trace-Id` 永不為空 |
| **發送結果觀測與異常處理** | 同步呼叫，網路或序列化錯誤於當下執行緒直接拋出；未開啟 Publisher Confirms 時僅代表已提交本地緩衝。 | 掛載 `future.whenComplete((accepted, ex) -> ...)` 非同步觀測三種狀態：<br>• `ex != null`：輸出 ERROR 日誌與完整堆疊<br>• `accepted == true`：輸出 DEBUG 確認 Broker 已接收<br>• `accepted == false`：輸出 WARN 告警 Broker 拒絕／未確認 |
| **自動裝配模板支援** | 直接複用 Spring Boot `RabbitAutoConfiguration` 建立的 `RabbitTemplate` | 若下游僅提供 `AmqpConnectionFactory` 尚未手動建立模板，SDK 自動裝配 `RabbitAmqpTemplate` 並複用容器內 `MessageConverter` |

### 2. 雙協議發布流程時序對照圖

```mermaid
sequenceDiagram
    autonumber
    participant Biz as 下游業務服務
    participant P091 as RabbitDelayPublisherImpl (0.9.1)
    participant P10 as RabbitAmqp10DelayPublisherImpl (1.0)
    participant Broker as RabbitMQ Broker

    rect rgb(240, 248, 255)
        Note over Biz,Broker: 模式 A：AMQP 0.9.1 發布流程 (預設)
        Biz->>P091: publishDelayed(queue, BaseEvent, delayMillis)
        Note over P091: 檢核非空 -> 讀 MDC traceId<br/>MessagePostProcessor 注入 expiration/x-delay 與 X-Trace-Id
        P091->>Broker: RabbitTemplate.convertAndSend(...) [同步提交]
        P091-->>Biz: 方法立即返回 void
    end

    rect rgb(245, 255, 245)
        Note over Biz,Broker: 模式 B：AMQP 1.0 發布流程 (spring-rabbitmq-client)
        Biz->>P10: publishDelayed(queue, BaseEvent, delayMillis)
        Note over P10: 檢核非空 -> 讀 MDC traceId<br/>MessagePostProcessor 注入 expiration/x-delay 與 X-Trace-Id
        P10->>Broker: RabbitAmqpTemplate.convertAndSend(...) [非同步發送]
        P10-->>Biz: 主執行緒立即返回 (不阻塞)
        Broker-->>P10: CompletableFuture 回呼 (accepted / exception)
        Note over P10: whenComplete 記錄確認成功 / 拒絕告警 / 異常堆疊
    end
```

---

## 四、如何在下游微服務中切換協議

### 1. 使用預設 AMQP 0.9.1（零額外配置）
下游只需引入 `blcpgt-infra-starter-rabbitmq`，並配置 `spring.rabbitmq.*`：
```yaml
blcpgt:
  rabbitmq:
    enabled: true
    protocol: amqp-0-9-1   # 預設值，可省略
    plugin-mode: false     # false: TTL+DLX；true: x-delayed-message 插件
```

### 2. 切換為 RabbitMQ 4.x AMQP 1.0（零業務程式碼修改）
1. **在下游微服務 `pom.xml` 補上可選依賴**（版本已由 Spring Boot 4.2.0 管理）：
   ```xml
   <dependency>
       <groupId>org.springframework.amqp</groupId>
       <artifactId>spring-rabbitmq-client</artifactId>
   </dependency>
   ```
2. **在下游微服務 `application.yml` 切換協議開關**：
   ```yaml
   blcpgt:
     rabbitmq:
       enabled: true
       protocol: amqp-1-0   # 自動切換裝配 RabbitAmqp10DelayPublisherImpl
       plugin-mode: false
   ```
3. **提供 `AmqpConnectionFactory` Bean**（SDK 會自動替您組裝 `RabbitAmqpTemplate` 並套用容器內的 `MessageConverter`）：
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

## 五、與 Backlog 通用 AMQP 1.0 切片的邊界釐清

| 項目 | 本模組 AMQP 1.0 分支 (`blcpgt-infra-starter-rabbitmq`) | 未來 Backlog (`blcpgt-infra-starter-amqp`) |
| :--- | :--- | :--- |
| **底層依賴** | `org.springframework.amqp:spring-rabbitmq-client` | `org.springframework.boot:spring-boot-starter-amqp`（`spring-amqp-client` + `qpid-protonj2`） |
| **適用 Broker** | 專注於 **RabbitMQ 4.x**（深度利用 RabbitMQ 專屬拓撲與管理 API） | **跨廠商通用**（ActiveMQ Artemis、Azure Service Bus、Solace、RabbitMQ 4.x 等） |
| **目前狀態** | **已落地完成並通過 31 項單元測試** | 已收錄於 [doc/BACKLOG.md](../../BACKLOG.md)（P1） |

---

## 六、消費端零樣板基底：`BaseEventListener<E>`

比照 `blcpgt-infra-starter-kafka` 的 `BaseEventHandler<E>`，本模組於 `iface/` 提供 [BaseEventListener.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/main/java/com/blcpgt/sdk/rabbitmq/iface/BaseEventListener.java)：
- **官方 `RabbitListenerConfigurer` 零樣板自動掛載**：由 `RabbitSdkAutoConfiguration.ListenerConfiguration` 自動掃描容器內所有 `BaseEventListener<?>` Bean 並透過 `SimpleRabbitListenerEndpoint` 註冊監聽端點，下游子類無須手寫 `@RabbitListener`。
- **支援純業務事件與巢狀泛型外殼**：透過 `ResolvableType` + Jackson 3 `JavaType` 完整保留泛型結構，同時支援 `BaseEventListener<OrderTimeoutEvent>` 與 `BaseEventListener<DelayTaskEnvelope<OrderTimeoutEvent>>`。
- **完整 Template Method 生命週期**：原始 AMQP `Message` UTF-8 JSON 反序列化 $\rightarrow$ 還原 MDC `traceId`（優先 AMQP Header `X-Trace-Id`，次之 `DelayTaskEnvelope.getTraceId()`） $\rightarrow$ `isDuplicate(event)` $\rightarrow$ `handle(event)` $\rightarrow$ `markProcessed(event)` $\rightarrow$ `finally` 清理 MDC。

```java
@Component
public class OrderTimeoutListener extends BaseEventListener<OrderTimeoutEvent> {

    public OrderTimeoutListener(ObjectMapper objectMapper) {
        super(objectMapper);
    }

    @Override
    public String getQueue() {
        return "order.timeout.work.queue";
    }

    @Override
    protected void handle(OrderTimeoutEvent event) {
        // 僅專注核心業務邏輯，MDC traceId 已自動還原
    }
}
```

---

## 七、完備化核心能力一覽（P0 已落地）

1. **Jackson 3 `JacksonJsonMessageConverter` 自動裝配**：透過 [RabbitMessageConverterAutoConfiguration.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/main/java/com/blcpgt/sdk/rabbitmq/config/RabbitMessageConverterAutoConfiguration.java) 排列於 `RabbitAutoConfiguration` 之前，自動註冊基於單例 `JsonMapper` 的 Jackson 3 轉換器，徹底取代已棄用的 `Jackson2JsonMessageConverter`。
2. **一般即時發布 Port (`RabbitMessagePublisher`)**：提供 `publish(exchange, routingKey, event)` 與 `publishToQueue(queue, event)`，同步具備 AMQP 0.9.1 與 AMQP 1.0 雙協議實作。
3. **消費端毒丸訊息防護**：自動裝配 `MessageRecoverer`（預設 `RejectAndDontRequeueRecoverer`，設 `blcpgt.rabbitmq.recovery.republish-to-dlq=true` 時切換為 `RepublishMessageRecoverer` 轉發 DLX 並附帶異常堆疊），並透過 `ContainerCustomizer` 預設停用無限 `requeue`（`defaultRequeueRejected=false`）。
4. **Publisher Confirms & Returns 統一觀測回呼**：透過 `blcpgt.rabbitmq.confirm-callback-enabled=true`（預設開啟）自動掛載 NACK 與 Unroutable 路由遺失告警（附 `X-Trace-Id`），若下游已自訂則安全讓位。
5. **延遲佇列拓撲工具 (`DelayQueueTopology`)**：以 `DelayQueueTopology.ttlPair(ttlQueue, workQueue)`（或四參數自訂 DLX）一行回傳 `Declarables`，零樣板宣告完整延遲佇列對。

---

## 八、單元測試涵蓋矩陣（共 31 項測試）

| 測試類別 | 測試數 | 驗證重點 |
| :--- | :---: | :--- |
| [BaseEventListenerTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/iface/BaseEventListenerTest.java) | 5 | `@EnableRabbit` + `RabbitListenerConfigurer` 多子類自動註冊不衝突、AMQP `Message` 反序列化與 MDC 透傳、冪等去重略過、巢狀泛型 `DelayTaskEnvelope<E>` 與外殼 `traceId` 退避、異常不誤標記與非法 JSON 快速失敗。 |
| [DelayQueueTopologyTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/iface/DelayQueueTopologyTest.java) | 2 | 預設 Direct Exchange 延遲佇列對、自訂 DLX + Binding 完整拓撲與空值參數防護。 |
| [RabbitMessagePublisherImplTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/infra/adapter/amqp091/RabbitMessagePublisherImplTest.java) | 2 | AMQP 0.9.1 指定 Exchange/RoutingKey 即時發布與 `publishToQueue` 直投佇列（含 MDC 與兜底 UUID）。 |
| [RabbitAmqp10MessagePublisherImplTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/infra/adapter/amqp10/RabbitAmqp10MessagePublisherImplTest.java) | 2 | AMQP 1.0 指定 Exchange 路由、佇列直投多載、非同步確認與異常回呼容錯。 |
| [RabbitTemplateCallbackInitializerTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/infra/adapter/amqp091/RabbitTemplateCallbackInitializerTest.java) | 2 | ConfirmCallback / ReturnsCallback 自動掛載、ACK/NACK/Unroutable 告警處理與下游自訂讓位。 |
| [RabbitDelayPublisherImplTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/infra/adapter/amqp091/RabbitDelayPublisherImplTest.java) | 4 | AMQP 0.9.1 TTL+DLX 與 MDC `X-Trace-Id` 透傳、Plugin 模式沿用 `DelayTaskEnvelope.traceId`、無上下文自動產生 32 碼 UUID 兜底、`null` 防護。 |
| [RabbitAmqp10DelayPublisherImplTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/infra/adapter/amqp10/RabbitAmqp10DelayPublisherImplTest.java) | 4 | AMQP 1.0 TTL+DLX 與 `CompletableFuture(true)` 確認回呼、Plugin 模式沿用外殼 `traceId` + `accepted=false` 告警、無上下文自動產生 UUID 並同步回填外殼、非同步異常容錯與 `null` 防護。 |
| [RabbitSdkAutoConfigurationTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/config/RabbitSdkAutoConfigurationTest.java) | 6 | 預設 AMQP 0.9.1 全套裝配（Jackson 3 Converter + 雙發布器 + 回呼 + `RejectAndDontRequeueRecoverer` + `defaultRequeueRejected=false`）、AMQP 1.0 雙發布器切換與模板自動組裝、`RepublishMessageRecoverer` 切換、`enabled=false` 停用與下游自訂 Bean 讓位。 |
| [DelayTaskEnvelopeTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/application/contract/DelayTaskEnvelopeTest.java) | 3 | `DelayTaskEnvelope`（實作 `BaseEvent`）建構子、工廠方法與欄位讀寫驗證。 |
| [RabbitSdkPropertiesTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/config/RabbitSdkPropertiesTest.java) | 1 | `enabled`、`protocol`（預設 `AMQP_0_9_1`）、`deadLetterExchange`、`deadLetterQueue`、`pluginMode` 屬性綁定驗證。 |
