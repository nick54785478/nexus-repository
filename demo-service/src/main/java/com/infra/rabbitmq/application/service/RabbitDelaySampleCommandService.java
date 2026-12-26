package com.infra.rabbitmq.application.service;

import com.infra.rabbitmq.application.contract.DelaySampleDispatchedResult;
import com.infra.rabbitmq.application.contract.DelaySampleTriggeredEvent;
import com.infra.rabbitmq.application.contract.DispatchDelaySampleCommand;
import com.infra.rabbitmq.application.port.in.DispatchDelaySampleUseCase;
import com.infra.rabbitmq.application.port.out.DelaySamplePublisherPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

/**
 * RabbitMQ 延遲範例命令應用服務 (CQRS Command Service - Inbound Adapter)
 * <p>
 * <b>【六角形架構定位】</b><br>
 * 遵循 AGENTS.md 規範 3-9：實作入站埠 {@link DispatchDelaySampleUseCase}，
 * 並僅依賴應用層自有出站埠 {@link DelaySamplePublisherPort} 進行延遲事件投遞；
 * 應用層對 RabbitMQ SDK、AMQP 0.9.1 / AMQP 1.0 協議細節、外殼封裝與佇列拓撲維持零感知。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Service
public class RabbitDelaySampleCommandService implements DispatchDelaySampleUseCase {

    private static final Logger log = LoggerFactory.getLogger(RabbitDelaySampleCommandService.class);
    private static final String DELAY_SAMPLE_TASK_TYPE = "DELAY_SAMPLE_TASK";

    private final DelaySamplePublisherPort delaySamplePublisherPort;

    /**
     * 建構延遲範例命令應用服務
     *
     * @param delaySamplePublisherPort 延遲範例訊息發布出站埠
     */
    public RabbitDelaySampleCommandService(DelaySamplePublisherPort delaySamplePublisherPort) {
        this.delaySamplePublisherPort = delaySamplePublisherPort;
    }

    /**
     * 執行延遲事件派發流程（依據 {@code useEnvelope} 委派至出站埠以純事件或標準外殼模式發布）
     *
     * @param command 派發延遲範例命令
     * @return 派發結果 DTO
     */
    @Override
    public DelaySampleDispatchedResult dispatch(DispatchDelaySampleCommand command) {
        String bizId = (command.bizId() != null && !command.bizId().isBlank())
                ? command.bizId()
                : "RMQ-SAMPLE-" + System.currentTimeMillis();
        String content = (command.content() != null && !command.content().isBlank())
                ? command.content()
                : "RabbitMQ Sample 延遲調度驗證訊息";
        long delaySeconds = command.delaySeconds() > 0 ? command.delaySeconds() : 10L;
        long delayMillis = delaySeconds * 1000L;

        DelaySampleTriggeredEvent event = new DelaySampleTriggeredEvent(
                bizId, content, delaySeconds, System.currentTimeMillis()
        );

        String dispatchMode;
        if (command.useEnvelope()) {
            delaySamplePublisherPort.publishEnvelope(
                    DELAY_SAMPLE_TASK_TYPE, event, delayMillis, MDC.get("traceId")
            );
            dispatchMode = "DELAY_TASK_ENVELOPE";
        } else {
            delaySamplePublisherPort.publishEvent(event, delayMillis);
            dispatchMode = "BASE_EVENT";
        }

        String protocol = delaySamplePublisherPort.getActiveProtocol();
        String adapterName = delaySamplePublisherPort.getAdapterName();
        String targetQueue = delaySamplePublisherPort.getTargetQueue();

        log.info("[RabbitSampleService] 已派發延遲範例訊息: BizId=[{}], Delay=[{}s], Mode=[{}], Protocol=[{}], Adapter=[{}]",
                bizId, delaySeconds, dispatchMode, protocol, adapterName);

        return new DelaySampleDispatchedResult(
                bizId,
                delaySeconds,
                protocol,
                adapterName,
                dispatchMode,
                String.format("已透過 %s (%s) 投遞至 %s，預計 %d 秒後轉發至消費佇列",
                        protocol, dispatchMode, targetQueue, delaySeconds)
        );
    }
}
