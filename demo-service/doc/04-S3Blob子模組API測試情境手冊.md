# 04 - S3Blob 子模組 API 測試情境手冊 (`com.infra.s3blob`)

> **適用 Profile**：`s3blob`（[application-s3blob.yml](../src/main/resources/application-s3blob.yml)；已停用 Kafka / RabbitMQ Listener 自動啟動）  
> **前置環境**：**僅需任一 S3 相容物件儲存中間件**（預設本機 Docker **RustFS**：`localhost:9000`，Access Key `rustfsadmin` / Secret Key `rustfssecret123`；亦可無痛替換為 MinIO / AWS S3 / Cloudflare R2 / Ceph RGW）  
> **涵蓋控制器**：`S3BlobSampleController`（`/api/v1/s3blob-sample`，共 11 支 API）  
> **工具端點**：Swagger UI `http://localhost:8080/swagger-ui.html` ｜ RustFS Console `http://localhost:9001`

---

## 前置啟動指令（RustFS + `demo-service`）

```powershell
# 1. 啟動本機 S3 相容中間件 (RustFS，Port 9000 S3 API / 9001 Web Console)
docker compose -f .\docker-compose\docker-compose-rustfs.yml up -d

# 2. 啟動 demo-service（application.yml 預設已指向 s3blob，亦可顯式指定）
# -Dspring.profiles.active=s3blob

# 3. 一鍵執行全量端到端自動化驗收（TC-01 ~ TC-08）
powershell -ExecutionPolicy Bypass -File .\demo-service\scripts\test-s3blob-sample-api.ps1

# 4. 進階：附帶產生 12MB 隨機二進位檔，實測超過 10MB 閾值自動走 S3 Multipart Upload
powershell -ExecutionPolicy Bypass -File .\demo-service\scripts\test-s3blob-sample-api.ps1 -TestLargeMultipart
```

---

## Bucket 開桶行為與前置說明（自動開桶 vs 手動開桶）

在對 S3 相容中間件進行物件上傳前，目標儲存桶（預設 `demo-bucket`）必須先存在。本 SDK 提供兩種運作模式以兼顧「開發便利性」與「正式環境最小權限原則」：

### 1. 開發／測試模式：`auto-create-bucket: true`（`application-s3blob.yml` 預設）
- **觸發時機**：首次呼叫任何上傳 API（`POST /objects/text`、`POST /objects/upload`）或複製目標桶（`POST /objects/copy`）時，SDK 內的 `S3BlobStorageOperatorImpl.ensureBucketExistsIfConfigured()` 會自動執行：
  1. 先呼叫 S3 `HeadBucket` 檢查 `demo-bucket` 是否存在。
  2. 若回傳 `404`，自動呼叫 S3 `CreateBucket` 建立 `demo-bucket`（後端日誌將印出 `[S3Blob] 偵測到儲存桶 [demo-bucket] 不存在且 auto-create-bucket=true，自動建立儲存桶`）。
  3. 建桶完成後將桶名寫入執行緒安全快取 `verifiedBuckets`，後續上傳**不再重複發送 `HeadBucket` 網路往返**。
- **注意（預簽名直傳 `TC-06`）**：若容器剛啟動且完全沒做過 `TC-02`/`TC-03` 上傳、直接從 `TC-06` 簽發預簽名 `PUT` URL 讓前端直傳 S3，因預簽名僅在本地計算 SigV4 簽章不會先建桶，請先跑一次上傳觸發自動建桶，或依下方方式手動開桶。

### 2. 正式環境模式：`auto-create-bucket: false`（搭配手動／IaC 預先開桶）
- **設計用意**：生產環境（AWS S3 / R2 / OSS）通常依最小權限原則不授予微服務 `s3:CreateBucket` 權限，Bucket 應由 Terraform／運維預先建立；若誤填不存在的 Bucket，SDK 會明確拋出 `BlobBucketNotFoundException`（HTTP **`404`**）快速失敗。
- **本機 RustFS 手動開桶方式（二選一）**：
  - **方式 A（RustFS Web Console）**：瀏覽器開啟 `http://localhost:9001`（帳密 `rustfsadmin` / `rustfssecret123`）→ 左側 **Buckets** → **Create Bucket** → 輸入 `demo-bucket` → 建立。
  - **方式 B（AWS CLI / S3 標準協議開桶，跨 RustFS / MinIO / AWS 通用）**：
    ```powershell
    aws --endpoint-url http://localhost:9000 s3 mb s3://demo-bucket
    ```

---

## 一、SDK 狀態與裝配檢核

### TC-01：查詢 S3Blob SDK 裝配與相容性開關狀態
- **情境說明**：開測前健康檢查，確認 `endpoint`、`publicEndpoint`、`pathStyleAccess`、`checksumWhenRequired`（跨第三方 S3 中間件防 400/501 關鍵開關）、`multipartThreshold` 與三大 Port 實作類別皆已正確自動裝配。
- **Endpoint**：`GET /api/v1/s3blob-sample/status`
- **Headers**：`X-Trace-Id: trace-s3-status-01`
- **預期結果**：HTTP `200 OK`，`data.enabled = true`、`data.defaultBucket = "demo-bucket"`、`data.keyPrefix = "demo-service"`、`data.pathStyleAccess = true`、`data.checksumWhenRequired = true`。

---

## 二、物件上傳、HEAD 中繼查詢與串流下載

### TC-02：純文字／JSON 上傳 → HEAD 查詢 → 串流下載內容比對
- **情境說明**：驗證「上傳自動安全命名（`DateUuidBlobKeyNamingStrategy`）→ 帶命名空間前綴隔離（`demo-service/...`）→ 首次上傳自動建桶（`auto-create-bucket=true`）→ 串流讀取與中文 UTF-8 完整性」。
- **步驟 1：上傳純文字檔**
  - **Endpoint**：`POST /api/v1/s3blob-sample/objects/text`
  - **Request Data**：
    ```json
    {
      "directory": "notes",
      "filename": "order-summary.txt",
      "content": "Hello S3Blob SDK! 跨中間件測試內容",
      "contentType": "text/plain; charset=utf-8",
      "userMetadata": {
        "biz-id": "ORD-2026-001"
      }
    }
    ```
  - **預期結果**：HTTP `200 OK`，`data.objectKey` 形如 `demo-service/notes/2026/12/27/{uuid}.txt`、`data.eTag` 不含雙引號。
- **步驟 2：查詢物件中繼資料 (HEAD Object)**
  - **Endpoint**：`GET /api/v1/s3blob-sample/objects/metadata?objectKey=<步驟1回傳的objectKey>`
  - **預期結果**：HTTP `200 OK`，`data.size` 與 UTF-8 位元組長度相符，`data.userMetadata["biz-id"] = "ORD-2026-001"`。
- **步驟 3：串流下載**
  - **Endpoint**：`GET /api/v1/s3blob-sample/objects/download?objectKey=<步驟1回傳的objectKey>`
  - **預期結果**：HTTP `200 OK`，回應內容與原始文字完全一致。

### TC-03：二進位檔案上傳（含 >10MB 自動切換 S3 Multipart Upload）
- **情境說明**：驗證大檔不經過全檔位元組陣列載入記憶體，當上傳檔案大於 `blcpgt.s3blob.multipart-threshold`（預設 `10MB`）時自動走 `createMultipartUpload` → `uploadPart (5MB/片)` → `completeMultipartUpload`；若中途失敗自動呼叫 `abortMultipartUpload` 清理殘片。
- **Endpoint**：`POST /api/v1/s3blob-sample/objects/upload`（`multipart/form-data`）
- **Form Fields**：`file`（任意檔案，建議實測 12MB 檔案）、`directory=uploads`
- **預期結果**：HTTP `200 OK`，`data.size` 等於上傳檔案大小，日誌印出 `[S3Blob] 分片上傳合併完成`。

---

## 三、列舉與伺服器端複製

### TC-04：依前綴列舉物件摘要 (ListObjectsV2)
- **Endpoint**：`GET /api/v1/s3blob-sample/objects?prefix=notes&maxKeys=50`
- **預期結果**：HTTP `200 OK`，回傳 `demo-service/notes` 前綴下所有物件摘要清單。

### TC-05：伺服器端複製物件（零應用程式記憶體搬運）
- **情境說明**：資料直接於 S3 / MinIO 儲存引擎內部完成複製，不經過 Java 後端記憶體與頻寬，適合大檔歸檔或版本快照。
- **Endpoint**：`POST /api/v1/s3blob-sample/objects/copy`
- **Request Data**：
  ```json
  {
    "sourceKey": "demo-service/notes/2026/12/27/<實際objectKey>",
    "targetKey": "archive/2026/12/27/copied-summary.txt"
  }
  ```
- **預期結果**：HTTP `200 OK`，`data.objectKey = "demo-service/archive/2026/12/27/copied-summary.txt"`。

---

## 四、預簽名直傳與限時下載 (`BlobPresignOperator`)

### TC-06：前端直傳 `PUT` 預簽名 URL（免經後端中轉大檔）
- **情境說明**：後端先鑑權並簽發 10 分鐘限時 `PUT` URL（使用 `public-endpoint` 計算 SigV4），前端直接以 `PUT` 攜帶 `requiredHeaders` 寫入 S3，大幅節省微服務頻寬與執行緒。
- **Endpoint**：`POST /api/v1/s3blob-sample/presign/upload`
- **Request Data**：
  ```json
  {
    "directory": "direct-uploads",
    "originalFilename": "report.txt",
    "contentType": "text/plain",
    "expirySeconds": 600
  }
  ```
- **預期結果**：
  1. HTTP `200 OK`，回傳 `data.httpMethod = "PUT"`、`data.url`（含 `X-Amz-Signature=`）、`data.requiredHeaders = {"Content-Type": "text/plain"}`。
  2. 使用該 `url` + `Content-Type: text/plain` 直接送出 HTTP `PUT` 上傳內容後，S3 回應 `200 OK`，且再呼叫 `GET /objects/metadata?objectKey=<data.objectKey>` 可查到已成功落庫的檔案。

### TC-07：限時下載 `GET` 預簽名 URL（支援瀏覽器中文另存檔名）
- **Endpoint**：`POST /api/v1/s3blob-sample/presign/download`
- **Request Data**：
  ```json
  {
    "objectKey": "<TC-06產生的objectKey>",
    "expirySeconds": 600,
    "downloadFilename": "2026對帳單.txt"
  }
  ```
- **預期結果**：HTTP `200 OK`，瀏覽器或 HTTP Client 直接存取 `data.url` 可下載原始內容，且回應標頭包含 `Content-Disposition: attachment; filename=...; filename*=UTF-8''...`。

---

## 五、刪除、404 驗證與資安路徑穿越攔截

### TC-08：單筆刪除 → 404 驗證 → 批次刪除 → `../` 路徑穿越 400 攔截
- **1. 單筆刪除**：`DELETE /api/v1/s3blob-sample/objects?objectKey=<目標objectKey>` → HTTP `200 OK`。
- **2. 刪除後重查中繼**：`GET /api/v1/s3blob-sample/objects/metadata?objectKey=<已刪objectKey>` → **`HTTP 404` / `code: 404`**（`BlobNotFoundException` 由 `GlobalExceptionHandler` 動態映射）。
- **3. 批次刪除**：`POST /api/v1/s3blob-sample/objects/batch-delete`
  ```json
  {
    "objectKeys": [
      "demo-service/archive/2026/12/27/copied-summary.txt",
      "demo-service/direct-uploads/2026/12/27/<實際objectKey>"
    ]
  }
  ```
  - **預期結果**：HTTP `200 OK`，`data.deletedCount` 等於請求筆數。
- **4. 路徑穿越資安攔截**：`GET /api/v1/s3blob-sample/objects/metadata?objectKey=../etc/passwd`
  - **預期結果**：**`HTTP 400` / `code: 400`**（`BlobValidationException` 攔截非法 `../` 片段）。

---

## 六、其他子模組測試手冊索引
- Demo 綜合業務（Task CQRS / Kafka / ID）：[01-Demo綜合業務API測試情境手冊.md](./01-Demo綜合業務API測試情境手冊.md)
- RabbitMQ 雙協議獨立測試：[02-RabbitMQ子模組API測試情境手冊.md](./02-RabbitMQ子模組API測試情境手冊.md)
- Redis 分散式鎖／10,000 搶 10／限流／單飛快取：[03-Redis子模組API測試情境手冊.md](./03-Redis子模組API測試情境手冊.md)
