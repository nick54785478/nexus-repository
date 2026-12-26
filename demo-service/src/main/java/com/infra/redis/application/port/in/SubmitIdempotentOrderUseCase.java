package com.infra.redis.application.port.in;

import com.infra.redis.application.contract.IdempotentOrderSubmittedResult;
import com.infra.redis.application.contract.SubmitIdempotentOrderCommand;

/**
 * 冪等防重送下單用例契約 (Submit Idempotent Order UseCase — Inbound Port)
 * <p>
 * 遵循 AGENTS.md 規範 3-8：Inbound Port 採單一職責設計並以 {@code UseCase} 結尾。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface SubmitIdempotentOrderUseCase {

    /**
     * 執行原子冪等防重送提交示範（支援模擬業務失敗主動釋放鍵允許重試）
     *
     * @param command 冪等提交命令
     * @return 冪等判定結果 DTO
     */
    IdempotentOrderSubmittedResult submit(SubmitIdempotentOrderCommand command);
}
