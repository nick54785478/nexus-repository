package com.infra.rabbitmq.adapter;

import com.infra.common.model.DelayTaskEnvelope;
import com.infra.common.port.messaging.DelayQueuePublisherPort;
import com.infra.rabbitmq.template.InfraRabbitTemplate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 延遲佇列發布器適配器 (實作 DelayQueuePublisherPort)
 * 透過 RabbitMQ TTL/DLX 機制實現時間調度
 */
@Slf4j
@RequiredArgsConstructor
public class RabbitDelayQueuePublisherAdapter implements DelayQueuePublisherPort {

    private final InfraRabbitTemplate infraRabbitTemplate;

    @Override
    public void publishDelayed(String queueOrRoutingKey, Object message, long delayMillis) {
        infraRabbitTemplate.sendDelayed(queueOrRoutingKey, message, delayMillis);
    }

    @Override
    public <T> void publishDelayed(String queueOrRoutingKey, DelayTaskEnvelope<T> taskEnvelope) {
        infraRabbitTemplate.sendDelayed(queueOrRoutingKey, taskEnvelope, taskEnvelope.getDelayMillis());
    }
}
