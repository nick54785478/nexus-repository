package com.infra.s3blob.application.contract;

import java.time.Instant;

/**
 * 列舉物件摘要結果 DTO (純資料載體 — 遵循 AGENTS.md 3-6: N + Searched + Result)
 *
 * @param bucket       所屬儲存桶
 * @param objectKey    物件鍵名
 * @param size         位元組大小
 * @param eTag         雜湊標籤
 * @param lastModified 最後異動時間
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record BlobSearchedResult(
        String bucket,
        String objectKey,
        long size,
        String eTag,
        Instant lastModified
) {
}
