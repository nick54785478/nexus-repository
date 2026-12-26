package com.infra.redis.application.contract;

/**
 * 分散式鎖執行結果資料載體 (Application DTO — 純資料載體)
 *
 * @param lockKey       實際套用之邏輯鎖鍵名
 * @param lockMode      鎖模式說明（WATCHDOG_AUTO_RENEW / FIXED_LEASE / FAIR_WATCHDOG）
 * @param waitSeconds   搶鎖等待秒數
 * @param holdMillis    臨界區實際持鎖耗時（毫秒）
 * @param elapsedMillis 整體執行耗時（毫秒）
 * @param message       執行結果說明
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record DistributedLockExecutedResult(
        String lockKey,
        String lockMode,
        long waitSeconds,
        long holdMillis,
        long elapsedMillis,
        String message
) {
}
