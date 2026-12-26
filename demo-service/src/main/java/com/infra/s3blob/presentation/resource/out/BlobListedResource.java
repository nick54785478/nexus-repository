package com.infra.s3blob.presentation.resource.out;

import java.time.Instant;

/**
 * 物件列舉摘要回應載體 (純資料載體 — 遵循 AGENTS.md 3-2: N + Ved + Resource)
 *
 * @param bucket       所屬儲存桶
 * @param objectKey    完整物件鍵名
 * @param size         位元組大小
 * @param eTag         雜湊標籤
 * @param lastModified 最後異動時間
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record BlobListedResource(
        String bucket,
        String objectKey,
        long size,
        String eTag,
        Instant lastModified
) {
}
