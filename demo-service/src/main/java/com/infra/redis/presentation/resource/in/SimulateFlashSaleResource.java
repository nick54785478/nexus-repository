package com.infra.redis.presentation.resource.in;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 高併發秒殺壓測請求載體 (Request Resource — 遵循 AGENTS.md 3-1: V + N + Resource，純資料載體)
 *
 * @param skuId              商品編號
 * @param initialStock       初始庫存數量
 * @param concurrentRequests 同時發起之併發搶購數
 * @param useLock            是否啟用 Redis 分散式鎖（false 可觀察無鎖併發超賣）
 * @param fairLock           啟用鎖時是否使用公平鎖
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Schema(description = "高併發秒殺扣庫存壓測請求參數")
public record SimulateFlashSaleResource(
        @Schema(description = "秒殺商品編號", example = "SKU-IPHONE-17")
        String skuId,

        @Schema(description = "初始庫存數量", example = "10")
        Integer initialStock,

        @Schema(description = "同時發起之併發請求數（支援最高 10000 搶 10 電商秒殺壓測）", example = "10000")
        Integer concurrentRequests,

        @Schema(description = "是否啟用 Redis 分散式鎖（true=零超賣；false=展示無鎖超賣現象）", example = "true")
        boolean useLock,

        @Schema(description = "啟用鎖時是否使用公平鎖模式", example = "false")
        boolean fairLock
) {
}
