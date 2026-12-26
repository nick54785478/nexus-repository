package com.infra.redis.presentation.resource.in;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 分散式鎖示範請求載體 (Request Resource — 遵循 AGENTS.md 3-1: V + N + Resource，純資料載體)
 *
 * @param lockKey      邏輯鎖鍵名
 * @param holdMillis   持鎖模擬耗時（毫秒）
 * @param waitSeconds  最長搶鎖等待秒數
 * @param fairLock     是否使用公平鎖模式
 * @param leaseSeconds 固定租約秒數（留空或 <=0 表示啟用 Redisson Watchdog 自動續期）
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Schema(description = "執行分散式鎖示範請求參數")
public record ExecuteDistributedLockResource(
        @Schema(description = "業務邏輯鎖鍵名", example = "order-1001")
        String lockKey,

        @Schema(description = "臨界區模擬耗時（毫秒，上限 30000ms）", example = "500")
        long holdMillis,

        @Schema(description = "搶鎖最長等待秒數（留空採預設 3 秒）", example = "3")
        Long waitSeconds,

        @Schema(description = "是否使用公平鎖（先到先得 + Watchdog）", example = "false")
        boolean fairLock,

        @Schema(description = "顯式固定租約秒數（留空或 0 代表啟用 Watchdog 自動續期）", example = "0")
        Long leaseSeconds
) {
}
