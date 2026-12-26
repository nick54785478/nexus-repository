# 02 - RabbitMQ 子模組 API 測試情境手冊 (`com.infra.rabbitmq`)

> **適用 Profile**：`rabbitmq`（[application-rabbitmq.yml](../src/main/resources/application-rabbitmq.yml)；已停用 Kafka Listener 自動啟動）  
> **前置環境**：RabbitMQ (`localhost:5672`, `admin/admin`) + Redis (`localhost:6379`, 密碼 `0935`)  
> **涵蓋控制器**：`RabbitSampleController`（`/api/v1/rabbitmq-sample`）  
> **涵蓋消費端**：`RabbitDelaySampleConsumer`、`RabbitEnvelopeSampleConsumer`（皆繼承 `BaseEventListener` 並內建 `DistributedLockOperator` 分散式鎖保護）  
> **工具端點**：Swagger UI `http://localhost:8080/swagger-ui.html` ｜ RabbitMQ Management `http://localhost:15672`

---

## 一、RabbitMQ Sample 獨立測試 API (`RabbitSampleController` — `/api/v1/rabbitmq-sample`)

### TC-01：查詢當前 RabbitMQ SDK 協議與裝配 Adapter（AMQP 0.9.1 預設）
- **Endpoint**：`GET /api/v1/rabbitmq-sample/protocol`
- **Headers**：`X-Trace-Id: trace-rmq-proto-01`
- **Request Data**：無
- **預期結果**：
  - **HTTP Status**：`200 OK`
  - **Response JSON**：
    ```json
    {
      "code": 200,
      "message": "success",
      "traceId": "trace-rmq-proto-01",
      "data": {
        "protocol": "AMQP_0_9_1",
        "pluginMode": false,
        "adapterClass": "com.blcpgt.sdk.rabbitmq.infra.adapter.amqp091.RabbitDelayPublisherImpl"
      }
    }
    ```
  - **關鍵驗證點**：`protocol = "AMQP_0_9_1"`、`pluginMode = false`（走原生 TTL + DLX 延遲拓撲）。

### TC-02：投遞純業務 `BaseEvent` 延遲範例訊息（正向 + 消費端分散式鎖驗證）
- **Endpoint**：`POST /api/v1/rabbitmq-sample/event`
- **Headers**：`Content-Type: application/json`、`X-Trace-Id: trace-rmq-event-01`
- **Request Data**：
  ```json
  {
    "bizId": "ORD-SAMPLE-001",
    "content": "驗證 BaseEventListener 零樣板消費與 Redis 分散式鎖",
    "delaySeconds": 5
  }
  ```
- **預期結果**：
  - **HTTP Status**：`200 OK`
  - **Response JSON**：
    ```json
    {
      "code": 200,
      "message": "success",
      "traceId": "trace-rmq-event-01",
      "data": {
        "bizId": "ORD-SAMPLE-001",
        "delaySeconds": 5,
        "protocol": "AMQP_0_9_1",
        "adapterName": "RabbitDelayPublisherImpl",
        "dispatchMode": "BASE_EVENT",
        "message": "已透過 AMQP_0_9_1 (BASE_EVENT) 投遞至 sample.delay.ttl.queue，預計 5 秒後轉發至消費佇列"
      }
    }
    ```
  - **後端副作用**：
    1. 訊息先進入無消費者的 `sample.delay.ttl.queue` 倒數 5 秒。
    2. 到期後由 DLX 轉發至 `sample.delay.queue`，`RabbitDelaySampleConsumer` 自動反序列化並以 `DistributedLockOperator` 取得鎖 `demo-service:lock:rabbit:delay-sample:ORD-SAMPLE-001`。
    3. Console 輸出：`[RabbitSampleConsumer] ⏰ 成功取得分散式鎖 [rabbit:delay-sample:ORD-SAMPLE-001] 並接收到 BaseEvent 延遲到期事件！BizId=[ORD-SAMPLE-001], ..., TraceId=[trace-rmq-event-01]`。

### TC-03：投遞標準外殼 `DelayTaskEnvelope` 延遲範例訊息（巢狀泛型 + 依 TaskId 加鎖）
- **Endpoint**：`POST /api/v1/rabbitmq-sample/envelope`
- **Headers**：`Content-Type: application/json`、`X-Trace-Id: trace-rmq-env-02`
- **Request Data**：
  ```json
  {
    "bizId": "ORD-SAMPLE-002",
    "content": "驗證巢狀泛型 DelayTaskEnvelope 反序列化與依 TaskId 加鎖",
    "delaySeconds": 5
  }
  ```
- **預期結果**：
  - **HTTP Status**：`200 OK`
  - **Response JSON**：
    ```json
    {
      "code": 200,
      "message": "success",
      "traceId": "trace-rmq-env-02",
      "data": {
        "bizId": "ORD-SAMPLE-002",
        "delaySeconds": 5,
        "protocol": "AMQP_0_9_1",
        "adapterName": "RabbitDelayPublisherImpl",
        "dispatchMode": "DELAY_TASK_ENVELOPE",
        "message": "已透過 AMQP_0_9_1 (DELAY_TASK_ENVELOPE) 投遞至 sample.delay.ttl.queue，預計 5 秒後轉發至消費佇列"
      }
    }
    ```
  - **後端副作用**：約 5 秒後 `RabbitEnvelopeSampleConsumer` 消費 `sample.envelope.delay.queue`，以 `envelope.getTaskId()` 加鎖並輸出 `[RabbitEnvelopeSampleConsumer] ⏰ 成功取得分散式鎖 [rabbit:envelope-sample:<taskId>] 並接收到 DelayTaskEnvelope 延遲到期訊息！TaskId=[...], TaskType=[DELAY_SAMPLE_TASK], BizId=[ORD-SAMPLE-002], ..., TraceId=[trace-rmq-env-02]`。

### TC-04：預設值兜底測試（省略 `bizId`、`content`、`delaySeconds`）
- **Endpoint**：`POST /api/v1/rabbitmq-sample/event`
- **Request Data**：
  ```json
  {
    "bizId": "",
    "content": "",
    "delaySeconds": 0
  }
  ```
- **預期結果**：
  - **HTTP Status**：`200 OK`
  - **關鍵驗證點**：`data.bizId` 自動生成 `RMQ-SAMPLE-<epochMillis>`、`data.delaySeconds = 10`（預設 10 秒），約 10 秒後消費端正常接收。

---

## 二、AMQP 1.0 協議切換驗證（選測）

若本機為 **RabbitMQ 4.x** 且已於 `pom.xml` 引入 `spring-rabbitmq-client` 並註冊 `AmqpConnectionFactory` Bean，可透過啟動參數切換：

```powershell
-Dspring.profiles.active=rabbitmq -DBLCPGT_RABBITMQ_PROTOCOL=amqp-1-0
```

- 再次執行 **TC-01**：預期 `data.protocol = "AMQP_1_0"`、`data.adapterClass` 變為 `com.blcpgt.sdk.rabbitmq.infra.adapter.amqp10.RabbitAmqp10DelayPublisherImpl`。
- 再次執行 **TC-02 / TC-03**：應用層與 Controller 零改動即可走原生 AMQP 1.0 投遞。

---

## 三、其他子模組測試手冊索引
- Demo 綜合業務（Task CQRS / Kafka / ID）：[01-Demo綜合業務API測試情境手冊.md](./01-Demo綜合業務API測試情境手冊.md)
- Redis 鎖／高併發／限流／JPA 紀錄表測試：[03-Redis子模組API測試情境手冊.md](./03-Redis子模組API測試情境手冊.md)
