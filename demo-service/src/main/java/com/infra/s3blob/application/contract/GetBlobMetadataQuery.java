package com.infra.s3blob.application.contract;

/**
 * 查詢物件中繼資料請求 (Query — 遵循 AGENTS.md 3-5: V + N + Query)
 *
 * @param objectKey 目標物件鍵名
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record GetBlobMetadataQuery(String objectKey) {
}
