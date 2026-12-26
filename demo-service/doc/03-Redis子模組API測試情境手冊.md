# 03 - Redis 子模組 API 測試情境手冊 (`com.infra.redis`)

> **適用 Profile**：`redis`（[application-redis.yml](../src/main/resources/application-redis.yml)；已停用 Kafka / RabbitMQ Listener 自動啟動）  
> **前置環境**：**僅需本機 Redis**（`localhost:6379`, `--requirepass 0935`）+ 內嵌 H2  
> **涵蓋控制器**：`RedisSampleController`（`/api/v1/redis-sample`，共 9 支 API）  
> **JPA 測試表**：`redis_rate_limit_record`（限流放行與 429 攔截明細）、`redis_flash_sale_record`（高併發秒殺壓測歷史）  
> **工具端點**：Swagger UI `http://localhost:8080/swagger-ui.html` ｜ H2 Console `http://localhost:8080/h2-console`（JDBC：`jdbc:h2:mem:testdb`、User：`sa`）

## 專項輔助腳本索引（連點與併發測試）

| 測試情境 | 腳本檔案 | 說明 |
| :--- | :--- | :--- |
| **全量端到端驗收 (TC-01 ~ TC-06)** | [test-redis-sample-api.ps1](../scripts/test-redis-sample-api.ps1) | 一鍵依序跑完全部 9 支 API 與自動斷言 |
| **TC-02-D 併發搶鎖 429** | [test-redis-lock-contention.ps1](../scripts/test-redis-lock-contention.ps1) | 多併發同時搶同一把鎖，驗證 1 筆成功 + 其餘 429 逾時 |
| **TC-04 限流連點 429 + JPA 查表** | [test-redis-rate-limit-burst.ps1](../scripts/test-redis-rate-limit-burst.ps1) | 自動清表 → 極速連點觸發 429 → 印出 `redis_rate_limit_record` 落庫明細 |
| **TC-05 冪等防重連點 + 異常重試** | [test-redis-idempotency-burst.ps1](../scripts/test-redis-idempotency-burst.ps1) | 併發連送相同 `requestId`（僅 1 次受理）並驗證失敗釋放後重試成功 |
| **TC-06 熱點冷啟動單飛防擊穿** | [test-redis-hot-cache-singleflight.ps1](../scripts/test-redis-hot-cache-singleflight.ps1) | 同時併發查詢未快取商品，驗證僅回源 1 次且 `loadedAt` 全部一致 |
| **IntelliJ 單步點測** | [redis-sample-api.http](../scripts/redis-sample-api.http) | IDEA 內建 HTTP Client 逐支點擊測試 |

---

## 一、SDK 狀態與裝配檢核

### TC-01：查詢 Redis SDK 裝配與 Watchdog 配置狀態
- **Endpoint**：`GET /api/v1/redis-sample/status`
- **Headers**：`X-Trace-Id: trace-redis-status-01`
- **Request Data**：無
- **預期結果**：
  - **HTTP Status**：`200 OK`
  - **Response JSON**：
    ```json
    {
      "code": 200,
      "message": "success",
      "traceId": "trace-redis-status-01",
      "data": {
        "enabled": true,
        "keyPrefix": "demo-service",
        "lockDefaultWaitTime": "PT3S",
        "lockWatchdogTimeout": "PT30S",
        "cacheTtlJitterPercent": 10,
        "lockAdapter": "com.blcpgt.sdk.redis.infra.adapter.RedissonDistributedLockOperatorImpl",
        "rateLimiterAdapter": "com.blcpgt.sdk.redis.infra.adapter.RedissonRateLimiterImpl",
        "cacheAdapter": "com.blcpgt.sdk.redis.infra.adapter.RedisCacheOperatorImpl",
        "idempotencyAdapter": "com.blcpgt.sdk.redis.infra.adapter.RedisIdempotencyStoreImpl"
      }
    }
    ```

---

## 二、分散式互斥鎖 (`DistributedLockOperator`)

### TC-02：分散式鎖三模式切換與併發搶鎖逾時 429
- **Endpoint**：`POST /api/v1/redis-sample/lock/execute`

#### 情境 02-A：Watchdog 自動續期模式（推薦預設）
- **Request Data**：
  ```json
  {
    "lockKey": "order-1001",
    "holdMillis": 500,
    "waitSeconds": 3,
    "fairLock": false,
    "leaseSeconds": 0
  }
  ```
- **預期結果**：HTTP `200 OK`、`data.lockKey = "sample:lock:order-1001"`、`data.lockMode = "WATCHDOG_AUTO_RENEW"`、`data.elapsedMillis >= 500`。

#### 情境 02-B：顯式固定租約模式（關閉 Watchdog）
- **Request Data**：將 `leaseSeconds` 改為 `5`、`lockKey` 改為 `"job-daily-sync"`。
- **預期結果**：HTTP `200 OK`、`data.lockMode = "FIXED_LEASE"`。

#### 情境 02-C：公平鎖模式（嚴格先到先得 + Watchdog 續期）
- **Request Data**：將 `fairLock` 改為 `true`、`leaseSeconds` 設為 `0`、`lockKey` 改為 `"coupon-draw-01"`。
- **預期結果**：HTTP `200 OK`、`data.lockMode = "FAIR_WATCHDOG"`。

#### 情境 02-D：雙請求併發搶同一把鎖（驗證 429 `LockAcquisitionException`）
- **專項輔助腳本**：[test-redis-lock-contention.ps1](../scripts/test-redis-lock-contention.ps1)
  ```powershell
  .\demo-service\scripts\test-redis-lock-contention.ps1 -HoldMillis 2500 -WaitSeconds 1 -Contenders 2
  ```
- **操作步驟**（或手動並行送出）：
  1. 請求 A 先發送：`{"lockKey": "busy-01", "holdMillis": 2500, "waitSeconds": 3, "fairLock": false, "leaseSeconds": 0}`
  2. 約 300ms 後請求 B 發送：`{"lockKey": "busy-01", "holdMillis": 100, "waitSeconds": 1, "fairLock": false, "leaseSeconds": 0}`
- **預期結果**：
  - 請求 A：約 2.5 秒後回傳 HTTP `200 OK` 並安全解鎖。
  - 請求 B：等待 1 秒仍無法取鎖，觸發 `LockAcquisitionException`，由 `GlobalExceptionHandler` 回傳 **HTTP `429` / `code: 429`**。

---

## 三、高併發秒殺扣庫存壓測 + JPA 歷史表 (`redis_flash_sale_record`)

### TC-03：無鎖超賣對照組 vs 有鎖零超賣驗證
- **Endpoint**：`POST /api/v1/redis-sample/concurrency/flash-sale`

#### 情境 03-A：無鎖對照組（觀察併發競態超賣）
- **Request Data**：
  ```json
  {
    "skuId": "SKU-NOLOCK-001",
    "initialStock": 10,
    "concurrentRequests": 30,
    "useLock": false,
    "fairLock": false
  }
  ```
- **預期結果**：HTTP `200 OK`、`data.lockMode = "NONE"`，因非原子 Read-Modify-Write 併發競爭，預期出現 `data.oversold = true`、`data.successCount > 10`。

#### 情境 03-B：啟用 Redis 分散式鎖（嚴格零超賣）
- **Request Data**：
  ```json
  {
    "skuId": "SKU-LOCKED-001",
    "initialStock": 10,
    "concurrentRequests": 30,
    "useLock": true,
    "fairLock": false
  }
  ```
- **預期結果**：
  - **HTTP Status**：`200 OK`
  - **強制斷言**：`data.oversold = false`、`data.successCount = 10`、`data.outOfStockCount = 20`、`data.lockTimeoutCount = 0`、`data.finalStock = 0`、`data.lockMode = "WATCHDOG"`。

#### 情境 03-C：查詢 JPA 壓測歷史紀錄表
- **Endpoint**：`GET /api/v1/redis-sample/concurrency/flash-sale/records`
- **預期結果**：HTTP `200 OK`，`data` 陣列包含剛執行的 `SKU-LOCKED-001`（`oversold=false`）與 `SKU-NOLOCK-001`（`oversold=true`）歷史紀錄，具雪花主鍵 `id` 與 `traceId`。
- **H2 檢核 SQL**：
  ```sql
  SELECT id, sku_id, use_lock, lock_mode, initial_stock, success_count, final_stock, oversold, elapsed_millis
  FROM redis_flash_sale_record
  ORDER BY recorded_at DESC;
  ```

---

## 四、分散式令牌桶限流 + JPA 測試表 (`redis_rate_limit_record`)

### TC-04：清空表 → 批次限流 → 單次連打觸發 429 → JPA 明細查驗

#### 步驟 1：清空限流紀錄表
- **Endpoint**：`DELETE /api/v1/redis-sample/rate-limit/records`
- **預期結果**：HTTP `200 OK`，`data = "已清空 redis_rate_limit_record 限流測試紀錄表"`。

#### 步驟 2：批次連發 5 次（10 秒視窗上限 3 次）
- **Endpoint**：`POST /api/v1/redis-sample/rate-limit/check`
- **Request Data**：
  ```json
  {
    "resourceKey": "sms:0912345678",
    "maxPermits": 3,
    "windowSeconds": 10,
    "attempts": 5,
    "throwOnLimit": false
  }
  ```
- **預期結果**：HTTP `200 OK`、`data.totalAttempts = 5`、`data.allowedCount = 3`、`data.rejectedCount = 2`。

#### 步驟 3：單次連打 3 次（15 秒視窗上限 2 次，第 3 次直拋 429）
- **專項輔助腳本（推薦一鍵連點並自動印出 JPA 明細表）**：[test-redis-rate-limit-burst.ps1](../scripts/test-redis-rate-limit-burst.ps1)
  ```powershell
  .\demo-service\scripts\test-redis-rate-limit-burst.ps1 -MaxPermits 2 -WindowSeconds 15 -ClickCount 6
  ```
- **Endpoint**：`POST /api/v1/redis-sample/rate-limit/check`（連續送 3 次相同 Request）
- **Request Data**：
  ```json
  {
    "resourceKey": "api:checkout",
    "maxPermits": 2,
    "windowSeconds": 15,
    "attempts": 1,
    "throwOnLimit": true
  }
  ```
- **預期結果**：
  - 第 1、2 次：HTTP `200 OK`，`data.allowedCount = 1`。
  - 第 3 次：**HTTP `429` / `code: 429`**（`RateLimitExceededException`），且攔截事件亦已於拋出前寫入 `redis_rate_limit_record`（`status = "REJECTED"`）。

#### 步驟 4：透過 API 與 H2 查驗 JPA 限流明細
- **全量查詢**：`GET /api/v1/redis-sample/rate-limit/records` → 預期共 **8 筆**（5 批次 + 3 單次）。
- **篩選查詢**：`GET /api/v1/redis-sample/rate-limit/records?resourceKey=api:checkout` → 預期精準回傳 **3 筆**（2 筆 `ALLOWED` + 1 筆 `REJECTED`）。
- **H2 檢核 SQL**：
  ```sql
  SELECT id, resource_key, attempt_no, max_permits, window_seconds, status, trace_id, remark, recorded_at
  FROM redis_rate_limit_record
  ORDER BY recorded_at DESC;
  ```

---

## 五、原子冪等防重送 (`IdempotencyStore`)

### TC-05：首次受理 → 重複攔截 → 模擬失敗釋放鍵後重試成功
- **專項輔助腳本（併發連點相同 `requestId` + 失敗釋放重試）**：[test-redis-idempotency-burst.ps1](../scripts/test-redis-idempotency-burst.ps1)
  ```powershell
  .\demo-service\scripts\test-redis-idempotency-burst.ps1 -ClickCount 5
  ```
- **Endpoint**：`POST /api/v1/redis-sample/idempotency/submit`

| 順序 | Request Data | 預期結果關鍵欄位 |
| :---: | :--- | :--- |
| **1（首次）** | `{"requestId":"REQ-ORDER-001","ttlSeconds":60,"simulateFailure":false}` | `accepted: true`, `duplicate: false`, `releasedOnFailure: false` |
| **2（重送）** | `{"requestId":"REQ-ORDER-001","ttlSeconds":60,"simulateFailure":false}` | `accepted: false`, `duplicate: true`（遭 `SET NX EX` 攔截） |
| **3（失敗釋放）** | `{"requestId":"REQ-RETRY-001","ttlSeconds":60,"simulateFailure":true}` | `accepted: false`, `releasedOnFailure: true`（主動 `release`） |
| **4（重試成功）** | `{"requestId":"REQ-RETRY-001","ttlSeconds":60,"simulateFailure":false}` | `accepted: true`, `duplicate: false`（釋放後可重新進入） |

---

## 六、熱點商品單飛防擊穿純 JSON 快取 (`CacheOperator.getOrLoadWithLock`)

### TC-06：首次單飛回源寫入純 JSON + 二次命中快取
- **專項輔助腳本（冷啟動 6 併發連點，驗證僅 1 次 `loadedFromDb=true`）**：[test-redis-hot-cache-singleflight.ps1](../scripts/test-redis-hot-cache-singleflight.ps1)
  ```powershell
  .\demo-service\scripts\test-redis-hot-cache-singleflight.ps1 -Concurrency 6
  ```
- **Endpoint**：`GET /api/v1/redis-sample/cache/hot-item/ITEM-HOT-001`
- **第 1 次呼叫（Cache Miss）預期結果**：
  - HTTP `200 OK`、`data.itemId = "ITEM-HOT-001"`、`data.loadedFromDb = true`。
  - **Redis CLI 驗證**：
    ```bash
    redis-cli -a 0935 GET demo-service:cache:sample:hot-item:ITEM-HOT-001
    redis-cli -a 0935 TTL demo-service:cache:sample:hot-item:ITEM-HOT-001
    ```
    - Value 必為乾淨純 UTF-8 JSON（**不含 `@class`**）。
    - TTL 介於 `60 ~ 66` 秒之間（含 0% ~ +10% 隨機抖動防雪崩）。
- **第 2 次呼叫（Cache Hit）預期結果**：
  - HTTP `200 OK`、`data.loadedFromDb = false`、`data.loadedAt` 與第一次完全相同。

---

## 七、其他子模組測試手冊索引
- Demo 綜合業務（Task CQRS / Kafka / ID）：[01-Demo綜合業務API測試情境手冊.md](./01-Demo綜合業務API測試情境手冊.md)
- RabbitMQ 雙協議獨立測試：[02-RabbitMQ子模組API測試情境手冊.md](./02-RabbitMQ子模組API測試情境手冊.md)
