package com.infra.redis.application.contract;

/**
 * 查詢限流測試紀錄清單參數 (Query — 遵循 AGENTS.md 3-5: V + N + Query)
 *
 * @param resourceKey 可選之限流資源鍵名篩選條件（可帶或不帶 {@code sample:ratelimit:} 前綴）
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record ListRateLimitRecordsQuery(String resourceKey) {
}
