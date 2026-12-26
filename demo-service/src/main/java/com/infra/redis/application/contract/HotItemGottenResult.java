package com.infra.redis.application.contract;

/**
 * 熱點商品單飛防擊穿查詢結果資料載體 (Application DTO — 遵循 AGENTS.md 3-6: N + Gotten + Result)
 *
 * @param itemId       熱點商品編號
 * @param itemName     商品名稱
 * @param loadedFromDb 本次是否實際回源載入（false 表示直接命中 Redis 純 JSON 快取）
 * @param loadedAt     資料載入時間戳（Epoch 毫秒）
 * @param message      查詢結果說明
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record HotItemGottenResult(
        String itemId,
        String itemName,
        boolean loadedFromDb,
        long loadedAt,
        String message
) {
}
