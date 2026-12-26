package com.infra.redis.application.contract;

/**
 * 查詢熱點商品查詢參數 (Query — 遵循 AGENTS.md 3-5: V + N + Query)
 *
 * @param itemId 熱點商品編號
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record GetHotItemQuery(String itemId) {
}
