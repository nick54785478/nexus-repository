# `blcpgt-infra-starter-rabbitmq` 子模組介紹與設計手冊

> **模組座標**：`com.blcpgt.sdk:blcpgt-infra-starter-rabbitmq:1.0.0-SNAPSHOT`  
> **技術基準**：Java 21 ｜ Spring Boot 4.2.0 ｜ Spring AMQP 4.2 (`spring-boot-starter-rabbitmq` + 可選 `spring-rabbitmq-client`) ｜ Jackson 3 (`tools.jackson`)  
> **架構範本**：精簡六角形 SDK 範本（`iface` / `application` / `infra` / `config`，`infra/adapter/` 依協議分層為 `amqp091` 與 `amqp10`）  
> **延伸閱讀**：
> - 下游微服務快速接入請參閱 [blcpgt-infra-starter-rabbitmq-配置與使用手冊.md](./blcpgt-infra-starter-rabbitmq-配置與使用手冊.md)
> - AMQP 0.9.1 與 AMQP 1.0 協議深層差異請參閱 [blcpgt-infra-starter-rabbitmq-雙協議架構與設計手冊.md](./blcpgt-infra-starter-rabbitmq-雙協議架構與設計手冊.md)

---

## 一、模組定位與核心價值

`blcpgt-infra-starter-rabbitmq` 是 `blcpgt-infra-sdk` 個人微服務基礎設施套件中，專責 **RabbitMQ 精準延遲調度、即時任務路由與零樣板消費** 的獨立切片模組。

### 核心解決的開發痛點
1. **統一延遲與即時雙發布契約**：對外暴露 `RabbitDelayPublisher`（延遲調度，支援原生 TTL+DLX 與 `x-delayed-message` 插件）與 `RabbitMessagePublisher`（即時 Exchange 路由與佇列直投），全面約束共用核心 `BaseEvent` 契約。
2. **雙協議平滑演進（AMQP 0.9.1 / AMQP 1.0）**：透過 `blcpgt.rabbitmq.protocol` 配置即可在 `amqp091/`（`RabbitTemplate`）與 `amqp10/`（`spring-rabbitmq-client` `RabbitAmqpTemplate`）間無痛切換，業務程式碼零異動。
3. **消除 Jackson 2 棄用警告與跨服務 `__TypeId__` 耦合**：透過 `RabbitMessageConverterAutoConfiguration` 搶先於 `RabbitAutoConfiguration` 之前註冊 Jackson 3 `JacksonJsonMessageConverter`（複用容器單例 `JsonMapper`），並由 `BaseEventListener` 直接從原始 AMQP `Message` 反序列化，徹底擺脫 `__TypeId__` 類別路徑綁定。
4. **消費端零樣板自動掛載與冪等預留**：提供 `BaseEventListener<E>` 抽象基底，由 `RabbitSdkAutoConfiguration` 透過 Spring AMQP 官方 `RabbitListenerConfigurer` 自動掃描並註冊端點；下游子系統無須手寫 `@RabbitListener`，即可同時支援純業務事件與巢狀泛型 `DelayTaskEnvelope<E>`。
5. **全鏈路追蹤三層兜底 (`X-Trace-Id`)**：發布端透過 `RabbitTraceIdResolver` 依序解析 `MDC` $\rightarrow$ `DelayTaskEnvelope.getTraceId()` $\rightarrow$ `TraceConstants.generateTraceId()`，確保非 HTTP 背景排程投遞時也不會遺失追蹤碼；消費端自動還原並在 `finally` 清除 MDC。
6. **生產級毒丸防護與發送觀測**：自動裝配 `MessageRecoverer`（支援 `RejectAndDontRequeueRecoverer` 與 `RepublishMessageRecoverer` 死信轉發切換）、預設停用無限 `requeue`（`defaultRequeueRejected=false`），並為 AMQP 0.9.1 自動掛載 `ConfirmCallback` / `ReturnsCallback` 告警觀測與一行拓撲工具 `DelayQueueTopology`。

---

## 二、依賴邊界與責任劃分

### 1. Maven 依賴結構 (`pom.xml`)
- **精簡傳遞依賴**：僅依賴純 Java 共用核心 `blcpgt-infra-core`（取得 `BaseEvent`、`TraceConstants`）、`spring-boot-starter-rabbitmq` 與 `spring-boot-starter-jackson`。
- **可選依賴隔離**：`org.springframework.amqp:spring-rabbitmq-client` 宣告為 `<optional>true</optional>`，未啟用 AMQP 1.0 時絕不污染下游 Classpath；`lombok` 同樣設為 `<optional>true</optional>`。
- **嚴格隔離**：**零 JPA / Hibernate、零 Kafka、零 Servlet 依賴**。

### 2. SDK 與下游微服務的邊界

| 維度 | `blcpgt-infra-starter-rabbitmq` 職責 | 下游微服務職責 |
| :--- | :--- | :--- |
| **環境與連線配置** | 僅提供 `blcpgt.rabbitmq.*` 協議開關、回呼與毒丸恢復策略。 | 全權配置 `spring.rabbitmq.*`（Host、Port、帳密、VirtualHost、重試次數）。 |
| **佇列與交換機拓撲** | 提供輕量工廠 `DelayQueueTopology.ttlPair(...)` 消除重複樣板。 | 依業務領域宣告專屬佇列／交換機 Bean 與命名規約。 |
| **JSON 序列化** | 自動註冊 Jackson 3 `JacksonJsonMessageConverter` 複用單例 `JsonMapper`。 | 免手動宣告；如需特殊序列化器可自訂 `MessageConverter` Bean 覆蓋。 |
| **生產端投遞** | 提供 `RabbitDelayPublisher` / `RabbitMessagePublisher` 與雙協議實作及三層 `X-Trace-Id`。 | 依賴 Port 介面呼叫；在六角架構下建議再包一層微服務專屬 Outbound Port。 |
| **消費端監聽與容錯** | 提供 `BaseEventListener<E>`、`RabbitListenerConfigurer` 自動掛載、MDC 還原與毒丸防護。 | 繼承 `BaseEventListener<E>` 實作 `getQueue()` 與 `handle()`（選配覆寫 `isDuplicate` / `markProcessed`）。 |

---

## 三、精簡六角形內部結構

```text
blcpgt-infra-starter-rabbitmq/
├── pom.xml
└── src/
    ├── main/
    │   ├── java/com/blcpgt/sdk/rabbitmq/
    │   │   ├── iface/                                         # 【入口／消費基底與公開工具層】
    │   │   │   ├── BaseEventListener.java                     # 消費端 Template Method 基底 (自動註冊 + Jackson 3 + MDC + 冪等)
    │   │   │   └── DelayQueueTopology.java                    # 一行宣告 TTL + DLX Declarables 工廠工具
    │   │   ├── application/                                   # 【應用契約層】
    │   │   │   ├── port/
    │   │   │   │   ├── RabbitDelayPublisher.java              # 延遲發布 Port (約束 BaseEvent + DelayTaskEnvelope default 重載)
    │   │   │   │   └── RabbitMessagePublisher.java            # 即時發布 Port (Exchange+RoutingKey 與 publishToQueue)
    │   │   │   └── contract/
    │   │   │       └── DelayTaskEnvelope.java                 # 標準延遲任務外殼 (實作 core.BaseEvent)
    │   │   ├── infra/                                         # 【基礎設施實作層】
    │   │   │   └── adapter/
    │   │   │       ├── RabbitTraceIdResolver.java             # 雙協議共用三層 TraceId 解析工具
    │   │   │       ├── amqp091/                               # AMQP 0.9.1 實作群 (RabbitTemplate)
    │   │   │       │   ├── RabbitDelayPublisherImpl.java
    │   │   │   │   │   ├── RabbitMessagePublisherImpl.java
    │   │   │   │   │   └── RabbitTemplateCallbackInitializer.java
    │   │   │   │   └── amqp10/                                # AMQP 1.0 實作群 (spring-rabbitmq-client)
    │   │   │   │       ├── RabbitAmqp10DelayPublisherImpl.java
    │   │   │   │       └── RabbitAmqp10MessagePublisherImpl.java
    │   │   └── config/                                        # 【自動裝配層 - The Dirtiest Layer】
    │   │       ├── RabbitMessageConverterAutoConfiguration.java # Jackson 3 轉換器自動裝配 (before RabbitAutoConfiguration)
    │   │       ├── RabbitSdkAutoConfiguration.java            # 雙協議條件裝配 + Listener 自動註冊 + 毒丸防護
    │   │       └── RabbitSdkProperties.java                   # @ConfigurationProperties(prefix = "blcpgt.rabbitmq")
    │   └── resources/META-INF/spring/
    │       └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
    └── test/java/com/blcpgt/sdk/rabbitmq/                     # 【單元測試 - 對應同層結構，共 31 項測試】
        ├── iface/
        │   ├── BaseEventListenerTest.java
        │   └── DelayQueueTopologyTest.java
        ├── application/contract/
        │   └── DelayTaskEnvelopeTest.java
        ├── infra/adapter/
        │   ├── amqp091/
        │   │   ├── RabbitDelayPublisherImplTest.java
        │   │   ├── RabbitMessagePublisherImplTest.java
        │   │   └── RabbitTemplateCallbackInitializerTest.java
        │   └── amqp10/
        │       ├── RabbitAmqp10DelayPublisherImplTest.java
        │       └── RabbitAmqp10MessagePublisherImplTest.java
        └── config/
            ├── RabbitSdkAutoConfigurationTest.java
            └── RabbitSdkPropertiesTest.java
```

### 內部元件依賴關係圖

```mermaid
flowchart LR
    subgraph Core ["blcpgt-infra-core 純 Java 基座"]
        BaseEvent["BaseEvent<br/>純業務事件標記介面"]
        TraceConst["TraceConstants<br/>X-Trace-Id 與 UUID 生成"]
    end

    subgraph RabbitStarter ["blcpgt-infra-starter-rabbitmq 精簡六角形結構"]
        subgraph IfaceLayer ["iface 消費基底與拓撲工具"]
            Listener["BaseEventListener<br/>MessageListener + Template Method"]
            Topology["DelayQueueTopology<br/>TTL+DLX Declarables 工廠"]
        end

        subgraph AppLayer ["application 應用契約層"]
            DelayPort["port.RabbitDelayPublisher<br/>延遲發布介面"]
            MsgPort["port.RabbitMessagePublisher<br/>即時發布介面"]
            Envelope["contract.DelayTaskEnvelope<br/>延遲任務外殼"]
        end

        subgraph InfraLayer ["infra 雙協議適配層"]
            Resolver["RabbitTraceIdResolver<br/>三層 TraceId 解析"]
            A091["adapter.amqp091<br/>RabbitDelayPublisherImpl / RabbitMessagePublisherImpl / CallbackInitializer"]
            A10["adapter.amqp10<br/>RabbitAmqp10DelayPublisherImpl / RabbitAmqp10MessagePublisherImpl"]
        end

        subgraph ConfigLayer ["config 自動裝配層"]
            ConvCfg["RabbitMessageConverterAutoConfiguration<br/>Jackson 3 Converter"]
            AutoCfg["RabbitSdkAutoConfiguration<br/>雙協議 + ListenerConfigurer + Recoverer"]
            Props["RabbitSdkProperties<br/>blcpgt.rabbitmq 配置"]
        end
    end

    Envelope -.->|"implements"| BaseEvent
    DelayPort --> BaseEvent
    MsgPort --> BaseEvent
    A091 -.->|"implements"| DelayPort
    A091 -.->|"implements"| MsgPort
    A10 -.->|"implements"| DelayPort
    A10 -.->|"implements"| MsgPort
    A091 --> Resolver
    A10 --> Resolver
    Resolver --> TraceConst
    Listener --> TraceConst
    AutoCfg --> Props
    AutoCfg -.->|"amqp-0-9-1"| A091
    AutoCfg -.->|"amqp-1-0"| A10
    AutoCfg -.->|"自動掃描掛載"| Listener
```

---

## 四、消費端 `BaseEventListener` 執行時序

```mermaid
sequenceDiagram
    autonumber
    participant Broker as RabbitMQ Broker
    participant Container as SimpleMessageListenerContainer
    participant Base as BaseEventListener (SDK)
    participant Sub as 下游子類 Consumer

    Broker->>Container: 投遞到期或即時 AMQP Message
    Container->>Base: onMessage(Message)
    Note over Base: 1. 讀取原始 UTF-8 body 與 X-Trace-Id Header<br/>2. Jackson 3 依 ResolvableType JavaType 反序列化為 E<br/>3. 還原 MDC traceId (Header 優先 -> Envelope.traceId)
    Base->>Sub: isDuplicate(event)
    alt 重複事件 (回傳 true)
        Note over Base: 記錄 INFO 略過日誌，直接進入 finally 清理 MDC
    else 首次事件 (回傳 false)
        Base->>Sub: handle(event)
        alt 業務執行成功
            Base->>Sub: markProcessed(event)
        else 業務拋出異常
            Note over Base: 不呼叫 markProcessed()，原樣重拋交由重試 / MessageRecoverer 處理
        end
    end
    Note over Base: finally 強制執行 MDC.remove("traceId")
```

---

## 五、關鍵架構設計決策 (ADR)

### ADR-01：拆分 `RabbitMessageConverterAutoConfiguration` 排列於 `RabbitAutoConfiguration` 之前
- **問題**：若將 `JacksonJsonMessageConverter` 放在 `@AutoConfiguration(after = RabbitAutoConfiguration.class)` 內部，Spring Boot 建立 `RabbitTemplate` 時可能尚未看到該 `MessageConverter` Bean。
- **決策**：獨立出 `RabbitMessageConverterAutoConfiguration`，明確標註 `@AutoConfiguration(after = JacksonAutoConfiguration.class, before = RabbitAutoConfiguration.class)`，保證 `RabbitTemplate` 與 `SimpleRabbitListenerContainerFactory` 皆自動獲得 Jackson 3 轉換器且完全消除 `Jackson2JsonMessageConverter` 棄用警告。

### ADR-02：消費端自動註冊採用 `RabbitListenerConfigurer` 而非 `@RabbitListener` SpEL
- **問題**：Spring Kafka 支援在父類 `@KafkaListener` 中透過 SpEL `#{__listener.topic}` 動態存取當前子類實例，但 Spring AMQP 4.2 的 `RabbitListenerAnnotationBeanPostProcessor` 不提供 `__listener` 變數，於父類寫 SpEL 會在啟動期報 `EL1008E`。
- **決策**：讓 `BaseEventListener` 實作官方 `MessageListener` 介面，由 `RabbitSdkAutoConfiguration.ListenerConfiguration` 透過 `RabbitListenerConfigurer` + `SimpleRabbitListenerEndpoint` 自動掃描並掛載容器內所有 `BaseEventListener<?>` 子類，零 SpEL、零反射脆弱性且同時相容 AMQP 0.9.1 與 AMQP 1.0。

### ADR-03：毒丸防護預設關閉無限 `requeue` + 可切換 `RepublishMessageRecoverer`
- **問題**：RabbitMQ 預設在消費端拋異常時將訊息重新放回佇列頭部，遇非暫態錯誤（如格式毀損、資料不存在）會引發死循環打爆資源。
- **決策**：透過 `ContainerCustomizer<SimpleMessageListenerContainer>` 預設設定 `defaultRequeueRejected=false`，並自動裝配 `MessageRecoverer`（預設 `RejectAndDontRequeueRecoverer`，開啟 `republish-to-dlq=true` 時切換為 `RepublishMessageRecoverer` 附帶異常堆疊轉發至 DLX）。

### ADR-04：`infra/adapter/` 依協議分包 (`amqp091/` 與 `amqp10/`) 搭配可選依賴隔離
- **決策**：將 `RabbitTemplate` 系實作收斂於 `amqp091/`、將 `spring-rabbitmq-client` 系實作收斂於 `amqp10/`，共用 `RabbitTraceIdResolver` 留於上層 `adapter/`；配合靜態內部配置類與 `@ConditionalOnClass(RabbitAmqpTemplate.class)`，確保未引入 `spring-rabbitmq-client` 時零類別載入風險。

---

## 六、單元測試涵蓋矩陣（共 31 項測試）

| 測試類別 | 測試數 | 驗證重點 |
| :--- | :---: | :--- |
| [BaseEventListenerTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/iface/BaseEventListenerTest.java) | 5 | `@EnableRabbit` + `RabbitListenerConfigurer` 多子類自動註冊、AMQP `Message` 反序列化與 MDC 透傳、冪等略過、巢狀泛型 `DelayTaskEnvelope`、異常不誤標記與非法 JSON 快速失敗。 |
| [DelayQueueTopologyTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/iface/DelayQueueTopologyTest.java) | 2 | 預設 Direct Exchange 延遲佇列對、自訂 DLX + Binding 完整拓撲與參數空值防護。 |
| [RabbitDelayPublisherImplTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/infra/adapter/amqp091/RabbitDelayPublisherImplTest.java) | 4 | AMQP 0.9.1 TTL+DLX、Plugin 模式 + 外殼 `traceId` 退避、無上下文 32 碼 UUID 兜底、`null` 防護。 |
| [RabbitMessagePublisherImplTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/infra/adapter/amqp091/RabbitMessagePublisherImplTest.java) | 2 | AMQP 0.9.1 Exchange/RoutingKey 即時發布與 `publishToQueue` 直投佇列（含 MDC 與兜底 UUID）。 |
| [RabbitTemplateCallbackInitializerTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/infra/adapter/amqp091/RabbitTemplateCallbackInitializerTest.java) | 2 | ConfirmCallback / ReturnsCallback 自動掛載、ACK/NACK/Unroutable 告警處理與下游自訂讓位。 |
| [RabbitAmqp10DelayPublisherImplTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/infra/adapter/amqp10/RabbitAmqp10DelayPublisherImplTest.java) | 4 | AMQP 1.0 TTL+DLX 非同步確認、Plugin 模式、無上下文 UUID 同步回填外殼與非同步異常容錯。 |
| [RabbitAmqp10MessagePublisherImplTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/infra/adapter/amqp10/RabbitAmqp10MessagePublisherImplTest.java) | 2 | AMQP 1.0 Exchange 路由與佇列直投多載、非同步確認與異常回呼容錯。 |
| [RabbitSdkAutoConfigurationTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/config/RabbitSdkAutoConfigurationTest.java) | 6 | AMQP 0.9.1 全套裝配（Jackson 3 Converter / 雙發布器 / 回呼 / 毒丸防護）、AMQP 1.0 切換與模板自動建立、`RepublishMessageRecoverer` 切換、`enabled=false` 與自訂 Bean 讓位。 |
| [DelayTaskEnvelopeTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/application/contract/DelayTaskEnvelopeTest.java) | 3 | `DelayTaskEnvelope`（實作 `BaseEvent`）建構子、工廠方法與欄位存取驗證。 |
| [RabbitSdkPropertiesTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-rabbitmq/src/test/java/com/blcpgt/sdk/rabbitmq/config/RabbitSdkPropertiesTest.java) | 1 | `blcpgt.rabbitmq.*` 預設值與外部屬性綁定驗證。 |
