package com.infra.redis.application.contract;

/**
 * 分散式令牌桶限流檢查結果資料載體 (Application DTO — 純資料載體)
 *
 * @param resourceKey   受保護資源邏輯鍵
 * @param maxPermits    時間視窗內最大允許令牌數
 * @param windowSeconds 時間視窗（秒）
 * @param totalAttempts 實際執行之總嘗試次數
 * @param allowedCount  獲准放行次數
 * @param rejectedCount 遭限流攔截次數
 * @param message       結果說明
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record RateLimitCheckedResult(
        String resourceKey,
        long maxPermits,
        long windowSeconds,
        int totalAttempts,
        int allowedCount,
        int rejectedCount,
        String message
) {
}
