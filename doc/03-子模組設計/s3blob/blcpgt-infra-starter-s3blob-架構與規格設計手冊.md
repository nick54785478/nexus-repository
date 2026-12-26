# `blcpgt-infra-starter-s3blob` 架構與規格設計手冊 (S3 協議中立物件儲存切片)

> **文件狀態**：已實作落地並通過 17 項單元測試  
> **模組座標**：`com.blcpgt.sdk:blcpgt-infra-starter-s3blob:1.0.0-SNAPSHOT`  
> **技術基準**：Java 21 ｜ Spring Boot 4.2.0 ｜ AWS SDK for Java v2 (`2.61.4`, `software.amazon.awssdk:s3` + `apache5-client`)  
> **架構範本**：精簡六角形 SDK 範本（`application/port` / `application/contract` / `application/exception` / `infra/support` / `infra/adapter` / `config`）  
> **延伸閱讀**：下游微服務快速接入請參閱 [blcpgt-infra-starter-s3blob-配置與使用手冊.md](./blcpgt-infra-starter-s3blob-配置與使用手冊.md)。  
> **對應待辦**：[BACKLOG.md（P4：S3 協議物件儲存獨立切片）](../../BACKLOG.md)

---

## 一、模組定位與架構邊界紅線

`blcpgt-infra-starter-s3blob` 專注於 **Amazon S3 標準協議** 的物件儲存能力封裝，目標是做到「**業務程式碼零廠商綁定，凡相容 S3 協議的物件儲存中間件皆可只改 YAML 配置無痛切換**」——涵蓋 **AWS S3、MinIO、RustFS、Ceph RGW、Cloudflare R2、Backblaze B2、SeaweedFS、Garage、阿里雲 OSS（S3 相容端點）與 LocalStack**。

> **命名說明 (`s3blob`)**：將子模組明確命名為 `blcpgt-infra-starter-s3blob`，凸顯本切片專責 **S3 協議標準** 的物件儲存實作；未來若需擴充非 S3 協議原生儲存（例如 Azure Blob Storage 原生 SDK、GCS 原生 SDK 或分散式檔案系統），可獨立切分各自切片，維持單一職責與零依賴膨脹。

### 1. 嚴格模組邊界規範（除 `blcpgt-infra-core` 外，零其餘子模組耦合）

| 依賴對象 | 依賴狀態 | 邊界說明 |
| :--- | :---: | :--- |
| **`blcpgt-infra-core`** | **允許（唯一內部依賴）** | 100% Pure Java，僅用於讓物件儲存領域例外繼承 `BaseException` 與對應 `CommonErrorCode`（`400` / `404` / `500` / `503`）。 |
| **`blcpgt-infra-starter-web`** | **嚴格禁止** | 零 Servlet / `MultipartFile` / `HttpServletResponse` 依賴；純後端排程、MQ Worker、Batch 服務皆可獨立引入。 |
| **`blcpgt-infra-starter-jpa`** | **嚴格禁止** | 零資料庫／Hibernate 依賴；檔案中繼資料落庫（如附件表）由下游微服務自行維護。 |
| **`blcpgt-infra-starter-kafka`** | **嚴格禁止** | 零 Kafka 依賴。 |
| **`blcpgt-infra-starter-rabbitmq`** | **嚴格禁止** | 零 RabbitMQ 依賴。 |
| **`blcpgt-infra-starter-redis`** | **嚴格禁止** | 零 Redis / Redisson 依賴。 |
| **`blcpgt-infra-starter-id`** | **嚴格禁止** | 零發號模組依賴；預設命名策略僅採用 JDK 原生 `UUID` + 日期路徑，下游可透過覆蓋 `BlobKeyNamingStrategy` Bean 自行接入雪花 ID。 |

### 2. SDK 與下游微服務的責任邊界

| 維度 | `blcpgt-infra-starter-s3blob` 職責 | 下游微服務職責 |
| :--- | :--- | :--- |
| **協議與底層連線** | 封裝 S3 SigV4 簽章、Path-Style 切換、相容性 Checksum 處理、內外網分離 `S3Presigner` 與大檔自動 Multipart Upload。 | 透過 `blcpgt.s3blob.*` 配置目標 S3 中間件的 `endpoint`、`region`、金鑰與預設 `bucket`。 |
| **對外 Port 契約** | 僅接收與回傳純 Java 型別（`InputStream`、`byte[]`、`Duration`、`Instant`、純 Record），**嚴禁洩漏任何 `software.amazon.awssdk.*` 型別**。 | Controller 層負責將 Spring `MultipartFile` 轉為 `UploadBlobCommand`，下載時將 `BlobObjectStream` 串流寫入回應。 |
| **路徑安全與命名** | 透過 `BlobKeySanitizer` 強制過濾 `../` 路徑穿越與非法斜線，並套用 `key-prefix` 多服務命名空間隔離。 | 決定業務子目錄分類（如 `invoices/`、`avatars/`）或覆蓋 `BlobKeyNamingStrategy` 自訂路徑規則。 |
| **檔案權限與生命週期** | 提供短期有效的預簽名上傳／下載 URL（Presigned URL）簽發能力。 | 負責使用者登入鑑權、檔案歸屬權校驗、檔案大小／副檔名白名單與附件關聯表維護。 |

---

## 二、底層引擎選型與 S3 跨中間件相容性四大關鍵防護

### 1. 為什麼選用 AWS SDK for Java v2 (`software.amazon.awssdk:s3`)？

| 比較維度 | AWS SDK for Java v2 (`s3`) ✅ 採用 | MinIO Java SDK (`io.minio:minio`) |
| :--- | :--- | :--- |
| **協議標準度** | S3 協議官方基準實作，完整支援 SigV4、Presigner、Multipart Upload、Batch Delete | 以 MinIO 實作為核心，部分非 MinIO 廠商邊界行為差異較大 |
| **跨中間件相容性** | AWS S3 / MinIO / RustFS / Ceph RGW / Cloudflare R2 / Backblaze B2 / 阿里雲 OSS / LocalStack 全面互通 | 雲端原生 IAM Role（EKS IRSA / EC2 Instance Profile）支援較弱 |
| **Spring Boot 4.2 相容性** | 獨立純 HTTP Client（`url-connection-client`），無 Spring Data 橋接斷裂風險 | 額外傳遞綁定 OkHttp 與自有 XML 解析器 |
| **長期維護與風險** | AWS 官方長期維護、BOM 版本治理清晰 | 易受單一廠商授權政策或版本節奏影響 |

### 2. 跨 S3 中間件相容性四大實戰避坑設計

為確保**任何第三方 S3 相容中間件**皆可開箱即用，SDK 在裝配 `S3Client` 與 `S3Presigner` 時內建四項關鍵防護：

1. **Path-Style vs Virtual-Hosted-Style 可配置切換 (`path-style-access`)**
   - 自架 MinIO / RustFS / Ceph RGW / LocalStack 通常沒有萬用子網域 DNS（`*.localhost`），必須設 `path-style-access: true`（走 `http://localhost:9000/bucket/key`）。
   - 公有雲 AWS S3 / Cloudflare R2 / 阿里雲 OSS 則可設 `false`（走 Virtual-Hosted 風格 `https://bucket.s3.amazonaws.com/key`）。
2. **AWS SDK v2.30+ Flexible Checksum 相容性處理 (`checksum-when-required`)**
   - AWS SDK v2.30 起預設啟用 `RequestChecksumCalculation.WHEN_SUPPORTED` 與 `ResponseChecksumValidation.WHEN_SUPPORTED`（會送出 `x-amz-checksum-crc32` 與 `STREAMING-UNSIGNED-PAYLOAD-TRAILER`），導致 Cloudflare R2、舊版 MinIO、RustFS、Ceph RGW、阿里雲 OSS 等中間件頻繁回傳 `400 Bad Request` 或 `501 Not Implemented`。
   - 本 SDK 預設在 `checksum-when-required: true` 時顯式配置為 `WHEN_REQUIRED` 並關閉非必要 `chunkedEncodingEnabled`，徹底消除第三方 S3 協議相容地雷。
3. **內外網分離預簽名端點 (`endpoint` vs `public-endpoint`)**
   - 在 Docker Compose / Kubernetes 環境中，後端服務通常透過內網位址（如 `http://minio:9000`）連線，但前端瀏覽器必須透過外網位址（如 `https://storage.example.com` 或 `http://localhost:9000`）進行預簽名直傳或下載。
   - 由於 AWS SigV4 會將 HTTP `Host` 標頭納入簽章計算，**事後替換字串必導致 `SignatureDoesNotMatch (403)`**。因此 SDK 會為 `S3Presigner` 獨立套用 `public-endpoint`（未設定時自動沿用 `endpoint`）。
4. **雙軌認證提供者自動切換（靜態金鑰 ／ 雲端 IAM Role）**
   - 當 `access-key` 與 `secret-key` 皆非空白時，使用 `StaticCredentialsProvider`（適用 MinIO / RustFS / R2 / 自架 S3 / 本機開發）。
   - 當兩者皆留空時，自動退回 `DefaultCredentialsProvider`（無縫支援 AWS EKS IRSA、EC2 Instance Profile、環境變數與 `~/.aws/credentials`）。

---

## 三、預期 Maven 依賴清單 (`pom.xml`)

於父工程 `blcpgt-infra-sdk/pom.xml` 的 `<dependencyManagement>` 集中導入 `software.amazon.awssdk:bom`（版本統一由 `<aws.sdk.version>` 管控），子模組僅引入精簡必要依賴：

- `com.blcpgt.sdk:blcpgt-infra-core`（純 Java 異常基底）
- `org.springframework.boot:spring-boot-starter`（純自動裝配核心，零 Web / JPA / MQ / Redis 依賴）
- `software.amazon.awssdk:s3`（排除非同步 `netty-nio-client`，避免拉入多餘 Netty 依賴）
- `software.amazon.awssdk:apache5-client`（AWS SDK v2 同步 HTTP 連線池 Client，支援可配置 `max-connections` / `connect-timeout` / `read-timeout`）
- `org.projectlombok:lombok`（`<optional>true</optional>`，不傳遞污染下游）
- `org.springframework.boot:spring-boot-starter-test`（`<scope>test</scope>`）

---

## 四、精簡六角形內部結構規劃

```text
blcpgt-infra-starter-s3blob/
├── pom.xml
├── README.md
└── src/
    ├── main/
    │   ├── java/com/blcpgt/sdk/s3blob/
    │   │   ├── application/
    │   │   │   ├── port/                                   # 【對外 3 大純 Java 能力 Port / SPI】
    │   │   │   │   ├── BlobStorageOperator.java            # 核心 CRUD、串流下載、批次刪除、複製、列舉
    │   │   │   │   ├── BlobPresignOperator.java            # 預簽名上傳 / 下載 URL 簽發（ISP 介面隔離）
    │   │   │   │   └── BlobKeyNamingStrategy.java          # 物件鍵命名策略 SPI（下游可自訂覆蓋）
    │   │   │   ├── contract/                               # 【純 Java 不可變契約 Record / Stream】
    │   │   │   │   ├── UploadBlobCommand.java              # 上傳命令載體（含 ofStream / ofBytes 工廠）
    │   │   │   │   ├── BlobObjectMetadata.java             # 物件中繼資料（size, contentType, eTag, metadata）
    │   │   │   │   ├── BlobObjectSummary.java              # 列表摘要物件
    │   │   │   │   ├── BlobObjectStream.java               # AutoCloseable 串流下載包裝（防連線洩漏）
    │   │   │   │   └── PresignedBlobUrl.java               # 預簽名回應（url, method, expiresAt, headers）
    │   │   │   └── exception/                              # 【標準業務例外 (繼承 core.BaseException)】
    │   │   │       ├── BlobStorageException.java           # 500 / 503 底層連線或 I/O 失敗
    │   │   │       ├── BlobNotFoundException.java          # 404 目標物件不存在
    │   │   │       ├── BlobBucketNotFoundException.java    # 404 目標 Bucket 不存在
    │   │   │       └── BlobValidationException.java        # 400 非法鍵名 / 路徑穿越 / 超過大小上限
    │   │   ├── infra/
    │   │   │   ├── support/                                # 【基礎設施支撐元件（非 Adapter）】
    │   │   │   │   ├── BlobKeySanitizer.java               # 防 ../ 路徑穿越、斜線正規化、keyPrefix 拼接
    │   │   │   │   └── DateUuidBlobKeyNamingStrategy.java  # 預設命名：{prefix}/{yyyy}/{MM}/{dd}/{uuid}.{ext}
    │   │   │   └── adapter/                                # 【S3 協議適配實作層】
    │   │   │       ├── S3BlobStorageOperatorImpl.java      # S3Client 封裝（含自動 Multipart Upload）
    │   │   │       └── S3BlobPresignOperatorImpl.java      # 獨立 S3Presigner（支援 public-endpoint）
    │   │   └── config/                                     # 【自動裝配層】
    │   │       ├── S3BlobSdkProperties.java                # @ConfigurationProperties(prefix = "blcpgt.s3blob")
    │   │       └── S3BlobSdkAutoConfiguration.java         # 條件式自動裝配、@ConditionalOnMissingBean 與安全釋放
    │   └── resources/META-INF/spring/
    │       └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
    └── test/java/com/blcpgt/sdk/s3blob/                    # 【單元測試與自動裝配測試】
        ├── infra/
        │   ├── support/
        │   │   ├── BlobKeySanitizerTest.java
        │   │   └── DateUuidBlobKeyNamingStrategyTest.java
        │   └── adapter/
        │       ├── S3BlobStorageOperatorImplTest.java
        │       └── S3BlobPresignOperatorImplTest.java
        └── config/
            ├── S3BlobSdkAutoConfigurationTest.java
            └── S3BlobSdkPropertiesTest.java
```

### 內部元件依賴關係圖

```mermaid
flowchart LR
    subgraph Core ["blcpgt-infra-core (唯一內部依賴)"]
        BaseEx["BaseException / CommonErrorCode"]
    end

    subgraph S3BlobStarter ["blcpgt-infra-starter-s3blob 精簡六角形結構"]
        subgraph AppLayer ["application 應用契約層 (100% Pure Java)"]
            StoragePort["port.BlobStorageOperator"]
            PresignPort["port.BlobPresignOperator"]
            NamingSpi["port.BlobKeyNamingStrategy"]
            Contracts["contract.UploadBlobCommand<br/>BlobObjectMetadata / BlobObjectStream<br/>PresignedBlobUrl"]
            Ex["exception.BlobNotFoundException (404)<br/>BlobValidationException (400)<br/>BlobStorageException (503)"]
        end

        subgraph InfraLayer ["infra 適配與支撐層"]
            Sanitizer["support.BlobKeySanitizer<br/>防路徑穿越 + keyPrefix 隔離"]
            DateNaming["support.DateUuidBlobKeyNamingStrategy"]
            S3Storage["adapter.S3BlobStorageOperatorImpl<br/>S3Client + Multipart Upload"]
            S3Presign["adapter.S3BlobPresignOperatorImpl<br/>S3Presigner (public-endpoint)"]
        end

        subgraph ConfigLayer ["config 自動裝配層"]
            AutoCfg["S3BlobSdkAutoConfiguration"]
            Props["S3BlobSdkProperties (blcpgt.s3blob.*)"]
        end
    end

    Ex --> BaseEx
    StoragePort --> Contracts
    PresignPort --> Contracts
    S3Storage -.實作.-> StoragePort
    S3Presign -.實作.-> PresignPort
    DateNaming -.實作.-> NamingSpi
    S3Storage --> Sanitizer
    S3Presign --> Sanitizer
    AutoCfg --> Props
    AutoCfg --> S3Storage
    AutoCfg --> S3Presign
    AutoCfg --> DateNaming
```

---

## 五、核心 Port、Contract 與 Exception 契約設計

### 1. `BlobStorageOperator`（核心物件存取介面）

```java
public interface BlobStorageOperator {

    /** 上傳物件（超過 multipart-threshold 或未知串流長度時自動改走分片上傳） */
    BlobObjectMetadata upload(UploadBlobCommand command);

    /** 串流下載物件（呼叫端請搭配 try-with-resources 關閉連線） */
    BlobObjectStream download(String bucket, String objectKey);

    /** 小檔位元組下載（內建 max-in-memory-bytes 上限防 OOM） */
    byte[] downloadAsBytes(String bucket, String objectKey);

    /** HEAD 查詢物件中繼資料（不存在時回傳 Optional.empty()） */
    Optional<BlobObjectMetadata> stat(String bucket, String objectKey);

    /** 判斷物件是否存在 */
    boolean exists(String bucket, String objectKey);

    /** 刪除單一物件（冪等，不存在不報錯） */
    void delete(String bucket, String objectKey);

    /** 批次刪除物件（自動依 S3 上限每 1000 筆切片送出，回傳成功刪除總數） */
    long deleteBatch(String bucket, Collection<String> objectKeys);

    /** 伺服器端複製物件（資料不經過應用程式記憶體） */
    BlobObjectMetadata copy(String sourceBucket, String sourceKey, String targetBucket, String targetKey);

    /** 依前綴列舉物件摘要（ListObjectsV2） */
    List<BlobObjectSummary> listObjects(String bucket, String prefix, int maxKeys);

    // 同步提供省略 bucket 參數之 default 便利重載，自動套用 blcpgt.s3blob.default-bucket
    BlobObjectStream download(String objectKey);
    byte[] downloadAsBytes(String objectKey);
    Optional<BlobObjectMetadata> stat(String objectKey);
    boolean exists(String objectKey);
    void delete(String objectKey);
    long deleteBatch(Collection<String> objectKeys);
    List<BlobObjectSummary> listObjects(String prefix, int maxKeys);
}
```

### 2. `BlobPresignOperator`（預簽名 URL 簽發介面）

```java
public interface BlobPresignOperator {

    /** 簽發短期下載 URL（可選指定瀏覽器下載檔名，自動注入 Content-Disposition） */
    PresignedBlobUrl presignDownload(String bucket, String objectKey, Duration expiry, String downloadFilename);

    /** 使用預設 Bucket 與預設有效期簽發下載 URL */
    PresignedBlobUrl presignDownload(String objectKey);

    /** 簽發前端／App 直傳 PUT URL（綁定 Content-Type 防止竄改類型） */
    PresignedBlobUrl presignUpload(String bucket, String objectKey, String contentType, Duration expiry);

    /** 使用預設 Bucket 與預設有效期簽發直傳 URL */
    PresignedBlobUrl presignUpload(String objectKey, String contentType);
}
```

### 3. `BlobKeyNamingStrategy`（命名策略 SPI）

```java
public interface BlobKeyNamingStrategy {

    /**
     * 依業務目錄與原始檔名產生安全且不重複之邏輯物件鍵
     * 預設實作輸出範例：invoices/2026/12/27/9f8e7d6c5b4a.pdf
     */
    String generateKey(String directory, String originalFilename);
}
```

### 4. 純 Java 契約物件 (`application/contract/`)

| 契約名稱 | 型別 | 關鍵欄位與設計重點 |
| :--- | :---: | :--- |
| **`UploadBlobCommand`** | `record` | `bucket`（可空採預設）、`objectKey`、`contentType`、`contentLength`（`-1` 表未知長度）、`inputStream`、`userMetadata`；提供 `ofBytes(...)` / `ofStream(...)` 靜態工廠。 |
| **`BlobObjectMetadata`** | `record` | `bucket`、`objectKey`、`size`、`contentType`、`eTag`、`lastModified`、`userMetadata`。 |
| **`BlobObjectSummary`** | `record` | `bucket`、`objectKey`、`size`、`eTag`、`lastModified`。 |
| **`BlobObjectStream`** | `class` (`AutoCloseable`) | 封裝 `BlobObjectMetadata metadata` + `InputStream inputStream`，`close()` 委派關閉底層 `ResponseInputStream`，杜絕連線池耗盡。 |
| **`PresignedBlobUrl`** | `record` | `url`、`httpMethod`（`GET` / `PUT`）、`bucket`、`objectKey`、`expiresAt`、`requiredHeaders`（例如直傳時前端必帶之 `Content-Type`）。 |

### 5. 標準例外體系 (`application/exception/`)

全部繼承 `blcpgt-infra-core` 的 `BaseException`，當下游同時引入 `blcpgt-infra-starter-web` 時，`GlobalExceptionHandler` 會自動依錯誤碼動態映射對應 HTTP 狀態碼：

| 例外類別 | 對應 `CommonErrorCode` | HTTP 狀態碼 | 觸發時機 |
| :--- | :--- | :---: | :--- |
| **`BlobValidationException`** | `BAD_REQUEST` (`400`) | `400` | `objectKey` 為空、含 `../` 路徑穿越、`downloadAsBytes` 超過 `max-in-memory-bytes` 上限、無效過期時間 |
| **`BlobNotFoundException`** | `NOT_FOUND` (`404`) | `404` | 下載或複製時 S3 回應 `NoSuchKey` (`404`) |
| **`BlobBucketNotFoundException`** | `NOT_FOUND` (`404`) | `404` | 操作不存在之 Bucket 且 `auto-create-bucket=false` 時回 `NoSuchBucket` |
| **`BlobStorageException`** | `SERVICE_UNAVAILABLE` (`503`) | `503` | S3 網路逾時、簽章憑證錯誤、分片上傳中止失敗或其他底層 I/O 異常 |

---

## 六、關鍵流程設計

### 1. 上傳自動路由：Single PUT vs Multipart Upload

```mermaid
flowchart TD
    Start["呼叫 upload(UploadBlobCommand)"] --> Validate["BlobKeySanitizer 校驗與正規化鍵名"]
    Validate --> AutoBucket{"auto-create-bucket=true<br/>且 Bucket 尚未快取確認?"}
    AutoBucket -- 是 --> EnsureBucket["headBucket -> 不存在則 createBucket"]
    AutoBucket -- 否 --> CheckSize
    EnsureBucket --> CheckSize{"contentLength > 0<br/>且 <= multipart-threshold?"}
    CheckSize -- 是 --> SinglePut["單次 PutObjectRequest<br/>RequestBody.fromInputStream"]
    CheckSize -- 否 --> Multipart["createMultipartUpload<br/>逐片緩衝 multipart-part-size (>=5MB) 上傳 Part"]
    Multipart --> Complete{"所有分片成功?"}
    Complete -- 是 --> CompleteReq["completeMultipartUpload 合併物件"]
    Complete -- 否 --> AbortReq["abortMultipartUpload 清理殘留碎片<br/>拋出 BlobStorageException"]
    SinglePut --> ReturnMeta["回傳 BlobObjectMetadata"]
    CompleteReq --> ReturnMeta
```

> **關鍵保護**：若分片上傳中途拋出任何異常，`catch` 區塊必定呼叫 `abortMultipartUpload` 主動清理未合併碎片，避免在 S3 / MinIO 累積隱形容量費用。

### 2. 內外網分離預簽名直傳流程（前端免經 Java 後端轉發大檔）

```mermaid
sequenceDiagram
    participant Client as 前端 / App
    participant App as 下游微服務 (業務層)
    participant SDK as S3BlobPresignOperatorImpl
    participant S3 as S3 相容中間件 (MinIO / AWS / R2)

    Client->>App: 1. 申請上傳 (檔名、Content-Type、權限 Token)
    App->>App: 2. 鑑權 + BlobKeyNamingStrategy 產生安全 objectKey
    App->>SDK: 3. presignUpload(objectKey, contentType, 15m)
    SDK->>SDK: 4. 使用 public-endpoint 之 S3Presigner 本地計算 SigV4 簽章
    SDK-->>App: 5. 回傳 PresignedBlobUrl (PUT URL + requiredHeaders)
    App-->>Client: 6. 回傳直傳 URL 與 objectKey
    Client->>S3: 7. 直接 HTTP PUT 上傳二進位檔案 (不經 Java 後端)
    S3-->>Client: 8. HTTP 200 OK (ETag)
    Client->>App: 9. 回報上傳完成，後端呼叫 stat(objectKey) 核驗後寫入 DB
```

---

## 七、統一外部化配置與跨 S3 中間件切換矩陣

### 1. 標準配置範本 (`application.yml`)

```yaml
blcpgt:
  s3blob:
    enabled: true
    default-bucket: demo-bucket               # 未顯式指定 bucket 時之預設值
    key-prefix: demo-service                  # 多微服務共用 Bucket 時之命名空間隔離前綴
    auto-create-bucket: false                 # 開發環境可設 true；正式環境建議 false
    endpoint: http://localhost:9000           # 留空則直連官方 AWS S3
    public-endpoint: http://localhost:9000    # 預簽名 URL 對外位址（選填，預設同 endpoint）
    region: us-east-1                         # AWS 依實際區域；MinIO/RustFS 填 us-east-1；R2 填 auto
    access-key: ${S3_ACCESS_KEY:minioadmin}   # 留空則自動退回 AWS DefaultCredentialsProvider (IAM Role)
    secret-key: ${S3_SECRET_KEY:minioadmin}
    path-style-access: true                   # 自架 S3 (MinIO/RustFS/Ceph) 設 true；公有雲設 false
    chunked-encoding-enabled: false           # 避免部分 S3 相容中間件不支援 chunked trailer
    checksum-when-required: true              # 設為 WHEN_REQUIRED，解決 AWS SDK 2.30+ CRC32 相容問題
    multipart-threshold: 10MB                 # 超過此大小自動切換分片上傳
    multipart-part-size: 5MB                  # 單片大小（S3 協議最小下限 5MB）
    max-in-memory-bytes: 10MB                 # downloadAsBytes() 記憶體防 OOM 上限
    presign:
      enabled: true                           # 預簽名能力子開關
      default-expiry: 15m                     # 預簽名預設有效時間
      max-expiry: 7d                          # 預簽名最長有效上限（SigV4 協議上限 7 天）
    connect-timeout: 5s                       # HTTP 連線建立逾時
    read-timeout: 30s                         # HTTP 讀寫逾時
```

### 2. 各大 S3 相容中間件零改碼切換對照表

| 目標中間件 | `endpoint` | `region` | `path-style-access` | `checksum-when-required` |
| :--- | :--- | :--- | :---: | :---: |
| **AWS S3（官方）** | *(留空)* | `ap-northeast-1` | `false` | `false` 或 `true` 皆可 |
| **MinIO** | `http://localhost:9000` | `us-east-1` | `true` | `true`（推薦） |
| **RustFS** | `http://localhost:9000` | `us-east-1` | `true` | `true`（強烈建議） |
| **Cloudflare R2** | `https://<account-id>.r2.cloudflarestorage.com` | `auto` | `false` | `true`（必開） |
| **Ceph RGW** | `http://rgw.internal:7480` | `us-east-1` | `true` | `true`（推薦） |
| **Backblaze B2** | `https://s3.us-west-004.backblazeb2.com` | `us-west-004` | `false` | `true` |
| **阿里雲 OSS（S3 模式）** | `https://oss-ap-northeast-1.aliyuncs.com` | `oss-ap-northeast-1` | `false` | `true`（必開） |
| **LocalStack** | `http://localhost:4566` | `us-east-1` | `true` | `true` |

---

## 八、自動裝配與生命週期治理 (`S3BlobSdkAutoConfiguration`)

1. **總開關控制**：`@ConditionalOnProperty(prefix = "blcpgt.s3blob", name = "enabled", havingValue = "true", matchIfMissing = true)`。
2. **資源安全關閉**：註冊 `S3Client` 與 `S3Presigner` Bean 時顯式設定 `@Bean(destroyMethod = "close")`，確保微服務優雅停機（Graceful Shutdown）時正確釋放底層 HTTP 連線池與執行緒資源。
3. **全面 `@ConditionalOnMissingBean`**：
   - `BlobKeySanitizer`、`BlobKeyNamingStrategy`、`S3Client`、`S3Presigner`、`BlobStorageOperator`、`BlobPresignOperator` 皆支援由下游自訂 Bean 覆蓋。
4. **子能力開關**：
   - `blcpgt.s3blob.presign.enabled`（預設 `true`，純內網不對外簽發 URL 之服務可關閉不建立 `S3Presigner`）。
5. **前綴自動推斷**：
   - 與 `starter-redis` 一致：優先採用 `blcpgt.s3blob.key-prefix`，留空時自動退回 `spring.application.name`（可顯式設為空字串關閉前綴以讀取既有外部路徑）。

---

## 九、單元測試與整合驗證規劃

### 1. SDK 內部單元測試（100% 離線可跑，滿足 CI / SonarQube 門禁）
- **`BlobKeySanitizerTest`**：驗證拒絕 `../` 路徑穿越、空字串、前導斜線正規化與 `keyPrefix` 拼接不重複前綴。
- **`DateUuidBlobKeyNamingStrategyTest`**：驗證產出 `{dir}/{yyyy}/{MM}/{dd}/{uuid}.{ext}`、無副檔名處理與危險字元淨化。
- **`S3BlobStorageOperatorImplTest`**（Mockito Mock `S3Client`）：
  - 小檔走 `putObject`、大檔／未知長度串流走 `createMultipartUpload` → `uploadPart` → `completeMultipartUpload`。
  - 分片中途異常時驗證必觸發 `abortMultipartUpload` 清理殘片。
  - `NoSuchKeyException` 轉譯為 `BlobNotFoundException (404)`；`downloadAsBytes` 超限拋 `BlobValidationException (400)`。
  - `deleteBatch` 傳入 2,500 筆鍵名時驗證自動切為 3 批（`1000 + 1000 + 500`）送出。
- **`S3BlobPresignOperatorImplTest`**（Mock `S3Presigner`）：驗證下載預簽名注入 `Content-Disposition`、上傳預簽名攜帶 `Content-Type` 與過期上限超過 `7d` 拋 `BlobValidationException`。
- **`S3BlobSdkAutoConfigurationTest`**（`ApplicationContextRunner`）：驗證預設全量裝配、`enabled=false` 不裝配、`public-endpoint` 獨立生效與自訂 Bean 覆蓋。

### 2. 下游 `demo-service` 實機整合規劃（後續階段）
- 於 `demo-service` 依 `AGENTS.md` 六角形 CQRS 規範新增 `com.infra.s3blob` 獨立測試切片與 `application-s3blob.yml`。
- 搭配本機 Docker Compose（MinIO 或 RustFS）實機驗證：檔案上傳、串流下載、預簽名直傳、大檔分片上傳、伺服器端複製、批次刪除與 404/400 錯誤映射。
