# 03 - Redis 子模組 API 測試情境手冊 (`com.infra.redis`)

> **適用 Profile**：`redis`（[application-redis.yml](../src/main/resources/application-redis.yml)；已停用 Kafka / RabbitMQ Listener 自動啟動）  
> **前置環境**：**僅需本機 Redis**（`localhost:6379`, `--requirepass 0935`）+ 內嵌 H2  
> **涵蓋控制器**：`RedisSampleController`（`/api/v1/redis-sample`，共 10 支 API）  
> **JPA 測試表**：`redis_rate_limit_record`（限流明細）、`redis_flash_sale_record`（搶購壓測摘要）、`redis_flash_sale_order`（搶購成功訂單明細）  
> **工具端點**：Swagger UI `http://localhost:8080/swagger-ui.html` ｜ H2 Console `http://localhost:8080/h2-console`（JDBC：`jdbc:h2:mem:testdb`、User：`sa`）

## 專項輔助腳本索引（連點與併發測試）

| 測試情境 | 腳本檔案 | 執行指令（於專案根目錄 `infra-project` 執行） | 說明 |
| :--- | :--- | :--- | :--- |
| **全量端到端驗收 (TC-01 ~ TC-06)** | [test-redis-sample-api.ps1](../scripts/test-redis-sample-api.ps1) | `.\demo-service\scripts\test-redis-sample-api.ps1` | 一鍵依序跑完全部 9 支 API 與自動斷言 |
| **TC-02-D 併發搶鎖 429** | [test-redis-lock-contention.ps1](../scripts/test-redis-lock-contention.ps1) | `.\demo-service\scripts\test-redis-lock-contention.ps1 -HoldMillis 2500 -WaitSeconds 1 -Contenders 2` | 多併發同時搶同一把鎖，驗證 1 筆成功 + 其餘 429 逾時 |
| **TC-03 電商 10,000 搶 10 寫 DB 訂單** | [test-redis-flash-sale-10k.ps1](../scripts/test-redis-flash-sale-10k.ps1) | `.\demo-service\scripts\test-redis-flash-sale-10k.ps1` | 對比無鎖超賣髒單 vs 有鎖 10,000 搶 10 嚴格寫入 10 筆 DB 訂單 (`redis_flash_sale_order`) |
| **TC-04 限流連點 429 + JPA 查表** | [test-redis-rate-limit-burst.ps1](../scripts/test-redis-rate-limit-burst.ps1) | `.\demo-service\scripts\test-redis-rate-limit-burst.ps1 -MaxPermits 2 -WindowSeconds 15 -ClickCount 6` | 自動清表 → 極速連點觸發 429 → 印出 `redis_rate_limit_record` 落庫明細 |
| **TC-05 冪等防重連點 + 異常重試** | [test-redis-idempotency-burst.ps1](../scripts/test-redis-idempotency-burst.ps1) | `.\demo-service\scripts\test-redis-idempotency-burst.ps1 -ClickCount 5` | 併發連送相同 `requestId`（僅 1 次受理）並驗證失敗釋放後重試成功 |
| **TC-06 熱點冷啟動單飛防擊穿** | [test-redis-hot-cache-singleflight.ps1](../scripts/test-redis-hot-cache-singleflight.ps1) | `.\demo-service\scripts\test-redis-hot-cache-singleflight.ps1 -Concurrency 50` | RunspacePool + 齊發閘門同時打 50~100 筆冷啟動查詢，驗證僅回源 1 次且 `loadedAt` 全數一致 |
| **IntelliJ 單步點測** | [redis-sample-api.http](../scripts/redis-sample-api.http) | 於 IntelliJ IDEA 開啟後點擊左側綠色執行鍵 | IDEA 內建 HTTP Client 逐支點擊測試 |

### 快速執行指令集（PowerShell）

> **前提**：確認本地 Redis（`localhost:6379`，密碼 `0935`）與 `demo-service`（`-Dspring.profiles.active=redis`）皆已啟動；若 Windows 提示「無法載入檔案，因為這個系統上已停用指令碼執行」，請改用下方 `powershell -ExecutionPolicy Bypass -File ...` 形式執行。

```powershell
# 1. 全量端到端驗收（一口氣驗證 TC-01 ~ TC-06 全部 9 支 API）
powershell -ExecutionPolicy Bypass -File .\demo-service\scripts\test-redis-sample-api.ps1

# 2. TC-02-D 併發搶鎖 429 實測（請求 A 持鎖 2.5s，2 個競爭請求等 1s 觸發 429）
powershell -ExecutionPolicy Bypass -File .\demo-service\scripts\test-redis-lock-contention.ps1 -HoldMillis 2500 -WaitSeconds 1 -Contenders 2

# 3. TC-03 電商 10,000 搶 10 真實寫 DB 訂單壓測（對比無鎖超賣 vs 有鎖嚴格寫入 10 筆訂單）
powershell -ExecutionPolicy Bypass -File .\demo-service\scripts\test-redis-flash-sale-10k.ps1

# 4. TC-04 限流連點 429 + 自動查 JPA 紀錄表（15 秒上限 2 次，極速連點 6 次）
powershell -ExecutionPolicy Bypass -File .\demo-service\scripts\test-redis-rate-limit-burst.ps1 -MaxPermits 2 -WindowSeconds 15 -ClickCount 6

# 5. TC-05 冪等防重送併發連點 + 模擬失敗釋放重試（同 RequestId 同時打 5 次）
powershell -ExecutionPolicy Bypass -File .\demo-service\scripts\test-redis-idempotency-burst.ps1 -ClickCount 5

# 6. TC-06 熱點商品冷啟動 50 併發單飛防擊穿（可調 -Concurrency 100，驗證僅 1 次回源 loadedFromDb=true）
powershell -ExecutionPolicy Bypass -File .\demo-service\scripts\test-redis-hot-cache-singleflight.ps1 -Concurrency 50
```

> 若服務非跑在預設 `http://localhost:8080`，任一腳本皆可附加 `-BaseUrl "http://localhost:9090"` 指定目標位址。

---

## 一、SDK 狀態與裝配檢核

### TC-01：查詢 Redis SDK 裝配與 Watchdog 配置狀態
- **情境說明**：開測前的健康檢查。用於確認 `blcpgt-infra-starter-redis` 是否正確自動裝配四大核心 Adapter，以及多服務共用同一座 Redis 實例時所需的 `keyPrefix` 命名空間隔離、Watchdog 預設租期（`30s`）與快取 TTL 抖動比例（`10%`）是否皆已生效。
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
- **情境說明與使用時機**：
  - 當 `leaseSeconds = 0`（或留空）時，Redisson 預設上鎖 `30s` 並啟動背景 **Watchdog（看門狗）**，每 `10s`（租期 1/3）檢查持鎖執行緒是否仍存活，若業務尚未跑完便自動將鎖續期回 `30s`；萬一節點當機或網路中斷，沒人續期則最慢 `30s` 後自動釋放，防止死鎖。
  - **適用場景**：**執行耗時不可預期**的關鍵寫入流程（如訂單扣款、帳務結算、呼叫外部第三方金流 API），避免「業務還沒跑完鎖就過期，導致第二個請求闖入造成資料錯亂」。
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
- **情境說明與使用時機（為什麼要關閉 Watchdog？）**：
  - 傳入 `leaseSeconds > 0`（例如 `5` 秒）時，SDK 會**關閉 Watchdog 自動續期**，鎖到時間就會強制過期釋放。實務上會主動關閉 Watchdog 主要有三個原因：
    1. **防止「殭屍持鎖」無限霸佔（強制保險絲）**：若任務發生死迴圈、下游 RPC 永久卡死（Hang）但 JVM 進程依然存活，Watchdog 會誤以為「還在正常執行」而**無限期續約**，導致該資源永遠鎖死。顯式租約可保證超時必釋放。
    2. **降低背景心跳開銷**：對於耗時極短、上限完全可控的操作，不需要讓 Redisson 維護背景定時器頻繁對 Redis 續期，可省下排程與網路開銷。
    3. **分散式排程防重跑（搶佔冷卻語意）**：多節點 Cron Job（如 `job-daily-sync` 每日同步排程）同一秒觸發時，只需確保「一定時間內只有一個節點跑」，設固定租約最單純。
  - **注意事項**：使用固定租約時，務必確認 `leaseSeconds` **大於業務正常最長耗時**，否則鎖提前過期會造成併發重入。
- **Request Data**：
  ```json
  {
    "lockKey": "job-daily-sync",
    "holdMillis": 500,
    "waitSeconds": 3,
    "fairLock": false,
    "leaseSeconds": 5
  }
  ```
- **預期結果**：HTTP `200 OK`、`data.lockKey = "sample:lock:job-daily-sync"`、`data.lockMode = "FIXED_LEASE"`、`data.elapsedMillis >= 500`。

#### 情境 02-C：公平鎖模式（嚴格先到先得 + Watchdog 續期）
- **情境說明與使用時機（為什麼需要公平鎖？）**：
  - 預設的「非公平鎖（02-A）」在鎖釋放瞬間由所有等待者同時搶奪，高併發下剛進來的請求可能插隊成功，導致早來排隊的請求長期搶不到鎖（**飢餓現象 Starvation**）。
  - 開啟 `fairLock = true` 後，Redisson 會在 Redis 內部維護一條 **FIFO 等待佇列**，嚴格依照請求到達的先後順序派發鎖，並同時搭配 Watchdog 續期防過期。
  - **適用場景**：重視先後順序與公平性的業務（如限量領券 `coupon-draw-01`、抽獎排隊、依序派單）。因需額外維護排隊佇列，吞吐量略低於非公平鎖，一般場景維持 `fairLock = false` 即可。
- **Request Data**：
  ```json
  {
    "lockKey": "coupon-draw-01",
    "holdMillis": 500,
    "waitSeconds": 3,
    "fairLock": true,
    "leaseSeconds": 0
  }
  ```
- **預期結果**：HTTP `200 OK`、`data.lockKey = "sample:lock:coupon-draw-01"`、`data.lockMode = "FAIR_WATCHDOG"`、`data.elapsedMillis >= 500`。

#### 情境 02-D：雙請求併發搶同一把鎖（驗證 429 `LockAcquisitionException`）
- **情境說明與使用時機（為什麼要設定 `waitSeconds` 並回傳 429？）**：
  - 驗證多個請求同時競爭同一把業務鎖時，無法於 `waitSeconds`（本例為 1 秒）內取得鎖的請求不會無限期乾等，而是透過 **Fail-Fast（快速失敗）** 拋出 `LockAcquisitionException` 並統一轉為 HTTP `429 Too Many Requests`。
  - **保護目的**：避免大量請求同時卡在等鎖狀態而耗盡 Tomcat 執行緒池、引發服務雪崩，同時讓呼叫端能優雅提示「系統忙碌中，請稍後重試」。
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

## 三、高併發電商搶購壓測（10,000 搶 10 真實寫 DB 訂單表：`redis_flash_sale_order`）

### TC-03：無鎖超賣對照組 vs 有鎖 10,000 搶 10 零超賣驗證
- **專項壓測腳本（推薦一鍵對比無鎖超賣 + 10,000 搶 10 並印出 DB 10 筆得標訂單）**：[test-redis-flash-sale-10k.ps1](../scripts/test-redis-flash-sale-10k.ps1)
  ```powershell
  powershell -ExecutionPolicy Bypass -File .\demo-service\scripts\test-redis-flash-sale-10k.ps1
  ```
- **Endpoint**：`POST /api/v1/redis-sample/concurrency/flash-sale`

#### 情境 03-A：無鎖對照組（觀察 DB 寫入大量超賣髒單）
- **情境說明**：反面教材對照組。不加任何鎖直接執行「讀取庫存 → 判斷 > 0 → 扣減並寫入 DB 訂單」的經典 **Read-Modify-Write 競態條件（Race Condition）**。高併發下多條執行緒會讀到相同的舊庫存，最終導致只有 10 件庫存卻在 DB 寫出超過 10 筆超賣髒單。
- **Request Data**：
  ```json
  {
    "skuId": "SKU-NOLOCK-001",
    "initialStock": 10,
    "concurrentRequests": 200,
    "useLock": false,
    "fairLock": false
  }
  ```
- **預期結果**：HTTP `200 OK`、`data.lockMode = "NONE"`，因非原子 Read-Modify-Write 併發競爭，`data.oversold = true`、**DB 訂單表 `redis_flash_sale_order` 實際寫入筆數 (`data.persistedOrderCount`) 遠大於 10 筆**（出現超賣髒單）。

#### 情境 03-B：啟用 Redis 分散式鎖 — 10,000 搶 10 嚴格寫入 10 筆訂單（零超賣）
- **情境說明**：模擬真實電商秒殺（10,000 人同時搶 10 件限量商品）。結合 **L1 記憶體售罄標記**（一賣完立即秒拒剩餘流量、避免 9,990 人白打 Redis）、**L2 併發閥門 (`Semaphore`)** 與 **L3 Redis 分散式鎖內 Double-Check 扣減庫存並落庫 DB**，驗證在極端併發下依然能維持「零超賣、零少賣、精準落庫 10 筆訂單」。
- **Request Data**：
  ```json
  {
    "skuId": "SKU-10K-LOCKED",
    "initialStock": 10,
    "concurrentRequests": 10000,
    "useLock": true,
    "fairLock": false
  }
  ```
- **業務預期結果（強制斷言）**：
  - **HTTP Status**：`200 OK`
  - **寫入 DB 訂單表 (`redis_flash_sale_order`)**：**嚴格等於 `10` 筆**（`data.persistedOrderCount = 10`、`data.successCount = 10`）。
  - **剩餘庫存與攔截**：`data.finalStock = 0`、`data.outOfStockCount = 9990`（含 L1 售罄快速失敗秒拒）、`data.oversold = false`。

#### 情境 03-C：查詢 JPA 訂單明細表與壓測歷史表
- **查詢 10 筆得標訂單明細**：`GET /api/v1/redis-sample/concurrency/flash-sale/orders?skuId=SKU-10K-LOCKED`
  - 預期精準回傳 **10 筆**訂單，每筆包含雪花 `orderId`、`buyerId`、`stockAfterDeduct`（`9` 遞減至 `0`）、`traceId`。
- **查詢壓測歷史摘要**：`GET /api/v1/redis-sample/concurrency/flash-sale/records`
- **H2 檢核 SQL**：
  ```sql
  -- 1. 親眼核對有鎖組 DB 訂單表嚴格只有 10 筆、無鎖組則大於 10 筆
  SELECT sku_id, lock_mode, COUNT(*) AS db_order_count
  FROM redis_flash_sale_order
  GROUP BY sku_id, lock_mode;

  -- 2. 查看 10,000 搶 10 的 10 筆得標買家明細
  SELECT id AS order_id, sku_id, buyer_id, stock_after_deduct, trace_id, created_order_at
  FROM redis_flash_sale_order
  WHERE sku_id = 'SKU-10K-LOCKED'
  ORDER BY created_order_at ASC;
  ```

---

## 四、分散式令牌桶限流 + JPA 測試表 (`redis_rate_limit_record`)

### TC-04：清空表 → 批次限流 → 單次連打觸發 429 → JPA 明細查驗

#### 步驟 1：清空限流紀錄表
- **Endpoint**：`DELETE /api/v1/redis-sample/rate-limit/records`
- **預期結果**：HTTP `200 OK`，`data = "已清空 redis_rate_limit_record 限流測試紀錄表"`。

#### 步驟 2：批次連發 5 次（10 秒視窗上限 3 次）
- **情境說明（軟限流 `throwOnLimit = false`）**：展示「回傳布林而非拋例外」的限流用法。適合簡訊驗證碼發送（`sms:0912345678`）或批次任務控速，當觸及上限時由業務層決定記錄、延後重試或優雅降級，不直接回錯誤頁。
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
- **情境說明（硬限流 `throwOnLimit = true`）**：面向對外公開 API（如結帳 `api:checkout`）防惡意連點、爬蟲或瞬時流量洪峰。超過配額立即拋出 `RateLimitExceededException` 轉 HTTP `429`，並在拋出前同步將放行／攔截明細落庫至 `redis_rate_limit_record` 供風控稽核查證。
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
- **情境說明（為什麼需要冪等鍵與「失敗主動釋放」？）**：
  - 使用者網路卡頓連點下單、客戶端逾時自動重試，或 MQ 至少一次投遞（At-Least-Once），都可能讓同一筆 `requestId` 重複打進系統。SDK 透過 Redis 原子指令 `SET NX EX` 佔位，保證同一請求在 TTL 內只被受理一次（步驟 1 → 2）。
  - **為什麼步驟 3 要測「失敗釋放」？** 若業務處理到一半因暫時性異常（如 DB 逾時）失敗，必須主動呼叫 `release` 移除冪等鍵，否則後續重試（步驟 4）會被永久誤判為「已處理過」而無法補救。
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
- **情境說明（解決快取擊穿、快取雪崩與反序列化耦合三大痛點）**：
  - **防快取擊穿（Singleflight 單飛雙檢鎖）**：熱點商品 Key 冷啟動或剛好過期瞬間，若 50~100 個請求同時湧入，無保護時會全部打穿至 DB。`getOrLoadWithLock` 只放行 1 條執行緒回源查詢並回填快取，其餘請求待鎖釋放後直接命中快取。
  - **防快取雪崩（TTL 隨機抖動）**：寫入快取時自動加上 `0% ~ +10%` 隨機延長秒數，避免大量快取在同一秒集體過期造成 DB 尖峰。
  - **純 JSON 儲存（無 `@class` 汙染）**：避免 Jackson `DefaultTyping` 綁死 Java 類別路徑，確保未來重構 package 或其他微服務（Go/Node.js）共讀快取時不會反序列化失敗。
- **專項輔助腳本（冷啟動 50 併發齊發，可調至 100+，驗證僅 1 次 `loadedFromDb=true`）**：[test-redis-hot-cache-singleflight.ps1](../scripts/test-redis-hot-cache-singleflight.ps1)
  ```powershell
  powershell -ExecutionPolicy Bypass -File .\demo-service\scripts\test-redis-hot-cache-singleflight.ps1 -Concurrency 50
  # 如需更高壓測試（例如 100 併發並印出全部明細）：
  powershell -ExecutionPolicy Bypass -File .\demo-service\scripts\test-redis-hot-cache-singleflight.ps1 -Concurrency 100 -ShowAll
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
