# `blcpgt-infra-starter-web` 子模組介紹與使用手冊

> **模組座標**：`com.blcpgt.sdk:blcpgt-infra-starter-web:1.0.0-SNAPSHOT`  
> **技術基準**：Java 21 ｜ Spring Boot 4.2.0 ｜ Spring Web MVC (Servlet)  
> **架構定位**：Web MVC 橫切能力獨立切片（HTTP 全鏈路追蹤 + 統一異常封裝）

---

## 一、架構設計決策 (ADR)：為什麼獨立切片而不放進 `blcpgt-infra-core`？

| 設計決策 | 歸屬模組 | 背後考量 |
| :--- | :--- | :--- |
| **純常數與追蹤碼產生器 (`TraceConstants`)** | `blcpgt-infra-core` | 100% Pure Java（零 Spring、零 Servlet），作為 HTTP (`web`)、Kafka、RabbitMQ 跨模組共享的單一真實來源（`X-Trace-Id` / `traceId` / 32 碼 UUID 生成）。 |
| **`TraceIdFilter` 與 `GlobalExceptionHandler`** | `blcpgt-infra-starter-web` | 強依賴 `jakarta.servlet.*` 與 `spring-webmvc`；拆出獨立切片可避免純 Kafka/RabbitMQ Worker、Batch 排程或 WebFlux 微服務受到 Servlet 依賴汙染，且透過 `@ConditionalOnWebApplication(type = SERVLET)` 確保非 Web 環境零裝配。 |

---

## 二、套件結構與元件職責

```text
blcpgt-infra-starter-web/
├── pom.xml
└── src/main/
    ├── java/com/blcpgt/sdk/web/
    │   ├── config/
    │   │   ├── WebSdkProperties.java           # 外部化配置屬性 (blcpgt.web.*)
    │   │   └── WebSdkAutoConfiguration.java    # Servlet 條件自動裝配入口
    │   └── infra/
    │       ├── filter/
    │       │   └── TraceIdFilter.java          # 最高優先級 HTTP TraceId MDC 過濾器
    │       └── advice/
    │           └── GlobalExceptionHandler.java # 統一異常攔截與 ApiResponse 封裝
    └── resources/
        └── META-INF/spring/
            └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
```

### 核心元件說明
1. **[TraceIdFilter.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-web/src/main/java/com/blcpgt/sdk/web/infra/filter/TraceIdFilter.java)**（`@Order(Ordered.HIGHEST_PRECEDENCE)`）：
   - 優先讀取上游請求標頭（預設 `X-Trace-Id`）；若未攜帶則自動呼叫 `TraceConstants.generateTraceId()` 產生 32 碼無連字號 UUID。
   - 寫入 SLF4J `MDC`（鍵名 `traceId`），並視配置同步回寫至 HTTP Response Header。
   - 請求結束於 `finally` 區塊執行 `MDC.remove("traceId")`，杜絕 Servlet 執行緒池複用導致追蹤碼汙染。
2. **[GlobalExceptionHandler.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-web/src/main/java/com/blcpgt/sdk/web/infra/advice/GlobalExceptionHandler.java)**（`@RestControllerAdvice`）：
   - 統一攔截 `BaseException` (400)、`IllegalArgumentException` (400)、`IllegalStateException` (409)、`NoResourceFoundException` (404) 與未知 `Exception` (500)。
   - 回傳標準 `ApiResponse<Void>` 並自動讀取 `MDC` 中的 `traceId`（若 `BaseException` 未顯式指定）。

---

## 三、HTTP 到 MQ 全鏈路追蹤時序圖

```mermaid
sequenceDiagram
    autonumber
    participant Client as 外部呼叫端 / Swagger
    participant Filter as TraceIdFilter (starter-web)
    participant App as 業務 Controller / Service
    participant MQPub as Kafka / RabbitMQ Publisher
    participant MQCons as 下游 MQ Consumer

    Client->>Filter: HTTP Request (可選帶入 X-Trace-Id)
    Note over Filter: 讀取或自動產生 32 碼 traceId<br/>MDC.put("traceId", traceId)<br/>回寫 Response Header X-Trace-Id
    Filter->>App: 執行業務邏輯
    App->>MQPub: 發布事件 (BaseEvent)
    Note over MQPub: 自動從 MDC 擷取 traceId<br/>寫入 Kafka / AMQP Header X-Trace-Id
    App-->>Filter: 回傳 ApiResponse (異常時由 GlobalExceptionHandler 補齊 traceId)
    Note over Filter: finally 清除 MDC.remove("traceId")
    Filter-->>Client: HTTP Response (含 X-Trace-Id Header)
    MQPub-->>MQCons: 非同步投遞訊息 (附帶 X-Trace-Id)
    Note over MQCons: 消費端還原 MDC traceId<br/>完成跨服務全鏈路串聯
```

---

## 四、下游微服務接入與配置指南

### 1. Maven 引入（搭配 `blcpgt-infra-bom`）
```xml
<dependency>
    <groupId>com.blcpgt.sdk</groupId>
    <artifactId>blcpgt-infra-starter-web</artifactId>
</dependency>
```

### 2. `application.yml` 外部化配置（全部具備合理預設值，可零配置啟用）
```yaml
blcpgt:
  web:
    enabled: true                      # 總開關（預設 true）
    trace:
      enabled: true                    # 是否啟用 TraceIdFilter（預設 true）
      header-name: X-Trace-Id          # 請求與回應追蹤標頭鍵名（預設 X-Trace-Id）
      write-response-header: true      # 是否回寫至 HTTP Response Header（預設 true）
    exception-handler:
      enabled: true                    # 是否啟用 GlobalExceptionHandler（預設 true）
```

### 3. 客製化覆蓋方式
- **關閉特定元件**：例如下游已導入 OpenTelemetry 或有自製異常處理，只需將對應子開關設為 `false`。
- **註冊自訂 Bean 覆蓋**：`WebSdkAutoConfiguration` 全面採用 `@ConditionalOnMissingBean`，下游直接宣告自訂 `TraceIdFilter` 或 `GlobalExceptionHandler` Bean 即可無痛接管。

---

## 五、單元測試涵蓋矩陣（共 7 項測試）

| 測試類別 | 測試數 | 驗證重點 |
| :--- | :---: | :--- |
| [TraceIdFilterTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-web/src/test/java/com/blcpgt/sdk/web/infra/filter/TraceIdFilterTest.java) | 2 | 未帶標頭自動產生 32 碼追蹤碼與 MDC 清理、自訂標頭名稱與關閉 Response Header 回寫。 |
| [GlobalExceptionHandlerTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-web/src/test/java/com/blcpgt/sdk/web/infra/advice/GlobalExceptionHandlerTest.java) | 2 | `BaseException` 自動退避讀取 MDC `traceId`、參數／狀態衝突／404／500 異常統一包裝。 |
| [WebSdkAutoConfigurationTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-web/src/test/java/com/blcpgt/sdk/web/config/WebSdkAutoConfigurationTest.java) | 3 | Servlet 環境預設雙 Bean 裝配、非 Web 環境自動跳過裝配、子開關停用與自訂標頭綁定。 |
