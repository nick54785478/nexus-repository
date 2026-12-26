package com.infra.redis.presentation.resource.out;

import java.time.Instant;

/**
 * 高併發秒殺壓測紀錄查詢回應載體 (Response Resource — 遵循 AGENTS.md 3-2: N + Ved + Resource，純資料載體)
 *
 * @param id                 紀錄主鍵 ID
 * @param skuId              商品編號
 * @param initialStock       初始庫存
 * @param concurrentRequests 併發請求數
 * @param useLock            是否啟用分散式鎖
 * @param lockMode           鎖模式
 * @param successCount       成功扣減筆數
 * @param outOfStockCount    庫存不足筆數
 * @param lockTimeoutCount   搶鎖逾時筆數
 * @param finalStock          壓測結束剩餘庫存
 * @param persistedOrderCount 資料庫實際寫入訂單筆數 ({@code redis_flash_sale_order})
 * @param oversold            是否超賣
 * @param elapsedMillis      總耗時（毫秒）
 * @param traceId            全鏈路追蹤碼
 * @param summary            結論摘要
 * @param recordedAt         紀錄時間
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record FlashSaleRecordRetrievedResource(
        Long id,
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
        String traceId,
        String summary,
        Instant recordedAt
) {
}
