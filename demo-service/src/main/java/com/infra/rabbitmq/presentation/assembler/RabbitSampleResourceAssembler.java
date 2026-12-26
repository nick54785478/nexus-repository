package com.infra.rabbitmq.presentation.assembler;

import com.infra.rabbitmq.application.contract.DelaySampleDispatchedResult;
import com.infra.rabbitmq.application.contract.DispatchDelaySampleCommand;
import com.infra.rabbitmq.presentation.resource.in.DispatchDelaySampleResource;
import com.infra.rabbitmq.presentation.resource.out.DelaySampleDispatchedResource;
import org.springframework.stereotype.Component;

/**
 * RabbitMQ Sample 表現層防腐轉換器 (Presentation Resource Assembler)
 * <p>
 * 遵循 AGENTS.md 規範：所有 Resource 與 Command / Result 的資料轉換統一收斂於 {@code assembler/} 套件。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Component
public class RabbitSampleResourceAssembler {

    /**
     * 將 HTTP 請求載體轉換為應用層命令
     *
     * @param resource    請求載體
     * @param useEnvelope 是否採 {@code DelayTaskEnvelope} 模式封裝
     * @return 應用層命令物件
     */
    public DispatchDelaySampleCommand toCommand(DispatchDelaySampleResource resource, boolean useEnvelope) {
        return new DispatchDelaySampleCommand(
                resource.bizId(),
                resource.content(),
                resource.delaySeconds(),
                useEnvelope
        );
    }

    /**
     * 將應用層結果 DTO 轉換為 HTTP 回應載體
     *
     * @param result 應用層派發結果
     * @return 對外回應載體
     */
    public DelaySampleDispatchedResource toResource(DelaySampleDispatchedResult result) {
        return new DelaySampleDispatchedResource(
                result.bizId(),
                result.delaySeconds(),
                result.protocol(),
                result.adapterName(),
                result.dispatchMode(),
                result.message()
        );
    }
}
