package com.infra.rabbitmq.infrastructure.adapter;

import com.blcpgt.sdk.rabbitmq.application.contract.DelayTaskEnvelope;
import com.blcpgt.sdk.rabbitmq.application.port.RabbitDelayPublisher;
import com.blcpgt.sdk.rabbitmq.config.RabbitSdkProperties;
import com.infra.rabbitmq.application.contract.DelaySampleTriggeredEvent;
import com.infra.rabbitmq.application.port.out.DelaySamplePublisherPort;
import com.infra.rabbitmq.config.RabbitSampleTopologyConfig;
import org.springframework.stereotype.Component;

/**
 * RabbitMQ 延遲範例訊息發布適配器 (Outbound Adapter)
 * <p>
 * <b>【六角形架構定位】</b><br>
 * 遵循 AGENTS.md 規範 3-9：位於基礎設施層 {@code infrastructure/adapter/} 且以 {@code Adapter} 結尾，
 * 實作應用層出站埠 {@link DelaySamplePublisherPort}，將所有 RabbitMQ SDK 技術細節
 * （包含 {@link RabbitDelayPublisher}、{@link DelayTaskEnvelope}、{@link RabbitSdkProperties} 與佇列拓撲常數）
 * 嚴格封裝於基礎設施邊界之內。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Component
public class RabbitDelaySamplePublisherAdapter implements DelaySamplePublisherPort {

    private final RabbitDelayPublisher rabbitDelayPublisher;
    private final RabbitSdkProperties rabbitSdkProperties;

    /**
     * 建構 RabbitMQ 延遲範例發布適配器
     *
     * @param rabbitDelayPublisher SDK 暴露之延遲發布埠（底層自動依配置切換 AMQP 0.9.1 / AMQP 1.0）
     * @param rabbitSdkProperties  SDK 協議配置屬性
     */
    public RabbitDelaySamplePublisherAdapter(
            RabbitDelayPublisher rabbitDelayPublisher,
            RabbitSdkProperties rabbitSdkProperties) {
        this.rabbitDelayPublisher = rabbitDelayPublisher;
        this.rabbitSdkProperties = rabbitSdkProperties;
    }

    /**
     * 透過 {@link RabbitDelayPublisher} 直接以 {@code BaseEvent} 型別投遞至延遲緩衝佇列
     *
     * @param event       延遲範例觸發事件
     * @param delayMillis 延遲時間（毫秒）
     */
    @Override
    public void publishEvent(DelaySampleTriggeredEvent event, long delayMillis) {
        rabbitDelayPublisher.publishDelayed(
                RabbitSampleTopologyConfig.SAMPLE_DELAY_TTL_QUEUE,
                event,
                delayMillis
        );
    }

    /**
     * 將事件包裝為 {@link DelayTaskEnvelope} 並透過 {@link RabbitDelayPublisher} 投遞至延遲緩衝佇列
     *
     * @param taskType    任務類型標籤
     * @param event       延遲範例觸發事件
     * @param delayMillis 延遲時間（毫秒）
     * @param traceId     全鏈路追蹤識別碼
     */
    @Override
    public void publishEnvelope(String taskType, DelaySampleTriggeredEvent event, long delayMillis, String traceId) {
        DelayTaskEnvelope<DelaySampleTriggeredEvent> envelope = DelayTaskEnvelope.of(
                taskType, event, delayMillis, traceId
        );
        rabbitDelayPublisher.publishDelayed(
                RabbitSampleTopologyConfig.SAMPLE_ENVELOPE_DELAY_TTL_QUEUE,
                envelope
        );
    }

    @Override
    public String getActiveProtocol() {
        return rabbitSdkProperties.getProtocol().name();
    }

    @Override
    public String getAdapterName() {
        return rabbitDelayPublisher.getClass().getSimpleName();
    }

    @Override
    public String getTargetQueue() {
        return RabbitSampleTopologyConfig.SAMPLE_DELAY_TTL_QUEUE;
    }
}
