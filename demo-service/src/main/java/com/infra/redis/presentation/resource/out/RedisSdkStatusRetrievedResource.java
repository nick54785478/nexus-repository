package com.infra.redis.presentation.resource.out;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Redis SDK 裝配狀態查詢回應載體 (Response Resource — 遵循 AGENTS.md 3-2: N + Ved + Resource，純資料載體)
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
@Schema(description = "Redis SDK 裝配與 Watchdog 配置狀態回應載體")
public record RedisSdkStatusRetrievedResource(
        @Schema(description = "Redis SDK 總開關狀態", example = "true")
        boolean enabled,

        @Schema(description = "實際生效之全域 Key 命名空間前綴", example = "demo-service")
        String keyPrefix,

        @Schema(description = "分散式鎖預設最長搶鎖等待時間", example = "PT3S")
        String lockDefaultWaitTime,

        @Schema(description = "Redisson Watchdog 預設鎖超時時間", example = "PT30S")
        String lockWatchdogTimeout,

        @Schema(description = "快取防雪崩 TTL 隨機抖動百分比", example = "10")
        int cacheTtlJitterPercent,

        @Schema(description = "分散式鎖操作器實際裝配之 Adapter 類別")
        String lockAdapter,

        @Schema(description = "分散式限流器實際裝配之 Adapter 類別")
        String rateLimiterAdapter,

        @Schema(description = "純 JSON 快取操作器實際裝配之 Adapter 類別")
        String cacheAdapter,

        @Schema(description = "原子冪等去重儲存實際裝配之 Adapter 類別")
        String idempotencyAdapter
) {
}
