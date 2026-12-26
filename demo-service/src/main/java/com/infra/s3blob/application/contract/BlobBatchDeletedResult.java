package com.infra.s3blob.application.contract;

/**
 * 批次刪除物件結果 DTO (純資料載體 — 遵循 AGENTS.md 3-6)
 *
 * @param requestedCount 請求刪除總筆數
 * @param deletedCount   實際刪除成功總筆數
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record BlobBatchDeletedResult(
        int requestedCount,
        long deletedCount
) {
}
