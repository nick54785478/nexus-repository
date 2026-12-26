package com.infra.s3blob.application.contract;

/**
 * S3Blob SDK 裝配與配置狀態結果 DTO (純資料載體 — 遵循 AGENTS.md 3-6: N + Gotten + Result)
 *
 * @param enabled              是否啟用 S3Blob SDK
 * @param defaultBucket        預設儲存桶名稱
 * @param keyPrefix            正規化命名空間前綴
 * @param endpoint             內部連線端點
 * @param publicEndpoint       預簽名公開端點
 * @param region               區域代碼
 * @param pathStyleAccess      是否啟用 Path-Style 路徑存取
 * @param checksumWhenRequired 是否啟用跨中間件相容 Checksum 模式
 * @param autoCreateBucket     是否啟用自動建桶
 * @param multipartThreshold   自動分片上傳閾值
 * @param storageAdapter       BlobStorageOperator 實作類別名稱
 * @param presignAdapter       BlobPresignOperator 實作類別名稱
 * @param namingStrategy       BlobKeyNamingStrategy 實作類別名稱
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record S3BlobSdkStatusGottenResult(
        boolean enabled,
        String defaultBucket,
        String keyPrefix,
        String endpoint,
        String publicEndpoint,
        String region,
        boolean pathStyleAccess,
        boolean checksumWhenRequired,
        boolean autoCreateBucket,
        String multipartThreshold,
        String storageAdapter,
        String presignAdapter,
        String namingStrategy
) {
}
