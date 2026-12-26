package com.infra.redis.application.contract;

/**
 * 分散式令牌桶限流檢查命令 (Command — 遵循 AGENTS.md 3-4: V + N + Command)
 *
 * @param resourceKey   受保護資源識別鍵（例如 API 或使用者 ID）
 * @param maxPermits    視窗內最大允許令牌數
 * @param windowSeconds 令牌桶統計時間視窗（秒）
 * @param attempts      連續發起之測試次數（設為大於 maxPermits 可單次呼叫即觀察放行與限流對比）
 * @param throwOnLimit  單次測試 ({@code attempts == 1}) 觸發限流時是否直接拋出 429 異常
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record CheckRateLimitCommand(
        String resourceKey,
        Long maxPermits,
        Long windowSeconds,
        Integer attempts,
        boolean throwOnLimit
) {
}
