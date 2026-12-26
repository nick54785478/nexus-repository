package com.infra.redis.application.contract;

import java.time.Instant;

/**
 * 搶購成功訂單查詢結果 DTO (遵循 AGENTS.md 3-6: N + Gotten + Result，純資料載體)
 *
 * @param orderId          雪花訂單主鍵 ID
 * @param skuId            商品編號
 * @param buyerId          搶購買家識別碼
 * @param lockMode         扣減時使用之鎖模式
 * @param stockAfterDeduct 扣減後當下剩餘庫存
 * @param traceId          全鏈路追蹤碼
 * @param createdOrderAt   成單時間
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record FlashSaleOrderGottenResult(
        Long orderId,
        String skuId,
        String buyerId,
        String lockMode,
        int stockAfterDeduct,
        String traceId,
        Instant createdOrderAt
) {
}
