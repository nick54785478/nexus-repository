package com.infra.redis.application.contract;

/**
 * 冪等防重送執行結果資料載體 (Application DTO — 純資料載體)
 *
 * @param requestId         客戶端冪等請求識別碼
 * @param accepted          本次請求是否為首次進入並成功受理
 * @param duplicate         是否判定為重複請求而遭攔截
 * @param releasedOnFailure 是否因模擬業務失敗而主動釋放冪等鍵
 * @param ttlSeconds        冪等鍵保留秒數
 * @param message           執行結果說明
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record IdempotentOrderSubmittedResult(
        String requestId,
        boolean accepted,
        boolean duplicate,
        boolean releasedOnFailure,
        long ttlSeconds,
        String message
) {
}
