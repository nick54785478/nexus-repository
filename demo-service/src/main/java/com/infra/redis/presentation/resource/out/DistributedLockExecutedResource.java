package com.infra.redis.presentation.resource.out;

/**
 * 分散式鎖示範回應載體 (Response Resource — 遵循 AGENTS.md 3-2: N + Ved + Resource，純資料載體)
 *
 * @param lockKey       實際套用之邏輯鎖鍵名
 * @param lockMode      鎖模式
 * @param waitSeconds   搶鎖等待秒數
 * @param holdMillis    臨界區模擬耗時（毫秒）
 * @param elapsedMillis 整體執行耗時（毫秒）
 * @param message       執行結果說明
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record DistributedLockExecutedResource(
        String lockKey,
        String lockMode,
        long waitSeconds,
        long holdMillis,
        long elapsedMillis,
        String message
) {
}
