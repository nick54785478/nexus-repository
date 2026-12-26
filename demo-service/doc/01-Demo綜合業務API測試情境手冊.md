# 01 - Demo 綜合業務 API 測試情境手冊 (`com.infra.demo`)

> **適用 Profile**：`demo`（[application-demo.yml](../src/main/resources/application-demo.yml)）  
> **前置環境**：Kafka (`localhost:9092`) + RabbitMQ (`localhost:5672`) + Redis (`localhost:6379`, 密碼 `0935`) + 內嵌 H2  
> **涵蓋控制器**：`TaskController`（`/api/v1/tasks`）、`IdGeneratorTestController`（`/api/v1/id-test`）、`RabbitMqTestController`（`/api/v1/rabbitmq-test`）  
> **工具端點**：Swagger UI `http://localhost:8080/swagger-ui.html` ｜ H2 Console `http://localhost:8080/h2-console`（JDBC：`jdbc:h2:mem:testdb`、User：`sa`）

> **全鏈路追蹤通用驗證**：所有請求可於 Header 帶入 `X-Trace-Id`（缺省由 `TraceIdFilter` 自動生成 32 碼 UUID），Response Header 與 `ApiResponse.traceId` 皆須與之一致。

---

## 一、任務核心業務 API (`TaskController` — `/api/v1/tasks`)

### TC-01：建立新任務並觸發 Kafka 非同步狀態流轉（正向）
- **Endpoint**：`POST /api/v1/tasks`
- **Headers**：`Content-Type: application/json`、`X-Trace-Id: trace-task-001`
- **Request Data**：
  ```json
  {
    "title": "完成中台 SDK 整合驗證",
    "description": "驗證雪花 ID、DB 流水號、JPA 審計與 Kafka 消費端分散式鎖"
  }
  ```
- **預期結果**：
  - **HTTP Status**：`201 Created`
  - **Response JSON**：
    ```json
    {
      "code": 200,
      "message": "success",
      "traceId": "trace-task-001",
      "timestamp": 1798280000000,
      "data": {
        "id": 385403844634460160,
        "taskNo": "TSK-20261226-000001",
        "title": "完成中台 SDK 整合驗證",
        "status": "PENDING",
        "createdAt": "2026-12-26T10:30:00Z"
      }
    }
    ```
  - **關鍵驗證點**：
    1. `data.id` 為 64-bit 雪花主鍵；`data.taskNo` 為 `TSK-yyyyMMdd-000001`，連續建立第二筆嚴格遞增為 `-000002`。
    2. Console 印出 `[Kafka-Consumer] 📥 成功取得分散式鎖 [kafka:task-created:<id>]`，隨後出現 `✅ 任務已由 Kafka 非同步消費並完成生命週期狀態流轉`，且 `TraceId=[trace-task-001]` 一致。
    3. H2 檢核 SQL：`SELECT id, task_no, status, version, created_by, updated_by FROM demo_task;` → `status = 'COMPLETED'`、`created_by = 'SYSTEM'`。

### TC-02：建立任務標題空白（領域規則校驗失敗 400）
- **Endpoint**：`POST /api/v1/tasks`
- **Request Data**：
  ```json
  {
    "title": "",
    "description": "缺少標題應被領域聚合根攔截"
  }
  ```
- **預期結果**：
  - **HTTP Status**：`400 Bad Request`
  - **Response JSON**：`code = 400`、`message` 包含標題不得為空提示、`data = null`。

### TC-03：依 ID 查詢任務（CQRS Direct DB Projection 正向）
- **Endpoint**：`GET /api/v1/tasks/{id}`（帶入 TC-01 回傳之 `data.id`）
- **預期結果**：
  - **HTTP Status**：`200 OK`
  - **Response JSON**：
    ```json
    {
      "code": 200,
      "message": "success",
      "traceId": "...",
      "data": {
        "id": 385403844634460160,
        "taskNo": "TSK-20261226-000001",
        "title": "完成中台 SDK 整合驗證",
        "description": "驗證雪花 ID、DB 流水號、JPA 審計與 Kafka 消費端分散式鎖",
        "status": "COMPLETED",
        "version": 1,
        "createdAt": "2026-12-26T10:30:00Z",
        "completedAt": "2026-12-26T10:30:01Z"
      }
    }
    ```
  - **關鍵驗證點**：`status = "COMPLETED"`、`completedAt` 非空、`version = 1`。

### TC-04：查詢不存在之任務 ID（業務異常 404）
- **Endpoint**：`GET /api/v1/tasks/999999999999999`
- **預期結果**：
  - **HTTP Status / Code**：`404`（由 `GlobalExceptionHandler` 攔截 `TaskNotFoundException`）
  - **Response JSON**：`code = 404`、`message` 包含 `找不到指定之任務實體`、`traceId` 非空。

---

## 二、發號器切片獨立測試 API (`IdGeneratorTestController` — `/api/v1/id-test`)

### TC-05：產生純記憶體 64-bit 雪花主鍵
- **Endpoint**：`GET /api/v1/id-test/snowflake/next-id`
- **Request Data**：無
- **預期結果**：HTTP `200 OK`、`data.type = "SNOWFLAKE_LONG"`、`data.value` 為 18~19 碼單調遞增數字字串；連打兩次必嚴格遞增且不重複。

### TC-06：產生帶業務前綴雪花編碼
- **Endpoint**：`GET /api/v1/id-test/snowflake/next-code?prefix=ORD`
- **Request Data**：Query Parameter `prefix=ORD`（缺省預設 `ORD`）
- **預期結果**：HTTP `200 OK`、`data.type = "SNOWFLAKE_PREFIX_CODE"`、`data.value` 格式如 `ORD-385403844634460161`。

### TC-07：取得資料庫悲觀鎖連續數值流水號
- **Endpoint**：`GET /api/v1/id-test/sequence/next?key=ORDER`
- **Request Data**：Query Parameter `key=ORDER`
- **預期結果**：
  - HTTP `200 OK`、`data.type = "DATABASE_SEQUENCE_LONG"`，連續呼叫 3 次依序回傳 `"1"`、`"2"`、`"3"`（零跳號）。
  - H2 檢核 SQL：`SELECT * FROM infra_sequence;` → `biz_code = 'ORDER'`、`current_value = 3`。

### TC-08：取得資料庫格式化日重置業務單號
- **Endpoint**：`GET /api/v1/id-test/sequence/next-code?key=INV&prefix=INV&length=6`
- **Request Data**：Query Parameters `key=INV`, `prefix=INV`, `length=6`
- **預期結果**：HTTP `200 OK`、`data.type = "DATABASE_SEQUENCE_FORMATTED_CODE"`、`data.value = "INV-20261226-000001"`。

---

## 三、RabbitMQ 基礎延遲測試 API (`RabbitMqTestController` — `/api/v1/rabbitmq-test`)

### TC-09：發送原生 TTL + DLX 延遲測試訊息
- **Endpoint**：`POST /api/v1/rabbitmq-test/delay-message`
- **Headers**：`Content-Type: application/json`、`X-Trace-Id: trace-rmq-test-001`
- **Request Data**：
  ```json
  {
    "bizId": "ORDER-8888",
    "content": "訂單 5 秒超時未付自動取消測試",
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
      "traceId": "trace-rmq-test-001",
      "data": {
        "bizId": "ORDER-8888",
        "delaySeconds": 5,
        "message": "延遲訊息已成功投遞至 RabbitMQ TTL 緩衝佇列，將於 5 秒後自動到期死信轉發至工作佇列觸發消費"
      }
    }
    ```
  - **後端副作用**：約 **5 秒後** Console 輸出 `[RabbitMQ-Consumer] ⏰ 成功取得分散式鎖 [rabbit:delay-test:ORDER-8888] 並接收到延遲到期訊息！BizId=[ORDER-8888], ..., TraceId=[trace-rmq-test-001]`。

---

## 四、其他子模組測試手冊索引
- RabbitMQ 雙協議獨立測試：[02-RabbitMQ子模組API測試情境手冊.md](./02-RabbitMQ子模組API測試情境手冊.md)
- Redis 鎖／高併發／限流／JPA 紀錄表測試：[03-Redis子模組API測試情境手冊.md](./03-Redis子模組API測試情境手冊.md)
