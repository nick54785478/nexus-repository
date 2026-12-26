package com.blcpgt.sdk.s3blob.application.port;

import com.blcpgt.sdk.s3blob.application.contract.PresignedBlobUrl;

import java.time.Duration;

/**
 * 物件預簽名網址簽發埠 (SDK Outbound Port — ISP 介面隔離，100% 純 Java)
 * <p>
 * <b>【架構定位】</b><br>
 * 獨立封裝前端／行動端直傳 ({@code PUT}) 與限時下載 ({@code GET}) 預簽名網址簽發能力，
 * 支援獨立 {@code public-endpoint} 以正確處理 Docker／Kubernetes 內外網分離之 SigV4 {@code Host} 簽章。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public interface BlobPresignOperator {

    /**
     * 簽發短期有效之物件下載預簽名網址
     *
     * @param bucket           儲存桶名稱（可空，採預設 Bucket）
     * @param objectKey        邏輯物件鍵名
     * @param expiry           有效期限（可空，採 {@code blcpgt.s3blob.presign.default-expiry}）
     * @param downloadFilename 瀏覽器另存檔名（非空時自動注入 {@code Content-Disposition: attachment}）
     * @return 預簽名下載網址契約
     */
    PresignedBlobUrl presignDownload(String bucket, String objectKey, Duration expiry, String downloadFilename);

    /**
     * 使用預設儲存桶與預設有效期簽發下載預簽名網址
     *
     * @param objectKey 邏輯物件鍵名
     * @return 預簽名下載網址契約
     */
    default PresignedBlobUrl presignDownload(String objectKey) {
        return presignDownload(null, objectKey, null, null);
    }

    /**
     * 簽發前端／App 直傳用之 {@code PUT} 預簽名網址
     *
     * @param bucket      儲存桶名稱（可空，採預設 Bucket）
     * @param objectKey   邏輯物件鍵名
     * @param contentType 限制上傳之 MIME 類型（可空；指定時將納入簽章並回傳於 {@code requiredHeaders}）
     * @param expiry      有效期限（可空，採 {@code blcpgt.s3blob.presign.default-expiry}）
     * @return 預簽名直傳網址契約
     */
    PresignedBlobUrl presignUpload(String bucket, String objectKey, String contentType, Duration expiry);

    /**
     * 使用預設儲存桶與預設有效期簽發直傳預簽名網址
     *
     * @param objectKey   邏輯物件鍵名
     * @param contentType 限制上傳之 MIME 類型（可空）
     * @return 預簽名直傳網址契約
     */
    default PresignedBlobUrl presignUpload(String objectKey, String contentType) {
        return presignUpload(null, objectKey, contentType, null);
    }
}
