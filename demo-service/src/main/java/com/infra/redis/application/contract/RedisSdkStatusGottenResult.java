package com.infra.redis.application.contract;

/**
 * Redis SDK 裝配與配置狀態查詢結果 DTO (遵循 AGENTS.md 3-6: N + Gotten + Result，純資料載體)
 *
 * @param enabled               Redis SDK 是否啟用
 * @param keyPrefix             實際生效之全域 Key 命名空間前綴
 * @param lockDefaultWaitTime   分散式鎖預設搶鎖等待時間
 * @param lockWatchdogTimeout   Redisson Watchdog 預設續期超時時間
 * @param cacheTtlJitterPercent 快取 TTL 隨機抖動百分比
 * @param lockAdapter           分散式鎖操作器實作類別名稱
 * @param rateLimiterAdapter    分散式限流器實作類別名稱
 * @param cacheAdapter          純 JSON 快取操作器實作類別名稱
 * @param idempotencyAdapter    原子冪等去重儲存實作類別名稱
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record RedisSdkStatusGottenResult(
        boolean enabled,
        String keyPrefix,
        String lockDefaultWaitTime,
        String lockWatchdogTimeout,
        int cacheTtlJitterPercent,
        String lockAdapter,
        String rateLimiterAdapter,
        String cacheAdapter,
        String idempotencyAdapter
) {
}
