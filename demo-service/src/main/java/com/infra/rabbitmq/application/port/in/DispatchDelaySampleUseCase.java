package com.infra.rabbitmq.application.port.in;

import com.infra.rabbitmq.application.contract.DelaySampleDispatchedResult;
import com.infra.rabbitmq.application.contract.DispatchDelaySampleCommand;

/**
 * 派發 RabbitMQ 延遲範例訊息用例 (Inbound Port / UseCase)
 * <p>
 * 遵循 AGENTS.md 規範 3-8：Inbound Port 一律以 {@code UseCase} 結尾。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface DispatchDelaySampleUseCase {

    /**
     * 派發延遲測試事件至 RabbitMQ（支援直接投遞 {@code BaseEvent} 或封裝為 {@code DelayTaskEnvelope}）
     *
     * @param command 派發延遲範例命令
     * @return 派發結果資料載體
     */
    DelaySampleDispatchedResult dispatch(DispatchDelaySampleCommand command);
}
