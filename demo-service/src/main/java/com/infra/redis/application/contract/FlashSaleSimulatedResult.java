package com.infra.redis.application.contract;

/**
 * 高併發秒殺扣庫存模擬結果資料載體 (Application DTO — 純資料載體)
 *
 * @param skuId              商品編號
 * @param initialStock       初始庫存
 * @param concurrentRequests 總併發請求數
 * @param useLock            是否啟用分散式鎖
 * @param lockMode           使用之鎖模式（WATCHDOG / FAIR_WATCHDOG / NONE）
 * @param successCount       成功扣減庫存筆數
 * @param outOfStockCount    因庫存不足遭拒筆數
 * @param lockTimeoutCount   因搶鎖逾時遭拒筆數
 * @param finalStock          壓測結束後 Redis 剩餘庫存
 * @param persistedOrderCount 實際寫入 JPA 訂單表 ({@code redis_flash_sale_order}) 之訂單總筆數
 * @param oversold            是否發生超賣（成功數或 DB 訂單數大於初始庫存，或剩餘庫存為負）
 * @param elapsedMillis      整場高併發壓測總耗時（毫秒）
 * @param summary            壓測結論摘要
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record FlashSaleSimulatedResult(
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
