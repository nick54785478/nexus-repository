package com.infra.redis.presentation.resource.in;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 分散式令牌桶限流檢查請求載體 (Request Resource — 遵循 AGENTS.md 3-1: V + N + Resource，純資料載體)
 *
 * @param resourceKey   受限流保護之資源識別鍵
 * @param maxPermits    視窗內最大允許請求次數
 * @param windowSeconds 統計時間視窗秒數
 * @param attempts      連續測試次數（大於 maxPermits 時單次呼叫即可看出放行與拒載數量）
 * @param throwOnLimit  當 attempts=1 且觸發限流時，是否直接拋出 429 RateLimitExceededException
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Schema(description = "分散式令牌桶限流檢查請求參數")
public record CheckRateLimitResource(
        @Schema(description = "限流資源鍵名（例如 sms:0912345678）", example = "sms:0912345678")
        String resourceKey,

        @Schema(description = "時間視窗內最大允許次數", example = "3")
        Long maxPermits,

        @Schema(description = "時間視窗長度（秒）", example = "10")
        Long windowSeconds,

        @Schema(description = "連續嘗試次數（設為 5 可一次觀測 3 次放行 + 2 次限流攔截）", example = "5")
        Integer attempts,

        @Schema(description = "單次測試 (attempts=1) 觸發限流時是否直拋 429 異常", example = "true")
        boolean throwOnLimit
) {
}
