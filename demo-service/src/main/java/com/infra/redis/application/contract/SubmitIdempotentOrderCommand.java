package com.infra.redis.application.contract;

/**
 * 冪等防重送下單示範命令 (Command — 遵循 AGENTS.md 3-4: V + N + Command)
 *
 * @param requestId       客戶端冪等請求唯一識別碼（相同 ID 重送將被攔截）
 * @param ttlSeconds      冪等鍵保留時間（秒）
 * @param simulateFailure 是否模擬業務處理失敗並主動釋放冪等鍵（驗證異常後允許重試機制）
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record SubmitIdempotentOrderCommand(
        String requestId,
        Long ttlSeconds,
        boolean simulateFailure
) {
}
