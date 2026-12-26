package com.infra.redis.application.port.in;

/**
 * 清空限流測試紀錄用例契約 (Clear Rate Limit Records UseCase — Inbound Port)
 * <p>
 * 遵循 AGENTS.md 規範 3-8：Inbound Port 採單一職責設計並以 {@code UseCase} 結尾。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface ClearRateLimitRecordsUseCase {

    /**
     * 清空 JPA 限流測試紀錄表 ({@code redis_rate_limit_record})，便於重新執行限流壓測
     */
    void clear();
}
