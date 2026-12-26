package com.infra.redis.application.contract;

import java.time.Instant;

/**
 * 限流測試紀錄查詢結果 DTO (遵循 AGENTS.md 3-6: N + Gotten + Result，純資料載體)
 *
 * @param id            紀錄主鍵 ID（雪花 ID）
 * @param resourceKey   受保護資源鍵名
 * @param attemptNo     當次測試序號
 * @param maxPermits    視窗內最大允許次數
 * @param windowSeconds 時間視窗（秒）
 * @param allowed       是否獲准放行
 * @param status        狀態（ALLOWED / REJECTED）
 * @param traceId       全鏈路追蹤碼
 * @param remark        備註說明
 * @param recordedAt    紀錄時間
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record RateLimitRecordGottenResult(
        Long id,
        String resourceKey,
        int attemptNo,
        long maxPermits,
        long windowSeconds,
        boolean allowed,
        String status,
        String traceId,
        String remark,
        Instant recordedAt
) {
}
