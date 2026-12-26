package com.infra.redis.presentation.resource.in;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 冪等防重送下單示範請求載體 (Request Resource — 遵循 AGENTS.md 3-1: V + N + Resource，純資料載體)
 *
 * @param requestId       客戶端冪等請求唯一識別碼
 * @param ttlSeconds      冪等鍵存活秒數
 * @param simulateFailure 是否模擬業務失敗並釋放冪等鍵以允許後續重試
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Schema(description = "冪等防重送示範請求參數")
public record SubmitIdempotentOrderResource(
        @Schema(description = "冪等請求唯一識別碼（重複傳相同值將被攔截）", example = "REQ-ORDER-20261226-001")
        String requestId,

        @Schema(description = "冪等防重保留秒數", example = "60")
        Long ttlSeconds,

        @Schema(description = "是否模擬業務失敗並主動釋放冪等鍵（驗證異常重試機制）", example = "false")
        boolean simulateFailure
) {
}
