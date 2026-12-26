package com.infra.redis.presentation.resource.out;

/**
 * 分散式令牌桶限流檢查回應載體 (Response Resource — 遵循 AGENTS.md 3-2: N + Ved + Resource，純資料載體)
 *
 * @param resourceKey   受保護資源鍵名
 * @param maxPermits    視窗內最大允許令牌數
 * @param windowSeconds 時間視窗秒數
 * @param totalAttempts 總嘗試次數
 * @param allowedCount  獲准放行次數
 * @param rejectedCount 遭限流攔截次數
 * @param message       結果說明
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record RateLimitCheckedResource(
        String resourceKey,
        long maxPermits,
        long windowSeconds,
        int totalAttempts,
        int allowedCount,
        int rejectedCount,
        String message
) {
}
