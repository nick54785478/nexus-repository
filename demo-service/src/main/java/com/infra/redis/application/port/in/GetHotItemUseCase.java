package com.infra.redis.application.port.in;

import com.infra.redis.application.contract.GetHotItemQuery;
import com.infra.redis.application.contract.HotItemGottenResult;

/**
 * 查詢熱點商品用例契約 (Get Hot Item UseCase — CQRS Query Side Inbound Port)
 * <p>
 * 遵循 AGENTS.md 規範 3-8：Inbound Port 採單一職責設計並以 {@code UseCase} 結尾，接收 {@link GetHotItemQuery}。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface GetHotItemUseCase {

    /**
     * 透過單飛防擊穿快取模式查詢熱點商品
     *
     * @param query 查詢熱點商品參數
     * @return 熱點商品查詢結果 DTO
     */
    HotItemGottenResult get(GetHotItemQuery query);
}
