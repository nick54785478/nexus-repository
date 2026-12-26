package com.infra.redis.application.port.in;

import com.infra.redis.application.contract.ListRateLimitRecordsQuery;
import com.infra.redis.application.contract.RateLimitRecordGottenResult;

import java.util.List;

/**
 * 查詢限流測試紀錄清單用例契約 (List Rate Limit Records UseCase — CQRS Query Side Inbound Port)
 * <p>
 * 遵循 AGENTS.md 規範 3-8：Inbound Port 採單一職責設計並以 {@code UseCase} 結尾，接收 {@link ListRateLimitRecordsQuery}。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface ListRateLimitRecordsUseCase {

    /**
     * 查詢 JPA 資料庫記錄之最近限流測試明細
     *
     * @param query 限流紀錄查詢條件（含可選 {@code resourceKey}）
     * @return 限流測試紀錄 DTO 清單
     */
    List<RateLimitRecordGottenResult> list(ListRateLimitRecordsQuery query);
}
