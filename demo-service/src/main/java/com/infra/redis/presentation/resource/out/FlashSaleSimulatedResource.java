package com.infra.redis.presentation.resource.out;

/**
 * 高併發秒殺壓測回應載體 (Response Resource — 遵循 AGENTS.md 3-2: N + Ved + Resource，純資料載體)
 *
 * @param skuId              商品編號
 * @param initialStock       初始庫存
 * @param concurrentRequests 總併發請求數
 * @param useLock            是否啟用分散式鎖
 * @param lockMode           鎖模式
 * @param successCount       成功扣減筆數
 * @param outOfStockCount    庫存不足遭拒筆數
 * @param lockTimeoutCount   搶鎖逾時遭拒筆數
 * @param finalStock          壓測結束後剩餘庫存
 * @param persistedOrderCount 實際寫入 JPA 訂單表 ({@code redis_flash_sale_order}) 之訂單筆數
 * @param oversold            是否發生超賣
 * @param elapsedMillis      整場壓測總耗時（毫秒）
 * @param summary            壓測結論摘要
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record FlashSaleSimulatedResource(
        String skuId,
        int initialStock,
        int concurrentRequests,
        boolean useLock,
        String lockMode,
        int successCount,
        int outOfStockCount,
        int lockTimeoutCount,
        int finalStock,
        long persistedOrderCount,
        boolean oversold,
        long elapsedMillis,
        String summary
) {
}
