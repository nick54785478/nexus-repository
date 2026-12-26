package com.infra.redis.application.contract;

/**
 * 查詢搶購成功訂單清單參數 (Query — 遵循 AGENTS.md 3-5: V + N + Query)
 *
 * @param skuId 可選之商品編號（留空查詢全表最新 100 筆）
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record ListFlashSaleOrdersQuery(String skuId) {
}
