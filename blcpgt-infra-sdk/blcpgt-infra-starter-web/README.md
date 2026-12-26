# `blcpgt-infra-starter-web`

Spring Boot 4.2 Web MVC 橫切能力 Starter，負責將所有 Servlet 微服務共通的 **HTTP 全鏈路追蹤 (`TraceIdFilter`)** 與 **統一異常封裝 (`GlobalExceptionHandler`)** 收斂至個人 SDK，同時維持 `blcpgt-infra-core` 100% 純 Java 零框架依賴。

## 核心特性
1. **HTTP 全鏈路追蹤 (`TraceIdFilter`)**：
   - 優先沿用請求標頭 `X-Trace-Id`（可透過 `blcpgt.web.trace.header-name` 客製）；未攜帶時自動透過 `TraceConstants.generateTraceId()` 產生 32 碼 UUID。
   - 寫入 SLF4J `MDC` (`traceId`) 並同步回寫 Response Header，請求結束於 `finally` 清除避免執行緒池汙染。
   - 與 `blcpgt-infra-starter-kafka`、`blcpgt-infra-starter-rabbitmq` 共用 `blcpgt-infra-core` 之 `TraceConstants`，開箱即打通 HTTP $\rightarrow$ MQ 全鏈路。
2. **統一全域異常攔截 (`GlobalExceptionHandler`)**：
   - 攔截 `BaseException`、`IllegalArgumentException`、`IllegalStateException`、`NoResourceFoundException` 與未知 `Exception`，統一回傳 `ApiResponse<Void>` 並自動補齊 `MDC` 的 `traceId`。
3. **精細條件裝配**：
   - 僅於 Servlet Web 應用環境生效（`@ConditionalOnWebApplication(type = SERVLET)`），支援透過 `application.yml` 獨立開關或以自訂 Bean 覆蓋。

## 外部化配置 (`blcpgt.web.*`)
```yaml
blcpgt:
  web:
    enabled: true
    trace:
      enabled: true
      header-name: X-Trace-Id
      write-response-header: true
    exception-handler:
      enabled: true
```
