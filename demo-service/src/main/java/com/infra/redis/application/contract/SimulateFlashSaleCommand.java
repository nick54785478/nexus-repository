package com.infra.redis.application.contract;

/**
 * 高併發秒殺扣庫存模擬命令 (Command — 遵循 AGENTS.md 3-4: V + N + Command)
 *
 * @param skuId              商品編號（留空時採用預設編號）
 * @param initialStock       初始化至 Redis 之庫存數量
 * @param concurrentRequests 同時發起的併發搶購請求數
 * @param useLock            是否啟用 Redis 分散式鎖保護（false 可直觀對比無鎖超賣現象）
 * @param fairLock           啟用鎖時是否使用公平鎖模式
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record SimulateFlashSaleCommand(
        String skuId,
        Integer initialStock,
        Integer concurrentRequests,
        boolean useLock,
        boolean fairLock
) {
}
