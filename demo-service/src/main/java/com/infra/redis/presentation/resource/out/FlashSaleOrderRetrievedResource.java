package com.infra.redis.presentation.resource.out;

import java.time.Instant;

/**
 * 搶購成功訂單明細回應載體 (Response Resource — 遵循 AGENTS.md 3-2: N + Ved + Resource，純資料載體)
 *
 * @param orderId          雪花訂單主鍵 ID
 * @param skuId            商品編號
 * @param buyerId          買家識別碼
 * @param lockMode         扣減當下鎖模式
 * @param stockAfterDeduct 扣減後剩餘庫存
 * @param traceId          全鏈路追蹤碼
 * @param createdOrderAt   成單時間
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record FlashSaleOrderRetrievedResource(
        Long orderId,
        String skuId,
        String buyerId,
        String lockMode,
        int stockAfterDeduct,
        String traceId,
        Instant createdOrderAt
) {
}
