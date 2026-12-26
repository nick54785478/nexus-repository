package com.infra.redis.presentation.resource.out;

/**
 * 熱點商品查詢回應載體 (Response Resource — 遵循 AGENTS.md 3-2: N + Ved + Resource，純資料載體)
 *
 * @param itemId       熱點商品編號
 * @param itemName     商品名稱
 * @param loadedFromDb 是否回源載入（false 代表直接命中純 JSON 快取）
 * @param loadedAt     資料載入時間戳（Epoch 毫秒）
 * @param message      查詢說明
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record HotItemRetrievedResource(
        String itemId,
        String itemName,
        boolean loadedFromDb,
        long loadedAt,
        String message
) {
}
