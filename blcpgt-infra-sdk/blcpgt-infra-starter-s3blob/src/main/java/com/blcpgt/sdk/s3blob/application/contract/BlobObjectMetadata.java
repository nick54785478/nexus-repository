package com.blcpgt.sdk.s3blob.application.contract;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 物件中繼資料契約 (Blob Object Metadata — 純 Java 不可變 Record)
 *
 * @param bucket       所屬儲存桶名稱
 * @param objectKey    含前綴正規化後之實際物件鍵名
 * @param size         物件大小（位元組；若底層未回報則為 {@code -1}）
 * @param contentType  MIME 類型
 * @param eTag         物件內容雜湊標籤（已去除外層雙引號）
 * @param lastModified 最後異動時間（UTC）
 * @param userMetadata 使用者自訂中繼資料（不可變映射）
 * @author blcpgt
 * @since 1.0.0
 */
public record BlobObjectMetadata(
        String bucket,
        String objectKey,
        long size,
        String contentType,
        String eTag,
        Instant lastModified,
        Map<String, String> userMetadata
) {

    /**
     * 緊湊建構子：確保中繼資料為不可變映射
     */
    public BlobObjectMetadata {
        userMetadata = (userMetadata == null || userMetadata.isEmpty())
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(userMetadata));
    }
}
