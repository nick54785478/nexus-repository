package com.blcpgt.sdk.s3blob.application.port;

import com.blcpgt.sdk.s3blob.application.contract.BlobObjectMetadata;
import com.blcpgt.sdk.s3blob.application.contract.BlobObjectStream;
import com.blcpgt.sdk.s3blob.application.contract.BlobObjectSummary;
import com.blcpgt.sdk.s3blob.application.contract.UploadBlobCommand;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 物件儲存核心操作埠 (SDK Outbound Port — 100% 純 Java，零供應商 SDK 耦合)
 * <p>
 * <b>【架構定位】</b><br>
 * 面向 S3 標準協議封裝通用物件存取能力（上傳、分片大檔、串流下載、中繼查詢、批次刪除、伺服器端複製與前綴列舉），
 * 下游微服務僅需依賴本介面，即可透過配置無痛切換 AWS S3、MinIO、RustFS、Ceph RGW、Cloudflare R2 或阿里雲 OSS（S3 模式）。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public interface BlobStorageOperator {

    /**
     * 上傳物件至儲存桶（當內容大於分片閾值或串流長度未知時自動切換 Multipart Upload）
     *
     * @param command 上傳命令載體
     * @return 上傳完成後之物件中繼資料
     */
    BlobObjectMetadata upload(UploadBlobCommand command);

    /**
     * 串流下載指定物件（呼叫端請務必搭配 {@code try-with-resources} 關閉串流）
     *
     * @param bucket    儲存桶名稱（可空，採預設 Bucket）
     * @param objectKey 邏輯物件鍵名
     * @return 實作 {@link AutoCloseable} 之串流下載包裝
     */
    BlobObjectStream download(String bucket, String objectKey);

    /**
     * 使用預設儲存桶串流下載物件
     *
     * @param objectKey 邏輯物件鍵名
     * @return 實作 {@link AutoCloseable} 之串流下載包裝
     */
    default BlobObjectStream download(String objectKey) {
        return download(null, objectKey);
    }

    /**
     * 下載小檔為位元組陣列（受 {@code blcpgt.s3blob.max-in-memory-bytes} 上限保護防 OOM）
     *
     * @param bucket    儲存桶名稱（可空，採預設 Bucket）
     * @param objectKey 邏輯物件鍵名
     * @return 完整位元組陣列
     */
    byte[] downloadAsBytes(String bucket, String objectKey);

    /**
     * 使用預設儲存桶下載小檔為位元組陣列
     *
     * @param objectKey 邏輯物件鍵名
     * @return 完整位元組陣列
     */
    default byte[] downloadAsBytes(String objectKey) {
        return downloadAsBytes(null, objectKey);
    }

    /**
     * 查詢物件中繼資料（HEAD Object，物件不存在時回傳 {@link Optional#empty()}）
     *
     * @param bucket    儲存桶名稱（可空，採預設 Bucket）
     * @param objectKey 邏輯物件鍵名
     * @return 物件中繼資料
     */
    Optional<BlobObjectMetadata> stat(String bucket, String objectKey);

    /**
     * 使用預設儲存桶查詢物件中繼資料
     *
     * @param objectKey 邏輯物件鍵名
     * @return 物件中繼資料
     */
    default Optional<BlobObjectMetadata> stat(String objectKey) {
        return stat(null, objectKey);
    }

    /**
     * 檢查目標物件是否存在
     *
     * @param bucket    儲存桶名稱（可空，採預設 Bucket）
     * @param objectKey 邏輯物件鍵名
     * @return 是否存在
     */
    boolean exists(String bucket, String objectKey);

    /**
     * 使用預設儲存桶檢查目標物件是否存在
     *
     * @param objectKey 邏輯物件鍵名
     * @return 是否存在
     */
    default boolean exists(String objectKey) {
        return exists(null, objectKey);
    }

    /**
     * 刪除單一物件（冪等操作，目標不存在時亦不拋錯）
     *
     * @param bucket    儲存桶名稱（可空，採預設 Bucket）
     * @param objectKey 邏輯物件鍵名
     */
    void delete(String bucket, String objectKey);

    /**
     * 使用預設儲存桶刪除單一物件
     *
     * @param objectKey 邏輯物件鍵名
     */
    default void delete(String objectKey) {
        delete(null, objectKey);
    }

    /**
     * 批次刪除多個物件（自動依 S3 單次上限每 1000 筆切片送出）
     *
     * @param bucket     儲存桶名稱（可空，採預設 Bucket）
     * @param objectKeys 欲刪除之邏輯物件鍵集合
     * @return 成功刪除總筆數
     */
    long deleteBatch(String bucket, Collection<String> objectKeys);

    /**
     * 使用預設儲存桶批次刪除多個物件
     *
     * @param objectKeys 欲刪除之邏輯物件鍵集合
     * @return 成功刪除總筆數
     */
    default long deleteBatch(Collection<String> objectKeys) {
        return deleteBatch(null, objectKeys);
    }

    /**
     * 執行伺服器端物件複製（資料於儲存引擎內部複製，不經過應用程式記憶體）
     *
     * @param sourceBucket 來源儲存桶（可空，採預設 Bucket）
     * @param sourceKey    來源邏輯物件鍵
     * @param targetBucket 目標儲存桶（可空，採預設 Bucket）
     * @param targetKey    目標邏輯物件鍵
     * @return 複製後目標物件中繼資料
     */
    BlobObjectMetadata copy(String sourceBucket, String sourceKey, String targetBucket, String targetKey);

    /**
     * 依前綴列舉物件摘要（ListObjectsV2）
     *
     * @param bucket  儲存桶名稱（可空，採預設 Bucket）
     * @param prefix  邏輯前綴（可空，列舉全命名空間）
     * @param maxKeys 單次最多回傳筆數（需大於 0）
     * @return 物件摘要清單
     */
    List<BlobObjectSummary> listObjects(String bucket, String prefix, int maxKeys);

    /**
     * 使用預設儲存桶依前綴列舉物件摘要
     *
     * @param prefix  邏輯前綴（可空）
     * @param maxKeys 單次最多回傳筆數
     * @return 物件摘要清單
     */
    default List<BlobObjectSummary> listObjects(String prefix, int maxKeys) {
        return listObjects(null, prefix, maxKeys);
    }
}
