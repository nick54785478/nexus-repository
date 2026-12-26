package com.infra.s3blob.presentation.resource.out;

/**
 * 批次刪除結果回應載體 (純資料載體 — 遵循 AGENTS.md 3-2: N + Ved + Resource)
 *
 * @param requestedCount 請求刪除總筆數
 * @param deletedCount   實際刪除成功筆數
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record BlobBatchDeletedResource(
        int requestedCount,
        long deletedCount
) {
}
