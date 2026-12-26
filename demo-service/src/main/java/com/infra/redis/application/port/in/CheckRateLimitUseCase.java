package com.infra.redis.application.port.in;

import com.infra.redis.application.contract.CheckRateLimitCommand;
import com.infra.redis.application.contract.RateLimitCheckedResult;

/**
 * 分散式令牌桶限流檢查用例契約 (Check Rate Limit UseCase — Inbound Port)
 * <p>
 * 遵循 AGENTS.md 規範 3-8：Inbound Port 採單一職責設計並以 {@code UseCase} 結尾。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface CheckRateLimitUseCase {

    /**
     * 執行分散式令牌桶限流檢查並寫入 JPA 限流測試紀錄表
     *
     * @param command 限流檢查命令
     * @return 限流統計結果 DTO
     */
    RateLimitCheckedResult check(CheckRateLimitCommand command);
}
