package com.infra.s3blob.application.port.out;

import com.infra.s3blob.application.contract.BlobGottenResult;
import com.infra.s3blob.application.contract.BlobSearchedResult;
import com.infra.s3blob.application.contract.BlobStreamGottenResult;
import com.infra.s3blob.application.contract.PresignedUrlGottenResult;
import com.infra.s3blob.application.contract.S3BlobSdkStatusGottenResult;

import java.io.InputStream;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * S3Blob Sample 出站基礎設施閘道埠 (Outbound Port — 遵循 AGENTS.md 3-8: ...Port)
 * <p>
 * 隔離業務應用層與底層 {@code blcpgt-infra-starter-s3blob} 實作細節，嚴禁任何技術類物件進出介面。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface S3BlobSampleGatewayPort {

    /**
     * 產生安全唯一邏輯物件鍵
     *
     * @param directory        業務目錄
     * @param originalFilename 原始檔名
     * @return 安全邏輯鍵名
     */
    String generateSafeKey(String directory, String originalFilename);

    /**
     * 上傳位元組陣列至預設儲存桶
     *
     * @param objectKey    邏輯鍵名
     * @param content      內容位元組
     * @param contentType  MIME 類型
     * @param userMetadata 自訂中繼資料
     * @return 上傳完成之中繼結果
     */
    BlobGottenResult uploadBytes(String objectKey, byte[] content, String contentType, Map<String, String> userMetadata);

    /**
     * 上傳串流資料至預設儲存桶（大檔或未知長度自動分片）
     *
     * @param objectKey     邏輯鍵名
     * @param inputStream   輸入串流
     * @param contentLength 位元組長度（未知傳 {@code -1}）
     * @param contentType   MIME 類型
     * @param userMetadata  自訂中繼資料
     * @return 上傳完成之中繼結果
     */
    BlobGottenResult uploadStream(
            String objectKey,
            InputStream inputStream,
            long contentLength,
            String contentType,
            Map<String, String> userMetadata);

    /**
     * 串流下載指定物件
     *
     * @param objectKey 物件鍵名
     * @return 串流下載結果
     */
    BlobStreamGottenResult download(String objectKey);

    /**
     * 查詢物件中繼資料
     *
     * @param objectKey 物件鍵名
     * @return 物件中繼結果（不存在時為空）
     */
    Optional<BlobGottenResult> stat(String objectKey);

    /**
     * 依前綴列舉物件清單
     *
     * @param prefix  前綴（可空）
     * @param maxKeys 筆數上限
     * @return 物件摘要清單
     */
    List<BlobSearchedResult> list(String prefix, int maxKeys);

    /**
     * 伺服器端複製物件
     *
     * @param sourceKey 來源物件鍵
     * @param targetKey 目標物件鍵
     * @return 目標物件中繼結果
     */
    BlobGottenResult copy(String sourceKey, String targetKey);

    /**
     * 刪除單一物件
     *
     * @param objectKey 物件鍵名
     */
    void delete(String objectKey);

    /**
     * 批次刪除物件
     *
     * @param objectKeys 物件鍵集合
     * @return 成功刪除筆數
     */
    long deleteBatch(Collection<String> objectKeys);

    /**
     * 簽發預簽名下載網址
     *
     * @param objectKey        物件鍵名
     * @param expiry           有效期限（可空）
     * @param downloadFilename 瀏覽器另存檔名（可空）
     * @return 預簽名下載結果
     */
    PresignedUrlGottenResult presignDownload(String objectKey, Duration expiry, String downloadFilename);

    /**
     * 簽發預簽名直傳網址
     *
     * @param objectKey   物件鍵名
     * @param contentType 限制 MIME 類型（可空）
     * @param expiry      有效期限（可空）
     * @return 預簽名直傳結果
     */
    PresignedUrlGottenResult presignUpload(String objectKey, String contentType, Duration expiry);

    /**
     * 取得當前 S3Blob SDK 裝配與配置狀態
     *
     * @return SDK 狀態 DTO
     */
    S3BlobSdkStatusGottenResult getSdkStatus();
}
