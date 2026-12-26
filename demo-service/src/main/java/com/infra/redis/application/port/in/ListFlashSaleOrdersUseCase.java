package com.infra.redis.application.port.in;

import com.infra.redis.application.contract.FlashSaleOrderGottenResult;
import com.infra.redis.application.contract.ListFlashSaleOrdersQuery;

import java.util.List;

/**
 * 查詢搶購成功訂單明細用例契約 (List Flash Sale Orders UseCase — CQRS Query Side Inbound Port)
 * <p>
 * 遵循 AGENTS.md 規範 3-8：Inbound Port 採單一職責設計並以 {@code UseCase} 結尾。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface ListFlashSaleOrdersUseCase {

    /**
     * 查詢寫入 JPA 表 ({@code redis_flash_sale_order}) 之搶購成功訂單明細
     *
     * @param query 查詢條件（可選依 {@code skuId} 篩選）
     * @return 搶購訂單 DTO 清單
     */
    List<FlashSaleOrderGottenResult> list(ListFlashSaleOrdersQuery query);
}
