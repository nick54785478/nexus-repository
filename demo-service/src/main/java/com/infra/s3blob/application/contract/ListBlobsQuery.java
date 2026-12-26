package com.infra.s3blob.application.contract;

/**
 * 依前綴列舉物件清單請求 (Query — 遵循 AGENTS.md 3-5: V + N + Query)
 *
 * @param prefix  查詢前綴（可空）
 * @param maxKeys 單次最多回傳筆數（預設 50）
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record ListBlobsQuery(String prefix, int maxKeys) {
}
