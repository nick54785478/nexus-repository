package com.infra.redis.presentation.resource.out;

/**
 * 冪等防重送回應載體 (Response Resource — 遵循 AGENTS.md 3-2: N + Ved + Resource，純資料載體)
 *
 * @param requestId         客戶端冪等請求識別碼
 * @param accepted          是否受理成功
 * @param duplicate         是否判定為重複請求
 * @param releasedOnFailure 是否因模擬異常而主動釋放冪等鍵
 * @param ttlSeconds        冪等鍵保留秒數
 * @param message           執行結果說明
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record IdempotentOrderSubmittedResource(
        String requestId,
        boolean accepted,
        boolean duplicate,
        boolean releasedOnFailure,
        long ttlSeconds,
        String message
) {
}
