package com.blcpgt.sdk.s3blob.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.time.Duration;

/**
 * S3 協議物件儲存 SDK 外部化配置屬性 ({@code blcpgt.s3blob.*})
 * <p>
 * <b>【跨中間件零改碼設計】</b><br>
 * 所有 S3 相容中間件（AWS S3 / MinIO / RustFS / Ceph RGW / Cloudflare R2 / Backblaze B2 / 阿里雲 OSS）
 * 皆可透過本屬性集中調整端點、區域、Path-Style 與 Checksum 相容模式，無需異動任何業務程式碼。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "blcpgt.s3blob")
public class S3BlobSdkProperties {

    /**
     * S3 協議 Multipart Upload 規範單片最小大小（5 MB）
     */
    public static final long MIN_MULTIPART_PART_BYTES = 5L * 1024L * 1024L;

    /**
     * 是否啟用 S3 Blob SDK 自動裝配（預設 {@code true}）
     */
    private boolean enabled = true;

    /**
     * 預設儲存桶名稱（當呼叫端未顯式傳入 {@code bucket} 時採用）
     */
    private String defaultBucket;

    /**
     * 多微服務共用 Bucket 時之邏輯前綴隔離（留空自動採用 {@code spring.application.name}；
     * 若欲完全停用前綴以讀取既有外部路徑，請設 {@code use-application-name-as-prefix=false}）
     */
    private String keyPrefix;

    /**
     * 當 {@code keyPrefix} 未設定時是否自動採用 {@code spring.application.name} 作為前綴（預設 {@code true}）
     */
    private boolean useApplicationNameAsPrefix = true;

    /**
     * 上傳時若目標 Bucket 不存在是否自動建立（開發環境可設 {@code true}；正式環境強烈建議 {@code false}）
     */
    private boolean autoCreateBucket = false;

    /**
     * S3 服務端點位址（例如 {@code http://localhost:9000}；留空則直連 AWS 官方 S3）
     */
    private String endpoint;

    /**
     * 預簽名 URL 對外公開端點位址（供 Docker / K8s 內外網分離情境使用；留空自動沿用 {@code endpoint}）
     */
    private String publicEndpoint;

    /**
     * 區域識別碼（AWS 依實際區域；MinIO / RustFS / Ceph 填 {@code us-east-1}；Cloudflare R2 填 {@code auto}）
     */
    private String region = "us-east-1";

    /**
     * 靜態存取金鑰（與 {@code secretKey} 皆留空時自動退回 AWS {@code DefaultCredentialsProvider} / IAM Role）
     */
    private String accessKey;

    /**
     * 靜態私密金鑰
     */
    private String secretKey;

    /**
     * 是否啟用 Path-Style 路徑存取（MinIO / RustFS / Ceph / LocalStack 設 {@code true}；AWS S3 / R2 / OSS 設 {@code false}）
     */
    private boolean pathStyleAccess = true;

    /**
     * 是否啟用 Chunked Encoding（預設 {@code false} 以提升第三方 S3 相容中間件穩定度）
     */
    private boolean chunkedEncodingEnabled = false;

    /**
     * 是否將請求與回應 Checksum 校驗設為 {@code WHEN_REQUIRED}（預設 {@code true}，
     * 解決 AWS SDK v2.30+ 預設 CRC32 導致 R2 / 舊版 MinIO / RustFS / OSS 回傳 400/501 之問題）
     */
    private boolean checksumWhenRequired = true;

    /**
     * 自動切換 S3 Multipart Upload 之檔案大小閾值（預設 {@code 10MB}）
     */
    private DataSize multipartThreshold = DataSize.ofMegabytes(10);

    /**
     * Multipart Upload 單片緩衝大小（預設 {@code 5MB}，不得小於 S3 協議規範 5MB）
     */
    private DataSize multipartPartSize = DataSize.ofMegabytes(5);

    /**
     * {@code downloadAsBytes} 單次讀取進 JVM 記憶體上限（預設 {@code 10MB}，防止大檔導致 OOM）
     */
    private DataSize maxInMemoryBytes = DataSize.ofMegabytes(10);

    /**
     * HTTP 連線建立逾時時間（預設 5 秒）
     */
    private Duration connectTimeout = Duration.ofSeconds(5);

    /**
     * HTTP 讀寫逾時時間（預設 30 秒）
     */
    private Duration readTimeout = Duration.ofSeconds(30);

    /**
     * HTTP 連線池最大連線數（預設 50）
     */
    private int maxConnections = 50;

    /**
     * 預簽名 URL 子功能配置
     */
    private PresignProperties presign = new PresignProperties();

    /**
     * 預簽名網址相關外部化配置
     */
    @Getter
    @Setter
    public static class PresignProperties {

        /**
         * 是否啟用預簽名網址簽發能力（預設 {@code true}）
         */
        private boolean enabled = true;

        /**
         * 預簽名預設有效期限（預設 15 分鐘）
         */
        private Duration defaultExpiry = Duration.ofMinutes(15);

        /**
         * 預簽名允許最長有效期限（預設 7 天，符合 AWS SigV4 協議上限）
         */
        private Duration maxExpiry = Duration.ofDays(7);
    }
}
