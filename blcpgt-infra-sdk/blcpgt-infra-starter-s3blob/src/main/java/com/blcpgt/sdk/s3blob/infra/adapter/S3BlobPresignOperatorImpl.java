package com.blcpgt.sdk.s3blob.infra.adapter;

import com.blcpgt.sdk.s3blob.application.contract.PresignedBlobUrl;
import com.blcpgt.sdk.s3blob.application.exception.BlobStorageException;
import com.blcpgt.sdk.s3blob.application.exception.BlobValidationException;
import com.blcpgt.sdk.s3blob.application.port.BlobPresignOperator;
import com.blcpgt.sdk.s3blob.config.S3BlobSdkProperties;
import com.blcpgt.sdk.s3blob.infra.support.BlobKeySanitizer;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * {@link BlobPresignOperator} 之標準 S3 預簽名適配器 (SDK Outbound Adapter — AWS SDK v2 {@link S3Presigner})
 * <p>
 * <b>【架構亮點】</b><br>
 * 獨立注入配置了 {@code public-endpoint}（未填時沿用 {@code endpoint}）的 {@link S3Presigner}，
 * 確保在 Docker／Kubernetes 內外網分離環境下，簽發給瀏覽器／App 的 SigV4 網址 {@code Host} 簽章 100% 吻合。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Slf4j
public class S3BlobPresignOperatorImpl implements BlobPresignOperator {

    private final S3Presigner s3Presigner;
    private final BlobKeySanitizer keySanitizer;
    private final S3BlobSdkProperties properties;

    /**
     * 建構 S3 預簽名網址簽發適配器
     *
     * @param s3Presigner  獨立 S3 預簽名器
     * @param keySanitizer 物件鍵淨化與前綴解析器
     * @param properties   S3 Blob SDK 外部化配置屬性
     */
    public S3BlobPresignOperatorImpl(
            S3Presigner s3Presigner,
            BlobKeySanitizer keySanitizer,
            S3BlobSdkProperties properties) {
        this.s3Presigner = Objects.requireNonNull(s3Presigner, "s3Presigner 不得為 null");
        this.keySanitizer = Objects.requireNonNull(keySanitizer, "keySanitizer 不得為 null");
        this.properties = Objects.requireNonNull(properties, "properties 不得為 null");
    }

    /**
     * 簽發短期下載預簽名網址（可選注入 RFC 5987 UTF-8 {@code Content-Disposition} 另存檔名）
     *
     * @param bucket           儲存桶名稱（可空）
     * @param objectKey        邏輯物件鍵名
     * @param expiry           有效期限（可空）
     * @param downloadFilename 瀏覽器另存檔名（可空）
     * @return 預簽名下載網址契約
     */
    @Override
    public PresignedBlobUrl presignDownload(String bucket, String objectKey, Duration expiry, String downloadFilename) {
        String resolvedBucket = resolveBucket(bucket);
        String fullKey = keySanitizer.resolveFullKey(objectKey);
        Duration effectiveExpiry = resolveExpiry(expiry);

        try {
            GetObjectRequest.Builder getBuilder = GetObjectRequest.builder()
                    .bucket(resolvedBucket)
                    .key(fullKey);
            if (downloadFilename != null && !downloadFilename.isBlank()) {
                getBuilder.responseContentDisposition(buildAttachmentDisposition(downloadFilename));
            }

            PresignedGetObjectRequest presigned = s3Presigner.presignGetObject(
                    GetObjectPresignRequest.builder()
                            .signatureDuration(effectiveExpiry)
                            .getObjectRequest(getBuilder.build())
                            .build()
            );

            log.debug("[S3Blob-Presign] 已簽發下載預簽名 URL: Bucket=[{}], Key=[{}], ExpiresAt=[{}]",
                    resolvedBucket, fullKey, presigned.expiration());
            return new PresignedBlobUrl(
                    presigned.url().toExternalForm(),
                    "GET",
                    resolvedBucket,
                    fullKey,
                    presigned.expiration(),
                    Collections.emptyMap()
            );
        } catch (SdkException ex) {
            throw new BlobStorageException(
                    "簽發下載預簽名網址失敗: bucket=[" + resolvedBucket + "], key=[" + fullKey + "]", ex);
        }
    }

    /**
     * 簽發前端／行動端直傳 {@code PUT} 預簽名網址
     *
     * @param bucket      儲存桶名稱（可空）
     * @param objectKey   邏輯物件鍵名
     * @param contentType 限制上傳之 MIME 類型（可空）
     * @param expiry      有效期限（可空）
     * @return 預簽名直傳網址契約（若指定 {@code contentType} 則一併回傳於 {@code requiredHeaders}）
     */
    @Override
    public PresignedBlobUrl presignUpload(String bucket, String objectKey, String contentType, Duration expiry) {
        String resolvedBucket = resolveBucket(bucket);
        String fullKey = keySanitizer.resolveFullKey(objectKey);
        Duration effectiveExpiry = resolveExpiry(expiry);

        try {
            PutObjectRequest.Builder putBuilder = PutObjectRequest.builder()
                    .bucket(resolvedBucket)
                    .key(fullKey);
            Map<String, String> requiredHeaders = new LinkedHashMap<>();
            if (contentType != null && !contentType.isBlank()) {
                String cleanContentType = contentType.trim();
                putBuilder.contentType(cleanContentType);
                requiredHeaders.put("Content-Type", cleanContentType);
            }

            PresignedPutObjectRequest presigned = s3Presigner.presignPutObject(
                    PutObjectPresignRequest.builder()
                            .signatureDuration(effectiveExpiry)
                            .putObjectRequest(putBuilder.build())
                            .build()
            );

            log.debug("[S3Blob-Presign] 已簽發直傳預簽名 URL: Bucket=[{}], Key=[{}], ExpiresAt=[{}]",
                    resolvedBucket, fullKey, presigned.expiration());
            return new PresignedBlobUrl(
                    presigned.url().toExternalForm(),
                    "PUT",
                    resolvedBucket,
                    fullKey,
                    presigned.expiration(),
                    requiredHeaders
            );
        } catch (SdkException ex) {
            throw new BlobStorageException(
                    "簽發上傳預簽名網址失敗: bucket=[" + resolvedBucket + "], key=[" + fullKey + "]", ex);
        }
    }

    /**
     * 解析有效儲存桶名稱
     *
     * @param explicitBucket 呼叫端指定之 Bucket（可空）
     * @return 有效儲存桶名稱
     */
    private String resolveBucket(String explicitBucket) {
        String candidate = (explicitBucket != null && !explicitBucket.isBlank())
                ? explicitBucket.trim()
                : properties.getDefaultBucket();
        if (candidate == null || candidate.isBlank()) {
            throw new BlobValidationException("未指定儲存桶名稱 (bucket) 且未配置預設 blcpgt.s3blob.default-bucket");
        }
        return candidate;
    }

    /**
     * 解析並校驗預簽名有效期限（不可小於等於 0，且不可超過 {@code max-expiry} 上限）
     *
     * @param explicitExpiry 呼叫端指定期限（可空）
     * @return 合法之有效期限
     */
    private Duration resolveExpiry(Duration explicitExpiry) {
        Duration target = explicitExpiry != null
                ? explicitExpiry
                : properties.getPresign().getDefaultExpiry();
        if (target == null || target.isZero() || target.isNegative()) {
            throw new BlobValidationException("預簽名有效期限 (expiry) 必須大於 0");
        }
        Duration maxExpiry = properties.getPresign().getMaxExpiry();
        if (maxExpiry != null && target.compareTo(maxExpiry) > 0) {
            throw new BlobValidationException(
                    "預簽名有效期限 (" + target + ") 不可超過允許上限 (" + maxExpiry + ")");
        }
        return target;
    }

    /**
     * 建構相容中文與特殊字元之 RFC 5987 {@code Content-Disposition: attachment} 標頭值
     *
     * @param rawFilename 原始下載檔名
     * @return 安全編碼後之標頭字串
     */
    private String buildAttachmentDisposition(String rawFilename) {
        String safeName = rawFilename.trim()
                .replace('\r', '_')
                .replace('\n', '_')
                .replace('"', '_');
        String encodedUtf8 = URLEncoder.encode(safeName, StandardCharsets.UTF_8).replace("+", "%20");
        return "attachment; filename=\"" + safeName + "\"; filename*=UTF-8''" + encodedUtf8;
    }
}
