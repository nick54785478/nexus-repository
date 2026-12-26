package com.blcpgt.sdk.s3blob.application.contract;

import java.time.Instant;

/**
 * 儲存物件列舉摘要契約 (Blob Object Summary — 純 Java 不可變 Record)
 *
 * @param bucket       所屬儲存桶名稱
 * @param objectKey    物件鍵名
 * @param size         物件大小（位元組）
 * @param eTag         物件內容雜湊標籤（已去除外層雙引號）
 * @param lastModified 最後異動時間（UTC）
 * @author blcpgt
 * @since 1.0.0
 */
public record BlobObjectSummary(
        String bucket,
        String objectKey,
        long size,
        String eTag,
        Instant lastModified
) {
}
