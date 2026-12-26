package com.infra.s3blob.presentation.resource.out;

import java.time.Instant;
import java.util.Map;

/**
 * 物件上傳／複製完成回應載體 (純資料載體 — 遵循 AGENTS.md 3-2: N + Ved + Resource)
 *
 * @param bucket       所屬儲存桶
 * @param objectKey    實際儲存之完整物件鍵名
 * @param size         位元組大小
 * @param contentType  MIME 類型
 * @param eTag         雜湊標籤
 * @param lastModified 最後更新時間
 * @param userMetadata 自訂中繼資料
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record BlobUploadedResource(
        String bucket,
        String objectKey,
        long size,
        String contentType,
        String eTag,
        Instant lastModified,
        Map<String, String> userMetadata
) {
}
