package com.infra.s3blob.application.contract;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 物件中繼資料結果 DTO (純資料載體 — 遵循 AGENTS.md 3-6: N + Gotten + Result)
 *
 * @param bucket       所屬儲存桶
 * @param objectKey    完整物件鍵名
 * @param size         檔案位元組大小
 * @param contentType  MIME 類型
 * @param eTag         雜湊標籤
 * @param lastModified 最後更新時間
 * @param userMetadata 自訂中繼資料
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record BlobGottenResult(
        String bucket,
        String objectKey,
        long size,
        String contentType,
        String eTag,
        Instant lastModified,
        Map<String, String> userMetadata
) {
    public BlobGottenResult {
        userMetadata = (userMetadata == null || userMetadata.isEmpty())
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(userMetadata));
    }
}
