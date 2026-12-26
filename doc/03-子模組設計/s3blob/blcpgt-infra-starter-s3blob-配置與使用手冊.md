# `blcpgt-infra-starter-s3blob` 配置與使用手冊 (Quick Start & User Guide)

> **適用對象**：引入 `blcpgt-infra-starter-s3blob` 的下游業務微服務開發者  
> **環境需求**：Java 21 ｜ Spring Boot 4.2.0 ｜ 任一 S3 相容物件儲存中間件（AWS S3 / MinIO / RustFS / Ceph RGW / Cloudflare R2 / 阿里雲 OSS S3 模式 / LocalStack）  
> **延伸閱讀**：若需了解架構邊界紅線（零跨 Starter 耦合）、AWS SDK v2 相容性避坑設計、分片上傳與內外網預簽名時序圖，請參閱 [blcpgt-infra-starter-s3blob-架構與規格設計手冊.md](./blcpgt-infra-starter-s3blob-架構與規格設計手冊.md)。

---

## Step 1：引入 Maven 依賴 (`pom.xml`)

透過 `blcpgt-infra-bom` 統一鎖定版本後，只需引入 `blcpgt-infra-starter-s3blob`（自動帶入 AWS SDK v2 `s3` + `apache5-client` 與純 Java `blcpgt-infra-core`，零 Web／JPA／MQ／Redis 依賴）：

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>com.blcpgt.sdk</groupId>
            <artifactId>blcpgt-infra-bom</artifactId>
            <version>1.0.0-SNAPSHOT</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<dependencies>
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-s3blob</artifactId>
    </dependency>
</dependencies>
```

---

## Step 2：配置 `application.yml`（換任何 S3 中間件只改設定）

### 2.1 本機開發（Docker MinIO / RustFS 預設範本）

```yaml
spring:
  application:
    name: order-service

blcpgt:
  s3blob:
    enabled: true
    default-bucket: demo-bucket
    key-prefix: ${spring.application.name:app}  # 自動以 order-service/ 隔離多服務物件
    auto-create-bucket: true                    # 開發環境自動建桶；正式環境建議設 false
    endpoint: http://localhost:9000             # 內部連線位址（Docker 內網可填 http://minio:9000）
    public-endpoint: http://localhost:9000      # 預簽名 URL 對外位址（瀏覽器實際存取位址）
    region: us-east-1
    access-key: ${S3_ACCESS_KEY:minioadmin}
    secret-key: ${S3_SECRET_KEY:minioadmin}
    path-style-access: true                     # MinIO / RustFS / Ceph / LocalStack 必開 true
    chunked-encoding-enabled: false
    checksum-when-required: true                # 確保跨第三方 S3 相容中間件零 400/501 錯誤
    multipart-threshold: 10MB                   # 超過 10MB 自動走分片上傳
    multipart-part-size: 5MB                    # 單片大小（S3 協議最小下限 5MB）
    max-in-memory-bytes: 10MB                   # downloadAsBytes() 防 OOM 上限
    presign:
      enabled: true
      default-expiry: 15m
      max-expiry: 7d
    connect-timeout: 5s
    read-timeout: 30s
    max-connections: 50
```

> **本機快速起一座 S3 相容服務（MinIO Docker Compose 參考）**：
> ```yaml
> services:
>   minio:
>     image: minio/minio:latest
>     container_name: local-minio
>     command: server /data --console-address ":9001"
>     environment:
>       MINIO_ROOT_USER: minioadmin
>       MINIO_ROOT_PASSWORD: minioadmin
>     ports:
>       - "9000:9000"   # S3 API 端點
>       - "9001:9001"   # Web 管理後台
> ```

### 2.2 切換至公有雲或其他 S3 中間件（零改碼範例）

- **切換為官方 AWS S3（支援 EKS IRSA / IAM Role 免填金鑰）**：
  ```yaml
  blcpgt:
    s3blob:
      default-bucket: prod-order-files
      auto-create-bucket: false
      endpoint: ""                # 留空直連 AWS 官方端點
      region: ap-northeast-1
      access-key: ""              # 留空自動退回 AWS DefaultCredentialsProvider (IAM Role)
      secret-key: ""
      path-style-access: false
  ```
- **切換為 Cloudflare R2**：
  ```yaml
  blcpgt:
    s3blob:
      default-bucket: r2-assets
      endpoint: https://<account-id>.r2.cloudflarestorage.com
      region: auto
      access-key: ${R2_ACCESS_KEY}
      secret-key: ${R2_SECRET_KEY}
      path-style-access: false
      checksum-when-required: true   # Cloudflare R2 必開
  ```
- **切換為阿里雲 OSS（S3 相容協議）**：
  ```yaml
  blcpgt:
    s3blob:
      default-bucket: oss-bucket
      endpoint: https://oss-ap-northeast-1.aliyuncs.com
      region: oss-ap-northeast-1
      access-key: ${OSS_ACCESS_KEY}
      secret-key: ${OSS_SECRET_KEY}
      path-style-access: false
      checksum-when-required: true
  ```

---

## Step 3：核心物件存取 (`BlobStorageOperator`)

### 3.1 小檔上傳與自動安全命名（搭配 `BlobKeyNamingStrategy`）

```java
import com.blcpgt.sdk.s3blob.application.contract.BlobObjectMetadata;
import com.blcpgt.sdk.s3blob.application.contract.UploadBlobCommand;
import com.blcpgt.sdk.s3blob.application.port.BlobKeyNamingStrategy;
import com.blcpgt.sdk.s3blob.application.port.BlobStorageOperator;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Map;

@Service
public class InvoiceFileService {

    private final BlobStorageOperator blobStorageOperator;
    private final BlobKeyNamingStrategy keyNamingStrategy;

    public InvoiceFileService(
            BlobStorageOperator blobStorageOperator,
            BlobKeyNamingStrategy keyNamingStrategy) {
        this.blobStorageOperator = blobStorageOperator;
        this.keyNamingStrategy = keyNamingStrategy;
    }

    public BlobObjectMetadata uploadReceipt(String originalFilename, byte[] pdfBytes, String orderNo) {
        // 產出安全鍵名：invoices/2026/12/27/9f8e7d6c5b4a...pdf
        String logicalKey = keyNamingStrategy.generateKey("invoices", originalFilename);

        UploadBlobCommand command = UploadBlobCommand.ofBytes(
                null,                     // null -> 自動採用 blcpgt.s3blob.default-bucket
                logicalKey,
                pdfBytes,
                "application/pdf",
                Map.of("order-no", orderNo)
        );
        return blobStorageOperator.upload(command);
    }
}
```

### 3.2 整合 Spring MVC `MultipartFile`（大檔自動切換 Multipart Upload）

SDK 嚴守零 Web 耦合紅線，Controller／Application 層只需將 `MultipartFile` 轉為純 Java `UploadBlobCommand` 即可；當檔案超過 `multipart-threshold`（預設 `10MB`）或串流長度傳 `-1` 時，SDK 會**自動走 S3 分片上傳**，且中途失敗自動呼叫 `abortMultipartUpload` 清理殘片：

```java
public BlobObjectMetadata uploadMultipartFile(MultipartFile file) throws IOException {
    String logicalKey = keyNamingStrategy.generateKey("attachments", file.getOriginalFilename());
    try (InputStream in = file.getInputStream()) {
        UploadBlobCommand command = UploadBlobCommand.ofStream(
                logicalKey,
                in,
                file.getSize(),          // 若長度未知可傳 -1L，將自動走 Multipart Upload
                file.getContentType()
        );
        return blobStorageOperator.upload(command);
    }
}
```

### 3.3 串流下載（`try-with-resources` 防連線洩漏）與小檔位元組下載

```java
// 1. 推薦：任意大小檔案串流下載（務必使用 try-with-resources 關閉連線）
public void streamTo(String objectKey, OutputStream target) throws IOException {
    try (BlobObjectStream objectStream = blobStorageOperator.download(objectKey)) {
        BlobObjectMetadata meta = objectStream.getMetadata();
        // 可從 meta.contentType() / meta.size() / meta.eTag() 取得中繼資訊
        objectStream.getInputStream().transferTo(target);
    }
}

// 2. 便利方法：確認為小檔（<= max-in-memory-bytes）時直接取 byte[]
public byte[] readSmallFile(String objectKey) {
    return blobStorageOperator.downloadAsBytes(objectKey);
}
```

### 3.4 查詢中繼、複製、列舉與批次刪除

```java
// 查詢中繼資料與存在判斷
Optional<BlobObjectMetadata> meta = blobStorageOperator.stat("invoices/2026/12/27/abc.pdf");
boolean exists = blobStorageOperator.exists("invoices/2026/12/27/abc.pdf");

// 伺服器端複製（不經過 JVM 記憶體）
BlobObjectMetadata backup = blobStorageOperator.copy(
        null, "invoices/2026/12/27/abc.pdf",
        "archive-bucket", "backup/abc.pdf"
);

// 依前綴列舉物件（最多 50 筆）
List<BlobObjectSummary> items = blobStorageOperator.listObjects("invoices/2026/12", 50);

// 單筆刪除（冪等）與批次刪除（超過 1,000 筆自動切片送出）
blobStorageOperator.delete("invoices/2026/12/27/abc.pdf");
long deletedCount = blobStorageOperator.deleteBatch(List.of("tmp/a.txt", "tmp/b.txt"));
```

---

## Step 4：預簽名直傳與限時下載 (`BlobPresignOperator`)

### 4.1 簽發帶瀏覽器中文另存檔名的下載 URL

```java
PresignedBlobUrl downloadUrl = blobPresignOperator.presignDownload(
        null,
        "invoices/2026/12/27/abc.pdf",
        Duration.ofMinutes(10),
        "2026年度對帳單.pdf"   // 自動編碼為 RFC 5987 Content-Disposition: attachment
);
// 回傳前端 downloadUrl.url()，瀏覽器開啟即以「2026年度對帳單.pdf」下載
```

### 4.2 簽發前端／App 直傳 `PUT` URL（大檔免經 Java 後端轉發）

```java
// 後端：先鑑權並產生安全鍵名，再簽發 15 分鐘直傳 URL
String objectKey = keyNamingStrategy.generateKey("videos", "demo.mp4");
PresignedBlobUrl uploadTicket = blobPresignOperator.presignUpload(
        null,
        objectKey,
        "video/mp4",
        Duration.ofMinutes(15)
);
```

前端取得 `uploadTicket` 後，**必須將 `requiredHeaders` 原樣帶入 `PUT` 請求**（否則 SigV4 簽章不符）：

```javascript
await fetch(uploadTicket.url, {
  method: uploadTicket.httpMethod, // "PUT"
  headers: uploadTicket.requiredHeaders, // { "Content-Type": "video/mp4" }
  body: selectedFile
});
// 上傳完成後通知後端 -> 後端呼叫 blobStorageOperator.stat(objectKey) 核驗後落庫
```

> **Docker / K8s 內外網分離提醒**：請務必將 `blcpgt.s3blob.endpoint` 設為內網位址（如 `http://minio:9000`），將 `blcpgt.s3blob.public-endpoint` 設為外網／本機瀏覽器可達位址（如 `https://files.example.com` 或 `http://localhost:9000`），SDK 會以獨立 `S3Presigner` 正確簽出外網 `Host`。

---

## Step 5：自訂命名策略 SPI（選用：例如整合雪花 ID）

所有預設 Bean 皆標註 `@ConditionalOnMissingBean`，若下游服務同時引入 `blcpgt-infra-starter-id`，可在自身服務的 `config/` 註冊自訂 `BlobKeyNamingStrategy` 覆蓋預設 UUID 策略：

```java
@Configuration
public class CustomBlobNamingConfig {

    @Bean
    public BlobKeyNamingStrategy snowflakeBlobKeyNamingStrategy(IdGenerator idGenerator) {
        return (directory, originalFilename) -> {
            String ext = (originalFilename != null && originalFilename.contains("."))
                    ? originalFilename.substring(originalFilename.lastIndexOf('.')).toLowerCase()
                    : "";
            return directory + "/" + idGenerator.nextId() + ext;
        };
    }
}
```

---

## Step 6：異常處理與 HTTP 狀態碼對應

本模組全部異常皆繼承純 Java `blcpgt-infra-core` 的 `BaseException`。若微服務同時引入 `blcpgt-infra-starter-web`，`GlobalExceptionHandler` 會自動完成標準 `ApiResponse` 與 HTTP 狀態碼映射：

| 例外類別 | HTTP 狀態碼 | 常見情境 |
| :--- | :---: | :--- |
| `BlobValidationException` | `400 Bad Request` | `objectKey` 為空、偵測到 `../` 路徑穿越、`downloadAsBytes` 超過上限、預簽名期限超過 7 天 |
| `BlobNotFoundException` | `404 Not Found` | 下載或複製不存在的物件鍵 |
| `BlobBucketNotFoundException` | `404 Not Found` | 指定 Bucket 不存在且 `auto-create-bucket=false` |
| `BlobStorageException` | `503 Service Unavailable` | S3 網路逾時、憑證錯誤、分片上傳失敗或底層 I/O 中斷 |

---

## Step 7：常見排障 FAQ

1. **連線本機 MinIO / RustFS 出現 `UnknownHostException: demo-bucket.localhost`？**
   - 請確認 `blcpgt.s3blob.path-style-access: true`（Virtual-Hosted Style 會把 Bucket 名稱拼到 Host 前方）。
2. **切換至 Cloudflare R2、舊版 MinIO、RustFS 或阿里雲 OSS 上傳時回 `400` / `501 NotImplemented`？**
   - 請保持 `blcpgt.s3blob.checksum-when-required: true` 與 `chunked-encoding-enabled: false`（關閉 AWS SDK 2.30+ 預設的 CRC32 串流尾標）。
3. **預簽名 URL 在瀏覽器打開回 `403 SignatureDoesNotMatch`？**
   - 常見原因有二：(1) 內外網位址不同卻事後替換了 URL Host，請改設 `blcpgt.s3blob.public-endpoint`；(2) 前端 `PUT` 直傳時忘記帶上 `PresignedBlobUrl.requiredHeaders()` 中的 `Content-Type`。
4. **需要讀取外部既有檔案，不想被自動加上 `{spring.application.name}/` 前綴怎麼辦？**
   - 在 `application.yml` 顯式設定 `blcpgt.s3blob.key-prefix: ""`（或 `use-application-name-as-prefix: false`）即可完全關閉自動前綴。
5. **`downloadAsBytes()` 報錯提示超過記憶體上限？**
   - 此為內建防 OOM 護欄（預設 `10MB`）；大檔請改用 `try (BlobObjectStream s = blobStorageOperator.download(key))` 串流輸出，避免將數百 MB 檔案一次載入 JVM Heap。
